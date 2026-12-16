package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CassettoTest {
    private val p = ParametriUfficio()
    private val g = LocalDate.of(2027, 3, 10)
    private fun t(giorno: Int, e: String?, u: String?) =
        Timbratura(g.withDayOfMonth(giorno), e?.let { LocalTime.parse(it) }, u?.let { LocalTime.parse(it) })

    @Test fun giornataNormaleVaAZero() {
        assertEquals(456, Cassetto.lavorati(t(10, "08:00", "16:06"), p))
        assertEquals(0, Cassetto.saldoGiorno(t(10, "08:00", "16:06"), p))
    }

    @Test fun oreInPiuEInMeno() {
        assertEquals(24, Cassetto.saldoGiorno(t(10, "08:00", "16:30"), p))
        assertEquals(-36, Cassetto.saldoGiorno(t(10, "08:00", "15:30"), p))
    }

    @Test fun incompletaNonConta() {
        assertNull(Cassetto.saldoGiorno(t(10, "08:00", null), p))
        assertNull(Cassetto.saldoGiorno(t(10, null, "16:00"), p))
        assertNull(Cassetto.saldoGiorno(t(10, "16:00", "08:00"), p))
        assertEquals(0, Cassetto.saldo(listOf(t(10, "08:00", null)), p))
    }

    @Test fun presenzaBrevePauseNonDetratta() {
        assertEquals(240, Cassetto.lavorati(t(10, "08:00", "12:00"), p))
    }

    @Test fun saldoSommaIGiorni() {
        val l = listOf(t(10, "08:00", "16:30"), t(11, "08:00", "15:30"), t(12, "08:00", "16:36"))
        assertEquals(24 - 36 + 30, Cassetto.saldo(l, p))
        assertEquals(24 - 36, Cassetto.saldo(l, p, g.withDayOfMonth(11)))
    }

    @Test fun limiteDelCassetto() {
        val q = p.copy(limiteCassettoMinuti = 60)
        val l = (1..5).map { t(it, "08:00", "17:06") } // +60 al giorno
        assertEquals(60, Cassetto.saldo(l, q))
    }

    @Test fun uscite() {
        assertEquals(LocalTime.of(16, 6), Cassetto.uscitaOrdinaria(LocalTime.of(8, 0), p))
        assertEquals(LocalTime.of(15, 6), Cassetto.uscitaConCassetto(LocalTime.of(8, 0), p, 60))
        assertEquals(LocalTime.of(17, 6), Cassetto.uscitaConCassetto(LocalTime.of(8, 0), p, -60))
        // mai sotto la metà dell'orario
        assertEquals(LocalTime.of(12, 18), Cassetto.uscitaConCassetto(LocalTime.of(8, 0), p, 9999))
    }

    @Test fun finestraEntrata() {
        assertTrue(Cassetto.entrataInFinestra(LocalTime.of(8, 0), p))
        assertTrue(!Cassetto.entrataInFinestra(LocalTime.of(9, 30), p))
    }

    @Test fun testoSaldo() {
        assertEquals("+1:05", Cassetto.testo(65))
        assertEquals("-0:20", Cassetto.testo(-20))
    }

    @Test fun statoWidget() {
        val oggi = g
        val ieri = Timbratura(oggi.minusDays(1), LocalTime.of(8, 0), LocalTime.of(16, 36)) // +30
        assertEquals("Non hai timbrato", Cassetto.stato(oggi, LocalTime.of(7, 0), emptyList(), p).titolo)
        val dentro = Cassetto.stato(oggi, LocalTime.of(12, 0), listOf(ieri, Timbratura(oggi, LocalTime.of(8, 0))), p)
        assertEquals("Esci alle 16:06", dentro.titolo)
        assertTrue(dentro.dettaglio.contains("mancano 4:06"))
        assertTrue(dentro.dettaglio.contains("con il cassetto dalle 15:36"))
        val fatto = Cassetto.stato(oggi, LocalTime.of(17, 0), listOf(ieri, Timbratura(oggi, LocalTime.of(8, 0), LocalTime.of(16, 6))), p)
        assertEquals("Oggi 7:36", fatto.titolo)
        assertTrue(fatto.nota.contains("+0:30"))
        val tardi = Cassetto.stato(oggi, LocalTime.of(12, 0), listOf(Timbratura(oggi, LocalTime.of(10, 0))), p)
        assertTrue(tardi.nota.contains("fuori dalla finestra"))
    }
}
