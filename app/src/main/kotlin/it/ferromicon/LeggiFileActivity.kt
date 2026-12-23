package it.ferromicon

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.format.DateTimeFormatter

/** Un solo posto per leggere cedolini, CU, diari e calendari: l'app riconosce da sola ogni PDF. */
class LeggiFileActivity : Activity() {

    private lateinit var contenuto: LinearLayout
    private lateinit var stato: TextView
    private lateinit var seguito: LinearLayout
    private val pulsanti = mutableListOf<Button>()
    private var inCorso = false

    private class Conto {
        var letti = 0
        var presenti = 0
        val nonCapiti = mutableListOf<String>()
        var agenda = 0
        var calendari = false
        var parentale: Uri? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Leggi file o cartella"
        contenuto = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        setContentView(ScrollView(this).apply { addView(contenuto) })
        contenuto.addView(testo("Scegli uno o più PDF, oppure una cartella (comprese le sottocartelle). " +
            "L'app riconosce cedolini, CU, diari di lavoro, calendari, turni e rotativo dei riposi. " +
            "Tutto viene letto sul telefono."))
        pulsante("Scegli uno o più file") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "application/pdf"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }, RICHIESTA_FILE)
        }
        pulsante("Scegli una cartella") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), RICHIESTA_CARTELLA)
        }
        pulsante("Usa i dati già nell'app") { leggiSalvati() }
        stato = testo("").also { contenuto.addView(it) }
        seguito = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contenuto.addView(seguito)
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post { Stile.rifinisci(window.decorView) }
    }

    @Deprecated("API di sistema semplice, senza librerie aggiuntive")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        if (requestCode == RICHIESTA_CARTELLA) data.data?.let { albero ->
            leggi { ElencoPdf.dalCartella(this, albero) }
        }
        if (requestCode == RICHIESTA_FILE) {
            val uris = mutableListOf<Uri>()
            data.clipData?.let { c -> for (i in 0 until c.itemCount) uris += c.getItemAt(i).uri }
            data.data?.let { if (it !in uris) uris += it }
            if (uris.isNotEmpty()) leggi { uris }
        }
    }

    private fun occupato(si: Boolean) {
        inCorso = si
        pulsanti.forEach { it.isEnabled = !si }
    }

    private fun leggi(elenco: () -> List<Uri>) {
        if (inCorso) return
        occupato(true)
        seguito.removeAllViews()
        stato.text = "Cerco i PDF…"
        Thread {
            val conto = Conto()
            val uris = runCatching(elenco).getOrDefault(emptyList())
            uris.forEachIndexed { i, uri ->
                runOnUiThread { stato.text = "Leggo ${i + 1} di ${uris.size}…" }
                val nome = nomeFile(uri)
                runCatching { uno(uri, nome, conto) }
                    .onFailure { conto.nonCapiti += "$nome (lettura non riuscita)" }
            }
            fine("${uris.size} PDF trovati.", conto)
        }.start()
    }

    /** Legge un PDF e salva quello che contiene. */
    private fun uno(uri: Uri, nome: String, c: Conto) {
        when (val tipo = RiconosciPdf.tipo(this, uri)) {
            RiconosciPdf.Tipo.DIARIO -> {
                val d = DiarioBordo.leggi(PdfTesto.pagine(this, uri))
                val mese = d?.mese
                if (d == null || mese == null) { c.nonCapiti += "$nome (diario senza giornate leggibili)"; return }
                if (DiarioArchivio.elenco(this).any { it.mese == mese }) c.presenti++ else c.letti++
                DiarioArchivio.salva(this, d)
                c.agenda += DiarioActivity.completaAgenda(this, d)
            }
            RiconosciPdf.Tipo.CALENDARIO -> {
                val cal = CalendarioAgenti.leggi(PdfTesto.pagine(this, uri))
                AgentiArchivio.salvaCalendari(this, cal)
                c.letti++; c.calendari = true
            }
            RiconosciPdf.Tipo.TURNI -> {
                AgentiArchivio.salvaGiornate(this, PdfTesto.pagine(this, uri).flatMap { TurniPdf.leggiPagina(it) })
                c.letti++; c.calendari = true
            }
            RiconosciPdf.Tipo.ROTATIVO -> {
                val rot = RotativoRiposi.leggi(PdfTesto.pagine(this, uri))
                if (rot == null) { c.nonCapiti += "$nome (rotativo non leggibile)"; return }
                AgentiArchivio.salvaRotativo(this, rot)
                c.letti++; c.calendari = true
            }
            RiconosciPdf.Tipo.PARENTALE -> { c.parentale = uri; c.letti++ }
            // Cedolini e CU; anche i PDF non riconosciuti, che a volte sono cedolini con le righe in blocco.
            RiconosciPdf.Tipo.CU, RiconosciPdf.Tipo.CEDOLINO, null -> cedolinoOCu(uri, nome, tipo, c)
        }
    }

    private fun cedolinoOCu(uri: Uri, nome: String, tipo: RiconosciPdf.Tipo?, c: Conto) {
        val pagine = PdfTesto.pagine(this, uri)
        val dati = Archivio.caricaTutto(this)
        if (CuParser.èCu(pagine)) {
            val cu = CuParser.parse(pagine, nome)
            if (!cu.valida) { c.nonCapiti += "$nome (CU: reddito non trovato)"; return }
            if (dati.certificazioniUniche.any { it.anno == cu.anno }) c.presenti++ else c.letti++
            Archivio.aggiungiCedolini(this, emptyList(), listOf(cu))
            return
        }
        var ced = CedolinoParser.parse(pagine, nome)
        if (ced.voci.isEmpty()) {
            val divise = CedolinoParser.parse(PdfTesto.pagine(this, uri, dividi = true), nome)
            if (divise.voci.isNotEmpty()) ced = divise
        }
        if (ced.anno == null || ced.mese == null || ced.voci.isEmpty()) {
            c.nonCapiti += if (tipo == null) nome else "$nome (cedolino non leggibile)"
            return
        }
        if (dati.cedolini.any { it.anno == ced.anno && it.mese == ced.mese }) c.presenti++ else c.letti++
        Archivio.aggiungiCedolini(this, listOf(ced), emptyList())
    }

    /** Ripassa i diari già importati e completa l'agenda dei giorni che mancano. */
    private fun leggiSalvati() {
        if (inCorso) return
        occupato(true)
        seguito.removeAllViews()
        stato.text = "Controllo i dati salvati…"
        Thread {
            val conto = Conto()
            val diari = DiarioArchivio.elenco(this)
            diari.forEach { conto.agenda += DiarioActivity.completaAgenda(this, it) }
            conto.calendari = AgentiArchivio.caricaCalendari(this).isNotEmpty()
            val dati = Archivio.caricaTutto(this)
            fine("Nell'app: ${diari.size} diari, ${dati.cedolini.size} cedolini, ${dati.certificazioniUniche.size} CU.", conto)
        }.start()
    }

    private fun fine(testa: String, c: Conto) = runOnUiThread {
        occupato(false)
        stato.text = buildString {
            appendLine(testa)
            if (c.letti + c.presenti + c.nonCapiti.size > 0) {
                appendLine("✓ Nuovi: ${c.letti}")
                appendLine("= Già presenti (aggiornati): ${c.presenti}")
                appendLine("? Non capiti: ${c.nonCapiti.size}")
                c.nonCapiti.forEach { appendLine("   • $it") }
            }
            appendLine("Voci aggiunte in agenda dai diari: ${c.agenda}")
        }
        if (c.calendari) {
            val cid = Archivio.caricaTutto(this).impostazioni.cid.trim()
            val fino = AgentiArchivio.caricaCalendari(this).filter { cal -> cal.righe.any { it.cid == cid } }.maxOfOrNull { it.al }
            seguito.addView(testo(when {
                cid.isEmpty() -> "Calendari salvati. Per metterli in agenda indica il tuo CID in Calendario agente."
                fino == null -> "Calendari salvati. Il tuo CID non compare in quelli caricati."
                else -> "Il tuo CID è nel calendario (fino al ${DateTimeFormatter.ofPattern("dd/MM/yyyy").format(fino)}). " +
                    "Mettilo in agenda da qui sotto."
            }))
            seguito.addView(Button(this).apply {
                text = "Apri Calendario agente"
                setOnClickListener { startActivity(Intent(this@LeggiFileActivity, AgenteActivity::class.java)) }
            })
        }
        c.parentale?.let { uri ->
            seguito.addView(Button(this).apply {
                text = "Controlla la domanda di congedo parentale"
                setOnClickListener {
                    startActivity(Intent(this@LeggiFileActivity, AssenzeActivity::class.java)
                        .putExtra(AssenzeActivity.EXTRA_FILE, uri.toString())
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }
            })
        }
        Stile.rifinisci(seguito)
    }

    private fun nomeFile(uri: Uri): String = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: "documento.pdf"

    private fun pulsante(t: String, azione: () -> Unit) {
        val b = Button(this).apply { text = t; setOnClickListener { azione() } }
        pulsanti += b
        contenuto.addView(b)
    }

    private fun testo(t: String) = TextView(this).apply {
        text = t; textSize = 14f; setTextColor(Stile.testo); setPadding(0, dp(6), 0, dp(6))
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val RICHIESTA_FILE = 61
        private const val RICHIESTA_CARTELLA = 62
    }
}
