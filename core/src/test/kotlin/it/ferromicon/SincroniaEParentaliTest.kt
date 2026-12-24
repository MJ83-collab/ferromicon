package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

class SincroniaEParentaliTest {
    private val g = LocalDate.of(2026, 3, 2)
    private fun dati(servizi: List<Servizio> = emptyList(), assenze: List<Assenza> = emptyList()) =
        Dati(servizi = servizi, assenze = assenze)
    private fun diario(vararg giorni: GiornoDiario) = Diario("", "", "", "", YearMonth.of(2026, 3), giorni.toList(), null)
    private fun lavoro(d: LocalDate, prescritto: Int, reale: Int) = GiornoDiario(d, "T1", attivita = listOf(
        AttivitaDiario("COND", "1", 325, prescritto, 325, reale, 0, 10)))
    private fun servizio(fine: LocalDateTime) = Servizio(1, Turno(g.atTime(5, 25), fine, Profilo.CAPOTRENO))

    @Test
    fun fineRealeEArrivoPiuAccessoriEIlPrescrittoResta() {
        val d = dati(listOf(servizio(g.atTime(11, 40))))
        val m = SincroniaDiario.modifiche(diario(lavoro(g, 700, 715)), d, 10).single().dopo
        assertEquals(g.atTime(12, 5), m.fineReale)
        assertEquals(g.atTime(11, 40), m.turno.fine)
        assertEquals(g.atTime(11, 55), m.turnoEffettivo().fine)
        assertEquals(0, SincroniaDiario.modifiche(diario(lavoro(g, 700, 715)), dati(listOf(m)), 10).size)
    }

    @Test
    fun ilRitardoNonSiContaDueVolte() {
        val m = SincroniaDiario.modifiche(diario(lavoro(g, 700, 715)), dati(listOf(servizio(g.atTime(11, 55)))), 10).single().dopo
        assertEquals(g.atTime(11, 55), m.turnoEffettivo().fine)
    }

    private fun parentale(d: LocalDate) = Assenza(d.toEpochDay(), d, TipoAssenza.PARENTALE)
    private fun riposo(d: LocalDate) = Assenza(d.toEpochDay(), d, TipoAssenza.RIPOSO)

    @Test
    fun iRiposiRacchiusiContano() {
        val e = ConteggioParentali.calcola(dati(assenze = listOf(parentale(g), riposo(g.plusDays(1)), parentale(g.plusDays(2)))), emptyList())
        assertEquals(listOf(g.plusDays(1)), e.riposi)
        assertEquals(3, e.assenze.count { it.tipo == TipoAssenza.PARENTALE })
    }

    @Test
    fun conIlLavoroInMezzoNonContano() {
        val e = ConteggioParentali.calcola(dati(assenze = listOf(parentale(g), riposo(g.plusDays(1)), parentale(g.plusDays(3)))),
            listOf(diario(lavoro(g.plusDays(2), 700, 700))))
        assertEquals(emptyList<LocalDate>(), e.riposi)
    }

    @Test
    fun meseInteroValeTrenta() {
        val febbraio = (1..28).map { LocalDate.of(2026, 2, it) }
        assertEquals(30, ConteggioParentali.giorniContati(febbraio))
        assertEquals(27, ConteggioParentali.giorniContati(febbraio.drop(1)))
    }
}
