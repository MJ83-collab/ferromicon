package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Impostazioni personali: anzianità, livello, ferie e promemoria. */
class ImpostazioniActivity : Activity() {

    private val opzioniPromemoria = listOf(0, 30, 60, 90, 120, 180)
    private val fmt = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN)
    private var assunzione: LocalDate? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Impostazioni"
        val imp = Archivio.caricaTutto(this).impostazioni
        assunzione = imp.dataAssunzione

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        val profiloScelto = Spinner(this).apply {
            adapter = ArrayAdapter(this@ImpostazioniActivity,
                android.R.layout.simple_spinner_dropdown_item, Profilo.values().map { it.etichetta })
            setSelection(imp.profiloAttivo.ordinal)
        }
        val nomeCampo = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            hint = "Nome e cognome"; setText(imp.nome)
        }
        val impiantoScelto = Spinner(this).apply {
            adapter = ArrayAdapter(this@ImpostazioniActivity,
                android.R.layout.simple_spinner_dropdown_item, listOf("Non impostato") + Impianti.tutti)
            setSelection(Impianti.tutti.indexOf(imp.impianto).let { if (it < 0) 0 else it + 1 })
        }
        col.addView(etichetta("Il mio nome"))
        col.addView(nota("Dà il nome al tuo profilo: compare nell'agenda e nei calendari che esporti."))
        col.addView(nomeCampo)
        col.addView(etichetta("Impianto di appartenenza")); col.addView(impiantoScelto)
        if (imp.cid.isNotBlank()) {
            col.addView(nota("CID ${imp.cid}" + if (imp.impianto.isNotBlank()) " · ${imp.impianto}" else ""))
            col.addView(Button(this).apply {
                text = "Controlla CID e impianto"
                setOnClickListener {
                    AlertDialog.Builder(this@ImpostazioniActivity)
                        .setTitle("CID e impianto sono giusti?")
                        .setMessage("CID ${imp.cid}" + if (imp.impianto.isNotBlank()) "\nImpianto attuale: ${imp.impianto}" else "")
                        .setPositiveButton("Sì, è giusto", null)
                        .setNegativeButton("Modifica impianto") { _, _ -> impiantoScelto.performClick() }
                        .show()
                }
            })
        }
        col.addView(android.widget.Button(this).apply {
            text = "Informazioni e responsabilità"
            setOnClickListener {
                startActivity(Intent(this@ImpostazioniActivity, BenvenutoActivity::class.java)
                    .putExtra(BenvenutoActivity.EXTRA_INFO, true))
            }
        })
        col.addView(android.widget.Button(this).apply {
            text = "Condividi Ferromicon"
            setOnClickListener {
                val (nome, codice) = Aggiornamenti.versioneAttuale(this@ImpostazioniActivity)
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "Ferromicon, versione $nome (build $codice)\n" +
                        "Scarica l'app: https://github.com/${Aggiornamenti.REPO}/releases/latest")
                }, "Condividi Ferromicon"))
            }
        })
        ImpostazioniExtra.aggiungi(this, col)
        col.addView(etichetta("Il mio profilo"))
        col.addView(nota("Macchinista o capo treno: decide limiti di prestazione, condotta o scorta e indennità."))
        col.addView(profiloScelto)

        // Idoneità: ogni cambio vale da una data; i giorni prima restano con il profilo di prima.
        val cambi = imp.cambiProfilo.toMutableList()
        col.addView(etichetta("Idoneità"))
        col.addView(nota("Inidoneo temporaneo: resti capotreno (livello e paga fissa) ma lavori in ufficio, orario 08:15-16:21, " +
            "senza le voci dei turni (scorta, notturno, domenicale...). Inidoneo definitivo: passi a ufficio/staff, " +
            "resti B1 ma senza indennità da capotreno o macchinista. Di nuovo idoneo: torni ai turni h24. " +
            "I mesi passati restano come erano. Da inidoneo le ferie a lettere non valgono. " +
            "L'infortunio si segna con il bottone qui sotto (va in agenda). Poi tocca Salva."))
        val storico = TextView(this).apply { textSize = 14f }
        fun aggiornaStorico() {
            val oggi = imp.copy(cambiProfilo = cambi.sortedBy { it.dal }).profiloIl(LocalDate.now(),
                Profilo.values()[profiloScelto.selectedItemPosition])
            storico.text = (if (cambi.isEmpty()) "Nessun cambio di idoneità." else cambi.sortedBy { it.dal }
                .joinToString("\n") { "• dal ${fmt.format(it.dal)}: ${it.statoEffettivo.etichetta}" }) +
                "\nOggi: ${oggi.etichetta}"
        }
        fun aggiungiCambio(motivo: String, profilo: Profilo, stato: StatoIdoneita) {
            val b = LocalDate.now()
            DatePickerDialog(this, { _, y, m, g ->
                val dal = LocalDate.of(y, m + 1, g)
                cambi.removeAll { it.dal == dal }
                cambi += CambioProfilo(dal, profilo, motivo, stato)
                aggiornaStorico()
            }, b.year, b.monthValue - 1, b.dayOfMonth).apply { setTitle("$motivo: da quale data?") }.show()
        }
        aggiornaStorico()
        col.addView(storico)
        // Proposta dai cedolini: non si salva da sola, l'utente sceglie lo stato e conferma.
        (SuggerimentoIdoneita.daCedolini(Archivio.caricaTutto(this).cedolini, cambi)
            ?: SuggerimentoIdoneita.daDiari(DiarioArchivio.elenco(this).map { it }, cambi))?.let { p ->
            col.addView(nota(if (p.fonte == "diario")
                "Dal diario di bordo risulta un mese quasi senza servizi in treno da ${fmt.format(p.dal)}. Se è una data di cambio di idoneità, scegli lo stato:"
                else "Dai cedolini risulta un calo della paga ordinaria del ${p.calo}% da ${fmt.format(p.dal)} " +
                "(da ${String.format(java.util.Locale.ITALIAN, "%,.0f", p.mediaPrima)} € a ${String.format(java.util.Locale.ITALIAN, "%,.0f", p.pagaDopo)} €). " +
                "Se è una data di cambio di idoneità, scegli lo stato:"))
            col.addView(Button(this).apply {
                text = "Registra da ${fmt.format(p.dal)}…"
                setOnClickListener {
                    val stati = listOf("Inidoneo temporaneo" to (Profilo.UFFICIO to StatoIdoneita.INIDONEO_TEMPORANEO),
                        "Inidoneo definitivo" to (Profilo.UFFICIO to StatoIdoneita.INIDONEO_DEFINITIVO),
                        "Non è un cambio" to null)
                    android.app.AlertDialog.Builder(this@ImpostazioniActivity).setTitle("Cambio dal ${fmt.format(p.dal)}")
                        .setItems(stati.map { it.first }.toTypedArray()) { _, i ->
                            stati[i].second?.let { (prof, st) ->
                                cambi.removeAll { it.dal == p.dal }
                                cambi += CambioProfilo(p.dal, prof, stati[i].first, st)
                                aggiornaStorico()
                            }
                        }.show()
                }
            })
        }
        col.addView(Button(this).apply {
            text = "Inidoneo temporaneo dal…"
            setOnClickListener { aggiungiCambio("Inidoneo temporaneo", Profilo.UFFICIO, StatoIdoneita.INIDONEO_TEMPORANEO) }
        })
        col.addView(Button(this).apply {
            text = "Di nuovo idoneo dal…"
            setOnClickListener {
                val scelte = arrayOf(Profilo.CAPOTRENO, Profilo.MACCHINISTA)
                AlertDialog.Builder(this@ImpostazioniActivity).setTitle("Torni come…")
                    .setItems(scelte.map { it.etichetta }.toTypedArray()) { _, i -> aggiungiCambio("Di nuovo idoneo", scelte[i], StatoIdoneita.IDONEO) }
                    .setNegativeButton("Annulla", null).show()
            }
        })
        col.addView(Button(this).apply {
            text = "Inidoneo definitivo dal…"
            setOnClickListener { aggiungiCambio("Inidoneo definitivo", Profilo.UFFICIO, StatoIdoneita.INIDONEO_DEFINITIVO) }
        })
        col.addView(Button(this).apply {
            text = "Togli l'ultimo cambio"
            setOnClickListener { cambi.maxByOrNull { it.dal }?.let { cambi.remove(it) }; aggiornaStorico() }
        })
        col.addView(Button(this).apply {
            text = "Infortunio in agenda: dal… al…"
            setOnClickListener {
                val b = LocalDate.now()
                DatePickerDialog(this@ImpostazioniActivity, { _, y, m, g ->
                    val da = LocalDate.of(y, m + 1, g)
                    DatePickerDialog(this@ImpostazioniActivity, { _, y2, m2, g2 ->
                        val a = LocalDate.of(y2, m2 + 1, g2)
                        if (a.isBefore(da)) Toast.makeText(this@ImpostazioniActivity, "La fine è prima dell'inizio.", Toast.LENGTH_LONG).show()
                        else {
                            Archivio.inserisciAssenze(this@ImpostazioniActivity, da, a, TipoAssenza.INFORTUNIO, "infortunio")
                            Toast.makeText(this@ImpostazioniActivity, "Infortunio segnato dal ${fmt.format(da)} al ${fmt.format(a)}.", Toast.LENGTH_LONG).show()
                        }
                    }, da.year, da.monthValue - 1, da.dayOfMonth).apply { setTitle("Infortunio: ultimo giorno") }.show()
                }, b.year, b.monthValue - 1, b.dayOfMonth).apply { setTitle("Infortunio: primo giorno") }.show()
            }
        })
        col.addView(etichetta("Prossima visita al sanitario"))
        col.addView(nota("Un avviso una settimana prima e uno il giorno prima, alle 9. Poi tocca Salva."))
        var visita: LocalDate? = imp.prossimaVisita
        val btnVisita = Button(this)
        fun aggiornaVisita() {
            btnVisita.text = visita?.let { "${fmt.format(it)} (tocca per cambiare)" } ?: "Nessuna visita (tocca per impostare)"
        }
        aggiornaVisita()
        btnVisita.setOnClickListener {
            val b = visita ?: LocalDate.now()
            DatePickerDialog(this, { _, y, m, g -> visita = LocalDate.of(y, m + 1, g); aggiornaVisita() },
                b.year, b.monthValue - 1, b.dayOfMonth).show()
        }
        col.addView(btnVisita)
        col.addView(Button(this).apply {
            text = "Togli la visita"
            setOnClickListener { visita = null; aggiornaVisita() }
        })

        col.addView(etichetta("Figura professionale (per il salario professionale)"))
        col.addView(nota("Automatica: dipende dal profilo. Scegli la figura solo se la conosci dal cedolino o dall'ufficio del personale."))
        val figuraScelta = Spinner(this).apply {
            adapter = ArrayAdapter(this@ImpostazioniActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("Automatica (dal profilo)") + FigureProfessionali.tutte.map { it.etichetta })
            setSelection(FigureProfessionali.tutte.indexOfFirst { it.nome == imp.figuraProfessionale } + 1)
        }
        col.addView(figuraScelta)

        col.addView(etichetta("Assegnazione temporanea (es. idoneità temporanea)"))
        col.addView(nota("Se sei assegnato in via provvisoria a un'altra mansione, indicalo qui: l'app lo ricorda."))
        var assegnazioneDal: LocalDate? = imp.assegnazioneTemporaneaDal
        val btnAssegnazione = Button(this)
        fun aggiornaAssegnazione() {
            btnAssegnazione.text = assegnazioneDal?.let { "Dal ${fmt.format(it)} (tocca per cambiare)" }
                ?: "Nessuna assegnazione temporanea (tocca per impostare)"
        }
        aggiornaAssegnazione()
        btnAssegnazione.setOnClickListener {
            val b = assegnazioneDal ?: LocalDate.now()
            DatePickerDialog(this, { _, y, m, g -> assegnazioneDal = LocalDate.of(y, m + 1, g); aggiornaAssegnazione() },
                b.year, b.monthValue - 1, b.dayOfMonth).show()
        }
        col.addView(btnAssegnazione)
        val notaAssegnazione = EditText(this).apply {
            hint = "Nota (es. ufficio, ruolo provvisorio)"; setText(imp.assegnazioneTemporaneaNota)
        }
        col.addView(notaAssegnazione)
        col.addView(Button(this).apply {
            text = "Annulla assegnazione temporanea"
            setOnClickListener { assegnazioneDal = null; notaAssegnazione.setText(""); aggiornaAssegnazione() }
        })
        val cidCampo = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER; hint = "Es. 1234567"; setText(imp.cid)
            isEnabled = Statistiche.cidBloccato(this@ImpostazioniActivity) == null
        }
        col.addView(etichetta("Il mio CID"))
        col.addView(nota("La tua matricola: serve a trovare il tuo calendario nei PDF dell'impianto." +
            if (Statistiche.cidBloccato(this) != null) " Bloccato: si cambia solo reinstallando l'app." else ""))
        col.addView(cidCampo)

        fun campoTesto(valore: String, suggerimento: String) = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            hint = suggerimento; setText(valore)
        }
        val aziendaCampo = campoTesto(imp.nomeAzienda, "Nome della tua azienda")
        col.addView(etichetta("La mia azienda"))
        col.addView(nota("Il nome che l'app mostra al posto di AZIENDA. L'app non è collegata a nessuna azienda."))
        col.addView(aziendaCampo)
        val portaleCampo = campoTesto(imp.portaleCedolini, "https://… (portale dei cedolini)")
        col.addView(etichetta("Indirizzo del portale cedolini"))
        col.addView(nota("Lo scrivi tu: l'app lo apre per scaricare cedolini e CU. Resti tu a fare l'accesso."))
        col.addView(portaleCampo)
        val dominioCampo = campoTesto(imp.dominioMail, "esempio.it")
        col.addView(etichetta("Dominio della mail di accesso"))
        col.addView(nota("Serve solo se attivi l'accesso automatico qui sotto (facoltativo, spento di default). Password e Authenticator restano a te."))
        col.addView(dominioCampo)
        var accessoAuto = imp.accessoAutomatico
        val accessoCheck = CheckBox(this).apply {
            text = "Accesso automatico al portale (facoltativo)"
            isChecked = accessoAuto
            setOnCheckedChangeListener { box, acceso ->
                if (acceso && !accessoAuto) {
                    box.isChecked = false // si accende solo dopo il consenso
                    AlertDialog.Builder(this@ImpostazioniActivity)
                        .setTitle("Prima di attivare")
                        .setMessage("L'app scriverà da sola matricola e dominio nella pagina di accesso e premerà Avanti; dopo l'accesso sceglierà Cedolino o CU.\n\n" +
                            "Password e codice di Authenticator li inserisci sempre tu: l'app non li vede e non li salva.\n\n" +
                            "Alcuni portali aziendali possono vietare strumenti automatici. Controlla le regole della tua azienda: la responsabilità dell'uso è tua. " +
                            "Se hai dubbi, lascia spento e fai l'accesso a mano.")
                        .setPositiveButton("Ho capito, attiva") { _, _ -> accessoAuto = true; box.isChecked = true }
                        .setNegativeButton("Lascia spento", null)
                        .show()
                } else accessoAuto = acceso
            }
        }
        col.addView(accessoCheck)
        val ufficioCheck = CheckBox(this).apply {
            text = "Riepilogo: non contare le ore d'ufficio previste nei giorni senza timbratura"
            isChecked = imp.escludiUfficioSenzaTimbratura
        }
        col.addView(ufficioCheck)
        col.addView(nota("Vale per i giorni in ufficio: se è spento, le ore previste dall'agenda o dal ciclo contano anche senza timbratura. Scegli tu."))
        val treniCampo = campoTesto(imp.paginaTreni, "https://… (treni in tempo reale)")
        col.addView(etichetta("Pagina dei treni in tempo reale"))
        col.addView(treniCampo)
        val welfareCampo = campoTesto(imp.sitoWelfare, "https://… (sito del welfare)")
        col.addView(etichetta("Sito del welfare"))
        col.addView(nota("Facoltativo: i tre indirizzi del welfare li scrivi tu. L'app li apre soltanto."))
        col.addView(welfareCampo)
        val circolariCampo = campoTesto(imp.paginaCircolari, "https://… (pagina delle circolari)")
        col.addView(circolariCampo)
        val richiesteCampo = campoTesto(imp.portaleRichieste, "https://… (portale delle richieste)")
        col.addView(richiesteCampo)
        col.addView(etichetta("Bussola welfare: nomi e dati scritti da te"))
        col.addView(nota("Facoltativi. Scrivi prima il sito del welfare: se lasci vuoto il nome dell'ente, l'app lo ricava dal sito. La guida usa quello che scrivi qui; i dati vanno presi dalle fonti ufficiali e controllati da te."))
        val enteCampo = campoTesto(imp.nomeEnteWelfare, "Nome dell'ente welfare (es. quello del tuo sito)")
        col.addView(enteCampo)
        val nomePortaleCampo = campoTesto(imp.nomePortaleRichieste, "Nome del portale delle richieste")
        col.addView(nomePortaleCampo)
        val nomeCraCampo = campoTesto(imp.nomeCra, "Nome del circolo o CRA")
        col.addView(nomeCraCampo)
        val emailCraCampo = campoTesto(imp.emailCra, "Email del circolo o CRA")
        col.addView(emailCraCampo)
        val codiceCampo = campoTesto(imp.codiceSconto, "Codice sconto (se ne hai uno)")
        col.addView(codiceCampo)

        val btnAssunzione = Button(this)
        fun aggiornaAssunzione() {
            btnAssunzione.text = assunzione?.let { fmt.format(it) } ?: "Non impostata"
        }
        btnAssunzione.setOnClickListener {
            val d = assunzione ?: LocalDate.now().minusYears(5)
            DatePickerDialog(this, { _, y, m, g ->
                assunzione = LocalDate.of(y, m + 1, g); aggiornaAssunzione()
            }, d.year, d.monthValue - 1, d.dayOfMonth).show()
        }
        aggiornaAssunzione()
        col.addView(etichetta("Data di assunzione"))
        col.addView(nota("Serve per ferie (oltre 8 anni: 25 giorni) e scatti di anzianità."))
        col.addView(btnAssunzione)

        val livello = Spinner(this).apply {
            adapter = ArrayAdapter(this@ImpostazioniActivity,
                android.R.layout.simple_spinner_dropdown_item, listOf("Non impostato") + Livello.values().map { it.name })
            setSelection((imp.livello?.ordinal ?: -1) + 1)
        }
        col.addView(etichetta("Livello / posizione retributiva"))
        col.addView(nota("Lo trovi in busta paga. Serve solo per stimare l'indennità festiva."))
        col.addView(livello)

        val adPersonam = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(if (imp.adPersonam == 0.0) "" else imp.adPersonam.toString())
            hint = "0"
        }
        col.addView(etichetta("Assegno ad personam mensile (€)")); col.addView(adPersonam)

        val seiGiorni = CheckBox(this).apply {
            text = "Orario settimanale su 6 giorni (ferie 24/29 invece di 20/25)"
            isChecked = imp.orarioSuSeiGiorni
        }
        col.addView(seiGiorni)

        val ferieResidue = numero(imp.ferieResidueAnnoPrecedente)
        col.addView(etichetta("Ferie residue dell'anno precedente"))
        col.addView(nota("Vanno godute entro il 30 settembre (CCNL art. 30.4)."))
        col.addView(ferieResidue)

        val permessi = numero(imp.permessiAggiuntivi)
        col.addView(etichetta("Permessi retribuiti aggiuntivi nell'anno"))
        col.addView(nota("Da 1 a 3 per il personale ex FS (AZIENDA art. 20). Lascia 0 se non ne hai."))
        col.addView(permessi)

        val accPartenza = numero(imp.accessorioPartenzaMinuti)
        col.addView(etichetta("Tempi accessori in partenza (minuti)"))
        col.addView(nota("Per macchinista e capotreno, nell'agenda. Materiale ordinario: 20. Valore fisso, modificabile."))
        col.addView(accPartenza)

        val accArrivo = numero(imp.accessorioArrivoMinuti)
        col.addView(etichetta("Tempi accessori in arrivo (minuti)"))
        col.addView(nota("Materiale ordinario: 10. Valore fisso, modificabile. Lascia 0 per non calcolarli."))
        col.addView(accArrivo)

        val parentali = numero(imp.parentaliSpettanti)
        col.addView(etichetta("Giorni parentali spettanti nell'anno"))
        col.addView(nota("Il riepilogo mostra quanti ne hai presi e quanti ne restano. Lascia 0 se non lo sai."))
        col.addView(parentali)

        val permessiSpettantiCampo = numero(imp.permessiSpettanti)
        col.addView(etichetta("Giorni di permesso (ex festività e altri) spettanti nell'anno"))
        col.addView(nota("La home e il widget mostrano quanti ne hai presi e quanti restano. Lascia 0 se non lo sai."))
        col.addView(permessiSpettantiCampo)

        val promemoria = Spinner(this).apply {
            adapter = ArrayAdapter(this@ImpostazioniActivity, android.R.layout.simple_spinner_dropdown_item,
                opzioniPromemoria.map { if (it == 0) "Disattivato" else "$it minuti prima" })
            setSelection(opzioniPromemoria.indexOf(imp.promemoriaMinuti).coerceAtLeast(0))
        }
        col.addView(etichetta("Promemoria prima del servizio")); col.addView(promemoria)

        if (Statistiche.disponibile) {
            col.addView(etichetta("Statistiche (versione beta)"))
            col.addView(nota("Invii attivi: CID cifrato e dati di utilizzo, mai i tuoi dati. Se ritiri il consenso, " +
                "questa versione dell'app non si potrà più usare: prima fai un backup."))
            col.addView(Button(this).apply {
                text = "Ritira il consenso"
                setOnClickListener {
                    AlertDialog.Builder(this@ImpostazioniActivity).setTitle("Ritirare il consenso?")
                        .setMessage("L'app si chiude e non potrai usarla finché non accetti di nuovo. Hai fatto un backup?")
                        .setPositiveButton("Ritira") { _, _ ->
                            Statistiche.impostaConsenso(this@ImpostazioniActivity, false); finishAffinity()
                        }
                        .setNegativeButton("Annulla", null).show()
                }
            })
        }

        val avvisoRecupero = CheckBox(this).apply {
            text = "Avviso per il recupero festività"
            isChecked = imp.avvisoRecuperoAttivo
        }
        val giorniRecupero = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(imp.giorniAvvisoRecupero.toString())
            hint = "7"
        }
        col.addView(etichetta("Recupero festività"))
        col.addView(nota("Ti avvisa ogni mattina alle 9 quando la scadenza più vicina è entro il numero di giorni indicato."))
        col.addView(avvisoRecupero)
        col.addView(TextView(this).apply { text = "Giorni prima della scadenza (1–30)"; textSize = 12f })
        col.addView(giorniRecupero)

        col.addView(etichetta("Copia di sicurezza"))
        col.addView(nota("Alla prima apertura di una nuova versione salva i dati in questa cartella. " +
            "Dopo una reinstallazione propone il ripristino dalla copia."))
        col.addView(Button(this).apply {
            text = if (CopiaSicurezza.cartella(this@ImpostazioniActivity) == null) "Scegli cartella" else "Cambia cartella"
            setOnClickListener { CopiaSicurezza.scegliCartella(this@ImpostazioniActivity) }
        })

        // Aspetto: chiaro, scuro o come il telefono (la scelta manuale richiede Android 12 o successivo)
        col.addView(etichetta("Aspetto"))
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val modi = getSystemService(android.app.UiModeManager::class.java)
            val memoria = getSharedPreferences("aspetto", MODE_PRIVATE)
            val valori = listOf(
                android.app.UiModeManager.MODE_NIGHT_AUTO to "Come il telefono",
                android.app.UiModeManager.MODE_NIGHT_NO to "Chiaro",
                android.app.UiModeManager.MODE_NIGHT_YES to "Scuro"
            )
            col.addView(Spinner(this).apply {
                adapter = ArrayAdapter(this@ImpostazioniActivity, android.R.layout.simple_spinner_dropdown_item,
                    valori.map { it.second })
                setSelection(valori.indexOfFirst { it.first == memoria.getInt("modo", android.app.UiModeManager.MODE_NIGHT_AUTO) }.coerceAtLeast(0))
                onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(p: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                        if (valori[pos].first != memoria.getInt("modo", android.app.UiModeManager.MODE_NIGHT_AUTO)) {
                            memoria.edit().putInt("modo", valori[pos].first).apply()
                            modi.setApplicationNightMode(valori[pos].first)
                        }
                    }
                    override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
                }
            })
        } else {
            col.addView(nota("L'app segue il tema chiaro o scuro del telefono."))
        }

        val profiloOrario = Spinner(this).apply {
            adapter = ArrayAdapter(this@ImpostazioniActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Contratto AZIENDA (limiti standard)", "Personalizzato"))
            setSelection(if (imp.limitiOrario == null) 0 else 1)
        }
        val diurno = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "Ore massime di giorno (es. 8,5)"
            setText(minutiAOre(imp.limitiOrario?.diurnoMinuti ?: 510))
        }
        val notturno = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "Ore massime di notte (es. 7)"
            setText(minutiAOre(imp.limitiOrario?.notturnoMinuti ?: 420))
        }
        col.addView(etichetta("Profilo orario"))
        col.addView(nota("Il contratto AZIENDA prevede 8 h 30' (macchina) o 10 h (bordo) di giorno, 7 h o 8 h di notte. " +
            "Con il profilo personalizzato i controlli di durata usano i tuoi limiti, uguali per tutti i servizi."))
        col.addView(profiloOrario); col.addView(diurno); col.addView(notturno)

        val reddito = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "Reddito imponibile annuo (es. 32000)"
            if (imp.redditoAnnuo > 0) setText(imp.redditoAnnuo.toString().removeSuffix(".0"))
        }
        val inpsPct = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "INPS a carico del lavoratore, % (es. 9,19)"
            setText(imp.inpsPct.toString().replace('.', ','))
        }
        val comunale = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "Addizionale comunale, % (es. 0,8)"
            setText(imp.addComunalePct.toString().replace('.', ','))
        }
        col.addView(etichetta("Stima del netto"))
        col.addView(nota("Serve a calcolare quanto resta in tasca di straordinario e competenze variabili. " +
            "Il reddito imponibile lo trovi nel CU o nel cedolino di dicembre; le percentuali nel cedolino."))
        col.addView(reddito); col.addView(inpsPct); col.addView(comunale)

        col.addView(Button(this).apply {
            text = "Salva"
            setOnClickListener {
                Archivio.salvaImpostazioni(this@ImpostazioniActivity, imp.copy(
                    profilo = Profilo.values()[profiloScelto.selectedItemPosition],
                    figuraProfessionale = figuraScelta.selectedItemPosition.let { if (it == 0) "" else FigureProfessionali.tutte[it - 1].nome },
                    assegnazioneTemporaneaDal = assegnazioneDal,
                    assegnazioneTemporaneaNota = notaAssegnazione.text.toString().trim(),
                    cambiProfilo = cambi.sortedBy { it.dal },
                    prossimaVisita = visita,
                    impianto = if (impiantoScelto.selectedItemPosition == 0) "" else Impianti.tutti[impiantoScelto.selectedItemPosition - 1],
                    cid = cidCampo.text.toString().trim(),
                    nomeAzienda = aziendaCampo.text.toString().trim().ifBlank { "AZIENDA" },
                    portaleCedolini = portaleCampo.text.toString().trim(),
                    dominioMail = dominioCampo.text.toString().trim().removePrefix("@"),
                    accessoAutomatico = accessoAuto,
                    paginaTreni = treniCampo.text.toString().trim(),
                    sitoWelfare = welfareCampo.text.toString().trim(),
                    paginaCircolari = circolariCampo.text.toString().trim(),
                    portaleRichieste = richiesteCampo.text.toString().trim(),
                    escludiUfficioSenzaTimbratura = ufficioCheck.isChecked,
                    nomeEnteWelfare = enteCampo.text.toString().trim(),
                    nomePortaleRichieste = nomePortaleCampo.text.toString().trim(),
                    nomeCra = nomeCraCampo.text.toString().trim(),
                    emailCra = emailCraCampo.text.toString().trim(),
                    codiceSconto = codiceCampo.text.toString().trim(),
                    nome = nomeCampo.text.toString().trim(),
                    dataAssunzione = assunzione,
                    livello = livello.selectedItemPosition.let { if (it == 0) null else Livello.values()[it - 1] },
                    adPersonam = adPersonam.text.toString().replace(',', '.').toDoubleOrNull() ?: 0.0,
                    orarioSuSeiGiorni = seiGiorni.isChecked,
                    ferieResidueAnnoPrecedente = ferieResidue.text.toString().toIntOrNull() ?: 0,
                    permessiAggiuntivi = permessi.text.toString().toIntOrNull() ?: 0,
                    accessorioPartenzaMinuti = accPartenza.text.toString().toIntOrNull() ?: 0,
                    accessorioArrivoMinuti = accArrivo.text.toString().toIntOrNull() ?: 0,
                    parentaliSpettanti = parentali.text.toString().toIntOrNull() ?: 0,
                    permessiSpettanti = permessiSpettantiCampo.text.toString().toIntOrNull() ?: 0,
                    promemoriaMinuti = opzioniPromemoria[promemoria.selectedItemPosition],
                    avvisoRecuperoAttivo = avvisoRecupero.isChecked,
                    giorniAvvisoRecupero = giorniRecupero.text.toString().toIntOrNull()?.coerceIn(1, 30) ?: 7,
                    redditoAnnuo = reddito.text.toString().replace(',', '.').toDoubleOrNull() ?: 0.0,
                    inpsPct = inpsPct.text.toString().replace(',', '.').toDoubleOrNull() ?: 9.19,
                    addComunalePct = comunale.text.toString().replace(',', '.').toDoubleOrNull() ?: 0.8,
                    limitiOrario = if (profiloOrario.selectedItemPosition == 0) null else LimitiOrario(
                        diurnoMinuti = oreAMinuti(diurno.text.toString(), 510),
                        notturnoMinuti = oreAMinuti(notturno.text.toString(), 420)
                    )
                ))
                // Da inidoneo le ferie a lettere non valgono: si tolgono quelle già in agenda nei giorni da ufficio.
                Archivio.caricaTutto(this@ImpostazioniActivity).let { d ->
                    val nuovo = Rigenera.togliFerieDaInidoneo(d)
                    if (nuovo.assenze.size != d.assenze.size) {
                        Archivio.copiaDiSicurezza(this@ImpostazioniActivity)
                        Archivio.salvaTutto(this@ImpostazioniActivity, nuovo)
                    }
                }
                Toast.makeText(this@ImpostazioniActivity,
                    if (Profilo.values()[profiloScelto.selectedItemPosition] != (imp.profilo ?: Profilo.MACCHINISTA))
                        "Profilo cambiato: i servizi già in agenda restano invariati" else "Impostazioni salvate",
                    Toast.LENGTH_SHORT).show()
                finish()
            }
        })

        col.addView(Button(this).apply {
            text = "Note legali e privacy"
            setOnClickListener { startActivity(Intent(this@ImpostazioniActivity, NoteLegaliActivity::class.java)) }
        })
        col.addView(Button(this).apply {
            text = "Licenze open source"
            setOnClickListener { startActivity(Intent(this@ImpostazioniActivity, LicenzeActivity::class.java)) }
        })

        setContentView(ScrollView(this).apply { addView(col) })
    }

    private fun minutiAOre(min: Int) = (min / 60.0).toString().removeSuffix(".0").replace('.', ',')

    private fun oreAMinuti(testo: String, predefinito: Int): Int =
        testo.replace(',', '.').toDoubleOrNull()?.let { Math.round(it * 60).toInt() }?.takeIf { it in 60..24 * 60 }
            ?: predefinito

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode == RESULT_OK && requestCode == CopiaSicurezza.RICHIESTA_CARTELLA) {
            CopiaSicurezza.dopoSceltaCartella(this, uri)
        }
    }

    private fun etichetta(t: String) = TextView(this).apply {
        text = t; textSize = 16f; setPadding(0, dp(16), 0, 0)
    }

    private fun nota(t: String) = TextView(this).apply { text = t; textSize = 12f }

    private fun numero(valore: Int) = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_NUMBER
        setText(if (valore == 0) "" else valore.toString())
        hint = "0"
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post { Stile.rifinisci(window.decorView) }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
