package it.ferromicon

import android.app.Activity
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Guida dell'app con ricerca: scrivi l'argomento e tocca Cerca. Tocca una voce per aprirla. */
class GuidaActivity : Activity() {

    private lateinit var elenco: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Guida"
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val radice = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setBackgroundColor(Stile.superficie)
        }
        radice.addView(TextView(this).apply {
            text = "Guida di Ferromicon ${Guida.VERSIONE}"; textSize = 20f; setTextColor(Stile.testo)
        })
        val campo = EditText(this).apply {
            hint = "Scrivi l'argomento (es. ferie, riposi, Giustificativi)"
            setSingleLine(true); imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, _, _ -> mostra(text.toString()); true }
        }
        radice.addView(campo)
        radice.addView(Button(this).apply { text = "Cerca"; setOnClickListener { mostra(campo.text.toString()) } })
        elenco = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        radice.addView(ScrollView(this).apply { addView(elenco) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(radice)
        mostra("")
    }

    private fun mostra(q: String) {
        if (q.isNotBlank()) Statistiche.registra(this, "guida", q.trim().lowercase().take(40))
        elenco.removeAllViews()
        val voci = Guida.cerca(q)
        if (voci.isEmpty()) {
            elenco.addView(TextView(this).apply { text = "Nessun risultato. Prova un'altra parola."; setTextColor(Stile.secondario); textSize = 15f })
            return
        }
        voci.forEach { v ->
            val dettaglio = TextView(this).apply {
                text = "📍 ${v.dove}\n\n${v.testo}"; textSize = 15f; setTextColor(Stile.testo)
                visibility = if (voci.size == 1) android.view.View.VISIBLE else android.view.View.GONE
                setPadding(0, 0, 0, 24)
            }
            elenco.addView(TextView(this).apply {
                text = "▸ ${v.titolo}"; textSize = 17f; setTextColor(Stile.primario); setPadding(0, 24, 0, 12)
                setOnClickListener {
                    dettaglio.visibility = if (dettaglio.visibility == android.view.View.GONE) android.view.View.VISIBLE else android.view.View.GONE
                }
            })
            elenco.addView(dettaglio)
        }
    }
}
