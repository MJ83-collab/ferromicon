package it.ferromicon

/**
 * Guida dell'app: una voce per funzione, cercabile. Va aggiornata a ogni versione:
 * il test GuidaTest fallisce se [VERSIONE] non è quella di app/build.gradle.kts.
 */
object Guida {
    const val VERSIONE = "0.0.99"

    data class Voce(val titolo: String, val dove: String, val testo: String, val parole: String = "")

    val VOCI = listOf(
        Voce("Le mie tessere", "Strumenti › Le mie tessere",
            "Tieni sul telefono CLC, free pass dei familiari e patente PdM, fronte e retro. Si apre con impronta o PIN del telefono; " +
                "le foto sono cifrate e non si possono fare schermate. Tocca la tessera per vederla grande e girarla. Avvisa prima della scadenza. " +
                "È una copia comoda e non sostituisce l'originale. Backup: scegli tu se tenerle solo sul telefono o anche in un file " +
                "protetto da password; il normale backup non le contiene.", "clc free pass carta libera circolazione patente ansfisa documento familiari"),
        Voce("Preferiti del menu", "Menu ☰ oppure scheda Strumenti",
            "Tocca la stella accanto a una funzione per metterla in alto tra i preferiti; toccala di nuovo per toglierla. " +
                "Le sezioni si aprono e si chiudono con un tocco. In alto puoi cercare una funzione per nome.", "stella menu preferiti sezioni"),
        Voce("Agenda", "Home › scheda Agenda",
            "Calendario del mese e elenco di servizi e assenze. Tocca un giorno per vederlo o aggiungere. " +
                "Tocca un servizio per i controlli, tienilo premuto per duplicarlo o salvarlo come preferito.", "calendario mese giorno"),
        Voce("Contatore ore", "Home › Agenda › riquadro Ore",
            "Ore della settimana (lunedì-domenica), del mese e dell'anno. Contano i servizi e le assenze che valgono ore " +
                "(ferie, permessi, malattia, disponibilità). I riposi non contano.", "ore lavorate settimana mese anno monte"),
        Voce("Ore delle assenze", "Agenda › tocca un'assenza › Modifica ore",
            "Capotreno e macchinista: un'assenza su una giornata di turno vale le ore di quella giornata. " +
                "Disponibilità e giorni senza turno: 7:36. Ufficio: sempre 7:36. " +
                "Con \"Modifica ore\" le cambi a mano; un nuovo calendario non le cambia più.", "7:36 ferie permesso disponibilità"),
        Voce("Widget nuovi", "Schermata Home › tieni premuto › Widget › Ferromicon",
            "Prossimo treno: conto alla rovescia alla partenza. Ore lavorate: settimana, mese e anno. " +
                "Ferie e permessi: usati, programmati e da usare. Prossimi 7 giorni: turni, ferie e riposi. " +
                "Ci sono anche Prossimo servizio, Il mio mese, Oggi, Prossimo riposo, Permessi e Ultimo netto. " +
                "Sono aiuti: verifica sempre il turno ufficiale.", "widget home treno partenza conto rovescia ore ferie permessi settimana"),
        Voce("Informazioni e responsabilità", "Impostazioni › Informazioni e responsabilità",
            "L'app non è ufficiale. L'autore non è responsabile di disservizi lavorativi o errori di calcolo: " +
                "verifica sempre le fonti ufficiali.", "disclaimer responsabilità avviso legale"),
        Voce("Tema, colori e testo", "Impostazioni › Tema, Colore principale, Dimensione del testo",
            "Scegli tema (automatico, chiaro, scuro, alto contrasto), colore principale (verde, blu, rosso, arancione, viola) " +
                "e dimensione del testo. Valgono per l'app e per i widget.", "colori tema scuro chiaro contrasto grandezza caratteri testo widget"),
        Voce("Premio biglietti (capotreno)", "Strumenti › Premio biglietti; widget Premio biglietti",
            "Solo profilo capotreno. Con \"Aggiungi un versamento\" scrivi data, totale emesso e premio (se lasci vuoto il premio, " +
                "l'app propone il 25% del totale). Vedi il totale del mese e dell'anno e il confronto con le voci del premio nel " +
                "cedolino importato (1A28, 1A86, 1A87, 1A99). Tocca un versamento per correggerlo o cancellarlo. " +
                "Gli importi sono quelli che scrivi tu: verifica sempre sulle fonti ufficiali.",
            "premio biglietti versamento emessi bordo capotreno 1A86 1A28 1A87 1A99 widget"),
        Voce("Idoneità, visita medica e perdita stipendiale", "Impostazioni › Idoneità; Strumenti › Perdita stipendiale",
            "Impostazioni › Idoneità: segna da quale data sei inidoneo temporaneo (resti capotreno ma lavori in ufficio 08:15-16:21, " +
                "paga fissa senza le voci dei turni), inidoneo definitivo (ufficio/staff, livello B1 senza indennità da capotreno o macchinista) " +
                "o di nuovo idoneo (turni h24). L'infortunio si segna con \"Infortunio in agenda\" e va in agenda come assenza. " +
                "Imposta anche la prossima visita al sanitario: l'app avvisa una settimana prima e il giorno prima, alle 9. " +
                "Strumenti › Perdita stipendiale confronta ogni cedolino dopo l'evento con la media degli ultimi 12 cedolini da idoneo " +
                "(senza tredicesima, quattordicesima, premio, arretrati, rimborsi e indennizzi): sono importi lordi e servono i cedolini già letti.",
            "idoneità inidoneo temporaneo definitivo infortunio visita medica sanitario perdita stipendio cedolini avviso"),
        Voce("Ferie, permessi e festività: cosa dice il contratto", "Agenda › Ferie e permessi; Impostazioni",
            "Il contratto AZIENDA (22/6/2012) rimanda al CCNL Attività Ferroviarie per ferie (art. 20), festività e riposi (art. 19) e permessi (art. 31); " +
                "cambia solo che il 7 dicembre (S. Ambrogio) sostituisce il 29 giugno. " +
                "FERIE (CCNL art. 30): 20 giorni su 5 giorni settimanali (24 su 6), 25 (29) oltre 8 anni di servizio. " +
                "Servono almeno 15 giorni di calendario di fila, di norma tra il 15/6 e il 15/9: l'app ti avvisa se non li hai ancora. " +
                "Le ferie vanno godute nell'anno; quelle non godute si usano entro il 30 settembre dell'anno dopo. " +
                "La malattia sospende le ferie, se avvisi e mandi il certificato. Per il personale di turno una giornata di ferie è di 24 ore libere dal servizio, " +
                "e per riprendere il turno si può spezzare a mezza giornata. " +
                "PERMESSI EX FESTIVITÀ (art. 29.4): 4 giornate l'anno, non frazionabili; fino a 8 anni di servizio una si può fare a ore (7:36 su 5 giorni, 6:20 su 6). " +
                "PERMESSI PER ANZIANITÀ (contratto FS art. 14.1, da verificare per AZIENDA): 3 giornate se in forza all'1/8/2003; altrimenti 1 dall'8° anno, 2 dal 10°, 3 dal 12° " +
                "(metà se l'anzianità si compie nel secondo semestre). L'app li calcola dalla data di assunzione; se scrivi un numero in Impostazioni vale il tuo. " +
                "PERMESSI RETRIBUILI (art. 42, non scalano le ferie): lutto 3 giorni per ogni decesso di coniuge, convivente o parente fino al 2° grado; " +
                "grave infermità documentata degli stessi familiari 3 giorni l'anno; matrimonio o unione civile 15 giorni di calendario di fila, con preavviso di 15 giorni. " +
                "Donazione di sangue (art. 43): giornata intera retribuita, preavviso 48 ore. Si segnano come tipi di assenza in agenda. " +
                "RIPOSI (AZIENDA art. 17.6): 52 giornate di riposo e 52 giornate libere dal servizio l'anno, riposo minimo settimanale 62 ore consecutive con 2 giornate solari complete.",
            "ferie permessi festività contratto ccnl lutto matrimonio grave infermità donazione sangue anzianità 30 settembre quindici giorni continuativi"),
        Voce("Recupero delle festività: scadenze e riposi", "Agenda › Festività",
            "Festa che cade nel tuo turno programmato (art. 29.2.2): riposo entro 30 giorni, che puoi prorogare con richiesta scritta fatta entro i 30; " +
                "se l'azienda non può darlo, ti spetta una giornata di retribuzione in più. " +
                "Festa lavorata per esigenze di servizio (art. 29.2.3): indennità e un riposo entro 90 giorni; se non lo fruisci, si paga come straordinario feriale diurno. " +
                "Festa che coincide con la domenica o con il tuo riposo (art. 29.2.4): un altro riposo entro 90 giorni, o una giornata di retribuzione. " +
                "Festa lavorata che coincide con domenica o riposo (art. 29.2.5): due riposi compensativi. " +
                "Coincidenza parziale (art. 29.2.6): entro 90 giorni una giornata intera se la festa lavorata supera 3 ore, mezza giornata se è di 3 ore o meno. " +
                "Se la festa cade su un riposo di recupero, il recupero va spostato in un altro giorno (art. 29.2.8). " +
                "L'app mostra per ogni festa la scadenza a 90 giorni e, accanto, quella a 30 giorni da usare se la festa era nel tuo turno programmato: " +
                "non sa distinguere i due casi da sola, scegli tu in base al tuo turno.",
            "festività recupero 30 giorni 90 giorni riposo compensativo mezza giornata tre ore domenica"),
        Voce("Badge, agenda e permessi a ore (ufficio)", "Widget Badge; Agenda; Strumenti › Timbrature",
            "Quando timbri entrata e uscita (dal widget Badge o da Timbrature), l'app mette la giornata in agenda con gli orari timbrati. " +
                "Se hai lavorato meno di 7:36, le ore mancanti diventano un «Permesso a ore» con i minuti esatti, scalato dal monte permessi: " +
                "le giornate di ex festività e di anzianità moltiplicate per 7:36. Il cassetto ore conta solo le ore in più. " +
                "Il saldo mostra permessi usati, quando li hai usati e quanti ne restano; lo trovi in Agenda › Ferie e permessi e nei widget. " +
                "Ogni salvataggio ricalcola tutto da zero: se correggi una timbratura vecchia, o cambi gli orari in Impostazioni, permessi e restanti si aggiornano. " +
                "Nella lista «Servizi e assenze» la giornata timbrata mostra entrata, uscita e permesso: tocca la riga per cambiare entrata e uscita. " +
                "Un «Permesso a ore» scritto a mano su un giorno timbrato viene sostituito dal calcolo; su un giorno senza timbratura vale l'ora scritta nella nota. " +
                "Una giornata in cui hai già segnato a mano ferie, malattia o un altro permesso non viene toccata. " +
                "In agenda puoi anche segnare «Recupero festività anticipato» e «Recupero riposo anticipato»: il riposo lo prendi prima, " +
                "e il saldo dei recuperi resta in negativo finché la festività o il riposo non vengono lavorati.",
            "badge timbrature permesso a ore agenda cassetto ore monte permessi recupero anticipato riposo festività antecedente"),
        Voce("Turni in terza (ufficio)", "Strumenti › Turni in terza",
            "Solo profilo ufficio. Imposta il ciclo una volta: quante giornate, quali sono di lavoro (con entrata e uscita) e quali di riposo, e il primo giorno. " +
                "\"Genera in agenda\" crea i servizi e i riposi per un anno. Poi cambi ogni servizio dall'agenda, uno per uno. " +
                "Rigenerando, i turni generati prima vengono sostituiti; dove c'è un servizio inserito a mano, il turno non viene messo. " +
                "\"Dimentica il ciclo\" toglie il ciclo ma non tocca l'agenda.",
            "turni terza ciclo giornate riposo agenda ufficio generazione"),
        Voce("Entrata e uscita, cassetto ore (ufficio)", "Strumenti › Entrata e uscita; widget Badge",
            "Solo profilo ufficio. Tocca \"Badge entrata\" o \"Badge uscita\" (nell'app o nel widget) per memorizzare l'ora. " +
                "L'app calcola a che ora esci e quanto manca. Entrata e uscita si correggono toccando il giorno. " +
                "Nei giorni di permesso retribuito il widget mostra «AG retribuita, non devi timbrare» e i pulsanti non compaiono. " +
                "Orario standard: entrata 08:15, uscita 16:21 (7:36 di lavoro e 30' di pausa). Puoi entrare fino alle 09:15: " +
                "ogni minuto dopo le 08:15 si recupera la sera (entri 08:17, esci 16:23). Se timbri prima delle 08:15 il conto parte dalle 08:15. " +
                "La pausa si toglie solo se resti oltre 6 ore. Se esci prima della fine del turno, la differenza è il permesso del giorno: " +
                "l'app lo mostra nell'elenco e nel widget, insieme alle ore lavorate finora. " +
                "Il cassetto ore somma le ore in più o in meno rispetto all'orario giornaliero; con \"Parametri\" cambi " +
                "orario, pausa, finestra di entrata flessibile e limite. I valori di partenza sono indicativi: controlla il contratto.",
            "badge timbratura entrata uscita cassetto flessibilità ufficio orario pausa permesso 08:15 16:21 09:15"),
        Voce("Abilitazioni: tratte e patente B1", "Strumenti › Abilitazioni",
            "Tratte (capotreno e macchinista): l'abilitazione si perde se non fai la tratta per 365 giorni; il conteggio riparte " +
                "ogni volta che la rifai, andata o ritorno. Un treno conta per una tratta dalle sue fermate reali, " +
                "scaricate da ViaggiaTreno (fonte libera): deve fermare in tutte le stazioni della tratta tra partenza e arrivo. " +
                "Per i treni che ViaggiaTreno non conosce valgono i \"Numeri dei treni\" (es. 24xxx, 25000-25999). In dubbio non conta. L'app guarda i servizi fatti in agenda e li confronta con il turno scaricato: " +
                "ti dice se il turno prevede la tratta prima della scadenza. Tocca una tratta per la data a mano o per cambiare le stazioni. " +
                "Patente B1 (macchinista): imposta la scadenza, e dopo il rinnovo la nuova data. Avvisi 2 mesi, 1 mese e 1 settimana prima.",
            "abilitazione linea tratta 365 patente b1 scadenza rinnovo avviso"),
        Voce("Nuovo servizio", "Agenda › + Servizio", "Inserisci inizio, fine, condotta o scorta, treni. L'app controlla i limiti del contratto."),
        Voce("Nuova assenza o riposo", "Agenda › + Assenza",
            "Scegli il tipo e le date dal-al. Se il giorno ha un servizio da turno, il servizio va nel cestino e l'assenza ne prende le ore.", "ferie malattia permesso riposo"),
        Voce("Sposta un riposo", "Agenda › tocca un riposo", "Sposta il riposo in un altro giorno libero, ad esempio se lavori in straordinario."),
        Voce("Calendario agente", "Strumenti › Calendario agente",
            "Carica i PDF: calendario agenti, turni del personale e rotativo riposi. Tocca \"Genera il mio calendario\" e poi \"Inserisci in agenda\". " +
                "Per la privacy dei colleghi si genera solo il calendario del proprio CID. " +
                "Un nuovo calendario sostituisce i dati generati prima; quelli inseriti a mano restano.", "pdf cid turno scarrucolamento"),
        Voce("Genera riposi dell'anno", "Strumenti › Calendario agente › Genera riposi dell'anno",
            "Scegli l'anno, poi la sequenza A-G oppure un giorno di lavoro e il numero di giornata. Controlli l'anteprima e salvi.", "riposi sequenza rotativo GRS RIP"),
        Voce("Ferie estive e invernali", "Strumenti › Calendario agente › Periodo e ferie",
            "Scegli la lettera estiva: le ferie vanno da riposo a riposo. Ogni giorno di ferie vale le ore della giornata di turno.", "ferie lettera periodo estivo invernale"),
        Voce("Il mio turno", "Strumenti › Il mio turno", "Compila il calendario fino al cambio turno dalle giornate del tuo turno."),
        Voce("Pianifica ferie", "Strumenti › Pianifica ferie", "Trova i periodi più lunghi a casa con meno giorni di ferie."),
        Voce("Servizi preferiti", "Strumenti › Servizi preferiti", "Modelli di servizio da inserire con un tocco."),
        Voce("Turno ciclico", "Strumenti › Turno ciclico", "Scrivi la sequenza (es. Mattina, Notte, R, RS) e genera più settimane."),
        Voce("Importa file", "Strumenti › Importa file", "Zip, .ics, backup o PDF: l'app riconosce il tipo da sola.", "importa pdf ics zip"),
        Voce("Riepilogo", "Home › scheda Riepilogo",
            "Ore riconosciute e monte ore, presenze, condotta o scorta, straordinario, diaria, ferie e permessi residui, stima delle competenze.", "monte ore straordinario competenze"),
        Voce("Riepilogo dell'anno", "Strumenti › Riepilogo dell'anno", "I dati mese per mese."),
        Voce("Recupero festivi", "Strumenti › Recupero festivi", "Festività lavorate da recuperare entro 90 giorni, con avviso."),
        Voce("Giustificativi assenze", "Strumenti › Giustificativi assenze",
            "Giustificativi di assenza. Scegli il mese: l'app compila CID, nome, impianto e le righe dalle assenze " +
                "(ferie A003, permesso giornata A204, festività soppresse A018, chiusura aziendale A004, recupero festivo A813). " +
                "Poi condividi il PDF o aprilo per completarlo e firmarlo. CID, nome e impianto si impostano nelle Impostazioni.",
            "giustificativi assenze permesso a ore"),
        Voce("Cedolini e CU", "Strumenti › Cedolini e CU", "Importa i PDF dei cedolini e delle CU, confrontali e scaricali.", "busta paga cedolino"),
        Voce("Straordinario netto", "Strumenti › Straordinario netto", "Quanto resta in tasca di un'ora di straordinario."),
        Voce("Diario di lavoro", "Strumenti › Diario di lavoro", "Controlla diario, turno e cedolino."),
        Voce("Cartellino SAP", "Strumenti › Cartellino SAP", "Importa il PDF: timbrature e flessibilità."),
        Voce("Residenza lavoro", "Strumenti › Residenza lavoro", "Ore fuori residenza per la diaria."),
        Voce("Welfare aziendale", "Strumenti › Welfare", "Circolari, richieste e scadenze. La guida la carichi tu da un file .json: Importa la guida, Esporta, Cancella."),
        Voce("Scansiona documenti welfare", "Strumenti › Welfare › Scansiona o carica documenti",
            "Fotografa una o più pagine, oppure carica PDF e foto: l'app raddrizza il foglio, legge il testo sul telefono e propone cartella, nome e data. " +
                "Confermi tu, e il PDF va in Welfare › anno › Rimborsi, Sanitari, Scuola e figli o Trasporti e altro, nella cartella del telefono che scegli. " +
                "Le spese possono finire anche in Richieste e scadenze.",
            "scanner scansione fotocamera foto documenti fattura ricevuta scontrino rimborso sanitari pdf"),
        Voce("Assenze: conteggi e regole", "Strumenti › Assenze: conteggi e regole",
            "Per ogni tipo di assenza: giorni nell'anno, limiti e regole d'uso di legge (riassunte da INPS, INAIL, Ministero del Lavoro, Normattiva) " +
                "e del contratto, con i link alle fonti ufficiali. Congedo parentale: aggiungi i figli con la data di nascita e scegli se sei padre, madre o genitore solo per vedere spettanti, usati e residui di ciascuno. Come si contano i giorni (circolare INPS 130 del 23/12/2026, da riassunti di stampa: verifica sul testo ufficiale). Riposi e festivi dentro il periodo di congedo contano come parentale, anche per i turnisti. Il riposo resta fuori solo se rientri davvero al lavoro: ferie, malattia o domande separate da sole non interrompono il periodo. Riposo chiuso da ferie o malattia sia prima sia dopo: non conta come parentale. Il recupero del riposo giornaliero non conta. Due figli senza giorni lavorati in mezzo: è un periodo unico; i riposi intermedi vanno al figlio del periodo precedente, salvo tua diversa indicazione. Un mese intero vale un mese di calendario; le frazioni si sommano e ogni 30 giorni fanno un mese. L'app incrocia agenda e diari: aggiunge i riposi racchiusi tra due giorni parentali senza lavoro in mezzo e conta 30 giorni per un mese intero. In «Diario di bordo», «Sincronizza fine reale» porta in agenda arrivo reale più accessori finali. Se hai inserito dei figli, le assenze «da certificare» (A999) diventano parentale: se è sbagliato correggi a mano. In «Congedo parentale» puoi importare da PDF o TXT, o incollare, la domanda INPS o l'elenco delle richieste. importa la ricevuta o il riepilogo della domanda INPS in PDF " +
                "e i giorni vanno in agenda come Giorno parentale; reimportandola si sincronizza. «Confronta con i cedolini» cerca le voci del congedo nei cedolini " +
                "dello stesso mese e del successivo. Sono un aiuto: verifica sempre le fonti e il tuo contratto.",
            "assenze parentale congedo inps domanda ricevuta limiti regole ferie malattia infortunio lutto cedolini"),
        Voce("Fondi pensione e TFR", "Strumenti › Fondi pensione e TFR", "Stima per confrontare TFR in azienda e fondo pensione, con ipotesi scelte da te. Non è una consulenza: controlla le fonti ufficiali."),
        Voce("Wiki Ferrovia", "Strumenti › Wiki Ferrovia", "Tempi accessori, abbreviazioni, permessi, regole del vademecum. Funziona senza connessione."),
        Voce("Abilitazioni", "Strumenti › Abilitazioni", "Linee e tipi di treno per cui sei abilitato, con avviso di scadenza."),
        Voce("Cerca treno e Cerca CID", "Strumenti › Cerca treno / Cerca CID", "Cronologia di un treno; nome e impianto da un CID."),
        Voce("Orario e Rubrica stazioni", "Strumenti › Orario Azienda / Rubrica stazioni", "Treni e fermate; numeri utili."),
        Voce("Calendario del telefono", "Strumenti › Calendario del telefono", "Scrive l'agenda in Google Calendar o in un calendario del telefono; se vuoi lo tiene aggiornato da solo.", "google calendar ferromicon"),
        Voce("Ferie e permessi per anno", "Strumenti › Ferie e permessi per anno", "Fatti, da confermare, programmati e rimasti; differenze tra diario e agenda. C'è anche il widget.", "ferie perse residue widget"),
        Voce("Leggi file o cartella", "Strumenti › Leggi file o cartella", "Legge insieme cedolini, CU, diari, calendari, turni e rotativo da file o da una cartella.", "importa pdf cartella"),
        Voce("Esporta e importa", "Strumenti › Esporta calendario / Importa calendario / Esporta in CSV / Report e dati",
            "File .ics, CSV, PDF mensile o annuale.", "ics csv excel report"),
        Voce("Backup", "Strumenti › Backup su file / Ripristina / Backup automatici",
            "Salva una copia dei dati, ripristinala, o lascia fare una copia al giorno. Fai un backup prima di ogni aggiornamento.", "copia sicurezza"),
        Voce("Cestino", "Strumenti › Cestino", "Servizi e assenze eliminati di recente: puoi ripristinarli."),
        Voce("Aggiornamenti", "Strumenti › Aggiornamenti", "Controlla se c'è una nuova versione e installala.", "versione nuova"),
        Voce("Avviso nuova versione", "Automatico (Strumenti › Aggiornamenti per spegnerlo)",
            "L'app controlla da sola ogni 12 ore, anche chiusa. Se c'è una versione nuova arriva una notifica: toccala, poi scegli " +
                "\"Scarica e installa\". A ogni apertura dell'app (anche dallo sfondo) controlla se è l'ultima versione e, se non lo è, compare la stessa finestra: se scegli \"Più tardi\" ricompare alla prossima apertura. Serve il permesso notifiche; " +
                "Android chiede sempre di confermare l'installazione.", "notifica aggiornamento versione scarica"),
        Voce("Accesso beta, CID e statistiche", "Prima apertura · Impostazioni › Statistiche",
            "Questa versione beta si usa con il proprio CID (7 cifre) e il consenso alle statistiche. Il CID è cifrato sul telefono: " +
                "all'autore arriva solo un codice cifrato, con aperture, funzioni usate, ricerche nella Guida, profilo, versione, telefono e Android. " +
                "Mai nome, CID, agenda, servizi, ore, assenze, turni, PDF o cedolini. Il CID si controlla sul calendario agenti " +
                "e sull'elenco CID caricati; una volta confermato non si cambia (solo reinstallando). Chi non accetta può salvare un backup dei propri dati.",
            "privacy dati consenso statistica cid beta"),
        Voce("Idoneità (inidoneo temporaneo o definitivo)", "Impostazioni › Idoneità",
            "Tocca \"Inidoneo temporaneo dal…\" e scegli la data: da quel giorno l'app conta come ufficio (7:36). " +
                "Quando torni idoneo tocca \"Di nuovo idoneo dal…\", scegli capotreno o macchinista e la data. " +
                "Se diventa definitiva tocca \"Inidoneo definitivo dal…\": resti ufficio. I mesi passati restano con il profilo di allora. " +
                "Da inidoneo le ferie a lettere (estive e invernali) non valgono: si tolgono dall'agenda e le ferie le metti tu. Poi tocca Salva.",
            "inidoneo idoneo inidoneità idoneità ufficio profilo"),
        Voce("Impostazioni", "Home › Impostazioni", "Profilo (capotreno, macchinista, ufficio), CID, nome, impianto, livello, ferie e permessi spettanti.", "cid profilo impianto")
    )

    /** Voci che contengono tutte le parole cercate (titolo, posizione, testo e parole chiave). */
    fun cerca(testo: String): List<Voce> {
        fun n(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        val parole = n(testo).split(Regex("\\s+")).filter { it.isNotEmpty() }
        val ordine = java.text.Collator.getInstance(java.util.Locale.ITALIAN)
        val voci = VOCI.sortedWith { a, b -> ordine.compare(a.titolo, b.titolo) }
        if (parole.isEmpty()) return voci
        return voci.filter { v -> val t = n(v.titolo + " " + v.dove + " " + v.testo + " " + v.parole); parole.all { it in t } }
    }
}
