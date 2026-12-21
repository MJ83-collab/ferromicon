package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Turni in terza per l'ufficio: si imposta una volta il ciclo di giornate; poi si modifica il suo agenda servizio per servizio. */
class TurniTerzaActivity : Activity() {

    private class Giorno(var lavoro: Boolean, var entrata: LocalTime, var uscita: LocalTime)

    private lateinit var contenuto: LinearLayout
    private val giorni = mutableListOf<Giorno>()
    private var partenza: LocalDate = LocalDate.now()
    private val ora = DateTimeFormatter.ofPattern("HH:mm")
    private val data = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Turni in terza (ufficio)"
        contenuto = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
            setBackgroundColor(Stile.superficie)
        }
        setContentView(ScrollView(this).apply { addView(contenuto); setBackgroundColor(Stile.superficie) })
        Archivio.caricaTutto(this).impostazioni.cicloUfficio?.let { c ->
            partenza = c.partenza
            c.giornate.forEach { g ->
                giorni += if (g.riposo) Giorno(false, LocalTime.of(8, 15), LocalTime.of(16, 21))
                else Giorno(true, g.entrata!!, g.uscita!!)
            }
        }
        if (giorni.isEmpty()) giorni += Giorno(true, LocalTime.of(8, 15), LocalTime.of(16, 21))
        disegna()
    }

    private fun testo(t: String, sp: Float = 15f, colore: Int = Stile.testo) = TextView(this).apply {
        text = t; textSize = sp; setTextColor(colore); setPadding(0, 6, 0, 6)
    }

    private fun bottone(t: String, azione: () -> Unit) = Button(this).apply {
        text = t; setOnClickListener { azione() }; Stile.rifinisci(this)
    }

    private fun disegna() {
        contenuto.removeAllViews()
        contenuto.addView(testo("Il ciclo si ripete sempre uguale. Ogni giornata è di lavoro (entrata e uscita) oppure di riposo. " +
            "Dopo la generazione puoi cambiare ogni servizio in agenda, uno per uno.", 13f, Stile.secondario))
        contenuto.addView(bottone("Giornate nel ciclo: ${giorni.size}") { chiediNumero() })
        giorni.forEachIndexed { i, g ->
            contenuto.addView(testo("Giornata ${i + 1}", 16f, Stile.primarioTesto))
            contenuto.addView(bottone(if (g.lavoro) "Lavoro" else "Riposo") { g.lavoro = !g.lavoro; disegna() })
            if (g.lavoro) {
                contenuto.addView(bottone("Entrata ${ora.format(g.entrata)}") {
                    TimePickerDialog(this, { _, h, m -> g.entrata = LocalTime.of(h, m); disegna() }, g.entrata.hour, g.entrata.minute, true).show()
                })
                contenuto.addView(bottone("Uscita ${ora.format(g.uscita)}") {
                    TimePickerDialog(this, { _, h, m -> g.uscita = LocalTime.of(h, m); disegna() }, g.uscita.hour, g.uscita.minute, true).show()
                })
            }
        }
        contenuto.addView(bottone("Primo giorno del ciclo: ${data.format(partenza)}") {
            DatePickerDialog(this, { _, y, m, d -> partenza = LocalDate.of(y, m + 1, d); disegna() },
                partenza.year, partenza.monthValue - 1, partenza.dayOfMonth).show()
        })
        contenuto.addView(bottone("Genera in agenda (un anno)") { genera() })
        contenuto.addView(bottone("Dimentica il ciclo (l'agenda non cambia)") {
            Archivio.applicaCiclo(this, null)
            Toast.makeText(this, "Ciclo tolto. I turni già in agenda restano.", Toast.LENGTH_LONG).show()
        })
    }

    private fun chiediNumero() {
        val campo = EditText(this).apply { setText(giorni.size.toString()); inputType = InputType.TYPE_CLASS_NUMBER }
        AlertDialog.Builder(this).setTitle("Giornate nel ciclo (da 1 a 14)").setView(campo)
            .setPositiveButton("OK") { _, _ ->
                val n = campo.text.toString().toIntOrNull()
                if (n == null || n !in 1..14) Toast.makeText(this, "Scrivi un numero da 1 a 14.", Toast.LENGTH_LONG).show()
                else {
                    while (giorni.size < n) giorni += Giorno(true, LocalTime.of(8, 15), LocalTime.of(16, 21))
                    while (giorni.size > n) giorni.removeAt(giorni.size - 1)
                    disegna()
                }
            }
            .setNegativeButton("Annulla", null).show()
    }

    private fun genera() {
        val errore = giorni.indexOfFirst { it.lavoro && !it.uscita.isAfter(it.entrata) }
        if (errore >= 0) {
            Toast.makeText(this, "Giornata ${errore + 1}: l'uscita deve essere dopo l'entrata.", Toast.LENGTH_LONG).show()
            return
        }
        val ciclo = CicloUfficio(
            giornate = giorni.map { if (it.lavoro) GiornataCiclo(it.entrata, it.uscita) else GiornataCiclo() },
            partenza = partenza
        )
        AlertDialog.Builder(this).setTitle("Genera turni in agenda")
            .setMessage("Da ${data.format(partenza)} per un anno. I turni generati prima vengono sostituiti. " +
                "Dove c'è già un servizio inserito a mano, il turno non viene messo.")
            .setPositiveButton("Genera") { _, _ ->
                Archivio.applicaCiclo(this, ciclo)
                Toast.makeText(this, "Turni generati in agenda.", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Annulla", null).show()
    }
}
