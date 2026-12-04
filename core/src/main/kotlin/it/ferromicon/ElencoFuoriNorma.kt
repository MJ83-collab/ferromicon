package it.ferromicon

/** Elenco completo dei fuori norma in CSV (separatore ';', si apre con Excel). */
object ElencoFuoriNorma {
    private fun c(s: String) = "\"" + s.replace("\"", "\"\"").replace("\n", " ") + "\""

    fun csv(strisce: List<StrisciaFuoriNorma>, giornate: List<GiornataFuoriNorma>): String = buildString {
        appendLine(listOf("Tipo", "Gravità", "Turno/impianto", "Profilo", "Giornata o agente", "Giorni", "Orario", "Lavoro", "Riposo dopo", "Motivo e norma").joinToString(";") { c(it) })
        for (g in giornate) {
            val d = g.giornata
            val gr = if (g.gravita == Gravita.VIOLAZIONE) "Fuori norma" else "Da controllare"
            for (m in g.motivi) appendLine(listOf("Giornata di turno", gr, d.turno, d.profilo, d.codice, d.tipo.sigla,
                "${d.inizio}-${d.fine}", "%d:%02d".format(d.lavoroMin / 60, d.lavoroMin % 60),
                if (d.riposoMin > 0) "%d:%02d".format(d.riposoMin / 60, d.riposoMin % 60) else "", m).joinToString(";") { c(it) })
        }
        for (s in strisce) appendLine(listOf("Striscia lavorativa", "Fuori norma", s.turno, s.profilo, "${s.agente.nome} (CID ${s.agente.cid})",
            "${s.dal} - ${s.al}", "", "${s.giorni} giorni di fila", "",
            "Oltre ${NormeCalendario.MAX_LAVORO} giornate di lavoro tra due riposi (D.Lgs. 66/2003 art. 9; Altarail art. 17.6.2)").joinToString(";") { c(it) })
        if (strisce.isEmpty() && giornate.isEmpty()) appendLine(c("Nessun fuori norma trovato."))
    }
}
