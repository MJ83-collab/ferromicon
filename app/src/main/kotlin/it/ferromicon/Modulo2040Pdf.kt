package it.ferromicon

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File

/** Compila il modulo M2040 (modello PDF vuoto fornito dall'utente) e lo salva nei file dell'app. */
object Modulo2040Pdf {
    fun crea(ctx: Context, campi: Map<String, String>, nomeFile: String): File {
        PDFBoxResourceLoader.init(ctx.applicationContext)
        val dir = File(ctx.filesDir, "m2040").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, nomeFile)
        val modello = File(ctx.filesDir, "m2040_modello.pdf")
        check(modello.exists()) { "Modello del modulo non presente: copia il PDF vuoto in m2040_modello.pdf." }
        modello.inputStream().use { input ->
            PDDocument.load(input).use { doc ->
                val form = doc.documentCatalog.acroForm
                form.needAppearances = true
                for ((nome, valore) in campi) {
                    val f = form.getField(nome) ?: continue
                    runCatching { f.setValue(valore) }
                }
                doc.save(out)
            }
        }
        return out
    }
}
