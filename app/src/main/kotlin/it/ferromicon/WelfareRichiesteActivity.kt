package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Le richieste welfare con la scadenza dei 120 giorni e gli avvisi 30 e 7 giorni prima. */
class WelfareRichiesteActivity : Activity() {

    private lateinit var contenuto: LinearLayout
    private val fmt = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Richieste welfare"
        val radice = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        radice.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(0, if (android.os.Build.VERSION.SDK_INT >= 30) insets.getInsets(android.view.WindowInsets.Type.statusBars()).top else insets.systemWindowInsetTop, 0, if (android.os.Build.VERSION.SDK_INT >= 30)
                insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom else 0)
            insets
        }
        contenuto = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
        }
        radice.addView(ScrollView(this).apply { addView(contenuto) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(radice)
    }

    override fun onResume() {
        super.onResume()
        mostra()
        window.decorView.post { Stile.rifinisci(window.decorView) }
    }

    private fun mostra() {
        contenuto.removeAllViews()
        contenuto.addView(testo("Le richieste di rimborso vanno caricate sul portale entro 120 giorni dalla data della " +
            "fattura a saldo. Qui segni la spesa: Ferromicon calcola l'ultimo giorno e ti avvisa 30 e 7 giorni prima. " +
            "In caso di dubbio vale la circolare ufficiale.", 13f, Stile.secondario))
        contenuto.addView(Button(this).apply {
            text = "+ Nuova richiesta"
            setOnClickListener { nuova() }
        })
        val lista = RichiesteWelfare.carica(this)
        if (lista.isEmpty()) {
            contenuto.addView(testo("Nessuna richiesta segnata.", 15f, Stile.testo))
            return
        }
        val oggi = LocalDate.now()
        lista.sortedWith(compareBy({ it.fatta }, { RichiesteWelfare.scadenza(it) })).forEach { r ->
            val scad = RichiesteWelfare.scadenza(r)
            val giorni = ChronoUnit.DAYS.between(oggi, scad)
            val stato = when {
                r.fatta -> "Caricata sul portale"
                giorni < 0 -> "SCADUTA da ${-giorni} giorni"
                giorni == 0L -> "Scade OGGI"
                else -> "Mancano $giorni giorni"
            }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = Stile.scheda()
                setPadding(dp(14), dp(10), dp(14), dp(10))
            }
            card.addView(testo(r.descrizione, 16f, Stile.testo, true))
            card.addView(testo("Fattura del ${fmt.format(r.fattura)}", 13f, Stile.secondario))
            card.addView(testo("Ultimo giorno: ${fmt.format(scad)}", 14f, Stile.testo))
            card.addView(testo(stato, 14f,
                if (r.fatta) Stile.ok else if (giorni < 0) Stile.errore else if (giorni <= 14) Stile.attenzione else Stile.testo, true))
            val riga = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            riga.addView(Button(this).apply {
                text = if (r.fatta) "Riapri" else "Fatto"
                textSize = 12f
                setOnClickListener {
                    RichiesteWelfare.salva(this@WelfareRichiesteActivity,
                        RichiesteWelfare.carica(this@WelfareRichiesteActivity).map { if (it.id == r.id) RichiestaWelfare(it.id, it.descrizione, it.fattura, !it.fatta) else it })
                    mostra()
                }
            }, LinearLayout.LayoutParams(0, -2, 1f))
            riga.addView(Button(this).apply {
                text = "Elimina"
                textSize = 12f
                setOnClickListener {
                    AlertDialog.Builder(this@WelfareRichiesteActivity).setMessage("Eliminare \"${r.descrizione}\"?")
                        .setPositiveButton("Elimina") { _, _ ->
                            RichiesteWelfare.salva(this@WelfareRichiesteActivity, RichiesteWelfare.carica(this@WelfareRichiesteActivity).filter { it.id != r.id })
                            mostra()
                        }.setNegativeButton("Annulla", null).show()
                }
            }, LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(riga)
            contenuto.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }
        window.decorView.post { Stile.rifinisci(window.decorView) }
    }

    private fun nuova() {
        val descrizione = EditText(this).apply { hint = "es. Libri scolastici Gabriele"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
        var fattura = LocalDate.now()
        val btnData = Button(this)
        fun aggiorna() { btnData.text = "Data della fattura a saldo: ${fmt.format(fattura)}" }
        aggiorna()
        btnData.setOnClickListener {
            DatePickerDialog(this, { _, a, m, g -> fattura = LocalDate.of(a, m + 1, g); aggiorna() },
                fattura.year, fattura.monthValue - 1, fattura.dayOfMonth).show()
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(descrizione); addView(btnData)
        }
        AlertDialog.Builder(this).setTitle("Nuova richiesta").setView(col)
            .setPositiveButton("Salva") { _, _ ->
                val d = descrizione.text.toString().trim().ifBlank { "Richiesta welfare" }
                RichiesteWelfare.salva(this, RichiesteWelfare.carica(this) +
                    RichiestaWelfare(System.currentTimeMillis(), d, fattura, false))
                mostra()
            }
            .setNegativeButton("Annulla", null).show()
    }

    private fun testo(t: String, dimensione: Float, colore: Int, grassetto: Boolean = false) = TextView(this).apply {
        text = t; textSize = dimensione; setTextColor(colore)
        setPadding(0, dp(2), 0, dp(2))
        if (grassetto) setTypeface(typeface, Typeface.BOLD)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
