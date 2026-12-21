package it.ferromicon

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.YearMonth

/**
 * Importa un giustificativo (PDF o scansione): si vede la pagina, si controllano le righe e si confrontano con agenda e diario.
 * Per ogni differenza si spiega il problema e si sceglie se correggere l'agenda. Tutto resta sul telefono.
 */
class ImportaGiustificativoActivity : Activity() {

    private class RigaUi(val vista: LinearLayout, val dal: EditText, val al: EditText, val codice: EditText,
                         val descrizione: EditText, val dalle: EditText, val alle: EditText, val motivo: EditText)

    private lateinit var colonna: LinearLayout
    private lateinit var righeBox: LinearLayout
    private lateinit var meseCampo: EditText
    private lateinit var annoCampo: EditText
    private val righe = ArrayList<RigaUi>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Stile.inizializza(this)
        title = "Importa giustificativo"
        colonna = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        setContentView(ScrollView(this).apply { addView(colonna) })
        schermataIniziale()
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post { Stile.rifinisci(window.decorView) }
    }

    private fun testo(t: String, size: Float = 14f, secondario: Boolean = false) = TextView(this).apply {
        text = t; textSize = size
        setTextColor(if (secondario) Stile.secondario else Stile.testo)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun bottone(t: String, azione: () -> Unit) = Button(this).apply {
        text = t; setOnClickListener { azione() }
    }

    private fun schermataIniziale() {
        colonna.removeAllViews()
        colonna.addView(testo("Scegli il PDF del giustificativo (anche una scansione). Lo vedi qui sotto e controlli le righe: " +
            "poi lo confronto con agenda e diario di bordo e ti segnalo le differenze, spiegando cosa non torna.", 14f))
        colonna.addView(testo("Se il PDF è un modulo creato da Ferromicon e compilato, le righe si riempiono da sole. " +
            "Per le scansioni a mano le scrivi tu: così sono sicure.", 13f, true))
        colonna.addView(bottone("Scegli il PDF") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "application/pdf"
            }, RICHIESTA_PDF)
        })
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK || requestCode != RICHIESTA_PDF) return
        val pagina = disegnaPagina(uri)
        val campi = runCatching { contentResolver.openInputStream(uri)?.use { GiustificativoPdf.leggiCampi(this, it) } }.getOrNull().orEmpty()
        val letto = Giustificativo.righeDaCampi(campi)
        schermataRighe(pagina, letto?.first, letto?.second.orEmpty())
        if (pagina == null) Toast.makeText(this, "Non riesco a mostrare la pagina: scrivi le righe a mano.", Toast.LENGTH_LONG).show()
    }

    private fun disegnaPagina(uri: Uri): Bitmap? = try {
        contentResolver.openFileDescriptor(uri, "r")?.let { pfd ->
            val r = PdfRenderer(pfd)
            try {
                val p = r.openPage(0)
                try {
                    val w = 1600
                    val h = (w.toFloat() * p.height / p.width).toInt()
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                } finally { p.close() }
            } finally { r.close(); pfd.close() }
        }
    } catch (e: Exception) { null }

    private fun campo(hint: String, valore: String = "", larghezza: Int = 0, numerico: Boolean = false) = EditText(this).apply {
        this.hint = hint; setText(valore); textSize = 14f; maxLines = 1
        inputType = if (numerico) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        layoutParams = if (larghezza > 0) LinearLayout.LayoutParams(dp(larghezza), -2) else LinearLayout.LayoutParams(0, -2, 1f)
    }

    private fun schermataRighe(pagina: Bitmap?, mese: YearMonth?, iniziali: List<RigaImportata>) {
        colonna.removeAllViews()
        righe.clear()
        if (pagina != null) {
            colonna.addView(testo("La pagina: scorri per vederla tutta.", 13f, true))
            colonna.addView(HorizontalScrollView(this).apply {
                addView(ImageView(this@ImportaGiustificativoActivity).apply {
                    setImageBitmap(pagina)
                    layoutParams = LinearLayout.LayoutParams(dp(900), (dp(900) * pagina.height.toFloat() / pagina.width).toInt())
                    scaleType = ImageView.ScaleType.FIT_CENTER
                })
            }, LinearLayout.LayoutParams(-1, dp(260)))
        }
        val oggi = YearMonth.now()
        val m = mese ?: oggi
        colonna.addView(testo("Mese e anno del giustificativo", 15f))
        meseCampo = campo("mese 1-12", m.monthValue.toString(), 100, true)
        annoCampo = campo("anno", m.year.toString(), 100, true)
        colonna.addView(LinearLayout(this).apply { addView(meseCampo); addView(annoCampo) })

        colonna.addView(testo("Righe del giustificativo", 15f))
        colonna.addView(testo("Giorni dal–al, codice (A003 ferie, A204 permesso, A018 ex festività, A004 chiusura aziendale, A203 permesso a ore; " +
            "vuoto per «AG retribuita»), descrizione. Per i permessi a ore scrivi anche dalle–alle (es. 14.26 e 16.21).", 12f, true))
        righeBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        colonna.addView(righeBox)
        (iniziali.ifEmpty { listOf(RigaImportata(0, 0, "", "")) }).forEach { aggiungiRiga(it) }
        colonna.addView(bottone("+ Aggiungi riga") { aggiungiRiga(null) })
        colonna.addView(bottone("Confronta con agenda e diario") { confronta() })
    }

    private fun aggiungiRiga(r: RigaImportata?) {
        val dal = campo("dal", r?.dal?.takeIf { it > 0 }?.toString().orEmpty(), 56, true)
        val al = campo("al", r?.al?.takeIf { it > 0 }?.toString().orEmpty(), 56, true)
        val codice = campo("codice", r?.codice.orEmpty(), 84)
        val descrizione = campo("descrizione", r?.descrizione.orEmpty())
        val dalle = campo("dalle", r?.dalle.orEmpty(), 84)
        val alle = campo("alle", r?.alle.orEmpty(), 84)
        val motivo = campo("motivo", r?.motivo.orEmpty())
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Stile.scheda()
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        }
        val ui = RigaUi(box, dal, al, codice, descrizione, dalle, alle, motivo)
        box.addView(LinearLayout(this).apply { addView(dal); addView(al); addView(codice); addView(descrizione) })
        box.addView(LinearLayout(this).apply {
            addView(dalle); addView(alle); addView(motivo)
            addView(Button(this@ImportaGiustificativoActivity).apply {
                text = "✕"; setOnClickListener { righeBox.removeView(box); righe.remove(ui) }
            })
        })
        righe += ui
        righeBox.addView(box)
    }

    private fun confronta() {
        val mese = meseCampo.text.toString().trim().toIntOrNull()
        val anno = annoCampo.text.toString().trim().toIntOrNull()
        if (mese == null || mese !in 1..12 || anno == null || anno !in 2000..2100) {
            Toast.makeText(this, "Scrivi mese (1-12) e anno.", Toast.LENGTH_LONG).show(); return
        }
        val letti = ArrayList<RigaImportata>()
        for (r in righe) {
            val dal = r.dal.text.toString().trim().toIntOrNull()
            val vuota = dal == null && r.codice.text.isBlank() && r.descrizione.text.isBlank()
            if (vuota) continue
            if (dal == null || dal !in 1..31) { Toast.makeText(this, "In ogni riga scrivi il giorno «dal» (1-31).", Toast.LENGTH_LONG).show(); return }
            val al = r.al.text.toString().trim().toIntOrNull() ?: dal
            if (al < dal || al > 31) { Toast.makeText(this, "Giorni sbagliati: «al» deve essere dopo «dal».", Toast.LENGTH_LONG).show(); return }
            letti += RigaImportata(dal, al, r.codice.text.toString().trim(), r.descrizione.text.toString().trim(),
                r.dalle.text.toString().trim(), r.alle.text.toString().trim(), r.motivo.text.toString().trim())
        }
        if (letti.isEmpty()) { Toast.makeText(this, "Scrivi almeno una riga.", Toast.LENGTH_LONG).show(); return }
        val m = YearMonth.of(anno, mese)
        val dati = Archivio.caricaTutto(this)
        val diario = DiarioArchivio.elenco(this).firstOrNull { it.mese == m }
        val trovate = GiustificativoConfronto.confronta(letti, m, dati.assenze, diario)
        mostraRisultato(m, trovate, diario != null)
    }

    private fun mostraRisultato(m: YearMonth, trovate: List<Incongruenza>, conDiario: Boolean) {
        colonna.removeAllViews()
        colonna.addView(testo("Confronto · ${m.monthValue}/${m.year}", 18f))
        colonna.addView(testo(if (conDiario) "Confrontato con l'agenda e con il diario di bordo del mese."
            else "Confrontato con l'agenda. Il diario di bordo di questo mese non è caricato: carica il diario per un controllo più completo.", 13f, true))
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        colonna.addView(box)
        val esito = testo("", 15f)
        colonna.addView(esito)
        colonna.addView(bottone("Torna alle righe") { schermataIniziale() })

        fun aggiornaEsito() {
            esito.text = if (box.childCount == 0) "✔ Nessuna differenza da controllare." else ""
        }
        if (trovate.isEmpty()) { aggiornaEsito(); return }
        colonna.addView(testo("Differenze trovate: ${trovate.size}. Per ognuna leggi il motivo e scegli.", 14f), 2)
        trovate.forEach { inc ->
            val scheda = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = Stile.scheda()
                setPadding(dp(12), dp(8), dp(12), dp(8))
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
            }
            scheda.addView(testo(inc.titolo, 16f))
            scheda.addView(testo(inc.spiegazione, 14f))
            val corr = inc.correzione
            if (corr != null) scheda.addView(bottone(inc.etichettaCorrezione) {
                applica(inc, corr)
                box.removeView(scheda); aggiornaEsito()
            })
            scheda.addView(bottone(if (corr != null) "Tieni l'agenda com'è" else "Ho capito") {
                box.removeView(scheda); aggiornaEsito()
            })
            box.addView(scheda)
        }
    }

    private fun applica(inc: Incongruenza, c: Correzione) {
        Archivio.inserisciAssenze(this, inc.dal, inc.al, c.tipo, "Da giustificativo")
        if (c.tipo == TipoAssenza.PERMESSO_ORARIO && c.minuti > 0) {
            val nuove = Archivio.caricaTutto(this).assenze.filter { it.tipo == c.tipo && !it.data.isBefore(inc.dal) && !it.data.isAfter(inc.al) }
            nuove.forEach { Archivio.oreAssenza(this, it.id, c.minuti) }
        }
        Toast.makeText(this, "Agenda aggiornata", Toast.LENGTH_SHORT).show()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object { private const val RICHIESTA_PDF = 7 }
}
