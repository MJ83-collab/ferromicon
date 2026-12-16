package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Premio biglietti del capotreno: ogni versamento ha data, totale emesso e premio. Totali del mese e dell'anno. */
class VersamentiActivity : Activity() {

    private lateinit var contenuto: LinearLayout
    private var mese: YearMonth = YearMonth.now()
    private val dataFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Premio biglietti"
        contenuto = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
            setBackgroundColor(Stile.superficie)
        }
        setContentView(ScrollView(this).apply { addView(contenuto); setBackgroundColor(Stile.superficie) })
    }

    override fun onResume() { super.onResume(); disegna() }

    private fun testo(t: String, sp: Float = 15f, colore: Int = Stile.testo) = TextView(this).apply {
        text = t; textSize = sp; setTextColor(colore); setPadding(0, 6, 0, 6)
    }

    private fun bottone(t: String, azione: () -> Unit) = Button(this).apply {
        text = t; setOnClickListener { azione() }; Stile.rifinisci(this)
    }

    private fun disegna() {
        contenuto.removeAllViews()
        val dati = Archivio.caricaTutto(this)
        if (dati.impostazioni.profiloAttivo != Profilo.CAPOTRENO) {
            contenuto.addView(testo("Il premio biglietti è per il profilo capotreno. Cambia il profilo in Impostazioni.", 16f))
            return
        }
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        nav.addView(bottone("◀") { mese = mese.minusMonths(1); disegna() })
        nav.addView(testo(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ITALIAN).format(mese).replaceFirstChar { it.uppercase() }, 18f)
            .apply { setPadding(24, 6, 24, 6) })
        nav.addView(bottone("▶") { mese = mese.plusMonths(1); disegna() })
        contenuto.addView(nav)

        val tm = Versamenti.totaliMese(dati.versamenti, mese)
        contenuto.addView(testo("Mese: ${tm.numero} versamenti · emesso ${Competenze.euro(tm.emesso)}", 17f, Stile.primarioTesto))
        contenuto.addView(testo("Premio del mese: ${Competenze.euro(tm.premio)}", 20f, Stile.primarioTesto))
        val ta = Versamenti.totaliAnno(dati.versamenti, mese.year)
        contenuto.addView(testo("Anno ${mese.year}: ${ta.numero} versamenti · emesso ${Competenze.euro(ta.emesso)} · premio ${Competenze.euro(ta.premio)}", 15f))

        contenuto.addView(bottone("Aggiungi un versamento") { modifica(null) })
        contenuto.addView(testo("Tocca un versamento per correggerlo o cancellarlo.", 12f, Stile.secondario))
        val lista = Versamenti.delMese(dati.versamenti, mese)
        if (lista.isEmpty()) contenuto.addView(testo("Nessun versamento in questo mese."))
        lista.forEach { v ->
            contenuto.addView(testo("${dataFmt.format(v.data).replaceFirstChar { it.uppercase() }}   emesso ${Competenze.euro(v.totaleEmesso)}   premio ${Competenze.euro(v.premio)}" +
                (if (v.note.isNotBlank()) "\n${v.note}" else "")).apply { setOnClickListener { modifica(v) } })
        }

        contenuto.addView(testo("Confronto con il cedolino", 17f, Stile.primarioTesto).apply { setPadding(0, 24, 0, 6) })
        val ced = Versamenti.cedolinoDel(dati.cedolini, mese)
        contenuto.addView(testo(
            if (ced == null) "Nessun cedolino importato per questo mese (Strumenti › Cedolini e CU)."
            else Versamenti.confronto(tm.premio, Versamenti.premioInCedolino(ced)), 14f))
        contenuto.addView(testo("Importi inseriti da te: l'app non li legge dai sistemi aziendali. Verifica sempre sulle fonti ufficiali.", 12f, Stile.secondario))
    }

    private fun numero(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }

    private fun modifica(esistente: Versamento?) {
        var data = esistente?.data ?: LocalDate.now().let { if (YearMonth.from(it) == mese) it else mese.atDay(1) }
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 16, 32, 0) }
        val bData = Button(this)
        fun agg() { bData.text = "Data: " + DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN).format(data) }
        bData.setOnClickListener {
            DatePickerDialog(this, { _, a, m, g -> data = LocalDate.of(a, m + 1, g); agg() }, data.year, data.monthValue - 1, data.dayOfMonth).show()
        }
        agg(); v.addView(bData)
        fun campo(et: String, valore: String): EditText {
            v.addView(TextView(this).apply { text = et; textSize = 13f })
            return EditText(this).apply {
                setText(valore); inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; v.addView(this)
            }
        }
        fun fmt(d: Double) = if (d == 0.0) "" else String.format(Locale.ITALIAN, "%.2f", d)
        val emesso = campo("Totale emesso (€)", fmt(esistente?.totaleEmesso ?: 0.0))
        val premio = campo("Premio (€) — vuoto: 25% del totale emesso", fmt(esistente?.premio ?: 0.0))
        v.addView(TextView(this).apply { text = "Nota (facoltativa)"; textSize = 13f })
        val nota = EditText(this).apply { setText(esistente?.note ?: ""); v.addView(this) }
        val b = AlertDialog.Builder(this).setTitle(if (esistente == null) "Nuovo versamento" else "Versamento")
            .setView(ScrollView(this).apply { addView(v) })
            .setPositiveButton("Salva") { _, _ ->
                val e = numero(emesso.text.toString())
                if (e == null) { Toast.makeText(this, "Scrivi il totale emesso (numero).", Toast.LENGTH_LONG).show(); return@setPositiveButton }
                val ptxt = premio.text.toString()
                val p = if (ptxt.isBlank()) Versamenti.premioSuggerito(e) else numero(ptxt)
                if (p == null) { Toast.makeText(this, "Il premio non è un numero valido.", Toast.LENGTH_LONG).show(); return@setPositiveButton }
                Archivio.salvaVersamento(this, Versamento(esistente?.id ?: System.currentTimeMillis(), data, e, p, nota.text.toString().trim()))
                mese = YearMonth.from(data)
                Widget.aggiornaTutti(this)
                disegna()
            }
            .setNegativeButton("Annulla", null)
        if (esistente != null) b.setNeutralButton("Cancella") { _, _ ->
            Archivio.eliminaVersamento(this, esistente.id); Widget.aggiornaTutti(this); disegna()
        }
        b.show()
    }
}
