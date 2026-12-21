package it.ferromicon

import java.time.LocalDate
import java.time.Month

/** Saldo annuo di ferie, permessi e recuperi festivi. */
data class SaldoFerie(
    val anno: Int,
    val ferieSpettanti: Int,
    val ferieAnnoPrecedente: Int,
    val ferieGodute: Int,
    val permessiExFestivitaSpettanti: Int,
    val permessiExFestivitaGoduti: Int,
    val permessiAggiuntivi: Int,
    val altriPermessiGoduti: Int,
    /** Permessi retribuiti del CCNL già usati nell'anno (art. 42, 43). */
    val lutto: Int = 0,
    val graveInfermita: Int = 0,
    val matrimonio: Int = 0,
    val donazioneSangue: Int = 0,
    val recuperiFestiviMaturati: Double,
    val recuperiFestiviGoduti: Int,
    /** Permessi a ore (dal badge): giorno e minuti di ognuno, dal più vecchio. */
    val permessiOrari: List<Pair<LocalDate, Int>> = emptyList(),
    /** Monte permessi dell'anno in minuti: (ex festività + anzianità) giornate x orario giornaliero. */
    val monteMinuti: Int = 0,
    /** Minuti già usati: permessi a giornata x orario giornaliero + permessi a ore. */
    val usatiMinuti: Int = 0,
    val note: List<String>
) {
    val ferieResidue get() = ferieSpettanti + ferieAnnoPrecedente - ferieGodute
    val permessiExFestivitaResidui get() = permessiExFestivitaSpettanti - permessiExFestivitaGoduti
    val permessiAggiuntiviResidui get() = permessiAggiuntivi - altriPermessiGoduti
    /** Permessi che restano, in minuti; negativo se si è oltre il monte. */
    val permessiRimanentiMinuti get() = monteMinuti - usatiMinuti
    val permessiOrariMinuti get() = permessiOrari.sumOf { it.second }
    val recuperiFestiviResidui get() = recuperiFestiviMaturati - recuperiFestiviGoduti
}

object Ferie {

    /**
     * Mesi di servizio nell'anno (art. 30.1): nell'anno di assunzione si contano
     * i mesi da lavorare, considerando intero il mese con più di 15 giorni.
     */
    fun mesiNellAnno(assunzione: LocalDate?, anno: Int): Int {
        if (assunzione == null || assunzione.year < anno) return 12
        if (assunzione.year > anno) return 0
        val giorniPrimoMese = assunzione.lengthOfMonth() - assunzione.dayOfMonth + 1
        return (12 - assunzione.monthValue) + if (giorniPrimoMese > 15) 1 else 0
    }

    /** Più di 8 anni di servizio entro la fine dell'anno (art. 30.1.b, interpretazione dell'app). */
    fun oltreOttoAnni(assunzione: LocalDate?, anno: Int): Boolean =
        assunzione != null && assunzione.plusYears(8).isBefore(LocalDate.of(anno, Month.DECEMBER, 31))

    /** Giornate di ferie spettanti nell'anno (CCNL 2025, art. 30.1). */
    fun ferieAnnue(imp: Impostazioni, anno: Int): Int {
        val oltre8 = oltreOttoAnni(imp.dataAssunzione, anno)
        val base = when {
            oltre8 && imp.orarioSuSeiGiorni -> 29
            oltre8 -> 25
            imp.orarioSuSeiGiorni -> 24
            else -> 20
        }
        return Math.round(base * mesiNellAnno(imp.dataAssunzione, anno) / 12.0).toInt()
    }

    /** Permessi per festività soppresse: 4 l'anno, in proporzione ai mesi (art. 29.4). */
    fun permessiExFestivita(imp: Impostazioni, anno: Int): Int =
        Math.round(4 * mesiNellAnno(imp.dataAssunzione, anno) / 12.0).toInt()

    /**
     * Permessi annui per anzianità (contratto aziendale FS 22/5/2025, art. 14.1, da verificare per AZIENDA):
     * 3 giornate se già in forza all'1/8/2003; altrimenti 1 dal compimento dell'8° anno di servizio,
     * 2 dal 10°, 3 dal 12°. Nell'anno in cui si compie l'anzianità valgono per intero se il compimento è nel
     * 1° semestre, a metà se nel 2°. Ritorna giornate (può finire con 0,5).
     */
    fun permessiAnzianita(assunzione: LocalDate?, anno: Int): Double {
        if (assunzione == null) return 0.0
        if (assunzione.isBefore(LocalDate.of(2003, Month.AUGUST, 1))) return 3.0
        var tot = 0.0
        for (anni in intArrayOf(8, 10, 12)) {
            val compimento = assunzione.plusYears(anni.toLong())
            tot += when {
                compimento.year < anno -> 1.0
                compimento.year == anno -> if (compimento.monthValue <= 6) 1.0 else 0.5
                else -> 0.0
            }
        }
        return tot
    }

    /** Giornate massime l'anno per grave infermità documentata di un familiare (CCNL art. 42.2.b). */
    const val GRAVE_INFERMITA_ANNUE = 3

    /** Giornate per ogni decesso di un familiare (CCNL art. 42.2.a). */
    const val GIORNI_LUTTO = 3

    /** Giornate di calendario consecutive per matrimonio o unione civile (CCNL art. 42.2.c). */
    const val GIORNI_MATRIMONIO = 15

    /** Ferie continuative: almeno 15 giorni di calendario, di norma tra il 15 giugno e il 15 settembre (CCNL art. 30.2). */
    const val GIORNI_FERIE_CONTINUATIVE = 15

    /**
     * Più lunga serie di giorni di calendario consecutivi di ferie (con riposi e permessi in mezzo) che tocca
     * la finestra 15/6-15/9 dell'anno. La serie deve contenere almeno un giorno di ferie.
     */
    fun ferieContinuative(assenze: List<Assenza>, anno: Int): Int {
        val ammessi = setOf(TipoAssenza.FERIE, TipoAssenza.RIPOSO_SETTIMANALE, TipoAssenza.RIPOSO,
            TipoAssenza.PERMESSO_EX_FESTIVITA, TipoAssenza.RECUPERO_FESTIVO,
            TipoAssenza.RECUPERO_FESTIVO_ANTICIPATO, TipoAssenza.RECUPERO_RIPOSO_ANTICIPATO)
        val giorni = assenze.filter { it.tipo in ammessi }.associateBy { it.data }
        val inizio = LocalDate.of(anno, Month.JUNE, 15)
        val fine = LocalDate.of(anno, Month.SEPTEMBER, 15)
        var migliore = 0
        var d = inizio.minusDays(40)
        val limite = fine.plusDays(40)
        var serie = 0
        var conFerie = false
        var tocca = false
        while (!d.isAfter(limite)) {
            val a = giorni[d]
            if (a != null) {
                serie++
                if (a.tipo == TipoAssenza.FERIE) conFerie = true
                if (!d.isBefore(inizio) && !d.isAfter(fine)) tocca = true
            } else {
                if (conFerie && tocca) migliore = maxOf(migliore, serie)
                serie = 0; conFerie = false; tocca = false
            }
            d = d.plusDays(1)
        }
        if (conFerie && tocca) migliore = maxOf(migliore, serie)
        return migliore
    }

    /**
     * Recuperi maturati per festività lavorate (CCNL art. 29.2.3 e 29.2.6):
     * una giornata se la prestazione nel festivo supera 3 h, mezza giornata altrimenti.
     */
    fun recuperiFestivi(servizi: List<Servizio>, anno: Int): Double {
        val minutiPerFestivo = mutableMapOf<LocalDate, Long>()
        servizi.forEach { s ->
            Competenze.minutiPerGiorno(s.turno.inizio, s.turno.fine).forEach { (giorno, minuti) ->
                if (giorno.year == anno && Festivi.èFestivoContrattuale(giorno))
                    minutiPerFestivo.merge(giorno, minuti, Long::plus)
            }
        }
        return minutiPerFestivo.values.sumOf { if (it > 3 * 60) 1.0 else 0.5 }
    }

    /** Riposi settimanali caduti in un festivo: un'altra giornata di riposo entro 90 giorni (art. 29.2.4). */
    fun riposiSuFestivi(assenze: List<Assenza>, anno: Int): Int = assenze.count {
        it.data.year == anno && it.tipo == TipoAssenza.RIPOSO_SETTIMANALE && Festivi.èFestivoContrattuale(it.data)
    }

    fun saldo(dati: Dati, anno: Int, finoAl: LocalDate = LocalDate.of(anno, Month.DECEMBER, 31)): SaldoFerie {
        val imp = dati.impostazioni
        val assenze = dati.assenze.filter { it.data.year == anno && !it.data.isAfter(finoAl) }
        fun conta(tipo: TipoAssenza) = assenze.count { it.tipo == tipo }
        val servizi = dati.servizi.filter { !it.turno.inizio.toLocalDate().isAfter(finoAl) }

        val note = mutableListOf<String>()
        if (imp.dataAssunzione == null)
            note += "Data di assunzione non impostata: ferie calcolate come anno intero e anzianità fino a 8 anni."
        if (imp.ferieResidueAnnoPrecedente > 0 && !finoAl.isBefore(LocalDate.of(anno, Month.SEPTEMBER, 30)))
            note += "Le ferie dell'anno precedente vanno godute entro il 30 settembre (art. 30.4)."
        note += "Le ferie si contano a giornata intera; la mezza giornata (per riprendere il turno, art. 30.9) si segna a mano."
        val anz = permessiAnzianita(imp.dataAssunzione, anno)
        if (imp.permessiAggiuntivi == 0 && anz > 0)
            note += "Permessi per anzianità: ${if (anz % 1.0 == 0.0) anz.toInt().toString() else "%.1f".format(anz)} giornate " +
                "(contratto FS art. 14.1: da verificare per AZIENDA sul cedolino). Se non valgono per te, mettili a 0 in Impostazioni."
        val oggi = LocalDate.now()
        if (anno == oggi.year && !oggi.isAfter(LocalDate.of(anno, Month.SEPTEMBER, 15)) && imp.profiloIl(oggi) != Profilo.UFFICIO) {
            val c = ferieContinuative(dati.assenze, anno)
            if (c < GIORNI_FERIE_CONTINUATIVE)
                note += "Ferie continuative: servono almeno $GIORNI_FERIE_CONTINUATIVE giorni di calendario tra il 15 giugno e il 15 settembre " +
                    "(art. 30.2); ora ne hai $c."
        }
        val gi = conta(TipoAssenza.GRAVE_INFERMITA)
        if (gi > GRAVE_INFERMITA_ANNUE)
            note += "Grave infermità familiare: $gi giornate, il massimo è $GRAVE_INFERMITA_ANNUE l'anno (art. 42.2.b)."

        val orarioGiorno = imp.ufficio.orarioMinuti
        val aOre = assenze.filter { it.tipo == TipoAssenza.PERMESSO_ORARIO && BadgeAgenda.minutiPermesso(it) > 0 }.sortedBy { it.data }
        val spettantiPermessi = permessiExFestivita(imp, anno) +
            (if (imp.permessiAggiuntivi > 0) imp.permessiAggiuntivi else permessiAnzianita(imp.dataAssunzione, anno).toInt())
        val giorniUsati = conta(TipoAssenza.PERMESSO_EX_FESTIVITA) + conta(TipoAssenza.PERMESSO)
        if (aOre.isNotEmpty() && spettantiPermessi * orarioGiorno - giorniUsati * orarioGiorno - aOre.sumOf { BadgeAgenda.minutiPermesso(it) } < 0)
            note += "Hai usato più permessi del monte dell'anno: controlla con l'azienda."

        return SaldoFerie(
            anno = anno,
            ferieSpettanti = ferieAnnue(imp, anno),
            ferieAnnoPrecedente = imp.ferieResidueAnnoPrecedente,
            ferieGodute = conta(TipoAssenza.FERIE),
            permessiExFestivitaSpettanti = permessiExFestivita(imp, anno),
            permessiExFestivitaGoduti = conta(TipoAssenza.PERMESSO_EX_FESTIVITA),
            permessiAggiuntivi = if (imp.permessiAggiuntivi > 0) imp.permessiAggiuntivi else permessiAnzianita(imp.dataAssunzione, anno).toInt(),
            altriPermessiGoduti = conta(TipoAssenza.PERMESSO),
            permessiOrari = aOre.map { it.data to BadgeAgenda.minutiPermesso(it) },
            monteMinuti = spettantiPermessi * orarioGiorno,
            usatiMinuti = giorniUsati * orarioGiorno + aOre.sumOf { BadgeAgenda.minutiPermesso(it) },
            lutto = conta(TipoAssenza.LUTTO),
            graveInfermita = conta(TipoAssenza.GRAVE_INFERMITA),
            matrimonio = conta(TipoAssenza.MATRIMONIO),
            donazioneSangue = conta(TipoAssenza.DONAZIONE_SANGUE),
            recuperiFestiviMaturati = recuperiFestivi(servizi, anno) + riposiSuFestivi(assenze, anno),
            recuperiFestiviGoduti = conta(TipoAssenza.RECUPERO_FESTIVO) + conta(TipoAssenza.RECUPERO_FESTIVO_ANTICIPATO),
            note = note
        )
    }
}
