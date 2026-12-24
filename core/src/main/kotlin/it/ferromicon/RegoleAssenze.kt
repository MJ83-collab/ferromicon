package it.ferromicon

import java.time.LocalDate

/**
 * Regole d'uso, limiti e conteggi delle assenze.
 * Le regole di legge sono riassunte da fonti pubbliche ufficiali (INPS, INAIL, Ministero del Lavoro, Gazzetta Ufficiale,
 * Normattiva, Ministero della Salute) e controllate alla data [CONTROLLATE]. Le regole del contratto riprendono la Guida dell'app.
 * Sono un aiuto, non una consulenza: valgono sempre il testo ufficiale e il proprio contratto.
 */
object RegoleAssenze {

    const val CONTROLLATE = "21/12/2026"
    const val AVVISO = "Riassunto fatto da fonti pubbliche il $CONTROLLATE: le regole possono cambiare. " +
        "Prima di decidere controlla sempre la fonte ufficiale, il tuo contratto e l'ufficio del personale. " +
        "L'app non dà consulenze e l'autore non risponde delle scelte fatte con queste informazioni."

    data class Fonte(val nome: String, val url: String)

    /** [limiteAnno]: giorni massimi nell'anno, se esiste un limite fisso; null = nessun limite fisso o dipende dal caso. */
    data class Scheda(
        val tipi: List<TipoAssenza>,
        val titolo: String,
        val legge: List<String>,
        val contratto: List<String>,
        val fonti: List<Fonte>,
        val limiteAnno: Int? = null,
        val notaLimite: String = ""
    )

    private val INPS_PARENTALE = Fonte("INPS: congedo parentale per lavoratori dipendenti",
        "https://www.inps.it/it/it/dettaglio-scheda.it.schede-servizio-strumento.schede-servizi.50583.indennit-di-congedo-parentale-per-lavoratrici-e-lavoratori-dipendenti.html")
    private val INPS_80 = Fonte("INPS: schema dei mesi indennizzati all'80%",
        "https://www.inps.it/content/dam/inps-site/pdf/allegati/2026/Schema_ripartizione_mesi_congedo_parentale_indennizzabili_80.pdf")
    private val FERIE = Fonte("Ministero del Lavoro: D.Lgs. 66/2003 (art. 10, ferie)",
        "https://www.lavoro.gov.it/documenti-e-norme/normative/Documents/2003/20030408_DLGS_66.pdf")
    private val INPS_MALATTIA = Fonte("INPS: indennità di malattia e visite di controllo",
        "https://www.inps.it/it/it/dettaglio-approfondimento.schede-informative.indennit--di-malattia-e-visite-mediche-di-controllo.html")
    private val INAIL = Fonte("INAIL: cosa deve fare il lavoratore in caso di infortunio",
        "https://www.inail.it/portale/it/supporto/faq/dettaglio-faq.2025.5.KB0013225.html")
    private val INAIL_UE = Fonte("INAIL: incidenti e infortuni sul lavoro",
        "https://www.inail.it/portale/assicurazione/it/lassicurazione-inail/La-tutela-assicurativa-nell-ue/Incidenti-e-infortuni-sul-lavoro.html")
    private val L53 = Fonte("Normattiva: legge 53/2000, art. 4",
        "https://www.normattiva.it/atto/caricaDettaglioAtto?atto.dataPubblicazioneGazzetta=2000-03-13&atto.codiceRedazionale=000G0092&atto.articolo.numero=4&atto.articolo.sottoArticolo=1&atto.articolo.sottoArticolo1=0&qId=&tabID=0.7576787728602803&title=lbl.dettaglioAtto")
    private val DM278 = Fonte("Ministero del Lavoro: D.M. 278/2000",
        "https://www.lavoro.gov.it/sites/default/files/documenti-e-norme/normative/Documents/2000/20000721_DM_278.pdf")
    private val SANGUE = Fonte("Ministero della Salute: il permesso per chi dona il sangue",
        "https://donailsangue.salute.gov.it/donaresangue/dettaglioContenutiCns.jsp?area=cns&id=4&lingua=italiano&menu=donazioneSangue")
    private val L219 = Fonte("Gazzetta Ufficiale: legge 219/2005, art. 8",
        "https://www.gazzettaufficiale.it/atto/serie_generale/caricaArticolo?art.progressivo=0&art.idArticolo=8&art.versione=1&art.codiceRedazionale=005G0238&art.dataPubblicazioneGazzetta=2005-10-27&art.idGruppo=3&art.idSottoArticolo1=10&art.idSottoArticolo=1&art.flagTipoArticolo=0")

    private const val SOLO_CONTRATTO = "Nessuna regola di legge specifica: valgono il contratto e gli accordi aziendali."

    val SCHEDE: List<Scheda> = listOf(
        Scheda(listOf(TipoAssenza.PARENTALE), "Congedo parentale",
            legge = listOf(
                "Spetta per ogni figlio, entro i primi 14 anni di vita del bambino.",
                "Tra i due genitori in tutto al massimo 10 mesi; diventano 11 se il padre ne prende almeno 3.",
                "Ogni genitore al massimo 6 mesi; il padre arriva a 7 se ne prende almeno 3. Il genitore solo arriva a 11.",
                "Si può prendere tutto insieme o a pezzi, anche nello stesso periodo dell'altro genitore.",
                "Indennità: per la coppia fino a 3 mesi all'80% della retribuzione, per figli sotto i 6 anni e periodi dal 2025; il resto ha un'indennità più bassa. Le condizioni sono nello schema INPS.",
                "Come si contano i giorni (circolare INPS 130 del 23/12/2026, da riassunti di stampa: verifica sul testo ufficiale).",
                "Riposi e festivi dentro il periodo di congedo contano come parentale, anche per i turnisti.",
                "Il riposo resta fuori solo se rientri davvero al lavoro: ferie, malattia o domande separate da sole non interrompono il periodo.",
                "Riposo chiuso da ferie o malattia sia prima sia dopo: non conta come parentale.",
                "Il recupero del riposo giornaliero non conta.",
                "Due figli senza giorni lavorati in mezzo: è un periodo unico; i riposi intermedi vanno al figlio del periodo precedente, salvo tua diversa indicazione.",
                "Un mese intero vale un mese di calendario; le frazioni si sommano e ogni 30 giorni fanno un mese.",
                "L'app incrocia agenda e diari: aggiunge i riposi racchiusi tra due giorni parentali senza lavoro in mezzo e conta 30 giorni per un mese intero. I riposi all'inizio o alla fine di un periodo li segnala soltanto."
            ),
            contratto = listOf("Preavviso e modo di chiederlo all'azienda: controlla il contratto e le disposizioni aziendali."),
            fonti = listOf(INPS_PARENTALE, INPS_80),
            notaLimite = "I limiti sono per figlio e per tutta la vita del congedo, non per anno: l'app conta i giorni che hai in agenda. " +
                "Aggiungi i figli qui sotto per avere spettanti, usati e residui di ciascuno."),
        Scheda(listOf(TipoAssenza.FERIE), "Ferie",
            legge = listOf(
                "Almeno 4 settimane di ferie pagate l'anno; il contratto può darne di più.",
                "Almeno 2 settimane vanno fatte nell'anno in cui maturano (di seguito, se le chiedi); le altre entro 18 mesi dalla fine di quell'anno, salvo regole diverse del contratto.",
                "Le 4 settimane minime non si possono pagare al posto delle ferie, salvo quando il rapporto di lavoro finisce."
            ),
            contratto = listOf(
                "CCNL art. 30: 20 giorni su 5 giorni settimanali (24 su 6), 25 (29) oltre 8 anni di servizio.",
                "Almeno 15 giorni di calendario di fila, di norma tra il 15/6 e il 15/9; quelle non godute entro il 30 settembre dell'anno dopo.",
                "La malattia sospende le ferie se avvisi e mandi il certificato."
            ),
            fonti = listOf(FERIE)),
        Scheda(listOf(TipoAssenza.PERMESSO_EX_FESTIVITA, TipoAssenza.PERMESSO, TipoAssenza.PERMESSO_ORARIO), "Permessi",
            legge = listOf(SOLO_CONTRATTO),
            contratto = listOf(
                "Ex festività (CCNL art. 29.4): 4 giornate l'anno, non frazionabili; fino a 8 anni di servizio una si può fare a ore.",
                "Permessi per anzianità: dipendono dalla data di assunzione (vedi Guida). Il numero scritto in Impostazioni vale sopra il calcolo.",
                "Permessi a ore (ufficio): si scalano dal monte permessi."
            ),
            fonti = emptyList()),
        Scheda(listOf(TipoAssenza.MALATTIA), "Malattia",
            legge = listOf(
                "Il certificato lo fa il medico e lo manda all'INPS per via telematica: non devi mandarlo tu al datore di lavoro, che lo vede dall'INPS.",
                "Controlla che sul certificato siano giusti i tuoi dati e l'indirizzo dove sei reperibile.",
                "Fasce di reperibilità per la visita di controllo: dalle 10 alle 12 e dalle 17 alle 19, tutti i giorni del certificato, anche sabato, domenica e festivi."
            ),
            contratto = listOf("Periodo massimo conservato (comporto) e trattamento economico: li decide il contratto. Controlla il CCNL."),
            fonti = listOf(INPS_MALATTIA)),
        Scheda(listOf(TipoAssenza.INFORTUNIO), "Infortunio sul lavoro",
            legge = listOf(
                "Avvisa subito il datore di lavoro, anche per lesioni leggere e anche per l'infortunio nel tragitto casa-lavoro.",
                "Dai al datore di lavoro numero del certificato medico, data di rilascio e giorni di prognosi.",
                "Se avvisi in ritardo, perdi l'indennità per i giorni prima di quello in cui il datore lo ha saputo."
            ),
            contratto = listOf("Trattamento economico durante l'assenza: lo decide il contratto."),
            fonti = listOf(INAIL, INAIL_UE)),
        Scheda(listOf(TipoAssenza.LUTTO, TipoAssenza.GRAVE_INFERMITA), "Lutto e grave infermità di un familiare",
            legge = listOf(
                "Per legge: 3 giorni lavorativi pagati l'anno per decesso o grave infermità documentata del coniuge, di un parente fino al 2° grado o del convivente.",
                "Avvisa prima il datore di lavoro dell'evento e dei giorni che userai.",
                "I giorni vanno usati entro 7 giorni dal decesso o dalla scoperta della grave infermità; festivi e giorni non lavorativi non contano.",
                "Per la grave infermità puoi concordare, al posto dei giorni, un modo diverso di lavorare."
            ),
            contratto = listOf("CCNL art. 42: lutto 3 giorni per ogni decesso; grave infermità 3 giorni l'anno. Se il contratto dà di più, vale il contratto."),
            fonti = listOf(L53, DM278),
            limiteAnno = 3, notaLimite = "Il limite di 3 giorni l'anno vale per la grave infermità; per il lutto il contratto dà 3 giorni per ogni decesso."),
        Scheda(listOf(TipoAssenza.MATRIMONIO), "Matrimonio o unione civile",
            legge = listOf(SOLO_CONTRATTO),
            contratto = listOf("CCNL art. 42: 15 giorni di calendario di fila, con preavviso di 15 giorni."),
            fonti = emptyList(), limiteAnno = 15),
        Scheda(listOf(TipoAssenza.DONAZIONE_SANGUE), "Donazione di sangue",
            legge = listOf(
                "Il giorno della donazione puoi stare a casa tutta la giornata, pagata come se lavorassi.",
                "Se non sei idoneo a donare, è pagato solo il tempo servito per i controlli.",
                "Consegna al datore di lavoro l'attestato che ti danno dopo la donazione."
            ),
            contratto = listOf("CCNL art. 43: preavviso di 48 ore."),
            fonti = listOf(SANGUE, L219)),
        Scheda(listOf(TipoAssenza.RIPOSO_SETTIMANALE, TipoAssenza.RIPOSO, TipoAssenza.RECUPERO_FESTIVO,
            TipoAssenza.RECUPERO_FESTIVO_ANTICIPATO, TipoAssenza.RECUPERO_RIPOSO_ANTICIPATO), "Riposi e recuperi",
            legge = listOf(SOLO_CONTRATTO),
            contratto = listOf(
                "AZIENDA art. 17.6: 52 giornate di riposo e 52 giornate libere dal servizio l'anno; riposo settimanale minimo 62 ore di fila.",
                "Recuperi delle festività: scadenze a 30 o 90 giorni secondo il caso (vedi Guida › Recupero delle festività)."
            ),
            fonti = emptyList()),
        Scheda(listOf(TipoAssenza.DISPONIBILITA, TipoAssenza.CHIUSURA_AZIENDALE, TipoAssenza.ALTRO), "Altre giornate",
            legge = listOf(SOLO_CONTRATTO),
            contratto = listOf("Disponibilità: vale 1/5 dell'orario settimanale. Chiusura aziendale: non consuma ferie."),
            fonti = emptyList())
    )

    fun scheda(t: TipoAssenza): Scheda = SCHEDE.first { t in it.tipi }

    /** Giorni per tipo nell'anno indicato. */
    fun conteggio(assenze: List<Assenza>, anno: Int): Map<TipoAssenza, Int> =
        assenze.filter { it.data.year == anno }.groupingBy { it.tipo }.eachCount()

    /** Righe di conteggio di una scheda, con limiti e avvisi quando si superano. */
    fun righe(s: Scheda, assenze: List<Assenza>, anno: Int, imp: Impostazioni): List<String> {
        val c = conteggio(assenze, anno)
        val out = ArrayList<String>()
        s.tipi.forEach { t -> out += "${t.simbolo} ${t.etichetta}: ${c[t] ?: 0} giorni nel $anno" }
        when {
            TipoAssenza.PARENTALE in s.tipi -> {
                val tot = assenze.count { it.tipo == TipoAssenza.PARENTALE }
                out += "In agenda, tutti gli anni: $tot giorni (circa ${"%.1f".format(tot / 30.0)} mesi)."
                if (imp.figli.isEmpty() && imp.parentaliSpettanti > 0) {
                    val presi = c[TipoAssenza.PARENTALE] ?: 0
                    out += "Spettanti nel $anno (Impostazioni): ${imp.parentaliSpettanti}, restano ${(imp.parentaliSpettanti - presi).coerceAtLeast(0)}."
                }
                if (imp.figli.isEmpty() && tot > 180) out += "⚠️ Più di 6 mesi in agenda: controlla i limiti per genitore e per figlio."
            }
            TipoAssenza.GRAVE_INFERMITA in s.tipi -> {
                val gi = c[TipoAssenza.GRAVE_INFERMITA] ?: 0
                if (gi > 3) out += "⚠️ Grave infermità: $gi giorni nel $anno, oltre i 3 previsti dalla legge."
            }
            s.limiteAnno != null -> {
                val n = s.tipi.sumOf { c[it] ?: 0 }
                if (n > s.limiteAnno) out += "⚠️ $n giorni nel $anno, oltre i ${s.limiteAnno} previsti."
            }
            TipoAssenza.PERMESSO_EX_FESTIVITA in s.tipi && imp.permessiSpettanti > 0 -> {
                val n = (c[TipoAssenza.PERMESSO_EX_FESTIVITA] ?: 0) + (c[TipoAssenza.PERMESSO] ?: 0)
                out += "Spettanti (Impostazioni): ${imp.permessiSpettanti}, restano ${(imp.permessiSpettanti - n).coerceAtLeast(0)}."
            }
        }
        if (s.notaLimite.isNotBlank()) out += s.notaLimite
        return out
    }

    /** Periodi di fila di un tipo di assenza, per mostrarli in elenco. */
    fun periodi(assenze: List<Assenza>, tipo: TipoAssenza): List<Pair<LocalDate, LocalDate>> {
        val giorni = assenze.filter { it.tipo == tipo }.map { it.data }.distinct().sorted()
        val out = ArrayList<Pair<LocalDate, LocalDate>>()
        for (g in giorni) {
            val ultimo = out.lastOrNull()
            if (ultimo != null && ultimo.second.plusDays(1) == g) out[out.size - 1] = ultimo.first to g else out += g to g
        }
        return out
    }
}
