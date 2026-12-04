package it.ferromicon

import java.time.LocalDate

/** Una giornata del PDF dei turni che non rispetta una regola del contratto. */
data class GiornataFuoriNorma(val giornata: GiornataDefinita, val gravita: Gravita, val motivi: List<String>) {
    val titolo get() = "${giornata.codice} (${giornata.tipo.sigla}) · ${giornata.turno}, ${giornata.profilo}"
    fun spiegazione(): String = buildString {
        val g = giornata
        append("Orario ${g.inizio}–${g.fine}")
        if (g.lavoroMin > 0) append(", lavoro ${g.lavoroMin / 60} h ${"%02d".format(g.lavoroMin % 60)}'")
        if (g.riposoMin > 0) append(", riposo dopo ${g.riposoMin / 60} h ${"%02d".format(g.riposoMin % 60)}'")
        append(".\n\n")
        append(if (gravita == Gravita.VIOLAZIONE) "Perché è fuori norma:\n" else "Da controllare:\n")
        motivi.forEach { append("• ").append(it).append('\n') }
    }.trim()
}

/** Controlla le giornate del PDF dei turni con le regole Altarail e CCNL già usate per l'agenda. */
object NormeTurni {

    private fun profilo(g: GiornataDefinita) = if (g.profilo.equals("Condotta", true)) Profilo.MACCHINISTA else Profilo.CAPOTRENO

    fun controlla(g: GiornataDefinita): GiornataFuoriNorma? {
        // Data di riferimento: un giorno qualsiasi del tipo giusto (feriale, sabato, festivo).
        val data = when (g.tipo) {
            TipoGiorno.FERIALE -> LocalDate.of(2026, 1, 14)
            TipoGiorno.SABATO -> LocalDate.of(2026, 1, 17)
            TipoGiorno.FESTIVO -> LocalDate.of(2026, 1, 18)
        }
        val s = CalendarioAgente.servizioDa(g, g.codice, data, profilo(g), 0)
        val esiti = RegoleAltarail.verificaTurno(s.turno)
            .filter { it.gravita == Gravita.VIOLAZIONE || it.gravita == Gravita.ATTENZIONE }
            .toMutableList()
        if (g.riposoMin in 1 until 24 * 60) {
            val (minOre, motivo) = RegoleAltarail.minimoRiposoDopo(s.turno)
            val ore = g.riposoMin / 60.0
            when {
                g.riposoMin < 7 * 60 -> esiti += Esito(Gravita.VIOLAZIONE,
                    "Riposo dopo la giornata di ${"%.1f".format(ore)} h: sotto le 7 h, il minimo anche fuori residenza (CCNL SP2 B.3).")
                g.riposoMin < minOre * 60 -> esiti += Esito(Gravita.ATTENZIONE,
                    "Riposo dopo la giornata di ${"%.1f".format(ore)} h: in residenza servono $minOre h $motivo (Altarail art. 17.4). " +
                        "Va bene solo se è un riposo fuori residenza (almeno 7 h).")
            }
        }
        if (esiti.isEmpty()) return null
        val grav = if (esiti.any { it.gravita == Gravita.VIOLAZIONE }) Gravita.VIOLAZIONE else Gravita.ATTENZIONE
        return GiornataFuoriNorma(g, grav, esiti.map { it.messaggio }.distinct())
    }

    /** Tutte le giornate: prima le violazioni, poi quelle da controllare; prima il turno indicato (il proprio). */
    fun controllaTutte(giornate: List<GiornataDefinita>, turnoProprio: String? = null): List<GiornataFuoriNorma> =
        giornate.distinctBy { Triple(it.turno, it.numero, it.tipo) }.mapNotNull { controlla(it) }
            .sortedWith(compareBy({ it.gravita != Gravita.VIOLAZIONE }, { turnoProprio == null || !it.giornata.turno.startsWith(turnoProprio) },
                { it.giornata.turno }, { it.giornata.numero.toIntOrNull() ?: 0 }))
}
