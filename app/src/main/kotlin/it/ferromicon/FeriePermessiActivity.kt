package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import android.widget.AdapterView
import android.view.View
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Giorni spettanti per anno scritti dall'utente, e risposte sulle voci del cedolino. */
object FerieAnni {
    private fun p(ctx: Context) = ctx.getSharedPreferences("ferie_anni", Context.MODE_PRIVATE)

    fun ferie(ctx: Context, dati: Dati, anno: Int, oggi: LocalDate): Int =
        p(ctx).getInt("ferie_$anno", -1).takeIf { it >= 0 } ?: ContoAssenze.ferieSpettanti(dati.impostazioni, anno, oggi)

    fun permessi(ctx: Context, dati: Dati, anno: Int): Int =
        p(ctx).getInt("permessi_$anno", -1).takeIf { it >= 0 } ?: ContoAssenze.permessiSpettanti(dati, anno)

    fun imposta(ctx: Context, chiave: String, valore: Int?) {
        p(ctx).edit().apply { if (valore == null) remove(chiave) else putInt(chiave, valore) }.apply()
    }

    /** Risposta a «questa voce è un permesso?»: null se non è stata ancora data. */
    fun voce(ctx: Context, descrizione: String): Boolean? =
        p(ctx).let { if (it.contains("voce_$descrizione")) it.getBoolean("voce_$descrizione", false) else null }

    fun impostaVoce(ctx: Context, descrizione: String, permesso: Boolean) {
        p(ctx).edit().putBoolean("voce_$descrizione", permesso).apply()
    }
}

/** Ferie, permessi e altre assenze anno per anno, incrociando diari, cedolini e agenda. */
class FeriePermessiActivity : Activity() {

    private lateinit var contenuto: LinearLayout
    private var anno = LocalDate.now().year
    private var bloccato = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Ferie e permessi per anno"
        anno = savedInstanceState?.getInt("anno") ?: anno
        contenuto = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }
        setContentView(ScrollView(this).apply { addView(contenuto) })
        if (savedInstanceState == null && Blocco.attivo(this)) bloccato = Blocco.richiedi(this, RICHIESTA_BLOCCO)
    }

    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putInt("anno", anno) }

    override fun onResume() {
        super.onResume()
        if (!bloccato) mostra()
    }

    @Deprecated("API di sistema semplice, senza librerie aggiuntive")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != RICHIESTA_BLOCCO) return
        if (resultCode == RESULT_OK) { bloccato = false; mostra() } else finish()
    }

    private fun mostra() {
        contenuto.removeAllViews()
        val oggi = LocalDate.now()
        val dati = Archivio.caricaTutto(this)
        val diari = DiarioArchivio.elenco(this)
        val anni = (dati.assenze.map { it.data.year } + dati.cedolini.mapNotNull { it.anno } +
            diari.mapNotNull { it.mese?.year } + oggi.year).distinct().sortedDescending()
        if (anno !in anni) anno = oggi.year
        contenuto.addView(Spinner(this).apply {
            adapter = ArrayAdapter(this@FeriePermessiActivity, android.R.layout.simple_spinner_dropdown_item,
                anni.map { "Anno $it" })
            setSelection(anni.indexOf(anno))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, i: Int, id: Long) {
                    if (anni[i] != anno) { anno = anni[i]; mostra() }
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        })
        contenuto.addView(testo("✅ fatti (diario) · 🟡 da confermare (passati senza diario) · 🕒 non ancora fatti", 13f))

        val righe = ContoAssenze.anno(dati, diari, anno, oggi)
        fun saldo(nome: String, riga: ContoAssenze.Riga, spettanti: Int, chiave: String) {
            titolo(nome)
            val restano = spettanti - riga.totale
            contenuto.addView(testo("Spettanti: $spettanti\n✅ Fatti: ${riga.fatti}\n🟡 Da confermare: ${riga.daConfermare}\n" +
                "🕒 Programmati: ${riga.programmati}\n" + when {
                restano < 0 -> "⚠️ Superi di ${-restano} giorni"
                anno < oggi.year -> "Perse o non usate: $restano (da verificare)"
                else -> "Rimaste: $restano"
            }, 15f))
            contenuto.addView(Button(this).apply {
                text = "Correggi gli spettanti del $anno"
                textSize = 12f
                setOnClickListener { chiediSpettanti(chiave, spettanti) }
            })
        }
        saldo("Ferie", ContoAssenze.somma(righe, listOf(TipoAssenza.FERIE)),
            FerieAnni.ferie(this, dati, anno, oggi), "ferie_$anno")
        saldo("Permessi", ContoAssenze.somma(righe, ContoAssenze.PERMESSI),
            FerieAnni.permessi(this, dati, anno), "permessi_$anno")
        val oreMinuti = Ferie.saldo(dati, anno).permessiOrariMinuti
        if (oreMinuti > 0) contenuto.addView(testo("In più, permessi a ore: ${Riepilogo.ore(oreMinuti.toLong())}", 13f))

        val altre = righe.filterKeys { it != TipoAssenza.FERIE && it !in ContoAssenze.PERMESSI }
        if (altre.isNotEmpty()) {
            titolo("Altre assenze")
            altre.forEach { (t, r) ->
                contenuto.addView(testo("${t.simbolo} ${t.etichetta}: ✅ ${r.fatti} · 🟡 ${r.daConfermare} · 🕒 ${r.programmati}", 14f))
            }
        }

        differenze(dati, diari, oggi)
        cedolini(dati, oggi)

        val senzaDiario = ContoAssenze.mesiMancanti(diari.mapNotNull { it.mese }.toSet(), anno, oggi)
        if (senzaDiario.isNotEmpty()) contenuto.addView(testo("Diari mancanti: ${senzaDiario.joinToString { mese(it) }}", 13f))
        contenuto.addView(Button(this).apply {
            text = "Leggi file o cartella"
            setOnClickListener { startActivity(Intent(this@FeriePermessiActivity, LeggiFileActivity::class.java)) }
        })
        contenuto.addView(testo("Sono conteggi dell'app e possono contenere errori: controlla i saldi ufficiali con l'azienda.", 12f))
        Stile.rifinisci(contenuto)
    }

    private fun differenze(dati: Dati, diari: List<Diario>, oggi: LocalDate) {
        val elenco = ContoAssenze.differenze(dati, diari, anno, oggi)
        if (elenco.isEmpty()) return
        titolo("Diario e agenda diversi")
        contenuto.addView(testo("Tocca un giorno per usare il dato del diario.", 13f))
        val giorno = DateTimeFormatter.ofPattern("dd/MM")
        elenco.groupBy { YearMonth.from(it.data) }.forEach { (m, lista) ->
            lista.forEach { d ->
                contenuto.addView(testo("⚠️ ${giorno.format(d.data)} · diario: ${d.diario} · agenda: ${d.agenda}", 14f).apply {
                    setOnClickListener { conferma(listOf(d.data), "il ${giorno.format(d.data)}") }
                })
            }
            contenuto.addView(Button(this).apply {
                text = "Usa il diario per tutto ${mese(m.monthValue)} (${lista.size})"
                setOnClickListener { conferma(lista.map { it.data }, "per ${lista.size} giorni di ${mese(m.monthValue)}") }
            })
        }
    }

    private fun conferma(date: List<LocalDate>, quando: String) {
        AlertDialog.Builder(this)
            .setTitle("Usare il diario?")
            .setMessage("Sostituisco in agenda quello che c'è $quando con quello del diario. " +
                "Prima faccio una copia di sicurezza; le voci tolte finiscono nel cestino.")
            .setPositiveButton("Usa il diario") { _, _ -> usaDiario(date.toSet()) }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun usaDiario(date: Set<LocalDate>) {
        Archivio.copiaDiSicurezza(this)
        val prima = Archivio.caricaTutto(this)
        var dati = prima
        val adesso = LocalDateTime.now()
        prima.assenze.filter { it.data in date }.forEach { dati = dati.eliminaAssenza(it.id, adesso) }
        // Dove il diario dice che ha lavorato e il servizio in agenda c'è già, il servizio resta.
        val diari = DiarioArchivio.elenco(this)
        val assente = diari.flatMap { it.giorni }.filter { it.data in date && !it.èServizio }.map { it.data }.toSet()
        prima.servizi.filter { it.turno.inizio.toLocalDate() in assente }.forEach { dati = dati.eliminaServizio(it.id, adesso) }
        var id = System.currentTimeMillis()
        diari.forEach { d ->
            val solo = d.copy(giorni = d.giorni.filter { it.data in date })
            val (s, a) = ControlloDiario.giornateMancanti(solo, dati, d.profilo ?: dati.impostazioni.profiloAttivo, id)
            id += solo.giorni.size + 1
            dati = dati.copy(servizi = dati.servizi + s, assenze = dati.assenze + a)
        }
        Archivio.salvaTutto(this, dati)
        Toast.makeText(this, "Agenda aggiornata", Toast.LENGTH_SHORT).show()
        mostra()
    }

    private fun cedolini(dati: Dati, oggi: LocalDate) {
        titolo("Dai cedolini")
        val ced = dati.cedolini.filter { it.anno == anno && it.mese != null }
        val a = Registro.ferieAnni(ced).firstOrNull()
        if (a == null) {
            contenuto.addView(testo("Nessun cedolino del $anno caricato.", 14f))
            return
        }
        fun n(v: Double) = if (v == Math.floor(v)) v.toInt().toString() else String.format(Locale.ITALIAN, "%.2f", v)
        contenuto.addView(testo("Ferie ${n(a.ferie)} · permessi e ass. retribuite ${n(a.assRetr)} · malattia ${n(a.malattie)} · " +
            "infortunio ${n(a.infortuni)} · non retribuite ${n(a.assNr)}", 14f))
        if (a.resAC != null || a.resAP != null) contenuto.addView(testo("Ferie residue al cedolino di ${mese(a.ultimoMese)}: " +
            "dell'anno ${a.resAC?.let(::n) ?: "—"}, del precedente ${a.resAP?.let(::n) ?: "—"}", 14f))
        val mancanti = ContoAssenze.mesiMancanti(ced.mapNotNull { c -> c.mese?.takeIf { it in 1..12 }?.let { YearMonth.of(anno, it) } }.toSet(), anno, oggi)
        if (mancanti.isNotEmpty()) contenuto.addView(testo("Cedolini mancanti: ${mancanti.joinToString { mese(it) }}", 13f))

        val parole = Regex("PERM|CONGEDO|LUTTO|DONAZ|STUDIO|104|FESTIVIT\\S* SOPP")
        val voci = ced.flatMap { c -> c.voci.map { it.descrizione.trim() to c.mese!! } }
            .filter { parole.containsMatchIn(it.first.uppercase()) }
            .groupBy({ it.first }, { it.second })
        voci.forEach { (nome, mesi) ->
            val quando = mesi.distinct().sorted().joinToString { mese(it) }
            when (FerieAnni.voce(this, nome)) {
                true -> contenuto.addView(testo("📝 Permesso: $nome ($quando)", 14f))
                false -> Unit
                null -> {
                    contenuto.addView(testo("«$nome» ($quando): è un permesso?", 14f))
                    contenuto.addView(LinearLayout(this).apply {
                        listOf("Sì" to true, "No" to false).forEach { (t, v) ->
                            addView(Button(this@FeriePermessiActivity).apply {
                                text = t
                                setOnClickListener { FerieAnni.impostaVoce(this@FeriePermessiActivity, nome, v); mostra() }
                            })
                        }
                    })
                }
            }
        }
    }

    private fun chiediSpettanti(chiave: String, attuale: Int) {
        val campo = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; setText(attuale.toString()) }
        AlertDialog.Builder(this).setTitle("Giorni spettanti")
            .setView(campo)
            .setPositiveButton("Salva") { _, _ ->
                FerieAnni.imposta(this, chiave, campo.text.toString().toIntOrNull()); Widget.aggiornaTutti(this); mostra()
            }
            .setNeutralButton("Calcola da solo") { _, _ ->
                FerieAnni.imposta(this, chiave, null); Widget.aggiornaTutti(this); mostra()
            }
            .setNegativeButton("Annulla", null).show()
    }

    private fun mese(m: Int) = when (m) {
        13 -> "tredicesima"
        14 -> "quattordicesima"
        else -> Month.of(m).getDisplayName(TextStyle.FULL_STANDALONE, Locale.ITALIAN)
    }

    private fun titolo(t: String) = contenuto.addView(testo(t, 17f).apply {
        setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(16), 0, dp(4))
    })

    private fun testo(t: String, size: Float) = TextView(this).apply {
        text = t; textSize = size; setTextColor(Stile.testo); setPadding(0, dp(4), 0, dp(4))
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object { private const val RICHIESTA_BLOCCO = 71 }
}

/** Widget «Ferie per anno»: anno in corso e precedente, solo ferie e permessi. */
class WidgetFerieAnni : android.appwidget.AppWidgetProvider() {

    override fun onUpdate(ctx: Context, gestore: android.appwidget.AppWidgetManager, ids: IntArray) {
        val v = android.widget.RemoteViews(ctx.packageName, R.layout.widget_mese)
        v.setViewVisibility(R.id.w_barra, View.GONE)
        val oggi = LocalDate.now()
        v.setTextViewText(R.id.w_etichetta, "Ferie per anno")
        v.setTextViewText(R.id.w_nota, "Da controllare con i saldi ufficiali.")
        if (Extra.bloccoCedolini(ctx)) {
            v.setTextViewText(R.id.w_titolo, "Numeri nascosti")
            v.setTextViewText(R.id.w_dettaglio, "Il blocco cedolini è attivo: apri l'app.")
        } else runCatching {
            val dati = Archivio.caricaTutto(ctx)
            val diari = DiarioArchivio.elenco(ctx)
            fun blocco(anno: Int): String {
                val r = ContoAssenze.anno(dati, diari, anno, oggi)
                fun riga(nome: String, x: ContoAssenze.Riga, spett: Int) =
                    "$nome: ✅${x.fatti} 🟡${x.daConfermare} 🕒${x.programmati} · " +
                        (if (anno < oggi.year) "non usate ${maxOf(0, spett - x.totale)}?" else "restano ${spett - x.totale}")
                return "$anno\n" + riga("Ferie", ContoAssenze.somma(r, listOf(TipoAssenza.FERIE)), FerieAnni.ferie(ctx, dati, anno, oggi)) +
                    "\n" + riga("Permessi", ContoAssenze.somma(r, ContoAssenze.PERMESSI), FerieAnni.permessi(ctx, dati, anno))
            }
            v.setTextViewText(R.id.w_titolo, blocco(oggi.year).substringAfter('\n').substringBefore('\n').substringAfter("· ")
                .replaceFirstChar { it.uppercase() } + " ferie")
            v.setTextViewText(R.id.w_dettaglio, blocco(oggi.year) + "\n" + blocco(oggi.year - 1))
        }.onFailure {
            v.setTextViewText(R.id.w_titolo, "—")
            v.setTextViewText(R.id.w_dettaglio, "Apri l'app per caricare i dati.")
        }
        apriApp(ctx, v)
        ids.forEach { gestore.updateAppWidget(it, v) }
    }
}
