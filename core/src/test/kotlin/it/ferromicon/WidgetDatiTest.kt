package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class WidgetDatiTest {
    private val g = LocalDate.of(2027, 3, 10)
    private fun riga(n: String, h: Int, m: Int, tipo: TipoRiga = TipoRiga.SCORTA) =
        RigaTreno(n, "Varese", "Milano", g.atTime(h, m), g.atTime(h + 1, m), tipo)
    private fun serv(id: Long, inizio: LocalDateTime, righe: List<RigaTreno> = emptyList(), origine: String = "") =
        Servizio(id, Turno(inizio, inizio.plusHours(7), Profilo.CAPOTRENO), righe = righe, origineTurno = origine)

    @Test fun prendeLaPrimaRigaFutura() {
        val s = serv(1, g.atTime(6, 0), listOf(riga("A", 6, 10), riga("B", 8, 30), riga("C", 11, 0)))
        val p = WidgetDati.prossimo(listOf(s), g.atTime(7, 0))!!
        assertEquals("B", p.numero)
        assertEquals(g.atTime(8, 30), p.partenza)
    }

    @Test fun usaOrarioRealeSeCe() {
        val r = riga("B", 8, 30).copy(partenzaReale = g.atTime(8, 45))
        val p = WidgetDati.prossimo(listOf(serv(1, g.atTime(6, 0), listOf(r))), g.atTime(7, 0))!!
        assertEquals(g.atTime(8, 45), p.partenza)
    }

    @Test fun passaAlServizioDelGiornoDopo() {
        val s1 = serv(1, g.atTime(6, 0), listOf(riga("A", 6, 10)))
        val s2 = serv(2, g.plusDays(1).atTime(5, 0), listOf(RigaTreno("Z", "", "", g.plusDays(1).atTime(5, 20), g.plusDays(1).atTime(6, 20))))
        assertEquals("Z", WidgetDati.prossimo(listOf(s1, s2), g.atTime(20, 0))!!.numero)
    }

    @Test fun senzaRigheValeLInizioDelServizio() {
        val p = WidgetDati.prossimo(listOf(serv(1, g.plusDays(1).atTime(5, 0))), g.atTime(20, 0))!!
        assertTrue(p.inizioServizio)
        assertEquals(g.plusDays(1).atTime(5, 0), p.partenza)
    }

    @Test fun nienteDaFare() {
        assertNull(WidgetDati.prossimo(listOf(serv(1, g.atTime(6, 0), listOf(riga("A", 6, 10)))), g.atTime(20, 0)))
        assertNull(WidgetDati.prossimo(emptyList(), g.atTime(20, 0)))
    }

    @Test fun lAttivitaGenericaNonContaComeTreno() {
        val s = serv(1, g.atTime(6, 0), listOf(riga("X", 9, 0, TipoRiga.ALTRO), riga("B", 10, 0)))
        assertEquals("B", WidgetDati.prossimo(listOf(s), g.atTime(7, 0))!!.numero)
    }

    @Test fun settimanaMostraServizioAssenzaERiposo() {
        val dati = Dati(
            listOf(serv(1, g.atTime(6, 12), origine = "3")),
            listOf(Assenza(1, g.plusDays(1), TipoAssenza.FERIE))
        )
        val s = WidgetDati.settimana(dati, g, 3)
        assertEquals(3, s.size)
        assertTrue(s[0].endsWith("06:12–13:12 · 3"))
        assertTrue(s[1].contains("Ferie"))
        assertTrue(s[2].endsWith("—"))
    }

    @Test fun ferieUsateProgrammateEDaProgrammare() {
        val oggi = LocalDate.of(2027, 6, 15)
        val assenze = listOf(
            Assenza(1, LocalDate.of(2027, 2, 1), TipoAssenza.FERIE),
            Assenza(2, LocalDate.of(2027, 2, 2), TipoAssenza.FERIE),
            Assenza(3, LocalDate.of(2027, 8, 3), TipoAssenza.FERIE),
            Assenza(4, LocalDate.of(2027, 3, 3), TipoAssenza.PERMESSO),
            Assenza(5, LocalDate.of(2027, 9, 3), TipoAssenza.PERMESSO_EX_FESTIVITA)
        )
        val f = WidgetDati.ferie(Dati(emptyList(), assenze), oggi)
        assertEquals(2, f.ferieUsate)
        assertEquals(1, f.ferieProgrammate)
        assertEquals(f.ferieSpettanti - 3, f.ferieDaProgrammare)
        assertEquals(1, f.permessiUsati)
        assertEquals(1, f.permessiProgrammati)
    }
}
