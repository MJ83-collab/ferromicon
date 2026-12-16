package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AbilitazioniTest {
    private val varese = Abilitazioni.TRATTE_TRENORD.first { it.nome.startsWith("165") }.copy(treni = listOf("24xxx"))
    private val saronno = Abilitazioni.TRATTE_TRENORD.first { it.nome.startsWith("166") }.copy(treni = listOf("25000-25999"))
    private val g = LocalDate.of(2027, 3, 10)
    private fun riga(da: String, a: String, tipo: TipoRiga = TipoRiga.SCORTA, n: String = "24101") =
        RigaTreno(n, da, a, g.atTime(8, 0), g.atTime(9, 0), tipo)
    private fun serv(d: LocalDate, righe: List<RigaTreno>, origine: String = "") =
        Servizio(d.toEpochDay(), Turno(d.atTime(7, 0), d.atTime(14, 0), Profilo.CAPOTRENO), righe = righe, origineTurno = origine)

    @Test fun catalogoLetto() {
        assertEquals(listOf("Porto Ceresio", "Varese", "Gallarate", "Milano"), varese.stazioni)
        assertTrue(Abilitazioni.TRATTE_TRENORD.size > 50)
    }

    @Test fun contaLaLineaDalNumero() {
        val viaGallarate = riga("Varese", "Milano", n = "24101")
        val viaSaronno = riga("Varese", "Milano", n = "25101")
        assertTrue(Abilitazioni.percorre(viaGallarate, varese))
        assertFalse(Abilitazioni.percorre(viaGallarate, saronno))
        assertTrue(Abilitazioni.percorre(viaSaronno, saronno))
        assertFalse(Abilitazioni.percorre(viaSaronno, varese))
        assertFalse(Abilitazioni.percorre(riga("Varese", "Milano", TipoRiga.VETTURA), varese))
        // senza numeri impostati nessun treno conta
        assertFalse(Abilitazioni.percorre(viaGallarate, varese.copy(treni = emptyList())))
    }

    @Test fun formatiNumeri() {
        assertTrue(Abilitazioni.numeroIn("10523", listOf("10523")))
        assertTrue(Abilitazioni.numeroIn("R 25101", listOf("25*")))
        assertTrue(Abilitazioni.numeroIn("24999", listOf("24000-24999")))
        assertFalse(Abilitazioni.numeroIn("2410", listOf("24xxx")))
        assertFalse(Abilitazioni.numeroIn("", listOf("*")))
    }

    @Test fun fattoEPrevisto() {
        val adesso = g.atTime(20, 0)
        val servizi = listOf(
            serv(g.minusDays(10), listOf(riga("Varese", "Milano"))),
            serv(g.minusDays(3), listOf(riga("Como", "Milano", n = "27001"))),
            serv(g.plusDays(5), listOf(riga("Gallarate", "Varese")), origine = "4"),
            serv(g.plusDays(2), listOf(riga("Gallarate", "Varese")))  // inserito a mano, non dal turno
        )
        assertEquals(g.minusDays(10), Abilitazioni.ultimaFatta(servizi, varese, adesso))
        assertEquals(g.plusDays(5), Abilitazioni.prossimaPrevista(servizi, varese, adesso))
        assertNull(Abilitazioni.ultimaFatta(emptyList(), varese, adesso))
    }

    @Test fun scadenzaEAvvisi() {
        val scad = Abilitazioni.scadenzaTratta(LocalDate.of(2027, 1, 15))
        assertEquals(LocalDate.of(2028, 1, 15), scad)
        assertEquals(listOf(LocalDate.of(2027, 11, 15), LocalDate.of(2027, 12, 15), LocalDate.of(2028, 1, 8)),
            Abilitazioni.dateAvviso(scad).map { it.second })
    }

    @Test fun statoConfrontaTurno() {
        val oggi = LocalDate.of(2027, 6, 1)
        assertTrue(Abilitazioni.stato(LocalDate.of(2026, 7, 1), LocalDate.of(2027, 6, 10), oggi).contains("si rinnova"))
        assertTrue(Abilitazioni.stato(LocalDate.of(2026, 6, 1), LocalDate.of(2027, 6, 10), oggi).contains("DOPO la scadenza"))
        assertTrue(Abilitazioni.stato(LocalDate.of(2026, 5, 1), null, oggi).contains("SCADUTA"))
    }

    @Test fun sceltePersonalizzateEManuali() {
        val mia = Tratta(varese.nome, listOf("Varese", "Saronno"), listOf("24xxx"))
        val imp = Impostazioni(abilitazioniLinee = listOf(varese.nome, "Mia linea"), tratte = listOf(mia),
            ultimoViaggio = mapOf("L:Mia linea" to g.minusDays(2)))
        val sc = Abilitazioni.scelte(imp)
        assertEquals(mia, sc[0])
        assertEquals(Tratta("Mia linea", emptyList()), sc[1])
        val dati = Dati(listOf(serv(g.minusDays(1), listOf(riga("Saronno", "Varese")))), emptyList(), imp)
        assertEquals(g.minusDays(1), Abilitazioni.ultima(dati, sc[0], g.atTime(20, 0)))
        assertEquals(g.minusDays(2), Abilitazioni.ultima(dati, sc[1], g.atTime(20, 0)))
    }

    @Test fun fermateRealiDistinguonoLaLinea() {
        val l165 = Abilitazioni.TRATTE_TRENORD.first { it.nome.startsWith("165") }
        val l166 = Abilitazioni.TRATTE_TRENORD.first { it.nome.startsWith("166") }
        val viaGallarate = listOf("VARESE", "GAZZADA", "CASTRONNO", "ALBIZZATE", "GALLARATE", "BUSTO ARSIZIO", "RHO", "MILANO PORTA GARIBALDI")
        val viaSaronno = listOf("VARESE NORD", "MALNATE", "TRADATE", "SARONNO", "MILANO BOVISA", "MILANO CADORNA")
        val r = RigaTreno("1", "Varese", "Milano P.ta Garibaldi", g.atTime(8, 0), g.atTime(9, 0), TipoRiga.SCORTA)
        assertTrue(Abilitazioni.percorre(r, l165, viaGallarate))
        assertFalse(Abilitazioni.percorre(r, l166, viaGallarate))
        val r2 = r.copy(da = "Varese Nord", a = "Milano Cadorna")
        assertTrue(Abilitazioni.percorre(r2, l166, viaSaronno))
        assertFalse(Abilitazioni.percorre(r2, l165, viaSaronno))
        // ritorno
        assertTrue(Abilitazioni.percorre(r.copy(da = "Milano P.ta Garibaldi", a = "Varese"), l165, viaGallarate.reversed()))
        // solo il pezzo fatto: Gallarate–Rho non tocca Varese ma tocca Gallarate e Milano? no: Rho non è Milano
        assertFalse(Abilitazioni.percorre(r.copy(da = "Gallarate", a = "Rho"), l165, viaGallarate))
    }

    @Test fun fermateNoteVinconoSulNumero() {
        val l = varese // treni 24xxx
        val r = RigaTreno("24101", "Como", "Milano", g.atTime(8, 0), g.atTime(9, 0), TipoRiga.SCORTA)
        assertFalse(Abilitazioni.percorre(r, l, listOf("COMO S.GIOVANNI", "MONZA", "MILANO CENTRALE")))
        assertTrue(Abilitazioni.percorre(r, l, null))
    }
}
