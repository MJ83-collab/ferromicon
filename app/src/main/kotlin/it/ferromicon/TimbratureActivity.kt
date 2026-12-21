package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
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
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Entrata e uscita (badge) del profilo ufficio, con cassetto ore. Entrata e uscita si possono correggere a mano. */
class TimbratureActivity : Activity() {

    private lateinit var contenuto: LinearLayout
    private var mese: YearMonth = YearMonth.now()
    private val ora = DateTimeFormatter.ofPattern("HH:mm")
    private val giorno = DateTimeFormatter.ofPattern("EEE d", Locale.ITALIAN)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Entrata e uscita"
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
        val p = dati.impostazioni.ufficio
        if (dati.impostazioni.profiloAttivo != Profilo.UFFICIO) {
            contenuto.addView(testo("Entrata, uscita e cassetto ore sono per il profilo ufficio. " +
                "Cambia il profilo in Impostazioni (o da Idoneità).", 16f))
            return
        }
        val oggi = LocalDate.now()
        val s = Cassetto.stato(oggi, LocalTime.now(), dati.timbrature, p)
        contenuto.addView(testo(s.titolo, 22f, Stile.primarioTesto))
        contenuto.addView(testo(s.dettaglio))
        contenuto.addView(testo(s.nota, 13f, Stile.secondario))
        contenuto.addView(bottone("Badge entrata ora") { Archivio.timbra(this, true); disegna() })
        contenuto.addView(bottone("Badge uscita ora") { Archivio.timbra(this, false); disegna() })
        contenuto.addView(testo("Cassetto ore totale: ${Cassetto.testo(Cassetto.saldo(dati.timbrature, p))}", 17f))
        contenuto.addView(bottone("Parametri (orario, pausa, flessibilità, limite)") { parametri(p) })

        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        nav.addView(bottone("◀") { mese = mese.minusMonths(1); disegna() })
        nav.addView(testo(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ITALIAN).format(mese).replaceFirstChar { it.uppercase() }, 17f)
            .apply { setPadding(24, 6, 24, 6) })
        nav.addView(bottone("▶") { mese = mese.plusMonths(1); disegna() })
        contenuto.addView(nav)
        contenuto.addView(testo("Tocca un giorno per correggere entrata e uscita.", 12f, Stile.secondario))

        var saldoMese = 0
        for (g in 1..mese.lengthOfMonth()) {
            val d = mese.atDay(g)
            val t = dati.timbrature.firstOrNull { it.data == d } ?: Timbratura(d)
            val sg = Cassetto.saldoGiorno(t, p)
            if (sg != null) saldoMese += sg.coerceAtLeast(0)
            val riga = "${giorno.format(d).replaceFirstChar { it.uppercase() }}   " +
                (t.entrata?.let { ora.format(it) } ?: "--:--") + " → " + (t.uscita?.let { ora.format(it) } ?: "--:--") +
                (sg?.takeIf { it >= 0 }?.let { "   ${Cassetto.testo(it)}" } ?: "") +
                (Cassetto.permessoGiorno(t, p)?.takeIf { it > 0 }?.let { " · permesso ${Riepilogo.ore(it.toLong())}" } ?: "")
            contenuto.addView(testo(riga, 15f, if (d == oggi) Stile.primarioTesto else Stile.testo).apply {
                setOnClickListener { modifica(t) }
            })
        }
        contenuto.addView(testo("Saldo del mese: ${Cassetto.testo(saldoMese)}", 16f))
        contenuto.addView(testo("Valori di partenza modificabili: verifica sempre orari e cassetto sulle fonti ufficiali.", 12f, Stile.secondario))
    }

    private fun scegliOra(attuale: LocalTime?, fatto: (LocalTime) -> Unit) {
        val a = attuale ?: LocalTime.of(8, 0)
        TimePickerDialog(this, { _, h, m -> fatto(LocalTime.of(h, m)) }, a.hour, a.minute, true).show()
    }

    private fun modifica(t: Timbratura) {
        var cur = t
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 16, 32, 0) }
        val e = Button(this); val u = Button(this)
        fun agg() {
            e.text = "Entrata: " + (cur.entrata?.let { ora.format(it) } ?: "non impostata")
            u.text = "Uscita: " + (cur.uscita?.let { ora.format(it) } ?: "non impostata")
        }
        e.setOnClickListener { scegliOra(cur.entrata) { cur = cur.copy(entrata = it); agg() } }
        u.setOnClickListener { scegliOra(cur.uscita) { cur = cur.copy(uscita = it); agg() } }
        agg(); v.addView(e); v.addView(u)
        AlertDialog.Builder(this).setTitle(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN).format(t.data))
            .setView(v)
            .setPositiveButton("Salva") { _, _ -> Archivio.salvaTimbratura(this, cur); disegna() }
            .setNeutralButton("Cancella giorno") { _, _ -> Archivio.salvaTimbratura(this, Timbratura(t.data)); disegna() }
            .setNegativeButton("Annulla", null).show()
    }

    private fun oreTesto(min: Int) = "${min / 60}:${"%02d".format(min % 60)}"

    private fun leggiOre(s: String): Int? {
        val x = s.trim().split(":", ".", ",")
        val h = x.getOrNull(0)?.toIntOrNull() ?: return null
        val m = if (x.size > 1) x[1].toIntOrNull() ?: return null else 0
        return h * 60 + m
    }

    private fun leggiOra(s: String): LocalTime? = leggiOre(s)?.takeIf { it in 0..1439 }?.let { LocalTime.of(it / 60, it % 60) }

    private fun parametri(p: ParametriUfficio) {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 16, 32, 0) }
        fun campo(etichetta: String, valore: String): EditText {
            v.addView(TextView(this).apply { text = etichetta; textSize = 13f })
            return EditText(this).apply { setText(valore); inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME; v.addView(this) }
        }
        val orario = campo("Orario giornaliero (ore:minuti)", oreTesto(p.orarioMinuti))
        val pausa = campo("Pausa detratta (ore:minuti)", oreTesto(p.pausaMinuti))
        val pausaDa = campo("Pausa detratta se presenza oltre (ore:minuti)", oreTesto(p.pausaDaMinuti))
        val da = campo("Entrata standard (HH:mm): se entri prima, conta da qui", ora.format(p.entrataDa))
        val a = campo("Entrata flessibile: ultima entrata (HH:mm)", ora.format(p.entrataA))
        val limite = campo("Limite del cassetto, in più o in meno (ore:minuti; 0 = nessun limite)", oreTesto(p.limiteCassettoMinuti))
        AlertDialog.Builder(this).setTitle("Parametri ufficio").setView(ScrollView(this).apply { addView(v) })
            .setPositiveButton("Salva") { _, _ ->
                val nuovo = runCatching {
                    ParametriUfficio(
                        orarioMinuti = leggiOre(orario.text.toString())!!.also { require(it in 60..720) },
                        pausaMinuti = leggiOre(pausa.text.toString())!!,
                        pausaDaMinuti = leggiOre(pausaDa.text.toString())!!,
                        entrataDa = leggiOra(da.text.toString())!!,
                        entrataA = leggiOra(a.text.toString())!!,
                        limiteCassettoMinuti = leggiOre(limite.text.toString())!!
                    )
                }.getOrNull()
                if (nuovo == null) Toast.makeText(this, "Valori non validi: usa il formato ore:minuti.", Toast.LENGTH_LONG).show()
                else {
                    val imp = Archivio.caricaTutto(this).impostazioni
                    Archivio.salvaImpostazioni(this, imp.copy(ufficio = nuovo)); disegna()
                }
            }
            .setNegativeButton("Annulla", null).show()
    }
}
