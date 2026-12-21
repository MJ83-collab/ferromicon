package it.ferromicon

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import com.googlecode.tesseract.android.TessBaseAPI
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.IOException
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** Immagini dello scanner: caricamento, ricerca dei bordi, raddrizzamento. */
object ImmaginiScanner {
    /** Carica la foto già girata nel verso giusto, con il lato lungo di circa [massimo] punti. */
    fun carica(f: File, massimo: Int): Bitmap? {
        val misure = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, misure)
        val lato = max(misure.outWidth, misure.outHeight)
        if (lato <= 0) return null
        var campione = 1
        while (lato / (campione * 2) >= massimo) campione *= 2
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply {
            inSampleSize = campione
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }) ?: return null
        val gradi = try {
            when (ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } catch (e: IOException) { 0f }
        val scala = minOf(1f, massimo.toFloat() / max(b.width, b.height))
        if (gradi == 0f && scala == 1f) return b
        val m = Matrix().apply { postScale(scala, scala); postRotate(gradi) }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }

    fun angoliInteri(b: Bitmap) = floatArrayOf(0f, 0f, b.width.toFloat(), 0f, b.width.toFloat(), b.height.toFloat(), 0f, b.height.toFloat())

    /** I bordi del foglio nella foto, o null se non si distinguono. */
    fun bordi(b: Bitmap): FloatArray? {
        val k = 300f / max(b.width, b.height)
        val w = (b.width * k).roundToInt().coerceAtLeast(1)
        val h = (b.height * k).roundToInt().coerceAtLeast(1)
        val piccola = Bitmap.createScaledBitmap(b, w, h, true)
        val px = IntArray(w * h)
        piccola.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) px[i] = SfondoChiaro.luce(px[i])
        val a = BordiFoglio.trova(px, w, h) ?: return null
        return FloatArray(8) { i -> if (i % 2 == 0) a[i] * b.width / w else a[i] * b.height / h }
    }

    /** Raddrizza il foglio compreso fra i quattro angoli e, se richiesto, schiarisce lo sfondo. */
    fun raddrizza(b: Bitmap, a: FloatArray, schiarisci: Boolean): Bitmap {
        fun lato(i: Int, j: Int) = hypot(a[i * 2] - a[j * 2], a[i * 2 + 1] - a[j * 2 + 1])
        var w = max(lato(0, 1), lato(3, 2)).coerceAtLeast(50f)
        var h = max(lato(0, 3), lato(1, 2)).coerceAtLeast(50f)
        val k = minOf(1f, 2200f / max(w, h))
        w *= k; h *= k
        val iw = w.roundToInt().coerceAtLeast(1)
        val ih = h.roundToInt().coerceAtLeast(1)
        val m = Matrix()
        val riuscito = m.setPolyToPoly(a, 0, floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, 4)
        if (!riuscito) throw IllegalArgumentException("Angoli non validi")
        val fuori = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888)
        Canvas(fuori).apply {
            drawColor(Color.WHITE)
            drawBitmap(b, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
        if (schiarisci) {
            val px = IntArray(iw * ih)
            fuori.getPixels(px, 0, iw, 0, 0, iw, ih)
            SfondoChiaro.applica(px, iw, ih)
            fuori.setPixels(px, 0, iw, 0, 0, iw, ih)
        }
        return fuori
    }

    fun salvaJpeg(b: Bitmap, f: File) {
        val provvisorio = File(f.path + ".tmp")
        val ok = provvisorio.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        if (!ok || !provvisorio.renameTo(f)) { provvisorio.delete(); throw IOException("Pagina non salvata") }
    }
}

/** PDF dei documenti: creazione dalle pagine, anteprima e lettura del testo (anche delle scansioni). Niente esce dal telefono. */
object PdfScanner {
    fun crea(ctx: Context, pagine: List<File>, fuori: File) {
        PDFBoxResourceLoader.init(ctx.applicationContext)
        val provvisorio = File(fuori.path + ".tmp")
        PDDocument().use { doc ->
            pagine.forEach { f ->
                val img = f.inputStream().use { JPEGFactory.createFromStream(doc, it) }
                val w = PDRectangle.A4.width
                val h = w * img.height / img.width
                val pagina = PDPage(PDRectangle(w, h))
                doc.addPage(pagina)
                PDPageContentStream(doc, pagina).use { it.drawImage(img, 0f, 0f, w, h) }
            }
            doc.save(provvisorio)
        }
        if (!provvisorio.renameTo(fuori)) throw IOException("PDF non salvato")
    }

    /** Le prime [quante] pagine come immagini larghe [larghezza] punti. */
    fun pagine(f: File, quante: Int, larghezza: Int): List<Bitmap> = try {
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                (0 until minOf(quante, r.pageCount)).map { i ->
                    r.openPage(i).use { p ->
                        val h = (larghezza.toLong() * p.height / p.width).toInt().coerceIn(1, larghezza * 3)
                        Bitmap.createBitmap(larghezza, h, Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(Color.WHITE)
                            p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                }
            }
        }
    } catch (e: Exception) { emptyList() }   // PDF protetto o rovinato

    /** Il testo del documento: quello del PDF se c'è, altrimenti letto dall'immagine. */
    fun testo(ctx: Context, f: File): String {
        val scritto = try {
            PDFBoxResourceLoader.init(ctx.applicationContext)
            PDDocument.load(f).use { doc -> PDFTextStripper().apply { endPage = 3 }.getText(doc) }
        } catch (e: Exception) { "" }
        if (scritto.count { it.isLetterOrDigit() } >= 30) return scritto
        return leggiImmagini(ctx, pagine(f, 2, 1700))
    }

    private fun leggiImmagini(ctx: Context, immagini: List<Bitmap>): String {
        if (immagini.isEmpty()) return ""
        var api: TessBaseAPI? = null
        return try {
            val base = File(ctx.noBackupFilesDir, "tesseract")
            val dati = File(base, "tessdata/ita.traineddata")
            if (!dati.exists()) {
                dati.parentFile?.mkdirs()
                val provvisorio = File(dati.path + ".tmp")
                ctx.assets.open("tessdata/ita.traineddata").use { i -> provvisorio.outputStream().use { i.copyTo(it) } }
                provvisorio.renameTo(dati)
            }
            val lettore = TessBaseAPI()
            api = lettore
            if (!lettore.init(base.path, "ita")) return ""
            immagini.joinToString("\n") { lettore.setImage(it); lettore.getUTF8Text() ?: "" }
        } catch (e: Exception) { "" } catch (e: LinkageError) { "" } finally {
            try { api?.recycle() } catch (_: Exception) { }
        }
    }
}

/** La cartella del telefono scelta dall'utente, con le sottocartelle Welfare › anno › tipo. */
object CartellaDocumenti {
    private const val CHIAVE = "cartella_documenti"
    private const val CARTELLA = DocumentsContract.Document.MIME_TYPE_DIR

    fun scelta(ctx: Context): Uri? {
        val u = WelfareDati.prefs(ctx).getString(CHIAVE, null)?.let(Uri::parse) ?: return null
        return u.takeIf { ctx.contentResolver.persistedUriPermissions.any { p -> p.uri == u && p.isWritePermission } }
    }

    fun ricorda(ctx: Context, uri: Uri) {
        ctx.contentResolver.takePersistableUriPermission(uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        WelfareDati.prefs(ctx).edit().putString(CHIAVE, uri.toString()).apply()
    }

    /** Nome leggibile, per esempio «Documenti». */
    fun nome(uri: Uri): String = DocumentsContract.getTreeDocumentId(uri).substringAfter(':').ifBlank { "memoria del telefono" }

    private class Voce(val id: String, val nome: String, val tipo: String)

    private fun contenuto(ctx: Context, tree: Uri, id: String): List<Voce> {
        val r = ArrayList<Voce>()
        val c = ctx.contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id), arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null) ?: throw IOException("Cartella non leggibile")
        c.use { while (it.moveToNext()) r += Voce(it.getString(0), it.getString(1) ?: "", it.getString(2) ?: "") }
        return r
    }

    private fun sottocartella(ctx: Context, tree: Uri, id: String, nome: String): String {
        contenuto(ctx, tree, id).firstOrNull { it.tipo == CARTELLA && it.nome.equals(nome, true) }?.let { return it.id }
        val nuova = DocumentsContract.createDocument(ctx.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, id), CARTELLA, nome)
            ?: throw IOException("Non riesco a creare la cartella $nome")
        return DocumentsContract.getDocumentId(nuova)
    }

    /** Copia [f] nella cartella giusta senza mai sovrascrivere, e controlla che sia arrivato intero. Restituisce il file e il percorso. */
    fun salva(ctx: Context, tree: Uri, f: File, percorso: List<String>, nome: String): Pair<Uri, String> {
        var id = DocumentsContract.getTreeDocumentId(tree)
        val giaWelfare = nome(tree).substringAfterLast('/').equals("Welfare", true)
        val passi = if (giaWelfare) percorso else listOf("Welfare") + percorso
        passi.forEach { id = sottocartella(ctx, tree, id, it) }
        val presenti = contenuto(ctx, tree, id).map { it.nome.lowercase() }.toSet()
        val base = nome.removeSuffix(".pdf")
        var libero = nome
        var n = 2
        while (libero.lowercase() in presenti) libero = "$base (${n++}).pdf"
        val uri = DocumentsContract.createDocument(ctx.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, id),
            "application/pdf", libero) ?: throw IOException("Non riesco a creare il file")
        try {
            (ctx.contentResolver.openOutputStream(uri, "w") ?: throw IOException("File non scrivibile")).use { o -> f.inputStream().use { it.copyTo(o) } }
            var scritti = 0L
            (ctx.contentResolver.openInputStream(uri) ?: throw IOException("File non leggibile")).use { i ->
                val b = ByteArray(65536)
                while (true) { val k = i.read(b); if (k < 0) break; scritti += k }
            }
            if (scritti != f.length()) throw IOException("Copia incompleta")
        } catch (e: Exception) {
            try { DocumentsContract.deleteDocument(ctx.contentResolver, uri) } catch (_: Exception) { }
            throw e
        }
        return uri to (passi + libero).joinToString(" › ")
    }
}
