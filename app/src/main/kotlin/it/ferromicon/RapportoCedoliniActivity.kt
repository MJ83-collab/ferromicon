package it.ferromicon

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

/** Rapporto di tutti i cedolini importati, anche di anni diversi: grafico, tabelle per anno, totali, voci principali. */
class RapportoCedoliniActivity : Activity() {

    private val mesi = listOf("gen", "feb", "mar", "apr", "mag", "giu", "lug", "ago", "set", "ott", "nov", "dic")
    private fun n(v: Double) = String.format(Locale.ITALIAN, "%,.2f", v)
    private fun euro(v: Double) = n(v) + " €"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Rapporto cedolini"
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pd = (16 * resources.displayMetrics.density).toInt()
            setPadding(pd, pd, pd, pd)
            setBackgroundColor(Stile.superficie)
        }
        setContentView(ScrollView(this).apply { addView(col); setBackgroundColor(Stile.superficie) })
        fun testo(t: String, sp: Float = 15f, grassetto: Boolean = false, mono: Boolean = false) = TextView(this).apply {
            text = t; textSize = sp; setTextColor(Stile.testo); setPadding(0, 6, 0, 6)
            if (mono) typeface = Typeface.MONOSPACE else if (grassetto) setTypeface(typeface, Typeface.BOLD)
        }

        val cedolini = Archivio.caricaTutto(this).cedolini
        val righe = RapportoCedolini.righe(cedolini)
        if (righe.isEmpty()) {
            col.addView(testo("Nessun cedolino letto: importali da Cedolini e riapri il rapporto."))
            return
        }
        val anni = RapportoCedolini.perAnno(cedolini)
        col.addView(testo("${righe.size} cedolini ordinari, dal ${mesi[righe.first().mese - 1]} ${righe.first().anno} " +
            "al ${mesi[righe.last().mese - 1]} ${righe.last().anno}. Importi lordi, salvo dove scritto netto.", 14f))

        col.addView(testo("Paga ordinaria mese per mese", 17f, true))
        col.addView(GraficoView(this, righe.map { "${mesi[it.mese - 1]} ${it.anno % 100}" }, righe.map { it.ordinario }, barre = false))
        col.addView(testo("Paga ordinaria = totale lordo senza tredicesima, quattordicesima, premio, arretrati, rimborsi e indennizzi.", 12f))

        col.addView(testo("Totali per anno", 17f, true))
        anni.forEach { a ->
            col.addView(testo("${a.anno}: ${a.cedolini} cedolini\nLordo ${euro(a.lordo)}\nNetto ${euro(a.netto)}\n" +
                "Paga ordinaria ${euro(a.ordinario)} (media ${euro(a.mediaOrdinaria)} al mese)"))
        }

        col.addView(testo("Mese per mese", 17f, true))
        col.addView(testo("mese     lordo   ordinar.    netto", 11f, mono = true))
        righe.groupBy { it.anno }.forEach { (anno, lista) ->
            col.addView(testo("$anno", 15f, true))
            col.addView(testo(lista.joinToString("\n") {
                "${mesi[it.mese - 1]} ${n(it.lordo).padStart(10)} ${n(it.ordinario).padStart(10)} ${(it.netto?.let { v -> n(v) } ?: "—").padStart(10)}"
            }, 12f, mono = true))
        }

        col.addView(testo("Voci principali (lordo)", 17f, true))
        col.addView(testo("mese    scorta  notturno straord. indenn.", 11f, mono = true))
        righe.groupBy { it.anno }.forEach { (anno, lista) ->
            col.addView(testo("$anno", 15f, true))
            col.addView(testo(lista.joinToString("\n") {
                "${mesi[it.mese - 1]} ${n(it.scorta).padStart(9)} ${n(it.notturno).padStart(9)} ${n(it.straordinario).padStart(9)} ${n(it.indennita).padStart(9)}"
            }, 11f, mono = true))
        }
        col.addView(testo("Le voci variabili si pagano di solito con un mese di ritardo.", 12f))
    }
}
