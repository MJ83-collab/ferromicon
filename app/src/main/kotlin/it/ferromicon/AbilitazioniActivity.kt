package it.ferromicon

import android.app.Activity
import android.app.DatePickerDialog
import android.os.Bundle
import android.text.InputType
import android.text.TextWatcher
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Abilitazioni: tratte (capotreno e macchinista, 365 giorni), tipi di treno e patente B1 (macchinista).
 * Per le tratte la data viene dai servizi fatti in agenda (o a mano) e si confronta con il turno scaricato.
 */
class AbilitazioniActivity : Activity() {

    private lateinit var dati: Dati
    private lateinit var soglia: EditText
    private val lineeBox = LinkedHashMap<String, CheckBox>()
    private val macchineBox = LinkedHashMap<String, CheckBox>()
    private val info = HashMap<String, TextView>()
    private val manuale = HashMap<String, LocalDate>()
    private val trattePers = HashMap<String, Tratta>()
    private var patente: LocalDate? = null
    private var fonte: Abilitazioni.Fermate = Abilitazioni.NESSUNA
    private lateinit var patenteRiga: TextView
    private val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Abilitazioni"
        dati = Archivio.caricaTutto(this)
        val imp = dati.impostazioni
        manuale.putAll(imp.ultimoViaggio)
        imp.tratte.forEach { trattePers[it.nome] = it }
        patente = imp.scadenzaPatenteB1
        fonte = Percorsi.fonte(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        col.addView(TextView(this).apply {
            text = "Spunta le abilitazioni che possiedi. Sotto ogni voce c'è l'ultimo viaggio: " +
                "tocca la riga per inserirlo a mano o per cambiare le stazioni della tratta."
            textSize = 14f
        })
        if (imp.profiloAttivo == Profilo.MACCHINISTA) {
            col.addView(TextView(this).apply { text = "Patente B1"; textSize = 17f; setPadding(0, dp(18), 0, dp(6)) })
            patenteRiga = TextView(this).apply { textSize = 14f }
            col.addView(patenteRiga)
            col.addView(Button(this).apply { text = "Imposta la data di scadenza (anche dopo il rinnovo)"; setOnClickListener { scegliPatente() } })
            mostraPatente()
        }
        soglia = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(imp.giorniSogliaAbilitazioni.toString())
            hint = "Giorni"
        }
        col.addView(TextView(this).apply { text = "Tipi di treno: rinnova dopo quanti giorni senza viaggi"; setPadding(0, dp(12), 0, 0) })
        col.addView(soglia)
        soglia.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { aggiornaTutte() }
        })
        sezione(col, "Tipi di treno (macchine)", MACCHINE_BASE, imp.abilitazioniMacchine, macchineBox, "M")
        if (imp.profiloAttivo != Profilo.UFFICIO) sezione(col, "Tratte (si perde dopo 365 giorni senza farla)",
            Abilitazioni.TRATTE_TRENORD.map { it.nome }, imp.abilitazioniLinee, lineeBox, "L")
        col.addView(TextView(this).apply {
            text = "Tratte dai quadri dell'orario Trenord. Un treno conta per una tratta dalle sue fermate reali (ViaggiaTreno, " +
                "fonte libera come nell'app Binario): deve fermare in tutte le stazioni della tratta tra partenza e arrivo. " +
                "ViaggiaTreno conosce solo i treni del giorno e può non avere la rete FerrovieNord: per quei treni " +
                "scrivi i numeri (tocca la tratta › \"Numeri dei treni\"). In dubbio il treno non conta. Il conteggio riparte ogni volta che fai la tratta (andata o ritorno). " +
                "Aggiungi la tua scrivendo \"Stazione X-Stazione Y\". Verifica sempre le abilitazioni sulle fonti ufficiali."
            textSize = 12f
            setPadding(0, dp(12), 0, 0)
        })
        if (imp.profiloAttivo != Profilo.UFFICIO) col.addView(Button(this).apply {
            text = "Scarica le fermate dei treni (ViaggiaTreno)"
            setOnClickListener {
                Toast.makeText(this@AbilitazioniActivity, "Scarico le fermate dei treni di oggi…", Toast.LENGTH_SHORT).show()
                Percorsi.aggiornaInBackground(this@AbilitazioniActivity, tutti = true) { n ->
                    runOnUiThread {
                        fonte = Percorsi.fonte(this@AbilitazioniActivity); aggiornaTutte()
                        Toast.makeText(this@AbilitazioniActivity,
                            if (n > 0) "Fermate aggiornate per $n treni" else "Nessun treno nuovo trovato su ViaggiaTreno",
                            Toast.LENGTH_LONG).show()
                    }
                }
            }
        })
        col.addView(Button(this).apply { text = "Salva"; setOnClickListener { salva() } })
        setContentView(ScrollView(this).apply { addView(col) })
    }

    private fun sezione(
        col: LinearLayout, titolo: String, base: List<String>, scelte: List<String>,
        mappa: MutableMap<String, CheckBox>, prefisso: String
    ) {
        col.addView(TextView(this).apply { text = titolo; textSize = 17f; setPadding(0, dp(18), 0, dp(6)) })
        val contenitore = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(contenitore)
        (base + scelte).distinct().forEach { aggiungiVoce(contenitore, it, it in scelte, mappa, prefisso) }
        val campo = EditText(this).apply { hint = "Nuovo"; inputType = InputType.TYPE_CLASS_TEXT; maxLines = 1 }
        col.addView(campo)
        col.addView(Button(this).apply {
            text = "Aggiungi"
            setOnClickListener {
                val nome = campo.text.toString().trim()
                if (nome.isEmpty()) return@setOnClickListener
                if (mappa.containsKey(nome)) {
                    Toast.makeText(this@AbilitazioniActivity, "\"$nome\" è già nell'elenco", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                aggiungiVoce(contenitore, nome, true, mappa, prefisso)
                campo.setText("")
            }
        })
    }

    private fun aggiungiVoce(
        contenitore: LinearLayout, nome: String, spuntata: Boolean,
        mappa: MutableMap<String, CheckBox>, prefisso: String
    ) {
        val box = CheckBox(this).apply { text = nome; isChecked = spuntata; textSize = 16f }
        val riga = TextView(this).apply {
            textSize = 13f
            setPadding(dp(32), 0, dp(8), dp(8))
            setOnClickListener { if (prefisso == "L") menuTratta(nome) else scegliData(prefisso, nome) }
        }
        mappa[nome] = box
        info["$prefisso:$nome"] = riga
        aggiorna(prefisso, nome)
        val largo = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        contenitore.addView(box, largo)
        contenitore.addView(riga, largo)
    }

    /** Ultimo viaggio: il più recente tra la data inserita a mano e i servizi già registrati con quel materiale. */
    private fun ultimo(prefisso: String, nome: String): LocalDate? {
        val a = manuale["$prefisso:$nome"]
        val b = if (prefisso == "M") {
            val ora = java.time.LocalDateTime.now()
            dati.servizi
                .filter { it.materiale.equals(nome, ignoreCase = true) && !it.turno.inizio.isAfter(ora) }
                .maxOfOrNull { it.turno.inizio.toLocalDate() }
        } else null
        return listOfNotNull(a, b).maxOrNull()
    }

    private fun tratta(nome: String): Tratta = trattePers[nome]
        ?: Abilitazioni.TRATTE_TRENORD.firstOrNull { it.nome == nome }
        ?: Tratta(nome, nome.split('-').map { it.trim() }.filter { it.isNotEmpty() })

    private fun aggiorna(prefisso: String, nome: String) {
        val riga = info["$prefisso:$nome"] ?: return
        if (prefisso == "L") {
            val t = tratta(nome)
            val adesso = java.time.LocalDateTime.now()
            val ultima = listOfNotNull(manuale["L:$nome"], Abilitazioni.ultimaFatta(dati.servizi, t, adesso)).maxOrNull()
            riga.text = "${t.stazioni.joinToString(" – ")}\n" +
                (if (t.treni.isEmpty()) "Numeri dei treni non impostati: nessun treno conta in automatico\n" else "Treni: ${t.treni.joinToString(", ")}\n") + Abilitazioni.stato(ultima, Abilitazioni.prossimaPrevista(dati.servizi, t, adesso), LocalDate.now())
            return
        }
        val d = ultimo(prefisso, nome)
        val limite = soglia.text.toString().toIntOrNull() ?: 90
        riga.text = if (d == null) {
            "ultimo viaggio: nessuno registrato · tocca per inserirlo"
        } else {
            val giorni = ChronoUnit.DAYS.between(d, LocalDate.now())
            "ultimo viaggio: ${fmt.format(d)} ($giorni giorni fa)" +
                if (giorni > limite) " · DA RINNOVARE" else ""
        }
    }

    private fun aggiornaTutte() {
        lineeBox.keys.forEach { aggiorna("L", it) }
        macchineBox.keys.forEach { aggiorna("M", it) }
    }

    private fun scegliData(prefisso: String, nome: String) {
        val oggi = LocalDate.now()
        DatePickerDialog(this, { _, y, m, g ->
            manuale["$prefisso:$nome"] = LocalDate.of(y, m + 1, g)
            aggiorna(prefisso, nome)
        }, oggi.year, oggi.monthValue - 1, oggi.dayOfMonth).show()
    }

    private fun menuTratta(nome: String) {
        android.app.AlertDialog.Builder(this).setTitle(nome)
            .setItems(arrayOf("Numeri dei treni di questa tratta", "Inserisci a mano l'ultima volta fatta", "Cambia le stazioni (da, intermedie, a)", "Togli la data a mano")) { _, i ->
                when (i) {
                    0 -> modificaTreni(nome)
                    1 -> scegliData("L", nome)
                    2 -> modificaStazioni(nome)
                    3 -> { manuale.remove("L:$nome"); aggiorna("L", nome) }
                }
            }.show()
    }

    private fun modificaStazioni(nome: String) {
        val campo = EditText(this).apply {
            setText(tratta(nome).stazioni.joinToString(" - ")); hint = "Varese - Gallarate - Milano"
        }
        android.app.AlertDialog.Builder(this).setTitle("Stazioni della tratta")
            .setMessage("Scrivi le stazioni dalla prima all'ultima, separate da un trattino. Vale andata e ritorno.")
            .setView(campo)
            .setPositiveButton("Salva") { _, _ ->
                val st = campo.text.toString().split('-').map { it.trim() }.filter { it.isNotEmpty() }
                if (st.size < 2) Toast.makeText(this, "Servono almeno due stazioni", Toast.LENGTH_SHORT).show()
                else { trattePers[nome] = tratta(nome).copy(stazioni = st); aggiorna("L", nome) }
            }
            .setNeutralButton("Ripristina") { _, _ -> trattePers.remove(nome); aggiorna("L", nome) }
            .setNegativeButton("Annulla", null).show()
    }

    private fun modificaTreni(nome: String) {
        val campo = EditText(this).apply {
            setText(tratta(nome).treni.joinToString(", ")); hint = "24xxx, 25000-25999, 10523"
        }
        android.app.AlertDialog.Builder(this).setTitle("Numeri dei treni")
            .setMessage("La tratta si rinnova solo con i treni di questi numeri. Separa con la virgola: numero esatto (10523), " +
                "intervallo (24000-24999) o serie (24xxx oppure 24*). Un treno con un numero non elencato non conta.")
            .setView(campo)
            .setPositiveButton("Salva") { _, _ ->
                val v = campo.text.toString().split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
                trattePers[nome] = tratta(nome).copy(treni = v); aggiorna("L", nome)
            }
            .setNegativeButton("Annulla", null).show()
    }

    private fun mostraPatente() {
        val p = patente
        patenteRiga.text = if (p == null) "Scadenza non impostata. Avvisi 2 mesi, 1 mese e 1 settimana prima." else {
            val g = ChronoUnit.DAYS.between(LocalDate.now(), p)
            "Scade il ${fmt.format(p)} " + (if (g < 0) "(SCADUTA)" else "(tra $g giorni)") +
                ". Avvisi 2 mesi, 1 mese e 1 settimana prima."
        }
    }

    private fun scegliPatente() {
        val d = patente ?: LocalDate.now().plusYears(1)
        DatePickerDialog(this, { _, y, m, g -> patente = LocalDate.of(y, m + 1, g); mostraPatente() },
            d.year, d.monthValue - 1, d.dayOfMonth).show()
    }

    private fun salva() {
        val imp = Archivio.caricaTutto(this).impostazioni
        Archivio.salvaImpostazioni(this, imp.copy(
            abilitazioniLinee = if (lineeBox.isEmpty()) imp.abilitazioniLinee else lineeBox.filterValues { it.isChecked }.keys.toList(),
            abilitazioniMacchine = macchineBox.filterValues { it.isChecked }.keys.toList(),
            ultimoViaggio = manuale.toMap(),
            tratte = trattePers.values.toList(),
            scadenzaPatenteB1 = patente,
            giorniSogliaAbilitazioni = soglia.text.toString().toIntOrNull() ?: 90
        ))
        Toast.makeText(this, "Abilitazioni salvate", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        /** Tipi di treno già noti; se ne servono altri si aggiungono dalla schermata. */
        private val MACCHINE_BASE = listOf("TSR", "Coradia", "Caravaggio", "Vivalto")

    }
}
