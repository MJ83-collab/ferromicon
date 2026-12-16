package it.ferromicon

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File

/** Compila il modulo M2040 (assets/m2040.pdf, vuoto) e lo salva nei file dell'app. */
object Modulo2040Pdf {
    fun crea(ctx: Context, campi: Map<String, String>, nomeFile: String): File {
        PDFBoxResourceLoader.init(ctx.applicationContext)
        val dir = File(ctx.filesDir, "m2040").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, nomeFile)
        ctx.assets.open("m2040.pdf").use { input ->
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
