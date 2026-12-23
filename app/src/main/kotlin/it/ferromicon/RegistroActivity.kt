package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import it.ferromicon.Registro.eur
import it.ferromicon.Registro.n0
import it.ferromicon.Registro.n2
import it.ferromicon.Registro.pct

/**
 * Registro cedolini: grafici e tabelle sui cedolini e le CU già caricati. Si calcola tutto sul telefono.
 * Schede: Panoramica, Mesi, Voci, Per anno, Ferie e TFR, CU, Straordinario, Anno su anno.
 */
class RegistroActivity : Activity() {

    private lateinit var corpo: LinearLayout
    private lateinit var barraSchede: LinearLayout
    private var scheda = 0
    private var da: Int? = null
    private var a: Int? = null
    private var con13 = true
    private var bloccato = false
    private var tuttiCed: List<Cedolino> = emptyList()
    private var cuList: List<CertificazioneUnica> = emptyList()
    private var ced: List<Cedolino> = emptyList()
    private var cercaMesi = ""
    private var cercaVoci = ""
    private var vociMostrate = 200
    private var voceScelta = 0
    private var tipoPivot = "all"
    private var annoConfronto = 0
    private var strAnno = 0
    private var strTipo = Registro.TIPI[0]
    private var strV: MutableMap<String, Double>? = null

    private val nomiSchede = listOf("Panoramica", "Mesi", "Voci", "Per anno", "Ferie e TFR", "CU", "Straordinario", "Anno su anno", "Fondo e TFR")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Registro cedolini"
        val radice = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        radice.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(0, if (android.os.Build.VERSION.SDK_INT >= 30) insets.getInsets(android.view.WindowInsets.Type.statusBars()).top else insets.systemWindowInsetTop, 0,
                if (android.os.Build.VERSION.SDK_INT >= 30) insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom else 0)
            insets
        }
        barraSchede = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(8), dp(4), dp(8), dp(4)) }
        radice.addView(HorizontalScrollView(this).apply { addView(barraSchede) })
        corpo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(8), dp(14), dp(24)) }
        radice.addView(ScrollView(this).apply { addView(corpo) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(radice)
        if (savedInstanceState == null && Blocco.attivo(this)) bloccato = Blocco.richiedi(this, RICHIESTA_BLOCCO)
        scheda = savedInstanceState?.getInt("scheda") ?: intent.getIntExtra("scheda", 0).coerceIn(0, nomiSchede.size - 1)
    }

    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putInt("scheda", scheda) }

    override fun onResume() {
        super.onResume()
        window.decorView.post { Stile.rifinisci(window.decorView) }
        if (!bloccato) carica()
    }

    @Deprecated("API di sistema semplice")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == RICHIESTA_BLOCCO) {
            if (resultCode == RESULT_OK) { bloccato = false; carica() } else finish()
        }
    }

    private fun carica() {
        val dati = Archivio.caricaTutto(this)
        tuttiCed = Registro.ordina(dati.cedolini)
        cuList = dati.certificazioniUniche.filter { it.anno != null }.sortedBy { it.anno }
        ricalcola()
    }

    private fun ricalcola() {
        ced = Registro.filtra(tuttiCed, da, a, con13)
        disegna()
    }

    // ---------- struttura ----------

    private fun disegna() {
        barraSchede.removeAllViews()
        nomiSchede.forEachIndexed { i, n ->
            barraSchede.addView(Button(this).apply {
                text = n; textSize = 12f; isAllCaps = false
                alpha = if (i == scheda) 1f else 0.55f
                setTypeface(typeface, if (i == scheda) Typeface.BOLD else Typeface.NORMAL)
                setOnClickListener { scheda = i; disegna() }
            })
        }
        corpo.removeAllViews()
        if (tuttiCed.isEmpty()) {
            corpo.addView(t("Nessun cedolino caricato. Carica i PDF dalla pagina Cedolini e CU, poi torna qui.", 15f))
            return
        }
        corpo.addView(filtri())
        when (scheda) {
            0 -> panoramica()
            1 -> mesi()
            2 -> voci()
            3 -> perAnno()
            4 -> ferieTfr()
            5 -> cuScheda()
            6 -> straordinario()
            7 -> annoSuAnno()
            8 -> fondoTfr()
        }
        window.decorView.post { Stile.rifinisci(window.decorView) }
    }

    private fun filtri(): View {
        val anni = tuttiCed.map { it.anno!! }.distinct().sorted()
        val voci = listOf("Tutti") + anni.map { it.toString() }
        val riga = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        riga.addView(t("Dal ", 13f))
        riga.addView(scelta(voci, if (da == null) 0 else anni.indexOf(da) + 1) { i -> da = if (i == 0) null else anni[i - 1]; ricalcola() })
        riga.addView(t(" al ", 13f))
        riga.addView(scelta(voci, if (a == null) 0 else anni.indexOf(a) + 1) { i -> a = if (i == 0) null else anni[i - 1]; ricalcola() })
        riga.addView(CheckBox(this).apply {
            text = "13ª"; isChecked = con13
            setOnCheckedChangeListener { _, on -> con13 = on; ricalcola() }
        })
        return riga
    }

    // ---------- Panoramica ----------

    private fun panoramica() {
        if (ced.isEmpty()) { corpo.addView(t("Nessun cedolino nel periodo scelto.", 14f)); return }
        val tot = Registro.totali(ced)
        corpo.addView(riquadro(
            "${tot.n} cedolini · lordo ${eur(tot.lordo)} · netto ${eur(tot.netto)}\n" +
                "Trattenute ${eur(tot.trattenute)} · netto medio al mese ${eur(tot.nettoMedio)}" +
                (tot.migliore?.let { "\nMese migliore: ${Registro.nome(it.mese)} ${it.anno} (${eur(it.netto)})" } ?: "") +
                (tot.peggiore?.let { "\nMese più basso: ${Registro.nome(it.mese)} ${it.anno} (${eur(it.netto)})" } ?: "")))

        corpo.addView(titolo("Lordo e netto, mese per mese"))
        val et = ced.map { "${Registro.breve(it.mese)} ${(it.anno!! % 100).toString().padStart(2, '0')}" }
        val info = t("Tocca il grafico per vedere il mese.", 12f)
        corpo.addView(legenda(listOf("Lordo" to COLORI_GRAFICO[0], "Netto" to COLORI_GRAFICO[2])))
        corpo.addView(GraficoLinee(this, et, listOf(
            SerieGrafico("Lordo", COLORI_GRAFICO[0], ced.map { it.lordo }),
            SerieGrafico("Netto", COLORI_GRAFICO[2], ced.map { it.netto })
        )) { i -> info.text = "${Registro.nome(ced[i].mese)} ${ced[i].anno}: lordo ${eur(ced[i].lordo)}, netto ${eur(ced[i].netto)}, trattenute ${eur(ced[i].trattenute)}" })
        corpo.addView(info)

        corpo.addView(titolo("Dove va il lordo, anno per anno"))
        val rip = Registro.riparto(ced)
        val s = listOf("Netto" to COLORI_GRAFICO[2], "IRPEF" to COLORI_GRAFICO[1], "INPS" to COLORI_GRAFICO[0], "Altre trattenute" to COLORI_GRAFICO[3])
        corpo.addView(legenda(s))
        val info2 = t("Tocca una barra per vedere l'anno.", 12f)
        corpo.addView(GraficoBarre(this, rip.map { it.anno.toString() }, listOf(
            SerieGrafico("Netto", s[0].second, rip.map { it.netto }), SerieGrafico("IRPEF", s[1].second, rip.map { it.irpef }),
            SerieGrafico("INPS", s[2].second, rip.map { it.inps }), SerieGrafico("Altre", s[3].second, rip.map { it.altre })
        )) { i ->
            val r = rip[i]
            info2.text = "${r.anno}: lordo ${eur(r.lordo)} · netto ${eur(r.netto)} (${if (r.lordo > 0) pct(r.netto / r.lordo) else "—"})\n" +
                "IRPEF ${eur(r.irpef)} · INPS ${eur(r.inps)} · altre ${eur(r.altre)}"
        })
        corpo.addView(info2)

        corpo.addView(titolo("Andamento di una voce"))
        val voci = Registro.elencoVoci(ced)
        if (voci.isEmpty()) return
        if (voceScelta !in voci.indices) voceScelta = 0
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun mostraVoce() {
            box.removeAllViews()
            val v = voci[voceScelta]
            val ser = Registro.serieVoce(ced, v)
            if (ser.isEmpty()) { box.addView(t("Nessun dato.", 13f)); return }
            val vals = ser.map { it.second }
            box.addView(t("Presente in ${ser.size} cedolini · totale ${eur(vals.sum())} · minimo ${eur(vals.min())} · massimo ${eur(vals.max())}", 12f))
            val inf = t("Tocca il grafico per vedere il mese.", 12f)
            box.addView(GraficoLinee(this, ser.map { "${Registro.breve(it.first.mese)} ${(it.first.anno!! % 100).toString().padStart(2, '0')}" },
                listOf(SerieGrafico(v.descrizione, COLORI_GRAFICO[0], vals))) { i ->
                inf.text = "${Registro.nome(ser[i].first.mese)} ${ser[i].first.anno}: ${eur(ser[i].second)}"
            })
            box.addView(inf)
        }
        corpo.addView(scelta(voci.map { "${it.codice} ${it.descrizione}".trim() }, voceScelta) { i -> voceScelta = i; mostraVoce() })
        corpo.addView(box)
        mostraVoce()
    }

    // ---------- Mesi ----------

    private fun mesi() {
        corpo.addView(cerca("Cerca un mese o una voce", cercaMesi) { cercaMesi = it; disegna() })
        val q = cercaMesi.trim().lowercase()
        val l = ced.asReversed().filter { c ->
            q.isEmpty() || "${Registro.nome(c.mese)} ${c.anno}".lowercase().contains(q) || c.voci.any { it.descrizione.lowercase().contains(q) }
        }
        corpo.addView(t("Un cedolino per riga. Tocca una riga per vederne le voci.", 12f))
        corpo.addView(tabella(listOf("Periodo", "Lordo", "Trattenute", "Netto", "IRPEF", "INPS", "Controllo"),
            l.map { c ->
                listOf("${Registro.breve(c.mese)} ${c.anno}", n2(c.lordo), n2(c.trattenute), n2(c.netto), n2(Registro.irpefTrattenuta(c)),
                    n2(c.n("inps")), if (c.controlloOk) "✓" else "⚠")
            }) { i -> dettaglio(l[i]) })
    }

    private fun dettaglio(c: Cedolino) {
        val testo = buildString {
            appendLine("Lordo ${eur(c.lordo)} · trattenute ${eur(c.trattenute)} · netto ${eur(c.netto)}")
            appendLine()
            c.voci.forEach {
                val imp = if ((it.competenza ?: 0.0) != 0.0) "+" + n2(it.competenza) else "−" + n2(it.trattenuta)
                appendLine("${it.codice.trim()} ${it.descrizione.trim()}: $imp")
            }
        }
        AlertDialog.Builder(this).setTitle("${Registro.nome(c.mese)} ${c.anno}").setMessage(testo).setPositiveButton("Chiudi", null).show()
    }

    // ---------- Voci ----------

    private fun voci() {
        corpo.addView(cerca("Cerca una voce o un codice", cercaVoci) { cercaVoci = it; vociMostrate = 200; disegna() })
        val q = cercaVoci.trim().lowercase()
        val righe = ced.asReversed().flatMap { c ->
            c.voci.filter { q.isEmpty() || it.descrizione.lowercase().contains(q) || it.codice.lowercase().contains(q) }.map { c to it }
        }
        corpo.addView(t("${righe.size} voci trovate. Le righe sono dal mese più recente.", 12f))
        val vis = righe.take(vociMostrate)
        corpo.addView(tabella(listOf("Periodo", "Codice", "Voce", "Tipo", "Importo"),
            vis.map { (c, v) ->
                val comp = (v.competenza ?: 0.0) != 0.0
                listOf("${Registro.breve(c.mese)} ${c.anno}", v.codice.trim(), v.descrizione.trim(), if (comp) "Comp." else "Tratt.",
                    n2(if (comp) v.competenza else v.trattenuta))
            }))
        if (righe.size > vociMostrate) corpo.addView(Button(this).apply {
            text = "Mostra altre 200"; setOnClickListener { vociMostrate += 200; disegna() }
        })
    }

    // ---------- Per anno ----------

    private fun perAnno() {
        corpo.addView(t("Somma degli importi per voce e anno, da gennaio a dicembre: la 13ª è esclusa perché viene ricalcolata a dicembre. Tocca una riga per il grafico.", 12f))
        corpo.addView(scelta(listOf("Tutte le voci", "Solo competenze", "Solo trattenute"),
            when (tipoPivot) { "Competenza" -> 1; "Trattenuta" -> 2; else -> 0 }) { i ->
            tipoPivot = listOf("all", "Competenza", "Trattenuta")[i]; disegna()
        })
        val righe = Registro.pivot(ced, tipoPivot)
        val anni = ced.filter { it.ordinario }.map { it.anno!! }.distinct().sorted()
        corpo.addView(tabella(listOf("Voce") + anni.map { it.toString() } + "Totale",
            righe.map { r -> listOf(r.voce.descrizione) + anni.map { n2(r.perAnno[it]) } + n2(r.totale) }) { i ->
            val r = righe[i]
            val ll = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), 0) }
            val inf = t("Tocca una barra.", 12f)
            ll.addView(GraficoBarre(this, anni.map { it.toString() }, listOf(SerieGrafico(r.voce.descrizione, COLORI_GRAFICO[0], anni.map { r.perAnno[it] ?: 0.0 }))) { k ->
                inf.text = "${anni[k]}: ${eur(r.perAnno[anni[k]] ?: 0.0)}"
            })
            ll.addView(inf)
            AlertDialog.Builder(this).setTitle(r.voce.descrizione).setView(ll).setPositiveButton("Chiudi", null).show()
        })
    }

    // ---------- Ferie, TFR, fondo, iscrizioni ----------

    private fun ferieTfr() {
        val uf = Registro.ultimoConFerie(ced)
        val ut = Registro.ultimoConTfr(ced)
        val fondo = Registro.fondoAccumulato(ced)
        val sb = StringBuilder()
        if (uf != null) {
            val ac = uf.presenze["res.ferie ac"] ?: 0.0
            val ap = uf.presenze["res.ferie ap"] ?: 0.0
            sb.appendLine("Ferie rimaste: ${n2(ac + ap)} giorni (al cedolino di ${Registro.nome(uf.mese)} ${uf.anno})")
            sb.appendLine("  di quest'anno: ${n2(ac)} · dell'anno scorso: ${n2(ap)}")
        }
        if (ut != null) sb.appendLine("TFR in azienda: ${eur(ut.tfr["TFR Disponib"] ?: ut.tfr["Anno Corrente"])}")
        if (fondo > 0) sb.appendLine("TFR nel fondo pensione: ${eur(fondo)} (senza rendimenti)")
        if (sb.isNotEmpty()) corpo.addView(riquadro(sb.toString().trim()))

        corpo.addView(Button(this).apply {
            text = "Ferie e permessi per anno (diari e agenda)"
            setOnClickListener { startActivity(Intent(this@RegistroActivity, FeriePermessiActivity::class.java)) }
        })

        val fa = Registro.ferieAnni(ced)
        corpo.addView(titolo("Giorni di assenza per anno"))
        val nomi = listOf("Ferie", "Permessi e ass. retribuite", "Malattia", "Ass. non retribuite", "Infortunio")
        corpo.addView(legenda(nomi.mapIndexed { i, n -> n to COLORI_GRAFICO[i] }))
        val info = t("Tocca una barra.", 12f)
        corpo.addView(GraficoBarre(this, fa.map { it.anno.toString() }, listOf(
            SerieGrafico(nomi[0], COLORI_GRAFICO[0], fa.map { it.ferie }), SerieGrafico(nomi[1], COLORI_GRAFICO[1], fa.map { it.assRetr }),
            SerieGrafico(nomi[2], COLORI_GRAFICO[2], fa.map { it.malattie }), SerieGrafico(nomi[3], COLORI_GRAFICO[3], fa.map { it.assNr }),
            SerieGrafico(nomi[4], COLORI_GRAFICO[4], fa.map { it.infortuni }))) { i ->
            val f = fa[i]
            info.text = "${f.anno}: ferie ${n2(f.ferie)} · permessi ${n2(f.assRetr)} · malattia ${n2(f.malattie)} · non retr. ${n2(f.assNr)} · infortunio ${n2(f.infortuni)}"
        })
        corpo.addView(info)
        corpo.addView(tabella(listOf("Anno", "Ferie", "Permessi", "Non retr.", "Malattia", "Infortunio", "Res. AC", "Res. AP"),
            fa.map { listOf(it.anno.toString() + if (it.mesi < 12) " (gen–${Registro.breve(it.ultimoMese).lowercase()})" else "",
                n2(it.ferie), n2(it.assRetr), n2(it.assNr), n2(it.malattie), n2(it.infortuni), n2(it.resAC), n2(it.resAP)) }))

        corpo.addView(titolo("TFR anno per anno"))
        val fine = ced.filter { it.ordinario && it.tfr.isNotEmpty() }.groupBy { it.anno!! }.map { it.value.last() }
        if (fine.isEmpty()) corpo.addView(t("Il cedolino non riporta il TFR.", 13f))
        else corpo.addView(tabella(listOf("Cedolino", "Al 31/12 prec.", "Maturato", "Rivalutazione", "Fondo garanzia", "TFR a fondi", "Disponibile"),
            fine.map { c -> listOf("${Registro.breve(c.mese)} ${c.anno}", n2(c.tfr["al 31.12.AP"]), n2(c.tfr["Anno Corrente"]), n2(c.tfr["Riv.Lorda MP"]),
                n2(c.tfr["Fondo Garanz"]), n2(c.tfr["TFR a Fondi"]), n2(c.tfr["TFR Disponib"])) }))

        corpo.addView(titolo("Iscrizioni e quote trattenute"))
        corpo.addView(t("Sindacati, casse e circoli ricavati dalle trattenute ricorrenti.", 12f))
        val isc = Registro.iscrizioni(ced)
        if (isc.isEmpty()) corpo.addView(t("Nessuna quota trovata nel periodo scelto.", 13f))
        else {
            corpo.addView(tabella(listOf("Voce", "Dal", "Al", "Mesi", "Ultima quota", "Totale", "Stato"),
                isc.map { listOf(it.descrizione, "${Registro.breve(it.primo.mese)} ${it.primo.anno}", "${Registro.breve(it.ultimo.mese)} ${it.ultimo.anno}",
                    it.mesi.toString(), n2(it.ultimaQuota), n2(it.totale), if (it.attiva) "attiva" else "finita") }))
            val attive = isc.filter { it.attiva }
            if (attive.isNotEmpty()) corpo.addView(t("Quote attive: ${eur(attive.sumOf { it.ultimaQuota })} al mese, circa ${eur(attive.sumOf { it.ultimaQuota } * 12)} all'anno.", 13f))
        }

    }

    /** Scheda "Fondo e TFR": dati dei cedolini, collegamenti ai siti ufficiali e una stima con le ipotesi scelte dall'utente. */
    private fun fondoTfr() {
        corpo.addView(titolo("Fondo pensione e TFR"))
        corpo.addView(riquadro("Solo una stima per confrontare due ipotesi: il TFR lasciato in azienda e il TFR versato a un fondo pensione, per esempio Eurofer. " +
            "Non è una consulenza né un consiglio. Le ipotesi (anni, contributi, rendimento, inflazione) le scegli tu e i risultati cambiano se le cambi. " +
            "Le regole e i rendimenti ufficiali vanno controllati sempre sulle fonti ufficiali. Decidi tu: l'autore dell'app non risponde delle scelte fatte con queste stime."))
        val ut = Registro.ultimoConTfr(ced)
        val fondo = Registro.fondoAccumulato(ced)
        val sb = StringBuilder("Dai tuoi cedolini:\n")
        if (ut != null) sb.appendLine("TFR in azienda: ${eur(ut.tfr["TFR Disponib"] ?: ut.tfr["Anno Corrente"])} (cedolino di ${Registro.nome(ut.mese)} ${ut.anno})")
        else sb.appendLine("Il cedolino non riporta il TFR.")
        sb.append(if (fondo > 0) "TFR e contributi nel fondo: ${eur(fondo)} (somma delle quote dei cedolini, senza rendimenti)" else "Nessuna quota di fondo pensione nei cedolini: il TFR resta in azienda.")
        corpo.addView(riquadro(sb.toString()))
        corpo.addView(t("Siti ufficiali (si aprono nel browser; i dati lì sono quelli che valgono):", 13f))
        listOf("Fondo Eurofer" to "https://www.fondoeurofer.it", "COVIP, autorità di vigilanza" to "https://www.covip.it").forEach { (nome, url) ->
            corpo.addView(Button(this).apply {
                text = nome
                setOnClickListener { try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) } catch (_: Exception) { } }
            })
        }
        corpo.addView(t("Valori di partenza: contributo tuo 1% e azienda 1%, rendimento 3%, inflazione 2%. Sono ipotesi di esempio, non i dati ufficiali del fondo: cambiali con quelli che trovi sui siti ufficiali.", 12f))
        fondoSimulatore()
    }

    private fun fondoSimulatore() {
        corpo.addView(titolo("Stima: fondo pensione o TFR in azienda"))
        val ds = Registro.datiStraordinario(tuttiCed, cuList) ?: run {
            corpo.addView(t("Servono dei cedolini caricati per la stima.", 13f)); return
        }
        val ultimo = ced.lastOrNull { it.ordinario }
        val impConv = ultimo?.fondoMese?.get("impConv")
        val oggiAnno = java.time.LocalDate.now().year
        val cur = ds.corrente
        val v = mutableMapOf(
            "anni" to 20.0, "iscr" to 0.0, "tfr" to ((ultimo?.tfr?.get("Anno Corrente") ?: 0.0).let { if (it > 0) it else ds.base * 13 / 13.5 }),
            "base" to (impConv?.let { it * 12 } ?: ds.base * 13), "tuo" to 1.0, "az" to 1.0, "vol" to 0.0,
            "reddito" to (cur.reddito ?: 0.0), "rend" to 3.0, "infl" to 2.0)
        val esito = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun calcola() {
            esito.removeAllViews()
            val p = Fisco.Parametri(ds.inps, ds.comPct, null)
            val s = Registro.simulaFondo(v["anni"]!!.toInt().coerceAtLeast(1), v["rend"]!! / 100, v["infl"]!! / 100, v["base"]!!, v["tfr"]!!,
                v["tuo"]!! / 100, v["az"]!! / 100, v["vol"]!!, v["iscr"]!!, v["reddito"]!!, oggiAnno, p)
            esito.addView(tabella(listOf("", "TFR in azienda", "Fondo pensione"), listOf(
                listOf("Versato in ${s.anni} anni", n2(s.versTfr), n2(s.versTfr + s.versAz + s.versTuo)),
                listOf("di cui azienda · tuoi", "0 · 0", "${n2(s.versAz)} · ${n2(s.versTuo)}"),
                listOf("Rendimento annuo", pct(s.rivTfr) + " garantito", pct(s.rend) + " non garantito"),
                listOf("Montante finale", n2(s.montanteAz), n2(s.montanteFo)),
                listOf("Tasse all'uscita", pct(s.mediaAliq) + " sul TFR", pct(s.aliqFondo) + " sui versamenti"),
                listOf("Netto alla fine", n2(s.nettoAz), n2(s.nettoFo)),
                listOf("Costo dei tuoi contributi (tolte le tasse risparmiate)", "—", n2(s.costoTuo)))))
            esito.addView(riquadro("Con le ipotesi che hai scelto, la differenza stimata dopo ${s.anni} anni è di circa ${eur(Math.abs(s.vantaggio))} " +
                "a favore ${if (s.vantaggio >= 0) "dell'ipotesi con il fondo" else "dell'ipotesi con il TFR in azienda"}, al netto di tasse e contributi pagati da te.\n" +
                "Nell'ipotesi con il fondo l'azienda versa ${eur(s.versAz)} in ${s.anni} anni. Il rendimento del fondo non è garantito. " +
                "È una stima fatta con numeri tuoi: la scelta e il confronto con le fonti ufficiali spettano a te."))
        }
        val nomi = listOf("anni" to "Anni alla pensione", "iscr" to "Anni già iscritto a un fondo", "tfr" to "TFR annuo (€)", "base" to "Base dei contributi (€/anno)",
            "tuo" to "Contributo tuo (% della base)", "az" to "Contributo azienda (% della base)", "vol" to "Versamento volontario (€/anno)",
            "reddito" to "Reddito imponibile (€)", "rend" to "Rendimento netto del fondo (%/anno)", "infl" to "Inflazione (%/anno)")
        nomi.forEach { (k, n) -> corpo.addView(campo(n, v[k]!!) { x -> v[k] = x ?: 0.0; calcola() }) }
        corpo.addView(esito)
        calcola()
    }

    // ---------- CU ----------

    private fun cuScheda() {
        val cus = cuList.filter { (da == null || it.anno!! >= da!!) && (a == null || it.anno!! <= a!!) }
        if (cus.isEmpty()) { corpo.addView(t("Nessuna CU caricata per questi anni. La CU dell'anno N certifica i redditi dell'anno N−1.", 14f)); return }
        corpo.addView(titolo("Reddito certificato e ritenute IRPEF"))
        corpo.addView(legenda(listOf("Reddito dopo l'IRPEF" to COLORI_GRAFICO[0], "Ritenute IRPEF" to COLORI_GRAFICO[1])))
        val info = t("Tocca una barra.", 12f)
        corpo.addView(GraficoBarre(this, cus.map { it.anno.toString() }, listOf(
            SerieGrafico("Reddito dopo l'IRPEF", COLORI_GRAFICO[0], cus.map { (it.reddito ?: 0.0) - (it.numeri["ritenuteIrpef"] ?: 0.0) }),
            SerieGrafico("Ritenute IRPEF", COLORI_GRAFICO[1], cus.map { it.numeri["ritenuteIrpef"] ?: 0.0 }))) { i ->
            val c = cus[i]
            val rit = c.numeri["ritenuteIrpef"] ?: 0.0
            info.text = "Redditi ${c.anno} · CU ${c.annoCu ?: (c.anno!! + 1)}: reddito ${eur(c.reddito)}, IRPEF ${eur(rit)}" +
                (c.reddito?.let { if (it > 0) ", aliquota media ${pct(rit / it)}" else "" } ?: "")
        })
        corpo.addView(info)
        corpo.addView(titolo("Confronto CU e cedolini"))
        corpo.addView(t("Imposte e contributi trattenuti nei cedolini da gennaio a dicembre (13ª esclusa) confrontati con la CU.", 12f))
        val conf = cus.map { Registro.confrontoCu(it, tuttiCed) }
        fun diff(d: Double?, mesi: Int) = if (d == null || mesi == 0) "" else if (Math.abs(d) < 1) "✓ uguali" else "⚠ " + (if (d > 0) "+" else "") + n2(d)
        corpo.addView(tabella(listOf("Redditi", "Reddito", "IRPEF CU", "IRPEF cedolini", "Differenza", "INPS cedolini", "Diff. INPS", "Mesi"),
            conf.map { c -> listOf(c.cu.anno.toString(), n2(c.cu.reddito), n2(c.impCu), n2(c.impCed), diff(c.dImp, c.mesi),
                n2(c.inpsCed), diff(c.dInps, c.mesi), c.mesi.toString()) }))
        val storti = conf.filter { it.mesi == 12 && Math.abs(it.dImp) >= 1 }
        corpo.addView(t(if (storti.isEmpty()) "Per gli anni completi, imposte e CU tornano." else
            "Controlla ${storti.joinToString { it.cu.anno.toString() }}: la differenza può dipendere da conguagli o dalla dichiarazione dei redditi.", 13f))
    }

    // ---------- Straordinario ----------

    private fun straordinario() {
        val ds = Registro.datiStraordinario(tuttiCed, cuList)
        if (ds == null) { corpo.addView(t("Carica i cedolini (meglio anche le CU) per vedere quanto ti rende un'ora di straordinario.", 14f)); return }
        val anni = ds.perAnno.map { it.anno }
        if (strAnno !in anni) strAnno = anni.last()
        var anno = strAnno
        var tipo = strTipo
        val v = strV ?: mutableMapOf("reddito" to (ds.perAnno.last().reddito ?: 0.0), "ore" to 50.0, "quota" to Math.round(ds.quota * 100) / 100.0,
            "oreord" to Math.round(38.0 * 52 - (26 + 12) * 7.6).toDouble(), "inps" to Math.round(ds.inps * 10000) / 100.0,
            "com" to ds.comPct, "reg" to -1.0, "isee" to 0.0, "scala" to 0.0).also { strV = it }
        val esito = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val fonte = t("", 12f)

        fun calcola() {
            esito.removeAllViews()
            val p = Fisco.Parametri(v["inps"]!! / 100, v["com"]!!, if (v["reg"]!! >= 0) v["reg"] else null)
            val r = Registro.simulaStraordinario(anno, v["reddito"]!!, v["ore"]!!.coerceIn(0.0, 400.0), tipo, v["quota"]!!, v["oreord"]!!, p)
            esito.addView(riquadro(
                "Paga oraria base: ${eur(v["quota"])} (paga base ${eur(ds.base)} ÷ 160)\n" +
                    "Un'ora di straordinario: ${eur(r.nettoOra)} netti su ${eur(r.lordoOra)} lordi\n" +
                    "Un'ora ordinaria: ${if (r.nettoOrdOra > 0) eur(r.nettoOrdOra) else "—"} netti in media" +
                    (if (r.nettoOrdOra > 0) " · lo straordinario ne vale il ${Math.round(r.nettoOra / r.nettoOrdOra * 100)}%" else "") + "\n" +
                    "Tasse sull'euro in più: ${pct(r.marginale)} (IRPEF, detrazioni perse e addizionali)\n" +
                    (r.oreAlGradino?.let { "Prossimo gradino fra ${Math.round(it)} ore, a ${n0(r.prossimoGradinoReddito)} € di reddito" }
                        ?: "Nessun cambio di fascia fino a 60.000 € di reddito")))
            val eroso = r.lordo - r.netto
            esito.addView(tabella(listOf("", "Importo"), listOf(
                listOf("Lordo (${n0(v["ore"])} ore × ${eur(r.lordoOra)})", n2(r.lordo)),
                listOf("− Contributi INPS", n2(-r.inps)),
                listOf("− IRPEF, detrazioni perse, addizionali", n2(-r.tasse)),
                listOf("= Netto in tasca", n2(r.netto)),
                listOf("Quanto viene eroso", "${n2(eroso)} (${if (r.lordo > 0) pct(eroso / r.lordo) else "—"})"))))
            esito.addView(t("${n0(v["ore"])} ore di straordinario ti lasciano ${eur(r.netto)} netti" + (if (r.segmenti.isNotEmpty()) ": ${r.segmenti}" else "") + ".\n" +
                "Con ${n0(v["oreord"])} ore ordinarie l'anno, la tua ora media passa da ${eur(r.nettoOrdOra)} a ${eur(r.nettoMedioOra)} netti. " +
                "Lo stesso netto si ottiene con circa ${Math.round(r.oreEquivalenti)} ore ordinarie.\n" +
                "Se puoi recuperare le ore in riposo compensativo, ogni ora recuperata vale un'ora ordinaria libera. Lo straordinario non entra nel TFR ma conta per la pensione.", 13f))
            val isee = v["isee"]!!; val scala = v["scala"]!!
            if (isee > 0 && scala > 0) {
                val nuovo = isee + r.lordo * (1 - p.inps) / scala
                val sb = StringBuilder("ISEE stimato fra due anni: ${n2(nuovo)} € (oggi ${n2(isee)} €), se il resto della famiglia non cambia.\n")
                listOf("Carta «Dedicata a te»" to 15000.0, "Dote Scuola materiale didattico" to 15748.78, "Assegno Unico al massimo" to 17468.51).forEach { (n, sg) ->
                    if (isee >= sg) sb.appendLine("$n (${n0(sg)} €): ISEE già sopra la soglia.")
                    else sb.appendLine("$n (${n2(sg)} €): " + (if (nuovo >= sg) "⚠ superata" else "non superata") +
                        "; si supera con circa ${Math.round((sg - isee) * scala / (r.lordoOra * (1 - p.inps)))} ore.")
                }
                esito.addView(t(sb.toString().trim(), 12f))
            }
            // fasce a gradini
            esito.addView(titolo("Quanto rende un'ora secondo il reddito"))
            val fa = Registro.fasce(10000.0, 60000.0, anno, p)
            val punti = fa.map { f -> val mid = (f.da + f.a) / 2; mid to Fisco.nettoExtra(mid, r.lordoOra, anno, p).netto }
            val inf = t("Tocca il grafico: netto di un'ora a quel reddito.", 12f)
            esito.addView(GraficoLinee(this, punti.map { n0(it.first / 1000) + "k" }, listOf(SerieGrafico("Netto per ora", COLORI_GRAFICO[0], punti.map { it.second }))) { i ->
                inf.text = "Con ${n0(punti[i].first)} € di reddito un'ora rende ${eur(punti[i].second)} netti (tasse sull'euro in più: ${pct(fa[i].m)})"
            })
            esito.addView(inf)
        }

        corpo.addView(t("Quanto rende davvero un'ora di straordinario, con le regole fiscali dell'anno scelto.", 12f))
        corpo.addView(t("Anno e regole fiscali", 12f))
        corpo.addView(scelta(anni.map { it.toString() }, anni.indexOf(anno)) { i ->
            strAnno = anni[i]
            ds.perAnno[i].reddito?.let { r -> v["reddito"] = r }
            disegna()
        })
        val pa = ds.perAnno[anni.indexOf(anno)]
        fonte.text = pa.reddito?.let { "Reddito $anno: ${pa.fonte}." } ?: "Reddito $anno non disponibile: inseriscilo a mano."
        corpo.addView(fonte)
        corpo.addView(scelta(Registro.TIPI.map { it.etichetta }, Registro.TIPI.indexOf(tipo)) { i -> tipo = Registro.TIPI[i]; strTipo = tipo; calcola() })
        listOf("reddito" to "Reddito imponibile annuo (€)", "ore" to "Ore di straordinario nell'anno", "quota" to "Paga oraria base (€)",
            "oreord" to "Ore ordinarie lavorate nell'anno", "inps" to "Contributi INPS a tuo carico (%)", "com" to "Addizionale comunale (%)",
            "reg" to "Addizionale regionale (%) — vuoto = Lombardia a scaglioni", "isee" to "ISEE attuale (facoltativo)",
            "scala" to "Scala di equivalenza ISEE (facoltativa)").forEach { (k, n) ->
            corpo.addView(campo(n, if ((k == "reg" && v[k]!! < 0) || ((k == "isee" || k == "scala") && v[k] == 0.0)) null else v[k]) { x -> v[k] = x ?: (if (k == "reg") -1.0 else 0.0); calcola() })
        }
        corpo.addView(esito)
        calcola()

        corpo.addView(titolo("Anno per anno: quanto ti è costato lo straordinario"))
        corpo.addView(t("Tasse su ogni euro in più al tuo reddito di quell'anno, con le regole di quell'anno. Il reddito viene dalla CU, dal cedolino di dicembre o da una stima.", 12f))
        corpo.addView(tabella(listOf("Anno", "Reddito", "Ore", "Lordo", "Tasse sull'euro in più", "Netto stimato", "Netto/ora lavorata"),
            ds.perAnno.map { p -> listOf(p.anno.toString() + if (p.mesi < 12) " (${p.mesi} mesi)" else "", n0(p.reddito), n2(p.ore), n2(p.lordoStr),
                p.marginale?.let { pct(it) } ?: "—", n2(p.nettoStr), n2(p.nettoOra)) }))
        corpo.addView(t("Regole IRPEF e detrazioni dal 2015 al 2026. Non considera bonus e trattamento integrativo sotto i 20.000 €, né detrazioni per familiari. Non è una consulenza fiscale.", 11f))
    }

    // ---------- Anno su anno ----------

    private fun annoSuAnno() {
        val anni = tuttiCed.map { it.anno!! }.distinct().sorted().reversed()
        if (annoConfronto !in anni) annoConfronto = anni.first()
        corpo.addView(t("Confronto mese per mese con lo stesso mese dell'anno prima.", 12f))
        corpo.addView(scelta(anni.map { it.toString() }, anni.indexOf(annoConfronto)) { i -> annoConfronto = anni[i]; disegna() })
        val righe = Registro.annoSuAnno(tuttiCed, annoConfronto)
        fun d(x: Double?, y: Double?) = if (x == null || y == null) "" else (if (x - y > 0) "+" else "") + n2(x - y)
        val belle = righe.filter { it.attuale != null || it.precedente != null }
        corpo.addView(tabella(listOf("Mese", "Netto $annoConfronto", "Netto ${annoConfronto - 1}", "Diff. netto", "Diff. lordo"),
            belle.map { r -> listOf(Registro.nome(r.mese), n2(r.attuale?.netto), n2(r.precedente?.netto), d(r.attuale?.netto, r.precedente?.netto), d(r.attuale?.lordo, r.precedente?.lordo)) }) { i ->
            val r = belle[i]
            val nuovo = r.attuale
            val vecchio = r.precedente
            if (nuovo != null && vecchio != null)
                AlertDialog.Builder(this).setTitle("${Registro.nome(r.mese)}: ${annoConfronto - 1} → $annoConfronto")
                    .setMessage(ConfrontoCedolini.confronta(vecchio, nuovo)).setPositiveButton("Chiudi", null).show()
        })
        val coppie = righe.filter { it.attuale?.netto != null && it.precedente?.netto != null }
        if (coppie.isNotEmpty()) {
            val a1 = coppie.sumOf { it.attuale!!.netto!! }; val a0 = coppie.sumOf { it.precedente!!.netto!! }
            corpo.addView(riquadro("Sui ${coppie.size} mesi in comune: netto ${eur(a1)} contro ${eur(a0)} (${if (a1 - a0 >= 0) "+" else ""}${eur(a1 - a0)}, ${if (a0 > 0) pct((a1 - a0) / a0) else "—"})."))
        }
    }

    // ---------- piccoli attrezzi ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun t(s: String, size: Float) = TextView(this).apply { text = s; textSize = size; setTextColor(Stile.testo); setPadding(0, dp(4), 0, dp(4)) }

    private fun titolo(s: String) = TextView(this).apply {
        text = s; textSize = 17f; setTypeface(typeface, Typeface.BOLD); setTextColor(Stile.testo); setPadding(0, dp(18), 0, dp(4))
    }

    private fun riquadro(s: String) = TextView(this).apply {
        text = s; textSize = 14f; setTextColor(Stile.testo); background = Stile.arrotondato(Stile.superficie, 12)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(4) }
    }

    private fun legenda(l: List<Pair<String, Int>>) = TextView(this).apply {
        val sp = android.text.SpannableStringBuilder()
        l.forEach { (n, c) ->
            val i = sp.length
            sp.append("■ ").setSpan(android.text.style.ForegroundColorSpan(c), i, sp.length, 0)
            sp.append("$n   ")
        }
        text = sp; textSize = 12f; setTextColor(Stile.secondario)
    }

    private fun scelta(voci: List<String>, selezione: Int, cambia: (Int) -> Unit) = Spinner(this).apply {
        adapter = ArrayAdapter(this@RegistroActivity, android.R.layout.simple_spinner_dropdown_item, voci)
        setSelection(selezione.coerceAtLeast(0))
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            var primo = true
            override fun onItemSelected(p: AdapterView<*>?, vw: View?, pos: Int, id: Long) { if (primo) { primo = false; return }; cambia(pos) }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
    }

    private fun cerca(suggerimento: String, valore: String, cambia: (String) -> Unit) = EditText(this).apply {
        hint = suggerimento; setText(valore); setSingleLine(true)
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        setOnEditorActionListener { v, _, _ -> cambia(v.text.toString()); true }
    }

    /** Campo numerico: chiama [cambia] a ogni modifica; vuoto = null. */
    private fun campo(etichetta: String, valore: Double?, cambia: (Double?) -> Unit): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(t(etichetta, 12f))
        col.addView(EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            setText(valore?.let { if (it == Math.floor(it)) it.toLong().toString() else it.toString() } ?: "")
            setSingleLine(true)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { cambia(s.toString().replace(",", ".").toDoubleOrNull()) }
            })
        })
        return col
    }

    /** Tabella a scorrimento orizzontale; la prima colonna a sinistra, le altre a destra. */
    private fun tabella(testa: List<String>, righe: List<List<String>>, tocco: ((Int) -> Unit)? = null): View {
        val tab = TableLayout(this)
        fun cella(s: String, i: Int, grassetto: Boolean) = TextView(this).apply {
            text = s; textSize = 12f; setTextColor(Stile.testo); setPadding(dp(8), dp(6), dp(8), dp(6))
            gravity = if (i == 0) android.view.Gravity.START else android.view.Gravity.END
            if (grassetto) setTypeface(typeface, Typeface.BOLD)
        }
        tab.addView(TableRow(this).apply {
            setBackgroundColor(Stile.superficie)
            testa.forEachIndexed { i, s -> addView(cella(s, i, true)) }
        })
        righe.forEachIndexed { k, r ->
            tab.addView(TableRow(this).apply {
                r.forEachIndexed { i, s -> addView(cella(s, i, false)) }
                if (tocco != null) { isClickable = true; setOnClickListener { tocco(k) } }
            })
        }
        return HorizontalScrollView(this).apply { addView(tab) }
    }

    companion object {
        private const val RICHIESTA_BLOCCO = 41
    }
}
