package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/**
 * Documenti del welfare: si fotografano una o più pagine (o si caricano PDF e foto), l'app propone cartella, nome e data
 * e, dopo la conferma, mette il PDF in ordine nella cartella scelta.
 * Il lavoro in corso sta su disco: se Android chiude l'app mentre è aperta la fotocamera, si riprende da lì.
 */
class WelfareScannerActivity : Activity() {

    private lateinit var radice: LinearLayout
    private val lavoro = Executors.newSingleThreadExecutor()
    private var finestra: AlertDialog? = null
    private var occupato = false
    private val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    private val base by lazy { File(filesDir, "scansione").apply { mkdirs() } }
    private val coda by lazy { File(base, "coda").apply { mkdirs() } }
    private val foto by lazy { File(base, "foto.jpg") }
    private fun pagine() = base.listFiles { f -> f.name.startsWith("pagina_") && f.name.endsWith(".jpg") }.orEmpty().sortedBy { it.name }
    /** I documenti pronti da archiviare. Il nome è «ordine__nome originale.pdf». */
    private fun daArchiviare() = coda.listFiles { f -> f.name.endsWith(".pdf") }.orEmpty().sortedBy { it.name }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Documenti welfare"
        radice = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        radice.setOnApplyWindowInsetsListener { v, insets ->
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                v.setPadding(b.left, b.top, b.right, b.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            }
            insets
        }
        setContentView(radice)
        // Con savedInstanceState il risultato della fotocamera arriva subito dopo e ci pensa lui.
        if (savedInstanceState == null) foto.delete()
        elenco()
    }

    override fun onDestroy() {
        finestra?.dismiss()
        lavoro.shutdown()
        super.onDestroy()
    }

    // ---------- schermata principale ----------

    private fun elenco() {
        radice.removeAllViews()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(16)) }
        radice.addView(ScrollView(this).apply { addView(col) }, LinearLayout.LayoutParams(-1, 0, 1f))
        col.addView(testo("Documenti welfare", 22f, Stile.testo, true))
        col.addView(testo("Fotografa tutte le pagine di un documento, poi tocca «Archivia». Oppure carica PDF e foto già pronti, anche più di uno.", 13f, Stile.secondario))

        val cartella = CartellaDocumenti.scelta(this)
        col.addView(testo(if (cartella == null) "Prima scegli dove salvare i documenti: crea o scegli una cartella, per esempio in Documenti."
            else "Salvo in: ${CartellaDocumenti.nome(cartella)}", 14f, Stile.testo, true))
        col.addView(pulsante(if (cartella == null) "Scegli la cartella" else "Cambia cartella") { scegliCartella() })

        if (occupato) {
            col.addView(testo("Un momento, sto lavorando sul documento…", 15f, Stile.primario, true))
        } else {
            val pagine = pagine()
            col.addView(pulsante(if (pagine.isEmpty()) "Fotografa un documento" else "Fotografa un'altra pagina") { fotografa() })
            if (pagine.isNotEmpty()) {
                col.addView(testo("Documento in corso: ${pagine.size} ${if (pagine.size == 1) "pagina" else "pagine"}", 16f, Stile.testo, true))
                pagine.forEachIndexed { i, f -> col.addView(rigaPagina(i + 1, f)) }
                col.addView(pulsante("Archivia questo documento") { chiudiDocumento() })
            } else {
                col.addView(pulsante("Carica file (PDF o foto)") { scegliFile() })
            }
            val attesa = daArchiviare().size
            if (attesa > 0) {
                col.addView(testo(if (attesa == 1) "C'è 1 documento da archiviare." else "Ci sono $attesa documenti da archiviare.", 14f, Stile.testo, true))
                col.addView(pulsante("Continua ad archiviare") { prossimo() })
            }
        }
        col.addView(testo("Tutto resta sul telefono: l'app non invia i documenti a nessuno. La lettura automatica può sbagliare: controlla sempre cartella, nome e data, " +
            "e conserva gli originali. I PDF nella cartella possono essere visti da altre app che hanno accesso ai tuoi file.", 12f, Stile.secondario))
        rifinisci()
    }

    private fun rigaPagina(n: Int, f: File) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(6), 0, dp(6))
        addView(ImageView(context).apply {
            setImageBitmap(ImmaginiScanner.carica(f, 300))
            contentDescription = "Pagina $n"
        }, LinearLayout.LayoutParams(dp(64), dp(84)))
        addView(testo("Pagina $n", 15f, Stile.testo).apply { setPadding(dp(12), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(Button(context).apply {
            text = "Togli"
            setOnClickListener {
                mostra(AlertDialog.Builder(this@WelfareScannerActivity).setTitle("Togliere la pagina $n?")
                    .setPositiveButton("Togli") { _, _ -> f.delete(); elenco() }.setNegativeButton("Annulla", null))
            }
        })
    }

    // ---------- scelta di cartella, foto e file ----------

    private fun scegliCartella() = avvia(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), CARTELLA)

    private fun fotografa() {
        if (serveCartella()) return
        foto.delete()
        val uri = FileProvider.getUriForFile(this, "$packageName.aggiornamenti", foto)
        avvia(Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, FOTO)
    }

    private fun scegliFile() {
        if (serveCartella()) return
        avvia(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*"))
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }, FILE)
    }

    private fun serveCartella(): Boolean {
        if (CartellaDocumenti.scelta(this) != null) return false
        avviso("Prima scegli la cartella dove salvare i documenti.")
        return true
    }

    private fun avvia(i: Intent, codice: Int) {
        try { startActivityForResult(i, codice) }
        catch (e: ActivityNotFoundException) { avviso("Sul telefono non c'è un'app per questa operazione.") }
        catch (e: SecurityException) { avviso("Il telefono non permette di aprire la fotocamera da qui.") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            FOTO -> if (resultCode == RESULT_OK && foto.length() > 0) ritaglia() else foto.delete()
            CARTELLA -> {
                val uri = data?.data
                if (resultCode == RESULT_OK && uri != null) {
                    try { CartellaDocumenti.ricorda(this, uri) } catch (e: SecurityException) { avviso("Questa cartella non si può usare: scegline un'altra.") }
                    elenco()
                }
            }
            FILE -> if (resultCode == RESULT_OK && data != null) {
                val scelti = ArrayList<Uri>()
                val clip = data.clipData
                if (clip != null) for (i in 0 until clip.itemCount) scelti += clip.getItemAt(i).uri
                else data.data?.let { scelti += it }
                if (scelti.isNotEmpty()) carica(scelti)
            }
        }
    }

    // ---------- ritaglio di una pagina ----------

    private fun ritaglia() = inSottofondo({
        val b = ImmaginiScanner.carica(foto, 2600) ?: throw IllegalArgumentException("Foto non leggibile")
        b to ImmaginiScanner.bordi(b)
    }, "La foto non è leggibile: riprova.") { (b, trovati) -> schermataRitaglio(b, trovati) }

    private fun schermataRitaglio(b: Bitmap, trovati: FloatArray?) {
        radice.removeAllViews()
        radice.addView(testo(if (trovati != null) "Controlla i bordi: trascina gli angoli verdi se non sono giusti."
            else "Non distinguo il foglio: trascina gli angoli verdi sui suoi bordi.", 15f, Stile.testo, true).apply { setPadding(dp(16), dp(10), dp(16), dp(6)) })
        val vista = RitaglioView(this, b, trovati ?: ImmaginiScanner.angoliInteri(b))
        radice.addView(vista, LinearLayout.LayoutParams(-1, 0, 1f))
        val sotto = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(8)) }
        val chiaro = CheckBox(this).apply { text = "Sfondo bianco, senza ombre"; isChecked = true; setTextColor(Stile.testo) }
        sotto.addView(chiaro)
        sotto.addView(LinearLayout(this).apply {
            addView(Button(context).apply { text = "Rifai"; setOnClickListener { elenco(); fotografa() } }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(Button(context).apply { text = "Tutta la foto"; setOnClickListener { vista.tuttaLaFoto() } }, LinearLayout.LayoutParams(0, -2, 1f))
        })
        sotto.addView(pulsante("Usa questa pagina") {
            val angoli = vista.angoli.copyOf()
            if (!BordiFoglio.valido(angoli)) { avviso("Gli angoli sono incrociati: rimettili ai quattro bordi del foglio."); return@pulsante }
            val schiarisci = chiaro.isChecked
            inSottofondo({
                ImmaginiScanner.salvaJpeg(ImmaginiScanner.raddrizza(b, angoli, schiarisci), File(base, "pagina_${System.currentTimeMillis()}.jpg"))
                foto.delete()
            }, "Non sono riuscito a salvare la pagina: riprova.") { }
        })
        radice.addView(sotto)
        rifinisci()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!occupato && foto.exists()) { foto.delete(); elenco(); return }
        if (pagine().isEmpty() && daArchiviare().isEmpty()) {
            @Suppress("DEPRECATION") super.onBackPressed()
            return
        }
        mostra(AlertDialog.Builder(this).setTitle("Documenti non archiviati")
            .setMessage("Quello che hai fatto resta nell'app: lo ritrovi qui la prossima volta.")
            .setPositiveButton("Esci") { _, _ -> finish() }.setNegativeButton("Resta", null))
    }

    // ---------- documenti pronti ----------

    private fun nuovoInCoda(nome: String): File {
        val pulito = nome.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace("__", "_").trim().take(80)
        return File(coda, "${System.currentTimeMillis()}-${System.nanoTime()}__$pulito.pdf")
    }

    private fun chiudiDocumento() {
        val fogli = pagine()
        inSottofondo({
            PdfScanner.crea(this, fogli, nuovoInCoda(""))
            fogli.forEach { it.delete() }
        }, "Non sono riuscito a creare il PDF: le pagine sono ancora qui.") { prossimo() }
    }

    private fun carica(scelti: List<Uri>) = inSottofondo({
        var falliti = 0
        scelti.forEach { uri ->
            val copia = File(base, "caricato.tmp")
            val immagine = File(base, "caricato.jpg")
            try {
                (contentResolver.openInputStream(uri) ?: throw IllegalArgumentException("File non leggibile")).use { i -> copia.outputStream().use { i.copyTo(it) } }
                val nome = nomeOriginale(uri).substringBeforeLast('.')
                val inizio = ByteArray(5).also { b -> copia.inputStream().use { it.read(b) } }
                if (String(inizio, Charsets.ISO_8859_1) == "%PDF-") {
                    if (!copia.renameTo(nuovoInCoda(nome))) throw IllegalArgumentException("File non copiato")
                } else {
                    val b = ImmaginiScanner.carica(copia, 2200) ?: throw IllegalArgumentException("Immagine non leggibile")
                    ImmaginiScanner.salvaJpeg(b, immagine)
                    // I nomi delle foto (IMG_2026…) non dicono niente: meglio leggere il testo.
                    PdfScanner.crea(this, listOf(immagine), nuovoInCoda(""))
                }
            } catch (e: Exception) { falliti++ } finally { copia.delete(); immagine.delete() }
        }
        falliti
    }, "Non sono riuscito a caricare i file.") { falliti ->
        if (falliti > 0) avviso(if (falliti == 1) "1 file non è leggibile e l'ho saltato." else "$falliti file non sono leggibili e li ho saltati.")
        prossimo()
    }

    private fun nomeOriginale(uri: Uri): String = try {
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: ""
    } catch (e: Exception) { "" }

    private class Letto(val file: File, val proposta: PropostaWelfare, val anteprima: Bitmap?)

    /** Legge il prossimo documento in attesa e chiede conferma. */
    private fun prossimo() {
        val f = daArchiviare().firstOrNull() ?: return
        inSottofondo({
            val nome = f.name.substringAfter("__").removeSuffix(".pdf")
            Letto(f, SmistaWelfare.proponi(PdfScanner.testo(this, f), LocalDate.now(), nome), PdfScanner.pagine(f, 1, 600).firstOrNull())
        }, "Non riesco a leggere il documento.") { chiedi(it) }
    }

    private fun chiedi(l: Letto) {
        val p = l.proposta
        val cartelle = CartellaWelfare.values()
        var data = p.data ?: LocalDate.now()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8)) }
        l.anteprima?.let { b ->
            col.addView(ImageView(this).apply { setImageBitmap(b); adjustViewBounds = true; contentDescription = "Anteprima della prima pagina" },
                LinearLayout.LayoutParams(-1, dp(200)))
        }
        if (!p.riconosciuto) col.addView(testo("Non ho capito che documento è: scegli tu.", 13f, Stile.secondario))
        col.addView(testo("Cartella", 13f, Stile.secondario))
        val scelta = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, cartelle.map { it.nome })
            setSelection(p.cartella.ordinal)
        }
        col.addView(scelta)
        col.addView(testo("Nome", 13f, Stile.secondario))
        val nome = EditText(this).apply {
            setText(p.nome)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        col.addView(nome)
        val btnData = Button(this)
        fun scriviData() { btnData.text = "Data del documento: ${fmt.format(data)}" }
        scriviData()
        btnData.setOnClickListener {
            DatePickerDialog(this, { _, a, m, g -> data = LocalDate.of(a, m + 1, g); scriviData() }, data.year, data.monthValue - 1, data.dayOfMonth).show()
        }
        col.addView(btnData)
        if (p.data == null) col.addView(testo("Non ho trovato la data: ho messo oggi, controllala.", 13f, Stile.secondario))
        val scadenza = CheckBox(this).apply {
            text = "È una spesa da rimborsare: aggiungila a Richieste e scadenze (${RichiesteWelfare.GIORNI} giorni dalla data qui sopra)"
            isChecked = p.spesa
        }
        col.addView(scadenza)
        mostra(AlertDialog.Builder(this).setTitle("Controlla e archivia").setCancelable(false)
            .setView(ScrollView(this).apply { addView(col) })
            .setPositiveButton("Archivia") { _, _ ->
                archivia(l.file, cartelle[scelta.selectedItemPosition.coerceAtLeast(0)], nome.text.toString(), data, scadenza.isChecked)
            }
            .setNeutralButton("Elimina") { _, _ ->
                mostra(AlertDialog.Builder(this).setTitle("Eliminare questa scansione?")
                    .setMessage("Si elimina solo la copia nell'app. Se l'hai caricata da un file, il tuo file resta dov'è.")
                    .setPositiveButton("Elimina") { _, _ -> l.file.delete(); elenco(); prossimo() }
                    .setNegativeButton("Annulla") { _, _ -> chiedi(l) }.setCancelable(false))
            }
            .setNegativeButton("Più tardi", null))
    }

    private fun archivia(f: File, cartella: CartellaWelfare, nome: String, data: LocalDate, scadenza: Boolean) {
        val tree = CartellaDocumenti.scelta(this)
        if (tree == null) { avviso("La cartella non è più disponibile: sceglila di nuovo, poi continua ad archiviare."); elenco(); return }
        inSottofondo({
            val esito = CartellaDocumenti.salva(this, tree, f, SmistaWelfare.percorso(data, cartella), SmistaWelfare.nomeFile(data, nome))
            f.delete()
            esito
        }, "Non sono riuscito a salvare nella cartella. Il documento è ancora qui: riprova o cambia cartella.") { (uri, percorso) ->
            if (scadenza) RichiesteWelfare.salva(this, RichiesteWelfare.carica(this) +
                RichiestaWelfare(System.currentTimeMillis(), nome.trim().ifBlank { "Richiesta welfare" }, data, false))
            if (daArchiviare().isNotEmpty()) { avviso("Archiviato: $percorso"); prossimo() } else mostra(AlertDialog.Builder(this)
                .setTitle("Documento archiviato")
                .setMessage(percorso + if (scadenza) "\n\nScadenza per il rimborso: ${fmt.format(data.plusDays(RichiesteWelfare.GIORNI.toLong()))}" else "")
                .setPositiveButton("Scansiona un altro") { _, _ -> fotografa() }
                .setNeutralButton("Apri") { _, _ -> apri(uri) }
                .setNegativeButton("Fine") { _, _ -> if (pagine().isEmpty()) finish() })
        }
    }

    private fun apri(uri: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (e: ActivityNotFoundException) { avviso("Sul telefono non c'è un'app per aprire i PDF.") }
    }

    // ---------- servizio ----------

    /** Esegue [cosa] senza bloccare lo schermo; alla fine torna all'elenco e passa il risultato a [poi]. */
    private fun <T> inSottofondo(cosa: () -> T, errore: String, poi: (T) -> Unit) {
        if (occupato) return
        occupato = true
        elenco()
        lavoro.execute {
            val r = try { Result.success(cosa()) } catch (e: Exception) { Result.failure<T>(e) } catch (e: OutOfMemoryError) { Result.failure<T>(e) }
            runOnUiThread {
                occupato = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                elenco()
                r.fold({ poi(it) }, { avviso(errore) })
            }
        }
    }

    private fun mostra(b: AlertDialog.Builder) {
        finestra?.dismiss()
        finestra = b.show()
    }

    private fun avviso(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    private fun rifinisci() { window.decorView.post { Stile.rifinisci(window.decorView) } }

    private fun pulsante(t: String, azione: () -> Unit) = Button(this).apply {
        text = t
        setOnClickListener { azione() }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) }
    }

    private fun testo(t: String, dimensione: Float, colore: Int, grassetto: Boolean = false) = TextView(this).apply {
        text = t; textSize = dimensione; setTextColor(colore)
        setPadding(0, dp(6), 0, dp(4))
        if (grassetto) setTypeface(typeface, Typeface.BOLD)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val FOTO = 7201
        const val CARTELLA = 7202
        const val FILE = 7203
    }
}
