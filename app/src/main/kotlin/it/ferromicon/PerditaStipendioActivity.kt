package it.ferromicon

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Idoneità: quanto si perde ogni mese rispetto a quando si è idonei, dai cedolini già letti. */
class PerditaStipendioActivity : Activity() {

    private val mesi = listOf("gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio",
        "agosto", "settembre", "ottobre", "novembre", "dicembre")
    private val fmt = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN)

    private fun euro(v: Double) = String.format(Locale.ITALIAN, "%,.2f €", v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Perdita stipendiale"
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
            setBackgroundColor(Stile.superficie)
        }
        setContentView(ScrollView(this).apply { addView(col); setBackgroundColor(Stile.superficie) })
        fun testo(t: String, sp: Float = 15f) = TextView(this).apply {
            text = t; textSize = sp; setTextColor(Stile.testo); setPadding(0, 6, 0, 6)
        }

        val dati = Archivio.caricaTutto(this)
        col.addView(android.widget.Button(this).apply {
            text = "Rapporto di tutti i cedolini"
            setOnClickListener { startActivity(android.content.Intent(this@PerditaStipendioActivity, RapportoCedoliniActivity::class.java)) }
        })
        // Evento: il primo giorno in cui non si lavora più come idoneo (il primo infortunio o il primo cambio di idoneità).
        val primoInfortunio = dati.assenze.filter { it.tipo == TipoAssenza.INFORTUNIO }.minOfOrNull { it.data }
        val primoCambio = dati.impostazioni.cambiProfilo.filter { it.statoEffettivo != StatoIdoneita.IDONEO }.minOfOrNull { it.dal }
        val evento: LocalDate? = listOfNotNull(primoInfortunio, primoCambio).minOrNull()
        if (evento == null) {
            col.addView(testo("Nessun infortunio o inidoneità in agenda: non c'è nulla da confrontare. " +
                "Segnali in Impostazioni → Idoneità."))
            return
        }
        col.addView(testo("Da: ${fmt.format(evento)}", 18f))
        val rif = PerditaStipendio.riferimento(dati.cedolini, evento)
        if (rif == null) {
            col.addView(testo("Servono almeno 3 cedolini ordinari fino a ${mesi[evento.monthValue - 1]} ${evento.year}. " +
                "Leggili da Cedolini e riprova."))
            return
        }
        col.addView(testo("Riferimento da idoneo: ${euro(rif.media)} lordi al mese (media di ${rif.mesi} cedolini fino a " +
            "${mesi[evento.monthValue - 1]} ${evento.year}, senza tredicesima, quattordicesima, premio, arretrati, rimborsi e indennizzi)."))
        val righe = PerditaStipendio.perMese(dati.cedolini, evento)
        if (righe.isEmpty()) {
            col.addView(testo("Non ci sono ancora cedolini dopo quella data."))
            return
        }
        col.addView(TextView(this).apply {
            val s = android.text.SpannableString("■ paga ordinaria lorda   ■ perdita fino alla media da idoneo   ■ netto in busta\nLinea tratteggiata: media da idoneo.")
            fun colora(da: Int, c: Int) = s.setSpan(android.text.style.ForegroundColorSpan(c), da, da + 1, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            colora(0, GraficoView.COLORE_LORDO)
            colora(s.indexOf("■ perdita"), GraficoView.COLORE_PERDITA)
            colora(s.indexOf("■ netto"), GraficoView.COLORE_NETTO)
            text = s; textSize = 12f; setTextColor(Stile.testo); setPadding(0, 6, 0, 6)
        })
        val et = righe.map { "${mesi[it.mese - 1].take(3)} ${it.anno % 100}" }
        col.addView(GraficoView(this, et, righe.map { it.ordinario }, righe.map { it.perdita }, rif.media, barre = true, netti = righe.map { it.netto }))
        col.addView(testo("Andamento della paga ordinaria dopo l'evento.", 12f))
        col.addView(GraficoView(this, et, righe.map { it.ordinario }, null, rif.media, barre = false))
        righe.forEach { m ->
            col.addView(testo("${mesi[m.mese - 1].replaceFirstChar { it.uppercase() }} ${m.anno}: paga ordinaria ${euro(m.ordinario)} → " +
                "perdita ${euro(m.perdita)}"))
        }
        col.addView(testo("Perdita totale: ${euro(righe.sumOf { it.perdita })} lordi in ${righe.size} cedolini " +
            "(media ${euro(righe.sumOf { it.perdita } / righe.size)} al mese).", 16f))
        col.addView(testo("Sono importi lordi. Nei cedolini il mese di un'assenza compare nel cedolino del mese dopo: " +
            "le voci variabili (scorta, turni, notturno) si pagano in ritardo di un mese.", 13f))
    }
}
