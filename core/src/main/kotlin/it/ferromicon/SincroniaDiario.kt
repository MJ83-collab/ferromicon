package it.ferromicon

/** Porta in agenda la fine reale del servizio letta dai diari, conservando l'orario prescritto. */
object SincroniaDiario {

    data class Modifica(val prima: Servizio, val dopo: Servizio)

    /** Solo i servizi che cambierebbero. [accessoriImpostati] vale se il diario non riporta gli accessori finali. */
    fun modifiche(diario: Diario, dati: Dati, accessoriImpostati: Int): List<Modifica> =
        diario.giorni.filter { it.èServizio }.mapNotNull { g ->
            val ultima = g.attivita.lastOrNull { it.realeArrivo != null } ?: return@mapNotNull null
            val s = dati.servizi.filter { it.turno.inizio.toLocalDate() == g.data && it.turno.profilo != Profilo.UFFICIO }
                .maxByOrNull { it.turno.fine } ?: return@mapNotNull null
            val zero = g.data.atStartOfDay()
            val reale = zero.plusMinutes(ultima.realeArrivo!!.toLong())
            val prescritto = g.finePrescritta?.let { zero.plusMinutes(it.toLong()) }
            // Se l'agenda ha già l'orario reale (servizio creato dal diario) si rimette il prescritto,
            // altrimenti il ritardo verrebbe contato due volte.
            val fine = if (prescritto != null && s.turno.fine == reale && prescritto.isAfter(s.turno.inizio)) prescritto
                else s.turno.fine
            val nuovo = s.copy(
                turno = s.turno.copy(fine = fine),
                arrivoRealeDiario = reale,
                ritardoDiario = g.ritardoFinale ?: 0,
                accessoriFinali = ultima.accessorieArrivo.takeIf { it > 0 } ?: accessoriImpostati
            )
            if (nuovo == s) null else Modifica(s, nuovo)
        }
}
