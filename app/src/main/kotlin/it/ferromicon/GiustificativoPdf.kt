package it.ferromicon

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.File

/**
 * Crea un giustificativo di assenza generico, con campi compilabili, disegnato dall'app (nessun modulo aziendale incluso).
 * I dati sono quelli dell'utente: li può cambiare nel PDF prima di condividerlo.
 */
object GiustificativoPdf {
    private val COLONNE = listOf("Nome" to 105f, "CID" to 55f, "Dal" to 30f, "Al" to 30f, "Codice" to 50f, "Descrizione" to 265f)

    fun crea(ctx: Context, campi: Map<String, String>, nomeFile: String): File {
        PDFBoxResourceLoader.init(ctx.applicationContext)
        val dir = File(ctx.filesDir, "giustificativi").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, nomeFile)
        PDDocument().use { doc ->
            val pagina = PDPage(PDRectangle.A4)
            doc.addPage(pagina)
            val form = PDAcroForm(doc)
            doc.documentCatalog.acroForm = form
            val risorse = PDResources()
            risorse.put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA)
            form.defaultResources = risorse
            form.defaultAppearance = "/Helv 9 Tf 0 g"
            val alto = pagina.mediaBox.height
            val sinistra = 30f

            fun campo(nome: String, x: Float, y: Float, w: Float, h: Float) {
                val f = PDTextField(form)
                f.partialName = nome
                f.defaultAppearance = "/Helv 9 Tf 0 g"
                val widget = PDAnnotationWidget()
                widget.rectangle = PDRectangle(x, y, w, h)
                widget.page = pagina
                widget.isPrinted = true
                f.widgets = listOf(widget)
                form.fields.add(f)
                pagina.annotations.add(widget)
                if (campi[nome] != null) f.value = campi[nome]
            }

            PDPageContentStream(doc, pagina).use { cs ->
                cs.beginText(); cs.setFont(PDType1Font.HELVETICA_BOLD, 15f); cs.newLineAtOffset(sinistra, alto - 45f)
                cs.showText("Giustificativi di assenza"); cs.endText()
                cs.beginText(); cs.setFont(PDType1Font.HELVETICA, 8f); cs.newLineAtOffset(sinistra, alto - 58f)
                cs.showText("Modulo generico creato da Ferromicon. Non e' un modulo ufficiale: controlla e completa i dati."); cs.endText()
                for ((etichetta, x) in listOf("Mese" to sinistra, "Anno" to 170f, "Impianto" to 260f, "Data" to 400f)) {
                    cs.beginText(); cs.setFont(PDType1Font.HELVETICA, 8f); cs.newLineAtOffset(x, alto - 82f)
                    cs.showText(etichetta); cs.endText()
                }
                var x = sinistra
                for ((titolo, larg) in COLONNE) {
                    cs.beginText(); cs.setFont(PDType1Font.HELVETICA_BOLD, 8f); cs.newLineAtOffset(x + 2f, alto - 132f)
                    cs.showText(titolo); cs.endText()
                    x += larg
                }
                for (r in 0..Giustificativo.RIGHE_MAX) {
                    val y = alto - 140f - r * 36f
                    cs.moveTo(sinistra, y); cs.lineTo(sinistra + COLONNE.sumOf { it.second.toDouble() }.toFloat(), y); cs.stroke()
                }
                cs.beginText(); cs.setFont(PDType1Font.HELVETICA, 9f); cs.newLineAtOffset(sinistra, 60f)
                cs.showText("Firma: ______________________________"); cs.endText()
            }
            campo("mese", sinistra, alto - 100f, 130f, 16f)
            campo("anno", 170f, alto - 100f, 80f, 16f)
            campo("impianto", 260f, alto - 100f, 130f, 16f)
            campo("data", 400f, alto - 100f, 150f, 16f)
            for (n in 1..Giustificativo.RIGHE_MAX) {
                val y = alto - 140f - n * 36f + 8f
                var x = sinistra
                for ((nome, larg) in COLONNE) {
                    campo("${nome.lowercase()}_$n", x + 1f, y, larg - 2f, 20f)
                    x += larg
                }
            }
            form.needAppearances = true
            doc.save(out)
        }
        return out
    }

    /** Legge i campi di un PDF con moduli (come quelli creati da Ferromicon). Vuoto se il PDF non ha campi. */
    fun leggiCampi(ctx: Context, input: java.io.InputStream): Map<String, String> {
        PDFBoxResourceLoader.init(ctx.applicationContext)
        PDDocument.load(input).use { doc ->
            val form = doc.documentCatalog.acroForm ?: return emptyMap()
            return form.fields.associate { it.fullyQualifiedName to (it.valueAsString ?: "") }
        }
    }
}
