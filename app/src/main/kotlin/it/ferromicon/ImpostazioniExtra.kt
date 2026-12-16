package it.ferromicon

import android.app.Activity
import android.graphics.Typeface
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

/** Avvisi, sicurezza e dimensione del testo, in fondo alla sezione di condivisione delle Impostazioni. */
object ImpostazioniExtra {

    private fun dp(a: Activity, v: Int) = (v * a.resources.displayMetrics.density).toInt()

    private fun etichetta(a: Activity, t: String) = TextView(a).apply {
        text = t; textSize = 15f; setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(a, 14), 0, dp(a, 2))
    }

    private fun nota(a: Activity, t: String) = TextView(a).apply { text = t; textSize = 12f }

    private fun scelta(a: Activity, voci: List<String>, corrente: Int, cambia: (Int) -> Unit) = Spinner(a).apply {
        adapter = ArrayAdapter(a, android.R.layout.simple_spinner_dropdown_item, voci)
        setSelection(corrente)
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            var primo = true
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (primo) { primo = false; return }
                cambia(pos)
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
    }

    fun aggiungi(a: Activity, col: LinearLayout) {
        Contatore.testo(a)?.let { col.addView(nota(a, it)) }
        Contatore.aggiorna(a) { }

        col.addView(etichetta(a, "Avvisi"))
        col.addView(nota(a, "L'avviso arriva la sera prima di ogni servizio, con l'orario di presentazione."))
        val ore = listOf(-1, 18, 19, 20, 21, 22)
        col.addView(scelta(a, listOf("Sera prima: spento") + ore.drop(1).map { "Sera prima: alle $it:00" },
            ore.indexOf(Extra.seraPrima(a)).coerceAtLeast(0)) { i ->
            Extra.impostaSeraPrima(a, ore[i]); Avvisi.riprogramma(a)
        })
        col.addView(nota(a, "Il promemoria ti ricorda di controllare se è uscito il nuovo cedolino. Il login al portale resta manuale."))
        val giorni = listOf(0, 10, 12, 15, 18, 20, 25)
        col.addView(scelta(a, listOf("Promemoria cedolino: spento") + giorni.drop(1).map { "Promemoria cedolino: il giorno $it" },
            giorni.indexOf(Extra.giornoCedolino(a)).coerceAtLeast(0)) { i ->
            Extra.impostaGiornoCedolino(a, giorni[i]); Avvisi.riprogramma(a)
        })

        col.addView(etichetta(a, "Sicurezza"))
        col.addView(CheckBox(a).apply {
            text = "Chiedi PIN, sequenza o impronta per aprire Cedolini e CU"
            isChecked = Extra.bloccoCedolini(a)
            setOnCheckedChangeListener { _, on ->
                val km = a.getSystemService(android.app.KeyguardManager::class.java)
                if (on && km?.isDeviceSecure != true) {
                    isChecked = false
                    Toast.makeText(a, "Prima imposta un blocco schermo sul telefono (PIN, sequenza o impronta).", Toast.LENGTH_LONG).show()
                } else Extra.impostaBloccoCedolini(a, on)
            }
        })

        col.addView(etichetta(a, "Tema"))
        col.addView(scelta(a, Aspetto.TEMI, Extra.tema(a)) { i -> Extra.impostaTema(a, i); Widget.aggiornaTutti(a); a.recreate() })
        col.addView(etichetta(a, "Colore principale"))
        col.addView(scelta(a, Aspetto.ACCENTI, Extra.accento(a)) { i -> Extra.impostaAccento(a, i); Widget.aggiornaTutti(a); a.recreate() })
        col.addView(nota(a, "Tema, colore e dimensione del testo valgono per l'app e per i widget."))
        col.addView(etichetta(a, "Dimensione del testo"))
        val scale = listOf(1f, 1.15f, 1.3f)
        col.addView(scelta(a, listOf("Normale", "Grande (115%)", "Molto grande (130%)"),
            scale.indexOfFirst { it == Extra.scalaTesto(a) }.coerceAtLeast(0)) { i ->
            Extra.impostaScalaTesto(a, scale[i])
            Widget.aggiornaTutti(a)
            a.recreate()
        })
    }
}
