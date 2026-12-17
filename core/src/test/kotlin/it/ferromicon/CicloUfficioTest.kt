package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class CicloUfficioTest {
    private val ap = LocalDate.of(2027, 1, 4)
    private fun lav(e: String, u: String) = GiornataCiclo(LocalTime.parse(e), LocalTime.parse(u))
    // tre giornate di lavoro, poi un riposo
    private val ciclo = CicloUfficio(listOf(lav("08:15", "16:21"), lav("08:15", "16:21"), lav("08:15", "16:21"), GiornataCiclo()), ap)

    @Test fun laGiornataSegueIlCiclo() {
        assertEquals(false, ciclo.giornataIl(ap)!!.riposo)
        assertEquals(true, ciclo.giornataIl(ap.plusDays(3))!!.riposo)
        assertEquals(false, ciclo.giornataIl(ap.plusDays(4))!!.riposo)
    }

    @Test fun primaDellaPartenzaNonCiSonoGiornate() {
        assertNull(ciclo.giornataIl(ap.minusDays(1)))
    }

    @Test fun generaServiziERiposi() {
        val d = CicloUfficioGen.genera(Dati(emptyList(), emptyList()), ciclo, 1L)
        val servizi = d.servizi.filter { it.origineTurno == CicloUfficioGen.ORIGINE }
        val riposi = d.assenze.filter { it.tipo == TipoAssenza.RIPOSO }
        assertEquals(274, servizi.size) // 365 giorni, 91 di riposo
        assertEquals(91, riposi.size)
        assertEquals(LocalDateTime.of(ap, LocalTime.of(8, 15)), servizi.first().turno.inizio)
        assertEquals(LocalDateTime.of(ap, LocalTime.of(16, 21)), servizi.first().turno.fine)
        assertEquals(ciclo, d.impostazioni.cicloUfficio)
    }

    @Test fun ilTurnoAManoRestaEIlGiornoNonSiDoppia() {
        val manuale = Servizio(99, Turno(LocalDateTime.of(ap, LocalTime.of(9, 0)), LocalDateTime.of(ap, LocalTime.of(17, 0)), Profilo.UFFICIO))
        val d = CicloUfficioGen.genera(Dati(listOf(manuale), emptyList()), ciclo, 1L)
        val quelGiorno = d.servizi.filter { it.turno.inizio.toLocalDate() == ap }
        assertEquals(listOf(99L), quelGiorno.map { it.id })
    }
}
