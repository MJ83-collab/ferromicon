package it.ferromicon

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Giornate d'ufficio future da mostrare nel calendario del telefono: da lunedì a venerdì orario d'ufficio,
 * sabato e domenica riposo; con i turni in terza vale il ciclo, weekend compresi. L'agenda non cambia.
 */
object UfficioFuturo {

    const val NOTA = "previsto ufficio"
    private const val BASE = 8_000_000_000_000L

    /** Fino al 31 dicembre, ma almeno [MINIMO_GIORNI] giorni avanti. */
    private const val MINIMO_GIORNI = 90L

    fun orizzonte(oggi: LocalDate): LocalDate =
        maxOf(LocalDate.of(oggi.year, 12, 31), oggi.plusDays(MINIMO_GIORNI))

    /** Aggiunge le giornate che mancano da [oggi] a [fino]. I giorni già in agenda restano come sono. */
    fun completa(dati: Dati, oggi: LocalDate, fino: LocalDate = orizzonte(oggi)): Dati {
        val occupati = dati.assenze.map { it.data }.toHashSet()
        dati.servizi.forEach { occupati += it.turno.inizio.toLocalDate() }
        val servizi = mutableListOf<Servizio>()
        val assenze = mutableListOf<Assenza>()
        var g = oggi
        while (!g.isAfter(fino)) {
            val giorno = g
            g = g.plusDays(1)
            if (giorno in occupati || dati.impostazioni.profiloIl(giorno) != Profilo.UFFICIO) continue
            val id = BASE + giorno.toEpochDay()
            val ciclo = dati.impostazioni.cicloUfficio?.giornataIl(giorno)
            if (ciclo != null) {
                if (ciclo.riposo) assenze += Assenza(id, giorno, TipoAssenza.RIPOSO, NOTA)
                else servizi += Servizio(id, Turno(giorno.atTime(ciclo.entrata!!), giorno.atTime(ciclo.uscita!!), Profilo.UFFICIO),
                    note = NOTA, origineTurno = CicloUfficioGen.ORIGINE)
            } else if (giorno.dayOfWeek == DayOfWeek.SATURDAY || giorno.dayOfWeek == DayOfWeek.SUNDAY) {
                assenze += Assenza(id, giorno, TipoAssenza.RIPOSO, NOTA)
            } else if (!Festivi.èFestivo(giorno)) {
                servizi += ControlloDiario.servizioUfficio(giorno, dati, id).copy(note = NOTA)
            }
        }
        return dati.copy(servizi = dati.servizi + servizi, assenze = dati.assenze + assenze)
    }
}
