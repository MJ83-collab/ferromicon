package it.ferromicon

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Salvataggio locale in un file JSON nella memoria privata dell'app.
 * Lo stesso formato è usato per il backup su file e il ripristino.
 */
object Archivio {

    private const val NOME_FILE = "servizi.json"
    private const val VERSIONE_FORMATO = 6
    private const val STATO = "stato_archivio"
    private const val KEY_DANNEGGIATO = "danneggiato"

    // ---------- lettura e scrittura ----------

    /** Un solo accesso alla volta al file: due salvataggi insieme potevano rovinarlo. */
    private val lucchetto = Any()

    /** Ultima lettura tenuta in memoria: si rilegge il file solo se è cambiato. Prima ogni chiamata lo rileggeva tutto. */
    private var inMemoria: Dati? = null
    private var chiave: Pair<Long, Long>? = null

    /** Backup giornaliero, widget, promemoria e avvisi: in un thread a parte, per non bloccare lo schermo. */
    private val dopoSalvataggio = Executors.newSingleThreadExecutor()

    fun caricaTutto(ctx: Context): Dati = synchronized(lucchetto) { leggi(ctx) }

    private fun leggi(ctx: Context): Dati {
        val file = File(ctx.filesDir, NOME_FILE)
        if (!file.exists()) { inMemoria = null; chiave = null; return Dati(emptyList(), emptyList()) }
        val k = file.lastModified() to file.length()
        inMemoria?.let { if (k == chiave) return it }
        return try {
            daTesto(file.readText()).also { inMemoria = it; chiave = k }
        } catch (e: Exception) {
            inMemoria = null; chiave = null
            // File danneggiato: lo mettiamo da parte e lo segnaliamo, invece di perderlo in silenzio.
            file.renameTo(File(ctx.filesDir, "$NOME_FILE.danneggiato"))
            ctx.getSharedPreferences(STATO, Context.MODE_PRIVATE).edit().putBoolean(KEY_DANNEGGIATO, true).apply()
            Dati(emptyList(), emptyList())
        }
    }

    /** True se l'archivio è stato messo da parte perché illeggibile e l'utente non è ancora stato avvisato. */
    fun danneggiatoDaSegnalato(ctx: Context): Boolean =
        ctx.getSharedPreferences(STATO, Context.MODE_PRIVATE).getBoolean(KEY_DANNEGGIATO, false)

    fun segnalazioneDanneggiatoVista(ctx: Context) {
        ctx.getSharedPreferences(STATO, Context.MODE_PRIVATE).edit().putBoolean(KEY_DANNEGGIATO, false).apply()
    }

    fun carica(ctx: Context): List<Servizio> = caricaTutto(ctx).servizi

    fun salvaTutto(ctx: Context, dati: Dati) {
        synchronized(lucchetto) {
            // Agenda e permessi a ore derivano dalle timbrature: si ricalcolano a ogni salvataggio.
            val pulito = BadgeAgenda.sincronizza(dati).pulisciCestino(LocalDateTime.now())
            // Scrittura su file temporaneo e rinomina, per non corrompere l'archivio.
            val file = File(ctx.filesDir, NOME_FILE)
            val tmp = File(ctx.filesDir, "$NOME_FILE.tmp")
            tmp.writeText(aTesto(pulito))
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
            inMemoria = pulito
            chiave = file.lastModified() to file.length()
        }
        val app = ctx.applicationContext
        dopoSalvataggio.execute {
            runCatching { synchronized(lucchetto) { backupAutomatico(app) } }
            runCatching { Promemoria.programma(app) }
            runCatching { Widget.aggiornaTutti(app) }
            runCatching { Avvisi.riprogramma(app) }
            runCatching { CalendarioTelefono.aggiornaSeAttivo(app) }
        }
    }

    /** Legge, cambia e salva senza che un altro salvataggio si infili nel mezzo. */
    private inline fun modifica(ctx: Context, cambia: (Dati) -> Dati) = synchronized(lucchetto) { salvaTutto(ctx, cambia(caricaTutto(ctx))) }

    // ---------- backup automatico: una copia al giorno, ultime 14 ----------

    private const val COPIE_CONSERVATE = 14

    private fun cartellaBackup(ctx: Context) = File(ctx.filesDir, "backup").apply { mkdirs() }

    /** Copia dell'archivio con la data di oggi; elimina le copie più vecchie. */
    private fun backupAutomatico(ctx: Context) {
        runCatching {
            val origine = File(ctx.filesDir, NOME_FILE)
            if (!origine.exists()) return
            origine.copyTo(File(cartellaBackup(ctx), "servizi-${LocalDate.now()}.json"), overwrite = true)
            backupDisponibili(ctx).drop(COPIE_CONSERVATE).forEach { it.delete() }
        }
    }

    /** Copia di sicurezza immediata (prima di operazioni che cambiano molti giorni). */
    fun copiaDiSicurezza(ctx: Context) = backupAutomatico(ctx)

    /** Copie automatiche, dalla più recente. */
    fun backupDisponibili(ctx: Context): List<File> =
        cartellaBackup(ctx).listFiles()?.filter { it.name.startsWith("servizi-") }?.sortedByDescending { it.name }
            ?: emptyList()

    fun leggiBackup(file: File): Dati = daTesto(file.readText())

    // ---------- modifiche ----------

    /**
     * Aggiunge servizi e assenze (importazione e generatore): i servizi già presenti con
     * gli stessi orari non vengono duplicati; le assenze sostituiscono quelle degli stessi giorni.
     * Restituisce il numero di servizi effettivamente aggiunti.
     */
    fun aggiungi(ctx: Context, servizi: List<Servizio>, assenze: List<Assenza>): Int {
        val d = caricaTutto(ctx)
        val nuovi = deduplica(d.servizi, servizi)
        val giorni = assenze.map { it.data }.toSet()
        salvaTutto(ctx, d.copy(
            servizi = d.servizi + nuovi,
            assenze = d.assenze.filterNot { it.data in giorni } + assenze
        ))
        return nuovi.size
    }

    fun aggiornaOInserisci(ctx: Context, servizio: Servizio) = modifica(ctx) { d ->
        d.copy(servizi = d.servizi.filterNot { it.id == servizio.id } + servizio)
    }

    /** Sposta il servizio nel cestino. */
    fun elimina(ctx: Context, id: Long) = modifica(ctx) { it.eliminaServizio(id, LocalDateTime.now()) }

    /** Inserisce un'assenza per ogni giorno da [da] ad [a], sostituendo quelle già presenti. */
    fun inserisciAssenze(ctx: Context, da: LocalDate, a: LocalDate, tipo: TipoAssenza, note: String) = modifica(ctx) { d ->
        Rigenera.assenzeSuGiorni(d, da, a, tipo, note, System.currentTimeMillis(), LocalDateTime.now())
    }

    /** Assegna a un figlio i giorni parentali tra [da] e [a]. */
    /** Sostituisce i servizi con lo stesso id (sincronizzazione dal diario). */
    fun sostituisciServizi(ctx: Context, nuovi: List<Servizio>) = modifica(ctx) { d ->
        val perId = nuovi.associateBy { it.id }
        d.copy(servizi = d.servizi.map { perId[it.id] ?: it })
    }

    /** Assenze «da certificare» del diario segnate come parentale, con copia di sicurezza prima. */
    fun parentaliAutomatici(ctx: Context, diari: List<Diario>, soloDalDiario: Boolean = true) {
        val nuovi = ControlloDiario.parentaliAutomatici(diari, caricaTutto(ctx), soloDalDiario) ?: return
        copiaDiSicurezza(ctx)
        salvaTutto(ctx, nuovi)
    }

    fun assegnaParentali(ctx: Context, da: LocalDate, a: LocalDate, figlio: Long) = modifica(ctx) { d ->
        d.copy(assenze = d.assenze.map {
            if (it.tipo == TipoAssenza.PARENTALE && !it.data.isBefore(da) && !it.data.isAfter(a)) it.copy(figlio = figlio) else it
        })
    }

    fun oreAssenza(ctx: Context, id: Long, minuti: Int) = modifica(ctx) { Rigenera.oreAMano(it, id, minuti) }

    /** Turni in terza: genera il ciclo in agenda per un anno, oppure toglie il ciclo (null) senza toccare l'agenda. */
    fun applicaCiclo(ctx: Context, c: CicloUfficio?) = modifica(ctx) { d ->
        if (c == null) d.copy(impostazioni = d.impostazioni.copy(cicloUfficio = null))
        else CicloUfficioGen.genera(d, c, System.currentTimeMillis())
    }

    /** Sposta l'assenza nel cestino. */
    fun eliminaAssenza(ctx: Context, id: Long) = modifica(ctx) { it.eliminaAssenza(id, LocalDateTime.now()) }

    /**
     * Sposta un riposo da [da] a [a] (es. quando quel giorno si lavora in straordinario).
     * Riuscito solo se [da] ha un riposo e [a] è libero: nessun servizio e nessuna assenza.
     * Ritorna true se lo spostamento è avvenuto.
     */
    fun spostaRiposo(ctx: Context, da: LocalDate, a: LocalDate): Boolean {
        val d = caricaTutto(ctx)
        val riposo = d.assenze.firstOrNull { it.data == da && it.tipo.riposo } ?: return false
        val occupato = d.assenze.any { it.data == a } ||
            d.servizi.any { it.turno.inizio.toLocalDate() == a || it.turno.fine.toLocalDate() == a }
        if (occupato) return false
        salvaTutto(ctx, d.copy(
            assenze = d.assenze.filterNot { it.data == da } +
                Assenza(System.currentTimeMillis(), a, riposo.tipo, "spostato dal $da")
        ))
        return true
    }

    fun ripristina(ctx: Context, voce: VoceCestino) = modifica(ctx) { it.ripristina(voce) }

    fun svuotaCestino(ctx: Context) = modifica(ctx) { it.copy(cestino = emptyList()) }

    fun salvaImpostazioni(ctx: Context, imp: Impostazioni) = modifica(ctx) { it.copy(impostazioni = imp) }

    fun salvaPreferito(ctx: Context, p: Preferito) = modifica(ctx) { d ->
        d.copy(preferiti = d.preferiti.filterNot { it.id == p.id || it.nome == p.nome } + p)
    }

    fun eliminaPreferito(ctx: Context, id: Long) = modifica(ctx) { d ->
        d.copy(preferiti = d.preferiti.filterNot { it.id == id })
    }

    fun salvaStazione(ctx: Context, s: Stazione) = modifica(ctx) { d ->
        d.copy(stazioni = d.stazioni.filterNot { it.id == s.id } + s)
    }

    fun eliminaStazione(ctx: Context, id: Long) = modifica(ctx) { d ->
        d.copy(stazioni = d.stazioni.filterNot { it.id == id })
    }

    fun salvaPerimetro(ctx: Context, p: Perimetro) = modifica(ctx) { d ->
        d.copy(perimetri = d.perimetri.filterNot { it.id == p.id } + p)
    }

    /** Aggiunge cedolini e CU letti dai PDF; uno stesso mese o anno viene sostituito. */
    /** Salva il cartellino SAP di un mese; uno stesso mese viene sostituito. */
    fun aggiungiCartellino(ctx: Context, c: CartellinoSap) = modifica(ctx) { d ->
        d.copy(cartellini = (d.cartellini.filterNot { it.anno == c.anno && it.mese == c.mese } + c)
            .sortedWith(compareBy({ it.anno }, { it.mese })))
    }

    fun eliminaCartellino(ctx: Context, anno: Int, mese: Int) = modifica(ctx) { d ->
        d.copy(cartellini = d.cartellini.filterNot { it.anno == anno && it.mese == mese })
    }

    fun aggiungiCedolini(ctx: Context, cedolini: List<Cedolino>, cu: List<CertificazioneUnica>) = modifica(ctx) { d ->
        val mesi = cedolini.map { it.anno to it.mese }.toSet()
        val anni = cu.map { it.anno }.toSet()
        d.copy(
            cedolini = (d.cedolini.filterNot { (it.anno to it.mese) in mesi } + cedolini)
                .sortedWith(compareBy({ it.anno ?: 0 }, { it.mese ?: 0 })),
            certificazioniUniche = (d.certificazioniUniche.filterNot { it.anno in anni } + cu)
                .sortedBy { it.anno ?: 0 }
        )
    }

    fun eliminaCedolini(ctx: Context) = modifica(ctx) {
        it.copy(cedolini = emptyList(), certificazioniUniche = emptyList())
    }

    fun eliminaPerimetro(ctx: Context, id: Long) = modifica(ctx) { d ->
        d.copy(perimetri = d.perimetri.filterNot { it.id == id })
    }

    // ---------- conversione JSON ----------

    fun aTesto(dati: Dati): String = JSONObject().apply {
        put("app", "ferromicon")
        put("formato", VERSIONE_FORMATO)
        put("servizi", JSONArray().apply {
            dati.servizi.sortedBy { it.turno.inizio }.forEach { put(servizioAJson(it)) }
        })
        put("assenze", JSONArray().apply { dati.assenze.sortedBy { it.data }.forEach { put(assenzaAJson(it)) } })
        put("timbrature", JSONArray().apply { dati.timbrature.sortedBy { it.data }.forEach { put(timbraturaAJson(it)) } })
        put("versamenti", JSONArray().apply { dati.versamenti.sortedBy { it.data }.forEach { put(versamentoAJson(it)) } })
        put("impostazioni", impostazioniAJson(dati.impostazioni))
        put("preferiti", JSONArray().apply { dati.preferiti.forEach { put(preferitoAJson(it)) } })
        put("stazioni", JSONArray().apply {
            dati.stazioni.sortedBy { it.nome.lowercase() }.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id); put("nome", s.nome); put("sigla", s.sigla)
                    put("telefono", s.telefono); put("note", s.note)
                })
            }
        })
        put("perimetri", JSONArray().apply {
            dati.perimetri.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id); put("nome", p.nome); put("attivo", p.attivo)
                    put("stazioni", JSONArray().apply { p.stazioni.forEach { put(it) } })
                })
            }
        })
        dati.turno?.let { put("turno", turnoAJson(it)) }
        put("cedolini", JSONArray().apply { dati.cedolini.forEach { put(CedoliniJson.cedolino(it)) } })
        put("cartellini", JSONArray().apply { dati.cartellini.forEach { put(CartellinoSapJson.aJson(it)) } })
        put("cu", JSONArray().apply { dati.certificazioniUniche.forEach { put(CedoliniJson.cu(it)) } })
        put("cestino", JSONArray().apply {
            dati.cestino.forEach { v ->
                put(JSONObject().apply {
                    put("eliminatoIl", v.eliminatoIl.toString())
                    v.servizio?.let { put("servizio", servizioAJson(it)) }
                    v.assenza?.let { put("assenza", assenzaAJson(it)) }
                })
            }
        })
    }.toString(1)

    /** Legge il formato attuale e quelli delle versioni precedenti. Solleva eccezione se non valido. */
    fun daTesto(testo: String): Dati {
        val t = testo.trim()
        if (t.startsWith("[")) return Dati(lista(JSONArray(t)) { servizioDa(it) }, emptyList())
        val o = JSONObject(t)
        require(o.has("servizi") || o.has("assenze")) { "Il file non contiene dati di Ferromicon." }
        return Dati(
            servizi = lista(o.optJSONArray("servizi")) { servizioDa(it) }.sortedBy { it.turno.inizio },
            assenze = lista(o.optJSONArray("assenze")) { assenzaDa(it) }.sortedBy { it.data },
            timbrature = lista(o.optJSONArray("timbrature")) { timbraturaDa(it) }.sortedBy { it.data },
            versamenti = lista(o.optJSONArray("versamenti")) { versamentoDa(it) }.sortedBy { it.data },
            impostazioni = o.optJSONObject("impostazioni")?.let { impostazioniDa(it) } ?: Impostazioni(),
            preferiti = lista(o.optJSONArray("preferiti")) { preferitoDa(it) },
            stazioni = lista(o.optJSONArray("stazioni")) {
                Stazione(it.getLong("id"), it.optString("nome", ""), it.optString("sigla", ""),
                    it.optString("telefono", ""), it.optString("note", ""))
            },
            perimetri = lista(o.optJSONArray("perimetri")) { p ->
                Perimetro(
                    id = p.getLong("id"), nome = p.optString("nome", ""), attivo = p.optBoolean("attivo", true),
                    stazioni = p.optJSONArray("stazioni")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList()
                )
            },
            turno = o.optJSONObject("turno")?.let { turnoDa(it) },
            cedolini = lista(o.optJSONArray("cedolini")) { CedoliniJson.cedolinoDa(it) },
            cartellini = lista(o.optJSONArray("cartellini")) { CartellinoSapJson.daJson(it) },
            certificazioniUniche = lista(o.optJSONArray("cu")) { CedoliniJson.cuDa(it) },
            cestino = lista(o.optJSONArray("cestino")) {
                VoceCestino(
                    eliminatoIl = LocalDateTime.parse(it.getString("eliminatoIl")),
                    servizio = it.optJSONObject("servizio")?.let { s -> servizioDa(s) },
                    assenza = it.optJSONObject("assenza")?.let { a -> assenzaDa(a) }
                )
            }
        )
    }

    private fun <T> lista(array: JSONArray?, leggi: (JSONObject) -> T): List<T> =
        if (array == null) emptyList() else List(array.length()) { leggi(array.getJSONObject(it)) }

    private fun data(o: JSONObject, chiave: String): LocalDateTime? =
        o.optString(chiave, "").takeIf { it.isNotBlank() }?.let { LocalDateTime.parse(it) }

    private fun righeAJson(righe: List<RigaTreno>) = JSONArray().apply {
        righe.forEach { r ->
            put(JSONObject().apply {
                put("numero", r.numero); put("da", r.da); put("a", r.a)
                put("partenza", r.partenza.toString()); put("arrivo", r.arrivo.toString())
                put("tipo", r.tipo.name)
                put("partenzaReale", r.partenzaReale?.toString() ?: "")
                put("arrivoReale", r.arrivoReale?.toString() ?: "")
                put("collegamento", r.collegamento)
                put("vettura", r.vettura)
            })
        }
    }

    private fun righeDa(array: JSONArray?): List<RigaTreno> = lista(array) {
        RigaTreno(
            numero = it.optString("numero", ""), da = it.optString("da", ""), a = it.optString("a", ""),
            partenza = LocalDateTime.parse(it.getString("partenza")),
            arrivo = LocalDateTime.parse(it.getString("arrivo")),
            tipo = runCatching { TipoRiga.valueOf(it.getString("tipo")) }.getOrDefault(TipoRiga.ALTRO),
            partenzaReale = data(it, "partenzaReale"),
            arrivoReale = data(it, "arrivoReale"),
            collegamento = it.optString("collegamento", ""),
            vettura = it.optBoolean("vettura", false)
        )
    }

    internal fun servizioAJson(s: Servizio) = JSONObject().apply {
        put("id", s.id)
        put("inizio", s.turno.inizio.toString())
        put("fine", s.turno.fine.toString())
        put("profilo", s.turno.profilo.name)
        put("condotta", s.turno.minutiCondotta)
        put("consecutiva", s.turno.maxCondottaConsecutiva)
        put("zeta", s.turno.turnoAZeta)
        put("rfrDopo", s.rfrDopo)
        put("note", s.note)
        put("regolarizzazioni", s.regolarizzazioni)
        put("sovrattasse", s.sovrattasse)
        put("riserva", s.riserva)
        put("fuoriResidenza", s.minutiFuoriResidenza)
        put("materiale", s.materiale)
        put("secondoAgente", s.secondoAgente)
        put("origineTurno", s.origineTurno)
        put("righe", righeAJson(s.righe))
        put("straordinario", s.straordinario)
        put("arrivoRealeDiario", s.arrivoRealeDiario?.toString() ?: "")
        put("ritardoDiario", s.ritardoDiario)
        put("accessoriFinali", s.accessoriFinali)
    }

    internal fun servizioDa(o: JSONObject) = Servizio(
        id = o.getLong("id"),
        turno = Turno(
            inizio = LocalDateTime.parse(o.getString("inizio")),
            fine = LocalDateTime.parse(o.getString("fine")),
            profilo = runCatching { Profilo.valueOf(o.getString("profilo")) }.getOrDefault(Profilo.MACCHINISTA),
            minutiCondotta = o.optInt("condotta", 0),
            maxCondottaConsecutiva = o.optInt("consecutiva", 0),
            turnoAZeta = o.optBoolean("zeta", false)
        ),
        rfrDopo = o.optBoolean("rfrDopo", false),
        note = o.optString("note", ""),
        regolarizzazioni = o.optInt("regolarizzazioni", 0),
        sovrattasse = o.optDouble("sovrattasse", 0.0),
        riserva = o.optBoolean("riserva", false),
        minutiFuoriResidenza = o.optInt("fuoriResidenza", 0),
        materiale = o.optString("materiale", ""),
        secondoAgente = o.optString("secondoAgente", ""),
        origineTurno = o.optString("origineTurno", ""),
        righe = righeDa(o.optJSONArray("righe")),
        straordinario = o.optBoolean("straordinario", false),
        arrivoRealeDiario = o.optString("arrivoRealeDiario", "").takeIf { it.isNotEmpty() }?.let { LocalDateTime.parse(it) },
        ritardoDiario = o.optInt("ritardoDiario", 0),
        accessoriFinali = o.optInt("accessoriFinali", 0)
    )

    internal fun turnoAJson(t: TurnoImpianto) = JSONObject().apply {
        put("nome", t.nome); put("impianto", t.impianto)
        put("giornate", JSONArray().apply { t.giornate.forEach { put(it) } })
        put("riferimento", t.dataRiferimento.toString()); put("posizione", t.posizione)
        put("validoFino", t.validoFino.toString())
    }

    internal fun turnoDa(o: JSONObject): TurnoImpianto? = runCatching {
        TurnoImpianto(
            nome = o.optString("nome", ""), impianto = o.optString("impianto", ""),
            giornate = o.optJSONArray("giornate")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList(),
            dataRiferimento = LocalDate.parse(o.getString("riferimento")),
            posizione = o.optInt("posizione", 0),
            validoFino = LocalDate.parse(o.getString("validoFino"))
        )
    }.getOrNull()

    fun salvaTurno(ctx: Context, turno: TurnoImpianto?) = modifica(ctx) { it.copy(turno = turno) }

    /** Applica al database una compilazione del turno (giorni compilati o giornata di default). */
    fun applicaCompilazione(ctx: Context, c: Compilazione) =
        modifica(ctx) { PianoTurno.applica(it, c, LocalDateTime.now()) }

    internal fun assenzaAJson(a: Assenza) = JSONObject().apply {
        put("id", a.id); put("data", a.data.toString()); put("tipo", a.tipo.name); put("note", a.note)
        if (a.minuti > 0) put("minuti", a.minuti)
        if (a.figlio != 0L) put("figlio", a.figlio)
    }

    internal fun assenzaDa(o: JSONObject) = Assenza(
        id = o.getLong("id"),
        data = LocalDate.parse(o.getString("data")),
        tipo = runCatching { TipoAssenza.valueOf(o.getString("tipo")) }.getOrDefault(TipoAssenza.ALTRO),
        note = o.optString("note", ""),
        minuti = o.optInt("minuti", 0),
        figlio = o.optLong("figlio", 0L)
    )

    internal fun preferitoAJson(p: Preferito) = JSONObject().apply {
        put("id", p.id); put("nome", p.nome)
        put("oraInizio", p.oraInizio.toString()); put("oraFine", p.oraFine.toString())
        put("profilo", p.profilo.name); put("condotta", p.minutiCondotta)
        put("consecutiva", p.maxCondottaConsecutiva); put("zeta", p.turnoAZeta)
        put("rfrDopo", p.rfrDopo); put("riserva", p.riserva)
        put("fuoriResidenza", p.minutiFuoriResidenza); put("note", p.note)
        put("materiale", p.materiale); put("secondoAgente", p.secondoAgente)
        put("righe", righeAJson(p.righe))
        put("giornoRiferimento", p.giornoRiferimento?.toString() ?: "")
    }

    internal fun preferitoDa(o: JSONObject) = Preferito(
        id = o.getLong("id"),
        nome = o.optString("nome", "Servizio"),
        oraInizio = LocalTime.parse(o.getString("oraInizio")),
        oraFine = LocalTime.parse(o.getString("oraFine")),
        profilo = runCatching { Profilo.valueOf(o.getString("profilo")) }.getOrDefault(Profilo.MACCHINISTA),
        minutiCondotta = o.optInt("condotta", 0),
        maxCondottaConsecutiva = o.optInt("consecutiva", 0),
        turnoAZeta = o.optBoolean("zeta", false),
        rfrDopo = o.optBoolean("rfrDopo", false),
        riserva = o.optBoolean("riserva", false),
        minutiFuoriResidenza = o.optInt("fuoriResidenza", 0),
        note = o.optString("note", ""),
        materiale = o.optString("materiale", ""),
        secondoAgente = o.optString("secondoAgente", ""),
        righe = righeDa(o.optJSONArray("righe")),
        giornoRiferimento = o.optString("giornoRiferimento", "").takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) }
    )

    internal fun timbraturaAJson(t: Timbratura) = JSONObject().apply {
        put("data", t.data.toString())
        t.entrata?.let { put("entrata", it.toString()) }
        t.uscita?.let { put("uscita", it.toString()) }
    }

    internal fun timbraturaDa(o: JSONObject) = Timbratura(
        LocalDate.parse(o.getString("data")),
        o.optString("entrata", "").takeIf { it.isNotBlank() }?.let { java.time.LocalTime.parse(it) },
        o.optString("uscita", "").takeIf { it.isNotBlank() }?.let { java.time.LocalTime.parse(it) }
    )

    internal fun versamentoAJson(v: Versamento) = JSONObject().apply {
        put("id", v.id); put("data", v.data.toString())
        put("emesso", v.totaleEmesso); put("premio", v.premio)
        if (v.note.isNotBlank()) put("note", v.note)
    }

    internal fun versamentoDa(o: JSONObject) = Versamento(
        o.getLong("id"), LocalDate.parse(o.getString("data")),
        o.optDouble("emesso", 0.0), o.optDouble("premio", 0.0), o.optString("note", ""))

    /** Salva (nuovo o modificato) un versamento. */
    fun salvaVersamento(ctx: Context, v: Versamento) = modifica(ctx) { d ->
        d.copy(versamenti = (d.versamenti.filter { it.id != v.id } + v).sortedBy { it.data })
    }

    fun eliminaVersamento(ctx: Context, id: Long) = modifica(ctx) { d ->
        d.copy(versamenti = d.versamenti.filter { it.id != id })
    }

    /** Salva (o cancella, se vuota) la timbratura di un giorno. */
    fun salvaTimbratura(ctx: Context, t: Timbratura) = modifica(ctx) { d ->
        val altre = d.timbrature.filter { it.data != t.data }
        d.copy(timbrature = if (t.entrata == null && t.uscita == null) altre else (altre + t).sortedBy { it.data })
    }

    /** Badge: memorizza l'ora attuale come entrata o uscita di oggi. */
    fun timbra(ctx: Context, entrata: Boolean, ora: java.time.LocalTime = java.time.LocalTime.now().withSecond(0).withNano(0)) {
        val oggi = LocalDate.now()
        val t = caricaTutto(ctx).timbrature.firstOrNull { it.data == oggi } ?: Timbratura(oggi)
        salvaTimbratura(ctx, if (entrata) t.copy(entrata = ora) else t.copy(uscita = ora))
    }

    internal fun impostazioniAJson(i: Impostazioni) = JSONObject().apply {
        i.scadenzaPatenteB1?.let { put("scadenzaPatenteB1", it.toString()) }
        i.prossimaVisita?.let { put("prossimaVisita", it.toString()) }
        put("tratte", JSONArray().apply { i.tratte.forEach { t -> put(JSONObject().apply { put("nome", t.nome); put("stazioni", JSONArray(t.stazioni)); put("treni", JSONArray(t.treni)) }) } })
        put("ufficio", JSONObject().apply {
            put("orario", i.ufficio.orarioMinuti); put("pausa", i.ufficio.pausaMinuti); put("pausaDa", i.ufficio.pausaDaMinuti)
            put("entrataDa", i.ufficio.entrataDa.toString()); put("entrataA", i.ufficio.entrataA.toString())
            put("limite", i.ufficio.limiteCassettoMinuti)
        })
        i.cicloUfficio?.let { c -> put("cicloUfficio", JSONObject().apply {
            put("partenza", c.partenza.toString())
            put("giornate", JSONArray().apply { c.giornate.forEach { g -> put(JSONObject().apply { g.entrata?.let { put("entrata", it.toString()) }; g.uscita?.let { put("uscita", it.toString()) } }) } })
        }) }
        put("dataAssunzione", i.dataAssunzione?.toString() ?: "")
        i.livello?.let { put("livello", it.name) }
        put("adPersonam", i.adPersonam)
        put("orarioSuSeiGiorni", i.orarioSuSeiGiorni)
        put("ferieResidueAnnoPrecedente", i.ferieResidueAnnoPrecedente)
        put("permessiAggiuntivi", i.permessiAggiuntivi)
        put("accessorioPartenzaMinuti", i.accessorioPartenzaMinuti)
        put("nomeAzienda", i.nomeAzienda)
        put("portaleCedolini", i.portaleCedolini)
        put("dominioMail", i.dominioMail)
        put("accessoAutomatico", i.accessoAutomatico)
        put("paginaTreni", i.paginaTreni)
        put("sitoWelfare", i.sitoWelfare)
        put("paginaCircolari", i.paginaCircolari)
        put("portaleRichieste", i.portaleRichieste)
        put("escludiUfficioSenzaTimbratura", i.escludiUfficioSenzaTimbratura)
        put("accessorioArrivoMinuti", i.accessorioArrivoMinuti)
        put("parentaliSpettanti", i.parentaliSpettanti)
        put("ruoloGenitore", i.ruoloGenitore?.name ?: "")
        put("figli", JSONArray().apply { i.figli.forEach { x ->
            put(JSONObject().apply { put("id", x.id); put("nome", x.nome); put("nascita", x.nascita.toString())
                put("usatiPrima", x.usatiPrima); put("usatiAltro", x.usatiAltroGenitore)
                x.ultimoGiorno?.let { put("ultimoGiorno", it.toString()) } })
        } })
        put("permessiSpettanti", i.permessiSpettanti)
        put("abilitazioniLinee", JSONArray(i.abilitazioniLinee))
        put("abilitazioniMacchine", JSONArray(i.abilitazioniMacchine))
        put("ultimoViaggio", JSONObject().apply { i.ultimoViaggio.forEach { (k, v) -> put(k, v.toString()) } })
        put("giorniSogliaAbilitazioni", i.giorniSogliaAbilitazioni)
        put("promemoriaMinuti", i.promemoriaMinuti)
        put("avvisoRecuperoAttivo", i.avvisoRecuperoAttivo)
        put("giorniAvvisoRecupero", i.giorniAvvisoRecupero)
        put("letteraGruppoFerie", i.letteraGruppoFerie?.toString() ?: "")
        i.limitiOrario?.let { put("limitiOrario", JSONObject().apply {
            put("diurno", it.diurnoMinuti); put("notturno", it.notturnoMinuti)
        }) }
        put("redditoAnnuo", i.redditoAnnuo)
        put("inpsPct", i.inpsPct)
        put("addComunalePct", i.addComunalePct)
        put("profilo", i.profilo?.name ?: "")
        put("figuraProfessionale", i.figuraProfessionale)
        put("assegnazioneTemporaneaDal", i.assegnazioneTemporaneaDal?.toString() ?: "")
        put("assegnazioneTemporaneaNota", i.assegnazioneTemporaneaNota)
        put("cambiProfilo", JSONArray().apply { i.cambiProfilo.forEach { c ->
            put(JSONObject().apply { put("dal", c.dal.toString()); put("profilo", c.profilo.name); put("motivo", c.motivo)
                c.stato?.let { st -> put("stato", st.name) } })
        } })
        put("cid", i.cid)
        put("impianto", i.impianto)
        put("nome", i.nome)
        put("festiviForzati", JSONArray().apply {
            i.festiviForzati.forEach { (data, valore) ->
                put(JSONObject().apply { put("data", data.toString()); put("recuperabile", valore) })
            }
        })
    }

    internal fun impostazioniDa(o: JSONObject) = Impostazioni(
        prossimaVisita = o.optString("prossimaVisita", "").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        scadenzaPatenteB1 = o.optString("scadenzaPatenteB1", "").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        tratte = lista(o.optJSONArray("tratte")) { t ->
            Tratta(t.getString("nome"), t.optJSONArray("stazioni")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                t.optJSONArray("treni")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList())
        },
        ufficio = o.optJSONObject("ufficio")?.let { u ->
            val d = ParametriUfficio()
            val da = runCatching { java.time.LocalTime.parse(u.getString("entrataDa")) }.getOrDefault(d.entrataDa)
            val a = runCatching { java.time.LocalTime.parse(u.getString("entrataA")) }.getOrDefault(d.entrataA)
            // valori di partenza delle versioni 0.0.48–0.0.54 (7:30–9:00): passano a quelli del contratto (8:15–9:15)
            val vecchi = da == java.time.LocalTime.of(7, 30) && a == java.time.LocalTime.of(9, 0)
            ParametriUfficio(
                orarioMinuti = u.optInt("orario", d.orarioMinuti), pausaMinuti = u.optInt("pausa", d.pausaMinuti),
                pausaDaMinuti = u.optInt("pausaDa", d.pausaDaMinuti),
                entrataDa = if (vecchi) d.entrataDa else da,
                entrataA = if (vecchi) d.entrataA else a,
                limiteCassettoMinuti = u.optInt("limite", d.limiteCassettoMinuti)
            )
        } ?: ParametriUfficio(),
        cicloUfficio = o.optJSONObject("cicloUfficio")?.let { c ->
            val arr = c.optJSONArray("giornate")
            CicloUfficio(
                giornate = (0 until (arr?.length() ?: 0)).map { k ->
                    val g = arr!!.getJSONObject(k)
                    GiornataCiclo(g.optString("entrata", "").takeIf { it.isNotBlank() }?.let { LocalTime.parse(it) },
                        g.optString("uscita", "").takeIf { it.isNotBlank() }?.let { LocalTime.parse(it) })
                },
                partenza = LocalDate.parse(c.getString("partenza")))
        },
        dataAssunzione = o.optString("dataAssunzione", "").takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) },
        livello = runCatching { Livello.valueOf(o.getString("livello")) }.getOrNull(),
        adPersonam = o.optDouble("adPersonam", 0.0),
        orarioSuSeiGiorni = o.optBoolean("orarioSuSeiGiorni", false),
        ferieResidueAnnoPrecedente = o.optInt("ferieResidueAnnoPrecedente", 0),
        permessiAggiuntivi = o.optInt("permessiAggiuntivi", 0),
        accessorioPartenzaMinuti = o.optInt("accessorioPartenzaMinuti", 20),
        accessorioArrivoMinuti = o.optInt("accessorioArrivoMinuti", 10),
        parentaliSpettanti = o.optInt("parentaliSpettanti", 0),
        ruoloGenitore = runCatching { RuoloGenitore.valueOf(o.getString("ruoloGenitore")) }.getOrNull(),
        figli = o.optJSONArray("figli")?.let { a ->
            (0 until a.length()).mapNotNull { k ->
                runCatching { a.getJSONObject(k).let { x -> Figlio(x.getLong("id"), x.optString("nome", ""),
                    LocalDate.parse(x.getString("nascita")), x.optInt("usatiPrima", 0), x.optInt("usatiAltro", 0),
                    x.optString("ultimoGiorno", "").takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it) }) } }.getOrNull()
            }
        } ?: emptyList(),
        permessiSpettanti = o.optInt("permessiSpettanti", 0),
        abilitazioniLinee = o.optJSONArray("abilitazioniLinee")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
        abilitazioniMacchine = o.optJSONArray("abilitazioniMacchine")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
        ultimoViaggio = o.optJSONObject("ultimoViaggio")?.let { j ->
            j.keys().asSequence().associateWith { LocalDate.parse(j.getString(it)) }
        } ?: emptyMap(),
        giorniSogliaAbilitazioni = o.optInt("giorniSogliaAbilitazioni", 90),
        promemoriaMinuti = o.optInt("promemoriaMinuti", 60),
        avvisoRecuperoAttivo = o.optBoolean("avvisoRecuperoAttivo", true),
        giorniAvvisoRecupero = o.optInt("giorniAvvisoRecupero", 7).coerceIn(1, 30),
        letteraGruppoFerie = o.optString("letteraGruppoFerie", "").firstOrNull()?.uppercaseChar(),
        limitiOrario = o.optJSONObject("limitiOrario")?.let {
            LimitiOrario(it.optInt("diurno", 510), it.optInt("notturno", 420))
        },
        redditoAnnuo = o.optDouble("redditoAnnuo", 0.0),
        inpsPct = o.optDouble("inpsPct", 9.19),
        addComunalePct = o.optDouble("addComunalePct", 0.8),
        profilo = runCatching { Profilo.valueOf(o.getString("profilo")) }.getOrNull(),
        figuraProfessionale = o.optString("figuraProfessionale", ""),
        assegnazioneTemporaneaDal = o.optString("assegnazioneTemporaneaDal", "").takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) },
        assegnazioneTemporaneaNota = o.optString("assegnazioneTemporaneaNota", ""),
        cambiProfilo = o.optJSONArray("cambiProfilo")?.let { a ->
            (0 until a.length()).mapNotNull { k ->
                val x = a.getJSONObject(k)
                runCatching { CambioProfilo(LocalDate.parse(x.getString("dal")), Profilo.valueOf(x.getString("profilo")), x.optString("motivo"),
                    runCatching { StatoIdoneita.valueOf(x.getString("stato")) }.getOrNull()) }.getOrNull()
            }.sortedBy { it.dal }
        } ?: emptyList(),
        cid = o.optString("cid", ""),
        nomeAzienda = o.optString("nomeAzienda", "AZIENDA"),
        portaleCedolini = o.optString("portaleCedolini", ""),
        dominioMail = o.optString("dominioMail", ""),
        accessoAutomatico = o.optBoolean("accessoAutomatico", false),
        paginaTreni = o.optString("paginaTreni", ""),
        sitoWelfare = o.optString("sitoWelfare", ""),
        paginaCircolari = o.optString("paginaCircolari", ""),
        portaleRichieste = o.optString("portaleRichieste", ""),
        escludiUfficioSenzaTimbratura = o.optBoolean("escludiUfficioSenzaTimbratura", false),
        impianto = o.optString("impianto", ""),
        nome = o.optString("nome", ""),
        festiviForzati = o.optJSONArray("festiviForzati")?.let { a ->
            (0 until a.length()).associate {
                val x = a.getJSONObject(it)
                LocalDate.parse(x.getString("data")) to x.getBoolean("recuperabile")
            }
        } ?: emptyMap()
    )
}
