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
        assertEquals(456, Cassetto.lavorati(t(10, "08:15", "16:21"), p))
        assertEquals(0, Cassetto.saldoGiorno(t(10, "08:15", "16:21"), p))
    }

    @Test fun oreInPiuEInMeno() {
        assertEquals(24, Cassetto.saldoGiorno(t(10, "08:15", "16:45"), p))
        assertEquals(-36, Cassetto.saldoGiorno(t(10, "08:15", "15:45"), p))
    }

    @Test fun incompletaNonConta() {
        assertNull(Cassetto.saldoGiorno(t(10, "08:15", null), p))
        assertNull(Cassetto.saldoGiorno(t(10, null, "16:00"), p))
        assertNull(Cassetto.saldoGiorno(t(10, "16:00", "08:15"), p))
        assertEquals(0, Cassetto.saldo(listOf(t(10, "08:15", null)), p))
    }

    @Test fun presenzaBrevePauseNonDetratta() {
        assertEquals(240, Cassetto.lavorati(t(10, "08:15", "12:15"), p))
    }

    @Test fun saldoSommaIGiorni() {
        val l = listOf(t(10, "08:15", "16:45"), t(11, "08:15", "15:45"), t(12, "08:15", "16:51"))
        assertEquals(24 + 30, Cassetto.saldo(l, p)) // il giorno in meno è un permesso, non toglie dal cassetto
        assertEquals(24, Cassetto.saldo(l, p, g.withDayOfMonth(11)))
    }

    @Test fun limiteDelCassetto() {
        val q = p.copy(limiteCassettoMinuti = 60)
        val l = (1..5).map { t(it, "08:15", "17:21") } // +60 al giorno
        assertEquals(60, Cassetto.saldo(l, q))
    }

    @Test fun uscite() {
        assertEquals(LocalTime.of(16, 21), Cassetto.uscitaOrdinaria(LocalTime.of(8, 15), p))
        assertEquals(LocalTime.of(15, 21), Cassetto.uscitaConCassetto(LocalTime.of(8, 15), p, 60))
        assertEquals(LocalTime.of(17, 21), Cassetto.uscitaConCassetto(LocalTime.of(8, 15), p, -60))
        // mai sotto la metà dell'orario
        assertEquals(LocalTime.of(12, 33), Cassetto.uscitaConCassetto(LocalTime.of(8, 15), p, 9999))
    }

    @Test fun finestraEntrata() {
        assertTrue(Cassetto.entrataInFinestra(LocalTime.of(8, 0), p))
        assertTrue(Cassetto.entrataInFinestra(LocalTime.of(9, 15), p))
        assertTrue(!Cassetto.entrataInFinestra(LocalTime.of(9, 16), p))
    }

    @Test fun testoSaldo() {
        assertEquals("+1:05", Cassetto.testo(65))
        assertEquals("-0:20", Cassetto.testo(-20))
    }

    @Test fun statoWidget() {
        val oggi = g
        val ieri = Timbratura(oggi.minusDays(1), LocalTime.of(8, 15), LocalTime.of(16, 51)) // +30
        assertEquals("Non hai timbrato", Cassetto.stato(oggi, LocalTime.of(7, 0), emptyList(), p).titolo)
        val dentro = Cassetto.stato(oggi, LocalTime.of(12, 0), listOf(ieri, Timbratura(oggi, LocalTime.of(8, 15))), p)
        assertEquals("Esci alle 16:21", dentro.titolo)
        assertTrue(dentro.dettaglio.contains("mancano 4:21"))
        assertTrue(dentro.dettaglio.contains("con il cassetto dalle 15:51"))
        val fatto = Cassetto.stato(oggi, LocalTime.of(17, 0), listOf(ieri, Timbratura(oggi, LocalTime.of(8, 15), LocalTime.of(16, 21))), p)
        assertEquals("Oggi 7:36", fatto.titolo)
        assertTrue(fatto.nota.contains("+0:30"))
        val tardi = Cassetto.stato(oggi, LocalTime.of(12, 0), listOf(Timbratura(oggi, LocalTime.of(9, 30))), p)
        assertTrue(tardi.nota.contains("fuori dalla finestra"))
    }

    // --- Regole del report "Orari, flessibilità e permessi" ---
    @Test fun fineTurnoConFlessibilita() {
        fun u(e: String) = Cassetto.uscitaOrdinaria(LocalTime.parse(e), p)
        assertEquals(LocalTime.of(16, 21), u("08:15"))
        assertEquals(LocalTime.of(16, 23), u("08:17"))
        assertEquals(LocalTime.of(16, 36), u("08:30"))
        assertEquals(LocalTime.of(17, 6), u("09:00"))
        assertEquals(LocalTime.of(17, 21), u("09:15"))
    }

    @Test fun entrataAnticipataContaDalleOtto15() {
        assertEquals(LocalTime.of(16, 21), Cassetto.uscitaOrdinaria(LocalTime.of(8, 0), p))
        assertEquals(456, Cassetto.lavorati(t(10, "08:00", "16:21"), p))
    }

    @Test fun permessoDelPomeriggio() {
        // ieri: 08:15 -> 14:26, 6h11 di presenza, pausa tolta: 5h41 lavorate, 1h55 di permesso
        val ieri = t(10, "08:15", "14:26")
        assertEquals(341, Cassetto.lavorati(ieri, p))
        assertEquals(115, Cassetto.permessoGiorno(ieri, p))
        // permesso con entrata in flessibilità: 08:17, esce 16:23 -> nessun permesso
        assertEquals(0, Cassetto.permessoGiorno(t(10, "08:17", "16:23"), p))
        assertNull(Cassetto.permessoGiorno(t(10, "08:15", null), p))
    }

    @Test fun mezzaGiornataDiPermessoSuDuePomeriggi() {
        // 3h48 di permesso per giorno: si esce alle 12:03 (08:17 -> 12:05)
        assertEquals(LocalTime.of(12, 3), Cassetto.uscitaPerPermesso(LocalTime.of(8, 15), 228, p))
        assertEquals(LocalTime.of(12, 5), Cassetto.uscitaPerPermesso(LocalTime.of(8, 17), 228, p))
        assertEquals(228, Cassetto.permessoGiorno(t(10, "08:15", "12:03"), p))
        // permesso di 1h55: si lavora 5h41 (oltre 6 h di presenza la pausa si taglia) -> 14:26
        assertEquals(LocalTime.of(14, 26), Cassetto.uscitaPerPermesso(LocalTime.of(8, 15), 115, p))
    }

    @Test fun lavorateFinoraNelWidget() {
        assertEquals(0, Cassetto.lavoratiFinora(LocalTime.of(8, 15), LocalTime.of(8, 0), p))
        assertEquals(165, Cassetto.lavoratiFinora(LocalTime.of(8, 15), LocalTime.of(11, 0), p))
        assertEquals(341, Cassetto.lavoratiFinora(LocalTime.of(8, 15), LocalTime.of(14, 26), p))
        val s = Cassetto.stato(g, LocalTime.of(11, 0), emptyList(), p)
        assertEquals("Non hai timbrato", s.titolo)
        val dentro = Cassetto.stato(g, LocalTime.of(11, 0), listOf(Timbratura(g, LocalTime.of(8, 17))), p)
        assertEquals("Esci alle 16:23", dentro.titolo)
        assertTrue(dentro.nota.contains("Lavorate finora 2:43"))
        val fatto = Cassetto.stato(g, LocalTime.of(17, 0), listOf(Timbratura(g, LocalTime.of(8, 15), LocalTime.of(14, 26))), p)
        assertEquals("Oggi 5:41", fatto.titolo)
        assertTrue(fatto.nota.contains("Permesso di oggi 1:55"))
        val presto = Cassetto.stato(g, LocalTime.of(9, 0), listOf(Timbratura(g, LocalTime.of(8, 0))), p)
        assertTrue(presto.nota.contains("conta dalle 08:15"))
    }
}
