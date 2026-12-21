package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ElencoCidTest {
    private val csv = """
        CID;Cognome e nome;Impianto
        1000001;PERSONA UNO;
        1000002;PERSONA DUE;Varese
        1000003;PERSONA TRE;Milano
    """.trimIndent()

    @Test
    fun leggeLeRigheValide() {
        val e = ElencoCid.leggi(csv)
        assertEquals(3, e.size)
        assertEquals(VoceCid(1000002L, "PERSONA DUE", "Varese"), e[1])
    }

    @Test
    fun scartaRigheNonValide() {
        val e = ElencoCid.leggi("CID;Nome;Impianto\nabc;X;Y\n;;\n1000004;RIGA VALIDA;")
        assertEquals(1, e.size)
        assertEquals(1000004L, e[0].cid)
    }

    @Test
    fun cercaPerCidOPerNome() {
        val e = ElencoCid.leggi(csv)
        assertEquals("PERSONA UNO", ElencoCid.cerca(e, "1000001")[0].nominativo)
        assertEquals("PERSONA DUE", ElencoCid.cerca(e, "due")[0].nominativo)
        assertTrue(ElencoCid.cerca(e, "   ").isEmpty())
    }

    @Test
    fun daCalendariEUnione() {
        val riga = { n: String, c: String -> RigaAgente(1, n, c, emptyList(), 0) }
        val cal = CalendarioTurnoAgenti("VARESE_UN", "P", java.time.LocalDate.of(2026, 1, 1), java.time.LocalDate.of(2026, 1, 31),
            listOf(riga("ROSSI MARIO", "1000001"), riga("", "1000002"), riga("BIANCHI ANNA", "x"), riga("ROSSI MARIO", "1000001")), 4)
        val daCal = ElencoCid.daCalendari(listOf(cal))
        assertEquals(listOf(1000001L), daCal.map { it.cid })
        assertEquals("Varese UN", daCal.single().impianto)
        val csv = listOf(VoceCid(1000001, "ROSSI MARIO", "Varese"))
        assertEquals("Varese", ElencoCid.unisci(csv, daCal).single().impianto)
    }
}
