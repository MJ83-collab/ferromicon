package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Assenze: conteggi dell'anno, regole d'uso e limiti per ogni tipo, con le fonti ufficiali.
 * Per il congedo parentale: import della domanda INPS (PDF) in agenda e incrocio con i cedolini.
 */
class AssenzeActivity : Activity() {

    companion object {
        const val EXTRA_FILE = "file"
        private const val RICHIESTA_PDF = 7301
        private val GMA = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    }

    private lateinit var col: LinearLayout
    private var anno = LocalDate.now().year

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Assenze: conteggi e regole"
        anno = savedInstanceState?.getInt("anno") ?: anno
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(24)) }
        setContentView(ScrollView(this).apply { addView(col) })
        disegna()
        if (savedInstanceState == null) intent.getStringExtra(EXTRA_FILE)?.let { leggiDomanda(Uri.parse(it)) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("anno", anno)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun testo(s: String, size: Float = 14f, grassetto: Boolean = false, colore: Int = Stile.testo) = TextView(this).apply {
        text = s; textSize = size; setTextColor(colore); setPadding(0, dp(3), 0, dp(3))
        if (grassetto) setTypeface(typeface, Typeface.BOLD)
    }
    private fun pulsante(s: String, azione: () -> Unit) = Button(this).apply { text = s; isAllCaps = false; setOnClickListener { azione() } }

    private fun disegna() {
        col.removeAllViews()
        val dati = Archivio.caricaTutto(this)

        col.addView(testo(RegoleAssenze.AVVISO, 12f, colore = Stile.secondario))
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(pulsante("◀") { anno--; disegna() })
            addView(testo("Anno $anno", 18f, true).apply { gravity = android.view.Gravity.CENTER },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(pulsante("▶") { anno++; disegna() })
        })

        RegoleAssenze.SCHEDE.forEach { s ->
            col.addView(testo(s.titolo, 17f, true).apply { setPadding(0, dp(18), 0, dp(4)) })
            RegoleAssenze.righe(s, dati.assenze, anno, dati.impostazioni).forEach { r ->
                col.addView(testo(r, 14f, colore = if (r.startsWith("⚠️")) Stile.primario else Stile.testo))
            }
            if (TipoAssenza.PARENTALE in s.tipi) parentali(dati)
            col.addView(pulsante("Regole d'uso e limiti") { mostraRegole(s) })
        }
    }

    /** Parte del congedo parentale: import della domanda, periodi in agenda, confronto con i cedolini. */
    private fun parentali(dati: Dati) {
        col.addView(pulsante("Importa domanda INPS (PDF)") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "application/pdf"
            }, RICHIESTA_PDF)
        })
        val periodi = RegoleAssenze.periodi(dati.assenze, TipoAssenza.PARENTALE).filter { it.first.year == anno || it.second.year == anno }
        if (periodi.isNotEmpty()) {
            col.addView(testo("Periodi in agenda nel $anno:", 13f, true))
            periodi.forEach { (da, a) ->
                val nota = dati.assenze.firstOrNull { it.tipo == TipoAssenza.PARENTALE && it.data == da }?.note.orEmpty()
                col.addView(testo("• " + (if (da == a) da.format(GMA) else "${da.format(GMA)} – ${a.format(GMA)}") +
                    (if (nota.isNotBlank()) "  ($nota)" else ""), 13f))
            }
        }
        col.addView(pulsante("Confronta con i cedolini") { confrontaCedolini(dati) })
    }

    private fun mostraRegole(s: RegoleAssenze.Scheda) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8)) }
        box.addView(testo("Legge", 15f, true))
        s.legge.forEach { box.addView(testo("• $it")) }
        box.addView(testo("Contratto", 15f, true).apply { setPadding(0, dp(10), 0, dp(3)) })
        s.contratto.forEach { box.addView(testo("• $it")) }
        if (s.fonti.isNotEmpty()) {
            box.addView(testo("Fonti ufficiali (controllate il ${RegoleAssenze.CONTROLLATE})", 15f, true).apply { setPadding(0, dp(10), 0, dp(3)) })
            s.fonti.forEach { f ->
                box.addView(pulsante(f.nome) {
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(f.url))) } catch (_: Exception) {
                        Toast.makeText(this, "Nessun browser per aprire il link.", Toast.LENGTH_SHORT).show()
                    }
                })
            }
        }
        box.addView(testo("Le regole del contratto vengono dalla Guida dell'app: verifica sul testo del CCNL e degli accordi aziendali.", 12f, colore = Stile.secondario))
        AlertDialog.Builder(this).setTitle(s.titolo).setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Chiudi", null).show()
    }

    @Deprecated("API di sistema semplice, senza librerie aggiuntive")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == RICHIESTA_PDF && resultCode == RESULT_OK && uri != null) leggiDomanda(uri)
    }

    /** Legge il PDF in un thread a parte, poi mostra cosa ha trovato e chiede prima di scrivere in agenda. */
    private fun leggiDomanda(uri: Uri) {
        val attesa = AlertDialog.Builder(this).setTitle("Leggo la domanda").setMessage("Un attimo…").setCancelable(false).show()
        Thread {
            val domanda = try {
                if (!PdfPronto.fatto) { PDFBoxResourceLoader.init(applicationContext); PdfPronto.fatto = true }
                contentResolver.openInputStream(uri)?.use { ins ->
                    PDDocument.load(ins, MemoryUsageSetting.setupTempFileOnly()).use { doc -> CongedoInps.leggi(PDFTextStripper().getText(doc)) }
                }
            } catch (e: Throwable) { null }
            runOnUiThread {
                runCatching { attesa.dismiss() }
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (domanda == null) {
                    AlertDialog.Builder(this).setTitle("Domanda non riconosciuta")
                        .setMessage("Non trovo un periodo di congedo in questo PDF. Va bene la ricevuta o il riepilogo della domanda INPS, in PDF con testo (non una foto).")
                        .setPositiveButton("OK", null).show()
                } else conferma(domanda)
            }
        }.start()
    }

    private fun conferma(d: CongedoInps.Domanda) {
        val dati = Archivio.caricaTutto(this)
        val giorni = d.periodi.flatMap { (da, a) -> generateSequence(da) { it.plusDays(1) }.takeWhile { !it.isAfter(a) }.toList() }.toSet()
        val prot = d.protocollo
        val gia = prot != null && dati.assenze.any { it.tipo == TipoAssenza.PARENTALE && it.note.contains(prot) }
        val altre = dati.assenze.filter { it.data in giorni && it.tipo != TipoAssenza.PARENTALE }
        val servizi = dati.servizi.count { it.turno.inizio.toLocalDate() in giorni }
        val msg = buildString {
            appendLine("Tipo: ${d.tipo}")
            d.protocollo?.let { appendLine("Protocollo: $it") }
            d.presentata?.let { appendLine("Presentata il: ${it.format(GMA)}") }
            appendLine()
            d.periodi.forEach { (da, a) -> appendLine("Periodo: ${da.format(GMA)} – ${a.format(GMA)}") }
            appendLine("Giorni: ${d.giorni} (contano tutti i giorni del periodo)")
            if (!d.parentale) { appendLine(); appendLine("⚠️ Non è un congedo parentale: i giorni verranno segnati come Giorno parentale solo se confermi.") }
            if (gia) { appendLine(); appendLine("Questa domanda è già in agenda: se confermi, i giorni vengono riscritti (sincronizzazione).") }
            if (altre.isNotEmpty()) { appendLine(); appendLine("⚠️ In quei giorni ci sono altre assenze (${altre.joinToString { it.tipo.etichetta }.take(120)}): verranno sostituite.") }
            if (servizi > 0) { appendLine(); appendLine("In quei giorni ci sono $servizi servizi: i servizi previsti dal turno vanno nel cestino, quelli scritti da te restano.") }
            appendLine()
            append("Dal PDF l'app tiene solo tipo, protocollo e periodo: gli altri dati non vengono salvati.")
        }
        AlertDialog.Builder(this).setTitle("Metto in agenda?").setMessage(msg)
            .setPositiveButton("Metti in agenda") { _, _ ->
                d.periodi.forEach { (da, a) -> Archivio.inserisciAssenze(this, da, a, TipoAssenza.PARENTALE, d.nota) }
                Toast.makeText(this, "${d.giorni} giorni parentali in agenda.", Toast.LENGTH_LONG).show()
                anno = d.periodi.first().first.year
                disegna()
            }
            .setNegativeButton("Annulla", null).show()
    }

    private fun confrontaCedolini(dati: Dati) {
        val mesi = ParentaliCedolini.confronta(dati.assenze, dati.cedolini)
        val msg = if (mesi.isEmpty()) {
            if (dati.cedolini.isEmpty()) "Non ci sono cedolini caricati. Caricali da Strumenti › Cedolini e CU."
            else "Nessun giorno parentale in agenda e nessuna voce di congedo parentale trovata nei cedolini."
        } else buildString {
            mesi.forEach { m ->
                append("${Registro.nome(m.mese.monthValue)} ${m.mese.year}: ${m.giorniAgenda} giorni in agenda")
                if (m.voci.isEmpty()) appendLine(" · nessuna voce nei cedolini di questo mese e del successivo")
                else {
                    appendLine()
                    m.voci.forEach { r ->
                        val q = r.voce.param ?: r.voce.valFig
                        appendLine("   cedolino ${Registro.breve(r.cedolino.monthValue)} ${r.cedolino.year}: «${r.voce.descrizione}»" +
                            (q?.let { " quantità ${"%.2f".format(it)}" } ?: ""))
                    }
                }
            }
            appendLine()
            append("Le voci si cercano per parole chiave (parentale, congedo, astensione facoltativa). La quantità può essere in giorni o in ore, secondo il cedolino: controlla tu.")
        }
        AlertDialog.Builder(this).setTitle("Parentali e cedolini").setMessage(msg).setPositiveButton("Chiudi", null).show()
    }
}
