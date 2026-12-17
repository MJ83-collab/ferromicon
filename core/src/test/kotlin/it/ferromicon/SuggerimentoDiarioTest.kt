package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class SuggerimentoDiarioTest {
    private val servizio = AttivitaDiario(tipo = "TRENO", treno = "R1", prescrittoPartenza = 480, prescrittoArrivo = 600)

    /** Un mese con [servizi] giornate di servizio e il resto di riposo. */
    private fun mese(ym: YearMonth, servizi: Int) = Diario(
        matricola = "0", agente = "", settore = "Scorta", residenza = "", mese = ym,
        giorni = (1..ym.lengthOfMonth()).map { g ->
            val d = ym.atDay(g)
            if (g <= servizi) GiornoDiario(d, "VA001", attivita = listOf(servizio))
            else GiornoDiario(d, "RS", descrizione = "riposo")
        })

    @Test fun proponeIlMeseConPochiServiziDopoUnMesePieno() {
        val diari = listOf(mese(YearMonth.of(2026, 3), 20), mese(YearMonth.of(2026, 4), 2))
        val p = SuggerimentoIdoneita.daDiari(diari, emptyList())!!
        assertEquals(LocalDate.of(2026, 4, 1), p.dal)
        assertEquals("diario", p.fonte)
    }

    @Test fun nienteSeIMesiSonoTuttiPieniOTuttiVuoti() {
        assertNull(SuggerimentoIdoneita.daDiari(listOf(mese(YearMonth.of(2026, 3), 20), mese(YearMonth.of(2026, 4), 18)), emptyList()))
        assertNull(SuggerimentoIdoneita.daDiari(listOf(mese(YearMonth.of(2026, 3), 1), mese(YearMonth.of(2026, 4), 0)), emptyList()))
    }

    @Test fun nienteSeGiaRegistratoNelMese() {
        val diari = listOf(mese(YearMonth.of(2026, 3), 20), mese(YearMonth.of(2026, 4), 2))
        val cambi = listOf(CambioProfilo(LocalDate.of(2026, 4, 15), Profilo.UFFICIO, "x", StatoIdoneita.INIDONEO_TEMPORANEO))
        assertNull(SuggerimentoIdoneita.daDiari(diari, cambi))
    }
}
