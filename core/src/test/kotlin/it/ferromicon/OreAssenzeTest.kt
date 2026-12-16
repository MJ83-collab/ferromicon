package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

class OreAssenzeTest {
    private val giorno = LocalDate.of(2027, 3, 10)
    private fun servizio(origine: String, ore: Long = 6) = Servizio(1, Turno(
        giorno.atTime(6, 0), giorno.atTime(6, 0).plusHours(ore).plusMinutes(12), Profilo.CAPOTRENO, 0, 0, false), origineTurno = origine)

    @Test fun ferieSuGiornataDiTurnoPrendeLeOreDelTurno() {
        val d = Rigenera.assenzeSuGiorni(Dati(listOf(servizio("3")), emptyList()), giorno, giorno,
            TipoAssenza.FERIE, "", 10, LocalDateTime.now())
        assertEquals(372, d.assenze.single().minuti)
        assertEquals(0, d.servizi.size)
        assertEquals(1, d.cestino.size)
    }

    @Test fun senzaTurnoRestano736() {
        val d = Rigenera.assenzeSuGiorni(Dati(emptyList(), emptyList()), giorno, giorno, TipoAssenza.FERIE, "", 10, LocalDateTime.now())
        assertEquals(456L, Analisi.minutiAssenza(d.assenze.single(), Profilo.CAPOTRENO))
    }

        @Test fun ufficio736Sempre() {
        val a = Assenza(1, giorno, TipoAssenza.FERIE, "", 372)
        assertEquals(456L, Analisi.minutiAssenza(a, Profilo.UFFICIO))
        assertEquals(372L, Analisi.minutiAssenza(a, Profilo.MACCHINISTA))
    }

    @Test fun riposoNonSostituisceIlServizio() {
        val d = Rigenera.assenzeSuGiorni(Dati(listOf(servizio("3")), emptyList()), giorno, giorno, TipoAssenza.RIPOSO, "", 10, LocalDateTime.now())
        assertEquals(1, d.servizi.size)
    }

    @Test fun contatori() {
        val d = Dati(listOf(servizio("")), listOf(Assenza(2, giorno.plusDays(1), TipoAssenza.FERIE, "", 360),
            Assenza(3, giorno.plusDays(2), TipoAssenza.RIPOSO)),
            Impostazioni(profilo = Profilo.CAPOTRENO))
        val c = Riepilogo.contatori(d, giorno, YearMonth.from(giorno))
        assertEquals(372L + 360, c.settimana)
        assertEquals(372L + 360, c.mese)
        assertEquals(372L + 360, c.anno)
    }
}
