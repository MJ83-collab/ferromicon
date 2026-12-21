package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File

/**
 * Manuale operativo e normativo (PDF) nella Wiki: importa, apre, esporta.
 * Il file resta solo sul telefono, nella cartella interna dell'app. Non entra nel repository.
 */
class WikiPdf(private val a: Activity, private val web: WebView) {

    companion object {
        const val RICHIESTA_IMPORTA = 4101
        const val RICHIESTA_ESPORTA = 4102
        private const val NOME = "manuale_operativo.pdf"
    }

    private val file: File get() = File(a.filesDir, NOME)

    fun presente(): Boolean = file.isFile && file.length() > 0

    /** Ponte JavaScript: la pagina chiama Android.importa(), Android.apri(), Android.esporta(). */
    inner class Ponte {
        @JavascriptInterface
        fun importa() { a.runOnUiThread { chiediImporta() } }

        @JavascriptInterface
        fun apri() { a.runOnUiThread { apri() } }

        @JavascriptInterface
        fun esporta() { a.runOnUiThread { chiediEsporta() } }
    }

    /** Dice alla pagina se il manuale c'è. */
    fun aggiornaStato() {
        val testo = if (presente()) "Manuale presente sul telefono (${file.length() / 1024} KB)."
                    else "Nessun manuale caricato."
        val script = "aggiornaStatoManuale(${JSONObject.quote(testo)}, ${presente()});"
        web.post { web.evaluateJavascript(script, null) }
    }

    private fun chiediImporta() {
        if (!presente()) { lanciaImporta(); return }
        AlertDialog.Builder(a)
            .setTitle("Sostituire il manuale?")
            .setMessage("Sul telefono c'è già un manuale. Il nuovo PDF lo sostituisce.")
            .setPositiveButton("Sostituisci") { _, _ -> lanciaImporta() }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun lanciaImporta() {
        a.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/pdf"
        }, RICHIESTA_IMPORTA)
    }

    /** Copia il PDF scelto nella cartella interna. Restituisce il messaggio da mostrare. */
    fun importa(uri: Uri): String {
        val tmp = File(a.filesDir, "$NOME.tmp")
        return try {
            val letti = a.contentResolver.openInputStream(uri)?.use { ins ->
                tmp.outputStream().use { ins.copyTo(it) }
            }
            if (letti == null) return "Non riesco a leggere il file."
            val intestazione = ByteArray(5)
            val n = tmp.inputStream().use { it.read(intestazione) }
            if (n < 5 || String(intestazione) != "%PDF-") {
                tmp.delete()
                return "Il file scelto non è un PDF."
            }
            file.delete()
            if (!tmp.renameTo(file)) { tmp.delete(); return "Import non riuscito: salvataggio fallito." }
            "Manuale importato."
        } catch (e: Exception) {
            tmp.delete()
            "Import non riuscito: ${e.message ?: "errore sconosciuto"}"
        }
    }

    /** Apre il PDF con il lettore PDF del telefono. */
    fun apri() {
        if (!presente()) { Toast.makeText(a, "Prima importa un PDF.", Toast.LENGTH_LONG).show(); return }
        try {
            // Il provider esistente copre già la cartella interna dell'app (file_paths.xml).
            val uri = FileProvider.getUriForFile(a, "${a.packageName}.aggiornamenti", file)
            a.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (e: Exception) {
            Toast.makeText(a, "Non trovo un lettore PDF sul telefono.", Toast.LENGTH_LONG).show()
        }
    }

    private fun chiediEsporta() {
        if (!presente()) { Toast.makeText(a, "Prima importa un PDF.", Toast.LENGTH_LONG).show(); return }
        a.startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/pdf"
            putExtra(Intent.EXTRA_TITLE, "Manuale_operativo.pdf")
        }, RICHIESTA_ESPORTA)
    }

    /** Copia il PDF nel file scelto dall'utente. Restituisce il messaggio da mostrare. */
    fun esportaIn(uri: Uri): String = try {
        val copiati = a.contentResolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        }
        if (copiati == null) "Export non riuscito: file di destinazione non disponibile." else "Manuale esportato."
    } catch (e: Exception) {
        "Export non riuscito: ${e.message ?: "errore sconosciuto"}"
    }
}
