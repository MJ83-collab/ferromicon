package it.ferromicon

import java.time.LocalDate

/** Sostituzione in agenda dei dati generati in automatico, senza toccare quelli inseriti a mano. */
object Rigenera {

    /** Nota aggiunta quando l'utente cambia a mano le ore di un'assenza: da lì in poi resta sua. */
    const val ORE_A_MANO = "ore modificate a mano"

    /** Vero se l'assenza è stata creata da un calendario o da un turno, non dall'utente. */
    fun generata(a: Assenza): Boolean = !a.note.contains(ORE_A_MANO) && (
        a.note == "turno" || a.note.startsWith("turno ") ||
            a.note.startsWith("Estivo ") || a.note.startsWith("Invernale"))

    /**
     * Nuovo calendario agenti: da [da] in poi toglie tutto ciò che era stato generato
     * (anche nei giorni che il nuovo calendario lascia vuoti) e mette i dati nuovi.
     */
    fun calendario(d: Dati, servizi: List<Servizio>, assenze: List<Assenza>, da: LocalDate): Dati {
        val tengoS = d.servizi.filterNot { it.origineTurno.isNotEmpty() && !it.turno.inizio.toLocalDate().isBefore(da) }
        val tengoA = d.assenze.filterNot { generata(it) && !it.data.isBefore(da) }
        val occupati = tengoS.filter { it.origineTurno.isEmpty() }.map { it.turno.inizio.toLocalDate() }.toSet() +
            tengoA.map { it.data }
        val spostati = spostati(tengoA)
        return d.copy(
            servizi = (tengoS + servizi.filter { it.turno.inizio.toLocalDate() !in occupati })
                .sortedBy { it.turno.inizio },
            assenze = (tengoA + assenze.filter { it.data !in occupati && !(it.tipo.riposo && it.data in spostati) })
                .sortedBy { it.data }
        )
    }

    /** Date da cui l'utente ha spostato a mano un riposo: lì il riposo non va rimesso. */
    private fun spostati(assenze: List<Assenza>): Set<LocalDate> =
        assenze.mapNotNull { a ->
            if (a.note.startsWith("spostato dal "))
                runCatching { LocalDate.parse(a.note.removePrefix("spostato dal ")) }.getOrNull()
            else null
        }.toSet()

    private fun minutiServizio(s: Servizio) = java.time.Duration.between(s.turno.inizio, s.turno.fine).toMinutes().toInt()

    /**
     * Assenza su uno o più giorni. Se il giorno ha un servizio assegnato dal turno e l'assenza vale ore,
     * l'assenza prende le ore di quella giornata e il servizio va nel cestino (non si contano due volte).
     */
    fun assenzeSuGiorni(d: Dati, da: LocalDate, a: LocalDate, tipo: TipoAssenza, note: String, idIniziale: Long,
                        adesso: java.time.LocalDateTime): Dati {
        val giorni = generateSequence(da) { it.plusDays(1) }.takeWhile { !it.isAfter(a) }.toList()
        val vale = Analisi.valorizzata(Assenza(0, da, tipo))
        var dati = d
        var id = idIniziale
        val nuove = giorni.map { g ->
            val previsti = if (vale) d.servizi.filter { it.origineTurno.isNotEmpty() && it.turno.inizio.toLocalDate() == g } else emptyList()
            previsti.forEach { dati = dati.eliminaServizio(it.id, adesso) }
            Assenza(id++, g, tipo, note, previsti.sumOf { minutiServizio(it) })
        }
        return dati.copy(assenze = dati.assenze.filterNot { it.data in giorni } + nuove)
    }

    /** Legge ore scritte come "6:12", "6.12" o "612". Null se non valide. */
    fun leggiOre(t: String): Int? {
        val s = t.trim().replace('.', ':').replace(',', ':')
        val (h, m) = when {
            ':' in s -> s.substringBefore(':') to s.substringAfter(':')
            s.length in 3..4 -> s.dropLast(2) to s.takeLast(2)
            else -> s to "0"
        }
        val ore = h.toIntOrNull() ?: return null
        val min = m.toIntOrNull() ?: return null
        if (ore !in 0..23 || min !in 0..59 || ore * 60 + min == 0) return null
        return ore * 60 + min
    }

    /** Cambia a mano le ore di un'assenza: un nuovo calendario non la sovrascrive più. */
    fun oreAMano(d: Dati, id: Long, minuti: Int): Dati = d.copy(assenze = d.assenze.map { a ->
        if (a.id != id) a else a.copy(minuti = minuti,
            note = if (a.note.contains(ORE_A_MANO)) a.note else listOf(a.note, ORE_A_MANO).filter { it.isNotBlank() }.joinToString(" · "))
    })

    /** Ferie a lettere (estive e invernali) generate dal calendario agenti. */
    fun feriaProgrammata(a: Assenza) = a.tipo == TipoAssenza.FERIE &&
        (a.note.startsWith("Estivo ") || a.note.startsWith("Invernale")) && !a.note.contains(ORE_A_MANO)

    /** Da inidoneo (ufficio) le ferie a lettere non valgono: si tolgono dall'agenda nei giorni da ufficio. */
    fun togliFerieDaInidoneo(d: Dati): Dati = d.copy(assenze = d.assenze.filterNot {
        feriaProgrammata(it) && d.impostazioni.profiloIl(it.data) == Profilo.UFFICIO
    })

    /** Riposi (GRS e RIP) di un anno per la sequenza A–G. */
    fun riposiAnno(sequenza: Char, anno: Int): List<Pair<LocalDate, TipoAssenza>> =
        generateSequence(LocalDate.of(anno, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == anno }
            .mapNotNull {
                when (CalendarioRiposi.codice(sequenza, it)) {
                    "GRS" -> it to TipoAssenza.RIPOSO_SETTIMANALE
                    "RIP" -> it to TipoAssenza.RIPOSO
                    else -> null
                }
            }.toList()

    /**
     * Sequenza ricavata da un giorno di lavoro di cui si conosce il numero di giornata
     * (quello del proprio turno). Conta la posizione nel blocco di 5: 1, 6, 11 e 16 sono uguali.
     */
    fun sequenzaDa(giorno: LocalDate, giornata: Int): Char? {
        if (giornata < 1) return null
        val posizione = ((giornata - 1) % 5 + 1).toString()
        return "ABCDEFG".firstOrNull { CalendarioRiposi.codice(it, giorno) == posizione }
    }

    /**
     * Mette in agenda i riposi dell'anno. Nei giorni di lavoro toglie i vecchi riposi generati.
     * Prima di [oggi] riempie solo i giorni vuoti: lo storico non si tocca.
     */
    fun riposi(d: Dati, sequenza: Char, anno: Int, oggi: LocalDate, idIniziale: Long): Dati {
        val nuovi = riposiAnno(sequenza, anno).toMap()
        fun futuro(g: LocalDate) = g.year == anno && !g.isBefore(oggi)
        val tengoA = d.assenze.filterNot { futuro(it.data) && generata(it) && (it.tipo.riposo || it.data in nuovi) }
        val tengoS = d.servizi.filterNot {
            val g = it.turno.inizio.toLocalDate()
            futuro(g) && g in nuovi && it.origineTurno.isNotEmpty()
        }
        val occupati = tengoA.map { it.data }.toSet() + tengoS.map { it.turno.inizio.toLocalDate() }
        val spostati = spostati(tengoA)
        var id = idIniziale
        val aggiunte = nuovi.filterKeys { it !in occupati && it !in spostati }
            .map { (g, t) -> Assenza(id++, g, t, "turno") }
        return d.copy(servizi = tengoS, assenze = (tengoA + aggiunte).sortedBy { it.data })
    }
}
