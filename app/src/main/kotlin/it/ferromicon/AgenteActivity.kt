package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Calendario di un agente: si caricano i PDF del calendario degli agenti e dei turni, si scrive il CID
 * o il nome, e l'app genera giornate di turno, riposi e periodi di ferie estivo e invernale.
 */
class AgenteActivity : Activity() {

    private val fmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ITALIAN)
    private lateinit var contenuto: LinearLayout
    private lateinit var stato: TextView
    private lateinit var ricerca: EditText
    private lateinit var risultati: LinearLayout
    private lateinit var estivo: Spinner
    private lateinit var btnFino: Button
    private lateinit var btnInvDal: Button
    private lateinit var btnInvAl: Button
    private var fino: LocalDate = CambioOrario.ultimoGiornoDelTurno(LocalDate.now())
    private var invDal: LocalDate? = null
    private var invAl: LocalDate? = null
    private var occupato = false
    private var fuoriNorma: List<StrisciaFuoriNorma> = emptyList()
    private var turniFuoriNorma: List<GiornataFuoriNorma> = emptyList()
    private var daEsportare = ""
    private var nomeEsportazione = "calendario.ics"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Calendario agente"
        contenuto = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        setContentView(ScrollView(this).apply { addView(contenuto) })

        contenuto.addView(testo("Carica i PDF dell'impianto, scrivi il CID o il nome dell'agente e genero il suo " +
            "calendario: giornate di turno con orari e treni, riposi e ferie. I PDF restano sul telefono.", 14f))
        // I tre caricamenti stanno in una scheda unica, con titolo e spazio tra i pulsanti.
        val caricamenti = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Stile.scheda(14)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        caricamenti.addView(titolo("Carica i PDF").apply { setPadding(0, 0, 0, dp(8)) })
        fun pulsante(etichetta: String, richiesta: Int) = Button(this).apply {
            text = etichetta
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(8)) }
            setOnClickListener { scegliPdf(richiesta) }
        }
        caricamenti.addView(pulsante("1. Calendario degli agenti (PDF)", RICHIESTA_CALENDARIO))
        caricamenti.addView(pulsante("2. Turni del personale (PDF, orari e treni)", RICHIESTA_TURNI))
        caricamenti.addView(pulsante("3. Calendario rotativo dei riposi (PDF)", RICHIESTA_ROTATIVO))
        contenuto.addView(caricamenti, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(8), 0, dp(4)) })
        stato = testo("", 13f)
        contenuto.addView(stato)

        contenuto.addView(titolo("Agente"))
        ricerca = EditText(this).apply {
            hint = "CID (es. 1234567) o cognome"
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setSingleLine(true)
            setOnEditorActionListener { _, _, _ -> cerca(); true }
        }
        // Privacy dei colleghi: si genera solo il calendario del proprio CID (salvato nelle Impostazioni).
        val mioCid = Archivio.caricaTutto(this).impostazioni.cid
        if (mioCid.isNotBlank()) {
            contenuto.addView(Button(this).apply {
                text = "Genera il mio calendario (CID $mioCid)"
                setOnClickListener { ricerca.setText(mioCid); cerca(true) }
            })
        } else contenuto.addView(testo("Salva il tuo CID nelle Impostazioni per generare il tuo calendario. " +
            "Per la privacy dei colleghi si può generare solo il proprio.", 13f))
        risultati = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contenuto.addView(risultati)

        contenuto.addView(Button(this).apply {
            text = "Genera riposi dell'anno"
            setOnClickListener { sceltaAnnoRiposi() }
        })

        contenuto.addView(titolo("Periodo e ferie"))
        contenuto.addView(testo("Le ferie vanno da riposo a riposo: iniziano dal primo riposo del periodo assegnato " +
            "e finiscono al riposo successivo. Le giornate di lavoro in mezzo diventano ferie.", 13f))
        btnFino = Button(this).apply {
            setOnClickListener {
                DatePickerDialog(this@AgenteActivity, { _, y, m, g -> fino = LocalDate.of(y, m + 1, g); aggiornaTesti() },
                    fino.year, fino.monthValue - 1, fino.dayOfMonth).show()
            }
        }
        contenuto.addView(etichetta("Genera fino al (di norma il cambio turno)")); contenuto.addView(btnFino)

        val estiviOggi = PeriodiFerie.estivi(LocalDate.now().year)
        estivo = Spinner(this).apply {
            adapter = ArrayAdapter(this@AgenteActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Nessuno") + estiviOggi.sortedBy { it.nome }.map {
                    "${it.nome} (${it.dal.dayOfMonth}/${it.dal.monthValue} – ${it.al.dayOfMonth}/${it.al.monthValue})"
                })
        }
        contenuto.addView(etichetta("Periodo ferie estivo assegnato"))
        contenuto.addView(testo("Date indicative: controllale ogni anno.", 12f))
        contenuto.addView(estivo)

        contenuto.addView(etichetta("Periodo ferie invernale (se scegli la lettera estiva si calcola da solo ogni anno)"))
        btnInvDal = Button(this).apply {
            setOnClickListener {
                val b = invDal ?: LocalDate.now()
                DatePickerDialog(this@AgenteActivity, { _, y, m, g ->
                    val da = LocalDate.of(y, m + 1, g)
                    invDal = da
                    if (invAl?.isBefore(da) != false) invAl = da.plusDays(6)
                    aggiornaTesti()
                },
                    b.year, b.monthValue - 1, b.dayOfMonth).show()
            }
        }
        btnInvAl = Button(this).apply {
            setOnClickListener {
                val b = invAl ?: invDal ?: LocalDate.now()
                DatePickerDialog(this@AgenteActivity, { _, y, m, g -> invAl = LocalDate.of(y, m + 1, g); aggiornaTesti() },
                    b.year, b.monthValue - 1, b.dayOfMonth).show()
            }
        }
        contenuto.addView(btnInvDal); contenuto.addView(btnInvAl)
        contenuto.addView(Button(this).apply {
            text = "Togli il periodo invernale"
            setOnClickListener { invDal = null; invAl = null; aggiornaTesti() }
        })

        contenuto.addView(Button(this).apply {
            text = "Scarica l'elenco completo dei fuori norma (Excel)"
            setOnClickListener {
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE); type = "text/csv"
                    putExtra(Intent.EXTRA_TITLE, "fuori_norma_turni.csv")
                }, RICHIESTA_ELENCO)
            }
        })
        contenuto.addView(Button(this).apply {
            text = "Controlla i turni con il contratto"
            setOnClickListener { controllaTurni() }
        })
        contenuto.addView(Button(this).apply {
            text = "Controlla le strisce lavorative"
            setOnClickListener { controllaNorme() }
        })
        contenuto.addView(Button(this).apply {
            text = "Cancella i PDF importati"
            setOnClickListener {
                AlertDialog.Builder(this@AgenteActivity)
                    .setMessage("Cancello dal telefono i calendari e i turni importati (nomi dei colleghi compresi)? L'agenda non cambia.")
                    .setPositiveButton("Cancella") { _, _ -> AgentiArchivio.cancella(this@AgenteActivity); aggiornaTesti() }
                    .setNegativeButton("Annulla", null).show()
            }
        })
        aggiornaTesti()
        val uriEsterno = intent.getStringExtra(EXTRA_FILE)
        if (savedInstanceState == null && uriEsterno != null) {
            val tipo = intent.getIntExtra(EXTRA_TIPO, RICHIESTA_CALENDARIO)
            window.decorView.post { importaPdf(tipo, Uri.parse(uriEsterno)) }
        }
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post { Stile.rifinisci(window.decorView) }
    }

    private fun aggiornaTesti() {
        btnFino.text = fmt.format(fino)
        btnInvDal.text = "Inizio: " + (invDal?.let { fmt.format(it) } ?: "non impostato")
        btnInvAl.text = "Fine: " + (invAl?.let { fmt.format(it) } ?: "non impostata")
        val cal = AgentiArchivio.caricaCalendari(this)
        val giornate = AgentiArchivio.caricaGiornate(this)
        val rot = AgentiArchivio.caricaRotativo(this)
        stato.text = buildString {
            append(if (cal.isEmpty()) "Calendario agenti: non caricato." else
                "Calendario agenti: ${cal.size} turni, dal ${fmt.format(cal.minOf { it.dal })} al ${fmt.format(cal.maxOf { it.al })}.")
            append("\n")
            append(if (giornate.isEmpty()) "Turni: non caricati (senza, i giorni di servizio non hanno orari)." else
                "Turni: ${giornate.size} giornate di ${giornate.map { it.turno }.distinct().size} turni.")
            append("\n")
            append(if (rot == null) "Rotativo riposi: non caricato (dopo i giorni del PDF i riposi non sono noti)." else
                "Rotativo riposi: ${rot.primo?.let { p -> rot.ultimo?.let { u -> "dal ${fmt.format(p)} al ${fmt.format(u)}" } } ?: "date non leggibili"}.")
        }
    }

    // ---------- importazione dei PDF ----------

    private fun scegliPdf(richiesta: Int) {
        if (occupato) return
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "application/pdf"
        }, richiesta)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        if (requestCode == RICHIESTA_ELENCO) {
            scriviElenco(uri); return
        }
        if (requestCode == RICHIESTA_ICS) {
            try {
                contentResolver.openOutputStream(uri)?.use { it.write(daEsportare.toByteArray()) }
                AlertDialog.Builder(this).setTitle("Calendario esportato")
                    .setMessage("Il file $nomeEsportazione è stato salvato dove hai scelto (anche su Google Drive, se l'hai selezionato). " +
                        "Aprilo da Drive o dal telefono per aggiungerlo a Google Calendar.")
                    .setPositiveButton("OK", null).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Esportazione non riuscita: ${e.message}", Toast.LENGTH_LONG).show()
            }
            return
        }
        if (requestCode != RICHIESTA_CALENDARIO && requestCode != RICHIESTA_TURNI && requestCode != RICHIESTA_ROTATIVO) return
        importaPdf(requestCode, uri)
    }

    /** Legge un PDF già scelto: [richiesta] dice se è calendario agenti, turni o rotativo. */
    private fun importaPdf(requestCode: Int, uri: Uri) {
        if (occupato) return
        occupato = true
        stato.text = "Lettura del PDF in corso…"
        Thread {
            val esito = runCatching {
                if (requestCode == RICHIESTA_ROTATIVO) {
                    val pagine = ArrayList<List<Pezzo>>()
                    PdfTesto.scorri(this, uri, { p, t -> runOnUiThread { stato.text = "Lettura pagina $p di $t…" } }) { _, pezzi -> pagine += pezzi }
                    val rot = RotativoRiposi.leggi(pagine)
                    if (rot == null) "Non ho riconosciuto un calendario rotativo in questo PDF." else {
                        AgentiArchivio.salvaRotativo(this, rot)
                        "Rotativo letto: ${rot.primo?.let { p -> rot.ultimo?.let { u -> "dal ${fmt.format(p)} al ${fmt.format(u)}" } } ?: "date non leggibili"}."
                    }
                } else if (requestCode == RICHIESTA_CALENDARIO) {
                    val pagine = ArrayList<List<Pezzo>>()
                    PdfTesto.scorri(this, uri, { p, t -> runOnUiThread { stato.text = "Lettura pagina $p di $t…" } }) { _, pezzi -> pagine += pezzi }
                    val cal = CalendarioAgenti.leggi(pagine)
                    if (cal.isEmpty()) "Non ho riconosciuto un calendario degli agenti in questo PDF." else {
                        AgentiArchivio.salvaCalendari(this, cal)
                        fuoriNorma = NormeCalendario.controllaTutti(cal, Archivio.caricaTutto(this).impostazioni.cid.ifBlank { null })
                        "Calendario letto: ${cal.size} turni, ${cal.sumOf { it.righe.size }} agenti." +
                            (if (fuoriNorma.isEmpty()) "\nStrisce lavorative: tutte nella norma." else "\nStrisce lavorative fuori norma: ${fuoriNorma.size}.")
                    }
                } else {
                    val giornate = ArrayList<GiornataDefinita>()
                    PdfTesto.scorri(this, uri, { p, t -> if (p % 5 == 0) runOnUiThread { stato.text = "Lettura pagina $p di $t…" } }) { _, pezzi ->
                        giornate += TurniPdf.leggiPagina(pezzi)
                    }
                    if (giornate.isEmpty()) "Non ho riconosciuto giornate di turno in questo PDF." else {
                        AgentiArchivio.salvaGiornate(this, giornate)
                        turniFuoriNorma = NormeTurni.controllaTutte(giornate, impiantoProprio())
                        "Turni letti: ${giornate.size} giornate di ${giornate.map { it.turno }.distinct().size} turni." +
                            (if (turniFuoriNorma.isEmpty()) "\nGiornate: tutte nella norma." else "\nGiornate da controllare: ${turniFuoriNorma.size}.")
                    }
                }
            }.getOrElse { "Errore nella lettura: ${it.message ?: it.javaClass.simpleName}" }
            runOnUiThread {
                occupato = false; aggiornaTesti(); Toast.makeText(this, esito, Toast.LENGTH_LONG).show()
                if (fuoriNorma.isNotEmpty() && !isFinishing) mostraFuoriNorma(fuoriNorma, 0)
                else if (turniFuoriNorma.isNotEmpty() && !isFinishing) mostraTurniFuoriNorma(turniFuoriNorma, 0)
                fuoriNorma = emptyList(); turniFuoriNorma = emptyList()
            }
        }.start()
    }

    // ---------- strisce lavorative fuori norma ----------

    /** Una finestra per ogni striscia fuori norma: "Passa al prossimo" o "Chiudi finestra". */
    private fun mostraFuoriNorma(l: List<StrisciaFuoriNorma>, i: Int) {
        val s = l[i]
        val mio = s.agente.cid == Archivio.caricaTutto(this).impostazioni.cid
        val b = AlertDialog.Builder(this)
            .setTitle("Fuori norma ${i + 1} di ${l.size}")
            .setMessage("${if (mio) "È la TUA riga. " else ""}${s.agente.nome} (CID ${s.agente.cid}), turno ${s.turno}, ${s.profilo}.\n\n${s.spiegazione()}")
            .setNegativeButton("Chiudi finestra", null)
        if (i + 1 < l.size) b.setPositiveButton("Passa al prossimo") { _, _ -> mostraFuoriNorma(l, i + 1) }
        else b.setPositiveButton("Fine", null)
        b.show()
    }

    private fun impiantoProprio(): String? =
        Archivio.caricaTutto(this).impostazioni.impianto.uppercase().take(2).ifBlank { null }

    /** Una finestra per ogni giornata di turno fuori norma: "Passa al prossimo" o "Chiudi finestra". */
    private fun mostraTurniFuoriNorma(l: List<GiornataFuoriNorma>, i: Int) {
        val g = l[i]
        val b = AlertDialog.Builder(this)
            .setTitle((if (g.gravita == Gravita.VIOLAZIONE) "Fuori norma " else "Da controllare ") + "${i + 1} di ${l.size}")
            .setMessage("${g.titolo}\n\n${g.spiegazione()}")
            .setNegativeButton("Chiudi finestra", null)
        if (i + 1 < l.size) b.setPositiveButton("Passa al prossimo") { _, _ -> mostraTurniFuoriNorma(l, i + 1) }
        else b.setPositiveButton("Fine", null)
        b.show()
    }

    private fun scriviElenco(uri: Uri) {
        val cal = AgentiArchivio.caricaCalendari(this)
        val giornate = AgentiArchivio.caricaGiornate(this)
        if (cal.isEmpty() && giornate.isEmpty()) { Toast.makeText(this, "Carica prima i PDF del calendario e dei turni.", Toast.LENGTH_LONG).show(); return }
        try {
            val strisce = NormeCalendario.controllaTutti(cal, Archivio.caricaTutto(this).impostazioni.cid.ifBlank { null })
            val gg = NormeTurni.controllaTutte(giornate, impiantoProprio())
            contentResolver.openOutputStream(uri)?.use { o ->
                o.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                o.write(ElencoFuoriNorma.csv(strisce, gg).toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(this, "Elenco salvato: ${gg.size} giornate e ${strisce.size} strisce. Aprilo con Excel.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Salvataggio non riuscito: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun controllaTurni() {
        val giornate = AgentiArchivio.caricaGiornate(this)
        if (giornate.isEmpty()) { Toast.makeText(this, "Carica prima il PDF dei turni del personale.", Toast.LENGTH_LONG).show(); return }
        val l = NormeTurni.controllaTutte(giornate, impiantoProprio())
        if (l.isEmpty()) Toast.makeText(this, "Tutte le giornate di turno rispettano le regole del contratto.", Toast.LENGTH_LONG).show()
        else mostraTurniFuoriNorma(l, 0)
    }

    private fun controllaNorme() {
        val cal = AgentiArchivio.caricaCalendari(this)
        if (cal.isEmpty()) { Toast.makeText(this, "Carica prima il calendario degli agenti.", Toast.LENGTH_LONG).show(); return }
        val l = NormeCalendario.controllaTutti(cal, Archivio.caricaTutto(this).impostazioni.cid.ifBlank { null })
        if (l.isEmpty()) Toast.makeText(this, "Tutte le strisce lavorative sono nella norma (al massimo ${NormeCalendario.MAX_LAVORO} giornate di fila).", Toast.LENGTH_LONG).show()
        else mostraFuoriNorma(l, 0)
    }

    // ---------- ricerca e generazione ----------

    private fun cerca(automatico: Boolean = false) {
        risultati.removeAllViews()
        val calendari = AgentiArchivio.caricaCalendari(this)
        if (calendari.isEmpty()) { risultati.addView(testo("Carica prima il calendario degli agenti.", 14f)); return }
        val mio = Archivio.caricaTutto(this).impostazioni.cid.trim()
        val trovati = if (mio.isEmpty()) emptyList()
            else CalendarioAgenti.cerca(calendari, ricerca.text.toString()).filter { it.riga.cid == mio }
        if (trovati.isEmpty()) { risultati.addView(testo("Nessun agente trovato.", 14f)); return }
        if (automatico && trovati.size == 1) { genera(trovati[0]); return }
        trovati.take(30).forEach { t ->
            risultati.addView(Button(this).apply {
                isAllCaps = false
                text = "${t.riga.nome} · ${t.riga.cid}\n${t.calendario.turno} · posizione ${t.riga.posizione}"
                setOnClickListener { genera(t) }
            })
        }
        if (trovati.size > 30) risultati.addView(testo("Altri ${trovati.size - 30} risultati: scrivi più lettere.", 12f))
        Stile.rifinisci(risultati)
    }

    private fun ferieScelte(cal: CalendarioTurnoAgenti, da: LocalDate): List<PeriodoFerie> {
        val lista = ArrayList<PeriodoFerie>()
        val sel = estivo.selectedItemPosition
        if (sel > 0) {
            // La lettera scelta vale per l'anno base (2026); negli anni successivi scorre nella sequenza.
            val base = PeriodiFerie.estivi(PeriodiFerie.ANNO_BASE).sortedBy { it.nome }[sel - 1].nome
                .substringAfter("Estivo ").trim()
            for (anno in da.year..fino.year) {
                PeriodiFerie.estivoPerAnno(base, anno)?.let {
                    if (!it.al.isBefore(da) && !it.dal.isAfter(fino)) lista += it
                }
            }
            for (stagione in (da.year - 1)..fino.year) {
                // Date invernali da FerieInvernali: senza tabella dell'anno non compare nulla.
                val lettera = FerieInvernali.letteraPerAnno(base.first(), stagione)
                FerieInvernali.invernale(lettera, stagione)?.let {
                    val p = PeriodoFerie("Invernale ${it.lettera} (${it.nome})", it.da, it.a)
                    if (!p.al.isBefore(da) && !p.dal.isAfter(fino)) lista += p
                }
            }
        } else {
            val a = invDal; val b = invAl
            if (a != null && b != null && !b.isBefore(a)) lista += PeriodoFerie("Invernale", a, b)
        }
        return lista
    }

    private fun genera(t: CalendarioAgenti.Trovato) {
        val cal = t.calendario
        val oggi = LocalDate.now()
        val da = if (oggi.isAfter(cal.dal)) oggi else cal.dal
        val giornate = AgentiArchivio.caricaGiornate(this)
        val ferie = ferieScelte(cal, da)
        val impUtente = Archivio.caricaTutto(this).impostazioni
        val inidoneo = { g: LocalDate -> impUtente.profiloIl(g) == Profilo.UFFICIO }
        val gen = CalendarioAgente.genera(cal, t.riga, giornate, da, fino, ferie, System.currentTimeMillis(),
            AgentiArchivio.caricaRotativo(this), inidoneo)
        val conInidoneita = generateSequence(da) { it.plusDays(1) }.takeWhile { !it.isAfter(fino) }.any(inidoneo)

        val messaggio = buildString {
            append("${t.riga.nome} (${t.riga.cid}) · turno ${cal.turno}\n")
            append("Dal ${fmt.format(da)} al ${fmt.format(gen.finoA)}:\n")
            append("• ${gen.servizi.size} giornate di servizio\n")
            append("• ${gen.assenze.count { it.tipo.riposo }} giorni di riposo\n")
            append("• ${gen.assenze.count { it.tipo == TipoAssenza.DISPONIBILITA }} disponibilità\n")
            if (gen.giorniFerie > 0) append("• ${gen.giorniFerie} giorni di ferie (${ferie.joinToString { it.nome }})\n")
            if (ferie.isNotEmpty() && conInidoneita)
                append("• Nei giorni da inidoneo le ferie a lettere non valgono: le ferie le metti tu.\n")
            if (ferie.isNotEmpty() && gen.giorniFerie == 0 && !conInidoneita)
                append("• Nessun giorno di ferie: nel periodo scelto non trovo un riposo.\n")
            if (gen.finoA.isBefore(fino))
                append("\n⚠ Arrivo solo fino al ${fmt.format(gen.finoA)}: " +
                    if (cal.estendibile) "il ciclo non copre oltre." else "il ciclo di questo turno non è ricostruibile, ho solo i giorni del PDF.")
            else if (gen.estesoOltreLaSettimana)
                append("\nOltre i giorni del PDF è una previsione dal ciclo del turno: se un giorno cambia, correggilo in agenda.")
            val finoTurno = CambioOrario.ultimoGiornoDelTurno(da)
            if (gen.finoA.isAfter(finoTurno))
                append("\n⚠ Il turno attuale finisce il ${fmt.format(finoTurno)} (cambio orario): dopo quella data " +
                    "le giornate sono solo una previsione e cambieranno con il nuovo turno.")
            if (gen.senzaDettaglio.isNotEmpty())
                append("\n\n⚠ Senza orari (carica il PDF dei turni): ${gen.senzaDettaglio.take(8).joinToString()}" +
                    if (gen.senzaDettaglio.size > 8) "…" else "")
        }
        AlertDialog.Builder(this).setTitle("Calendario generato").setMessage(messaggio)
            .setPositiveButton("Inserisci in agenda") { _, _ -> inserisci(gen, cal, t.riga) }
            .setNeutralButton("Esporta .ics") { _, _ ->
                daEsportare = CalendarioIcs.genera(Dati(gen.servizi, gen.assenze))
                nomeEsportazione = "calendario-${t.riga.cid}.ics"
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE); type = "text/calendar"
                    putExtra(Intent.EXTRA_TITLE, nomeEsportazione)
                }, RICHIESTA_ICS)
            }
            .setNegativeButton("Annulla", null).show()
    }

    private fun inserisci(gen: CalendarioGenerato, cal: CalendarioTurnoAgenti, riga: RigaAgente) {
        val d = Archivio.caricaTutto(this)
        Archivio.copiaDiSicurezza(this)
        var imp = d.impostazioni
        if (imp.profilo == null)
            imp = imp.copy(profilo = if (cal.profilo.equals("Condotta", true)) Profilo.MACCHINISTA else Profilo.CAPOTRENO)
        // Se si è cercato per CID e non ce n'è uno salvato, lo ricordo come il CID dell'utente.
        if (imp.cid.isBlank() && ricerca.text.toString().trim() == riga.cid) imp = imp.copy(cid = riga.cid)
        val oggi = LocalDate.now()
        val da = if (oggi.isAfter(cal.dal)) oggi else cal.dal
        val nuovo = Rigenera.calendario(d, gen.servizi, gen.assenze, da).copy(impostazioni = imp)
        Statistiche.registra(this, "funzione", "Calendario agente inserito")
        Archivio.salvaTutto(this, nuovo)
        val idS = gen.servizi.map { it.id }.toSet()
        val idA = gen.assenze.map { it.id }.toSet()
        val nS = nuovo.servizi.count { it.id in idS }
        val nA = nuovo.assenze.count { it.id in idA }
        Toast.makeText(this, "Calendario inserito: $nS servizi, $nA giorni. I tuoi inserimenti a mano restano.", Toast.LENGTH_LONG).show()
        AlertDialog.Builder(this).setTitle("Calendario inserito")
            .setMessage("Vuoi anche scriverlo nel calendario del telefono (Google Calendar)?")
            .setPositiveButton("Sì, sincronizza") { _, _ ->
                startActivity(Intent(this, CalendarioTelefonoActivity::class.java)); finish()
            }
            .setNegativeButton("No, grazie") { _, _ -> finish() }
            .setCancelable(false).show()
    }

    // ---------- riposi dell'anno ----------

    private fun sceltaAnnoRiposi() {
        val anni = listOf(LocalDate.now().year, LocalDate.now().year + 1)
        AlertDialog.Builder(this).setTitle("Riposi: quale anno?")
            .setItems(anni.map { it.toString() }.toTypedArray()) { _, i -> sceltaModoRiposi(anni[i]) }
            .setNegativeButton("Annulla", null).show()
    }

    private fun sceltaModoRiposi(anno: Int) {
        AlertDialog.Builder(this).setTitle("Come trovo i tuoi riposi?")
            .setItems(arrayOf("Scelgo la sequenza (A–G)", "Da un giorno di lavoro che conosco")) { _, i ->
                if (i == 0) sceltaSequenza(anno) else sceltaGiornoNoto(anno)
            }
            .setNegativeButton("Annulla", null).show()
    }

    private fun sceltaSequenza(anno: Int) {
        val sequenze = "ABCDEFG".toList()
        AlertDialog.Builder(this).setTitle("La tua sequenza di riposo")
            .setItems(sequenze.map { "Sequenza $it" }.toTypedArray()) { _, i -> anteprimaRiposi(sequenze[i], anno) }
            .setNegativeButton("Annulla", null).show()
    }

    private fun sceltaGiornoNoto(anno: Int) {
        val oggi = LocalDate.now()
        val finestra = DatePickerDialog(this, { _, y, m, g -> numeroGiornata(LocalDate.of(y, m + 1, g), anno) },
            oggi.year, oggi.monthValue - 1, oggi.dayOfMonth)
        finestra.setMessage("Scegli un giorno di lavoro (no riposo, no intervallo).")
        finestra.show()
    }

    private fun numeroGiornata(giorno: LocalDate, anno: Int) {
        val campo = EditText(this).apply {
            hint = "Es. 1"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        AlertDialog.Builder(this).setTitle("Numero di giornata del ${fmt.format(giorno)}")
            .setMessage("Il numero previsto dal tuo turno, non quello cambiato dalla distribuzione.")
            .setView(campo)
            .setPositiveButton("Avanti") { _, _ ->
                val s = campo.text.toString().toIntOrNull()?.let { Rigenera.sequenzaDa(giorno, it) }
                if (s == null) Toast.makeText(this, "Numero di giornata non valido.", Toast.LENGTH_LONG).show()
                else anteprimaRiposi(s, anno)
            }
            .setNegativeButton("Annulla", null).show()
    }

    private fun anteprimaRiposi(sequenza: Char, anno: Int) {
        Statistiche.registra(this, "funzione", "Genera riposi dell'anno")
        val riposi = Rigenera.riposiAnno(sequenza, anno)
        val testoAnteprima = buildString {
            append("${riposi.size} riposi. Controlla prima di salvare.\n")
            append("Prima di oggi riempio solo i giorni vuoti.\n")
            if (LocalDate.of(anno, 12, 31).isAfter(CalendarioRiposi.ultimoVerificato))
                append("⚠ Dopo il ${fmt.format(CalendarioRiposi.ultimoVerificato)} il calendario non è verificato.\n")
            riposi.groupBy { it.first.monthValue }.forEach { (mese, l) ->
                val nome = java.time.Month.of(mese)
                    .getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, java.util.Locale.ITALY)
                append("\n${nome.uppercase()}\n")
                append(l.joinToString(" · ") {
                    "${it.first.dayOfMonth} " + if (it.second == TipoAssenza.RIPOSO) "RIP" else "GRS"
                })
                append("\n")
            }
        }
        AlertDialog.Builder(this).setTitle("Sequenza $sequenza · $anno").setMessage(testoAnteprima)
            .setPositiveButton("Salva in agenda") { _, _ ->
                Archivio.copiaDiSicurezza(this)
                Archivio.salvaTutto(this, Rigenera.riposi(Archivio.caricaTutto(this), sequenza, anno,
                    LocalDate.now(), System.currentTimeMillis()))
                Toast.makeText(this, "Riposi salvati in agenda.", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Annulla", null).show()
    }

    // ---------- piccoli aiuti ----------

    private fun testo(t: String, size: Float) = TextView(this).apply {
        text = t; textSize = size; setTextColor(Stile.testo); setPadding(0, dp(6), 0, dp(2))
    }

    private fun titolo(t: String) = TextView(this).apply {
        text = "▶ $t"; textSize = 17f; setTypeface(typeface, Typeface.BOLD); setTextColor(Stile.testo)
        setPadding(0, dp(20), 0, dp(4))
    }

    private fun etichetta(t: String) = TextView(this).apply {
        text = t; textSize = 15f; setTextColor(Stile.testo); setPadding(0, dp(12), 0, 0)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        const val RICHIESTA_CALENDARIO = 41
        const val RICHIESTA_TURNI = 42
        private const val RICHIESTA_ICS = 43
        const val RICHIESTA_ROTATIVO = 44
        private const val RICHIESTA_ELENCO = 45
        const val EXTRA_FILE = "file_pdf"
        const val EXTRA_TIPO = "tipo_pdf"
    }
}
