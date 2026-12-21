package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.EditText
import android.widget.Toast
import androidx.core.content.FileProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Manuali PDF nella Wiki: più file, ognuno con un titolo modificabile.
 * I file restano solo sul telefono, nella cartella interna dell'app. Non entrano nel repository.
 * Importare un PDF non cancella mai gli altri. Il vecchio manuale unico (manuale_operativo.pdf) diventa "Manuale 1" al primo uso.
 */
class WikiPdf(private val a: Activity, private val web: WebView) {

    companion object {
        const val RICHIESTA_IMPORTA = 4101
        const val RICHIESTA_ESPORTA = 4102
        private const val CARTELLA = "manuali"
        private const val INDICE = "indice.json"
        private const val VECCHIO = "manuale_operativo.pdf"
    }

    data class Manuale(val id: String, var titolo: String, val creato: Long)

    private val cartella: File get() = File(a.filesDir, CARTELLA).apply { mkdirs() }
    private val indice: File get() = File(cartella, INDICE)
    private var esportaId: String? = null

    /** Elenco dei manuali, nell'ordine di caricamento. */
    fun elenco(): MutableList<Manuale> {
        migra()
        val out = mutableListOf<Manuale>()
        try {
            val arr = JSONArray(indice.takeIf { it.isFile }?.readText() ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val m = Manuale(o.getString("id"), o.getString("titolo"), o.optLong("creato", 0L))
                if (file(m.id).isFile) out += m
            }
        } catch (e: Exception) { /* indice illeggibile: si ricomincia dall'elenco vuoto, i PDF restano */ }
        return out
    }

    private fun salva(lista: List<Manuale>) {
        val arr = JSONArray()
        lista.forEach { arr.put(JSONObject().put("id", it.id).put("titolo", it.titolo).put("creato", it.creato)) }
        val tmp = File(cartella, "$INDICE.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(indice)) { indice.delete(); tmp.renameTo(indice) }
    }

    private fun file(id: String) = File(cartella, "$id.pdf")
    private fun fileGuida(id: String) = File(cartella, "$id.guida.json")
    private fun guida(id: String): JSONObject? = try { fileGuida(id).takeIf { it.isFile }?.let { JSONObject(it.readText()) } } catch (e: Exception) { null }
    @Volatile private var guidaInCorso = false

    /**
     * Crea la guida di tutti i manuali: pagine, se c'è testo, e i titoli trovati con la loro pagina.
     * Gira in un thread a parte. Un PDF che non si riesce a leggere non blocca gli altri e non fa chiudere l'app.
     */
    private fun creaGuida() {
        if (guidaInCorso) { Toast.makeText(a, "La guida è già in preparazione.", Toast.LENGTH_SHORT).show(); return }
        val lista = elenco()
        if (lista.isEmpty()) { Toast.makeText(a, "Prima importa un PDF.", Toast.LENGTH_LONG).show(); return }
        guidaInCorso = true
        Toast.makeText(a, "Creo la guida di ${lista.size} manuali…", Toast.LENGTH_SHORT).show()
        Thread {
            var ok = 0
            lista.forEachIndexed { n, m ->
                a.runOnUiThread { web.evaluateJavascript("statoGuida(${JSONObject.quote("Guida: ${n + 1} di ${lista.size}…")});", null) }
                try {
                    if (!PdfPronto.fatto) { PDFBoxResourceLoader.init(a.applicationContext); PdfPronto.fatto = true }
                    PDDocument.load(file(m.id), MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                        val tot = doc.numberOfPages
                        val stripper = PDFTextStripper()
                        val testi = (1..tot).map { pg -> stripper.startPage = pg; stripper.endPage = pg; stripper.getText(doc) }
                        val parole = testi.sumOf { t -> t.split(Regex("\\s+")).count { it.length > 1 } }
                        val titoli = JSONArray()
                        TitoliManuale.trova(testi).forEach { titoli.put(JSONObject().put("p", it.pagina).put("t", it.testo)) }
                        val g = JSONObject().put("pagine", tot).put("parole", parole).put("scansione", parole < 20 * tot)
                            .put("creata", System.currentTimeMillis()).put("titoli", titoli)
                        fileGuida(m.id).writeText(g.toString())
                        ok++
                    }
                } catch (e: Throwable) {
                    // PDF protetto, rovinato o troppo grande per la memoria: si salta, gli altri vanno avanti.
                }
            }
            a.runOnUiThread {
                guidaInCorso = false
                Toast.makeText(a, if (ok == lista.size) "Guida pronta." else "Guida pronta per $ok manuali su ${lista.size}: gli altri non si leggono.", Toast.LENGTH_LONG).show()
                aggiornaStato()
            }
        }.start()
    }

    /** Apre il manuale nel visore dell'app, alla pagina indicata. */
    fun leggi(id: String, pagina: Int) {
        if (!file(id).isFile) { Toast.makeText(a, "Manuale non trovato.", Toast.LENGTH_LONG).show(); return }
        val titolo = elenco().firstOrNull { it.id == id }?.titolo ?: "Manuale"
        a.startActivity(Intent(a, ManualeVisoreActivity::class.java)
            .putExtra(ManualeVisoreActivity.EXTRA_FILE, file(id).absolutePath)
            .putExtra(ManualeVisoreActivity.EXTRA_TITOLO, titolo)
            .putExtra(ManualeVisoreActivity.EXTRA_PAGINA, pagina))
    }

    /** Al primo uso sposta il vecchio manuale unico nell'elenco, senza perderlo. */
    private fun migra() {
        val vecchio = File(a.filesDir, VECCHIO)
        if (!vecchio.isFile || vecchio.length() == 0L) return
        val id = "m" + System.currentTimeMillis()
        if (vecchio.renameTo(file(id))) {
            val lista = try { JSONArray(indice.takeIf { it.isFile }?.readText() ?: "[]") } catch (e: Exception) { JSONArray() }
            val arr = JSONArray().put(JSONObject().put("id", id).put("titolo", "Manuale 1").put("creato", System.currentTimeMillis()))
            for (i in 0 until lista.length()) arr.put(lista.getJSONObject(i))
            File(cartella, "$INDICE.tmp").writeText(arr.toString())
            File(cartella, "$INDICE.tmp").renameTo(indice)
        }
    }

    /** Ponte JavaScript: la pagina chiama questi metodi. */
    inner class Ponte {
        @JavascriptInterface fun importa() { a.runOnUiThread { lanciaImporta() } }
        @JavascriptInterface fun apri(id: String) { a.runOnUiThread { apri(id) } }
        @JavascriptInterface fun esporta(id: String) { a.runOnUiThread { chiediEsporta(id) } }
        @JavascriptInterface fun rinomina(id: String) { a.runOnUiThread { chiediRinomina(id) } }
        @JavascriptInterface fun cancella(id: String) { a.runOnUiThread { chiediCancella(id) } }
        @JavascriptInterface fun creaGuida() { a.runOnUiThread { creaGuida() } }
        @JavascriptInterface fun leggi(id: String, pagina: Int) { a.runOnUiThread { leggi(id, pagina) } }
    }

    /** Manda alla pagina l'elenco dei manuali. */
    fun aggiornaStato() {
        val arr = JSONArray()
        elenco().forEach { m ->
            val f = file(m.id)
            val o = JSONObject().put("id", m.id).put("titolo", m.titolo).put("kb", f.length() / 1024).put("creato", m.creato)
            guida(m.id)?.let { o.put("guida", it) }
            arr.put(o)
        }
        val script = "aggiornaManuali(${JSONObject.quote(arr.toString())});"
        web.post { web.evaluateJavascript(script, null) }
    }

    private fun lanciaImporta() {
        a.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/pdf"
        }, RICHIESTA_IMPORTA)
    }

    /**
     * Copia il PDF scelto in un nuovo manuale. La copia gira in un thread a parte, così l'app non si blocca.
     * Gli altri manuali restano. Il nuovo file compare nell'elenco solo quando è salvato per intero.
     */
    fun importaDa(uri: Uri, alFinire: (String) -> Unit) {
        Thread {
            val id = "m" + System.currentTimeMillis()
            val tmp = File(cartella, "$id.tmp")
            val esito = try {
                val letti = a.contentResolver.openInputStream(uri)?.use { ins -> tmp.outputStream().use { ins.copyTo(it) } }
                if (letti == null) "Non riesco a leggere il file."
                else {
                    val intestazione = ByteArray(5)
                    val n = tmp.inputStream().use { it.read(intestazione) }
                    if (n < 5 || String(intestazione) != "%PDF-") {
                        tmp.delete(); "Il file scelto non è un PDF."
                    } else if (!tmp.renameTo(file(id))) {
                        tmp.delete(); "Import non riuscito: salvataggio fallito."
                    } else {
                        val lista = elenco()
                        lista.add(Manuale(id, "Manuale ${lista.size + 1}", System.currentTimeMillis()))
                        salva(lista)
                        "Manuale importato. Puoi cambiarne il titolo."
                    }
                }
            } catch (e: Exception) {
                tmp.delete()
                "Import non riuscito: ${e.message ?: "errore sconosciuto"}"
            }
            a.runOnUiThread { alFinire(esito); aggiornaStato() }
        }.start()
    }

    /** Apre il PDF con il lettore PDF del telefono. */
    fun apri(id: String) {
        val f = file(id)
        if (!f.isFile) { Toast.makeText(a, "Manuale non trovato.", Toast.LENGTH_LONG).show(); return }
        try {
            val uri = FileProvider.getUriForFile(a, "${a.packageName}.aggiornamenti", f)
            a.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (e: Exception) {
            Toast.makeText(a, "Non trovo un lettore PDF sul telefono.", Toast.LENGTH_LONG).show()
        }
    }

    private fun chiediRinomina(id: String) {
        val lista = elenco()
        val m = lista.firstOrNull { it.id == id } ?: return
        val campo = EditText(a).apply {
            inputType = InputType.TYPE_CLASS_TEXT
            setText(m.titolo)
            setSelection(m.titolo.length)
        }
        AlertDialog.Builder(a)
            .setTitle("Titolo del manuale")
            .setView(campo)
            .setPositiveButton("Salva") { _, _ ->
                val nuovo = campo.text.toString().trim()
                if (nuovo.isEmpty()) { Toast.makeText(a, "Il titolo non può essere vuoto.", Toast.LENGTH_LONG).show(); return@setPositiveButton }
                m.titolo = nuovo
                salva(lista)
                aggiornaStato()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun chiediCancella(id: String) {
        val m = elenco().firstOrNull { it.id == id } ?: return
        AlertDialog.Builder(a)
            .setTitle("Cancellare \"${m.titolo}\"?")
            .setMessage("Il PDF viene cancellato dal telefono. Se non l'hai esportato, non si recupera. Gli altri manuali restano.")
            .setPositiveButton("Cancella") { _, _ ->
                file(id).delete()
                fileGuida(id).delete()
                salva(elenco().filter { it.id != id })
                aggiornaStato()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun chiediEsporta(id: String) {
        if (!file(id).isFile) { Toast.makeText(a, "Manuale non trovato.", Toast.LENGTH_LONG).show(); return }
        esportaId = id
        val titolo = elenco().firstOrNull { it.id == id }?.titolo ?: "Manuale"
        a.startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/pdf"
            putExtra(Intent.EXTRA_TITLE, "$titolo.pdf")
        }, RICHIESTA_ESPORTA)
    }

    /** Copia il manuale scelto nel file indicato dall'utente. Restituisce il messaggio da mostrare. */
    fun esportaIn(uri: Uri): String {
        val id = esportaId ?: return "Export non riuscito: nessun manuale scelto."
        return try {
            val copiati = a.contentResolver.openOutputStream(uri)?.use { out ->
                file(id).inputStream().use { it.copyTo(out) }
            }
            if (copiati == null) "Export non riuscito: file di destinazione non disponibile." else "Manuale esportato."
        } catch (e: Exception) {
            "Export non riuscito: ${e.message ?: "errore sconosciuto"}"
        }
    }
}

/** PDFBox va preparato una volta sola per tutta l'app. */
object PdfPronto { @Volatile var fatto = false }
