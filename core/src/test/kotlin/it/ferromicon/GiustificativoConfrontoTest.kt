package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class GiustificativoConfrontoTest {
    private val mese = YearMonth.of(2026, 12)
    private fun ass(g: Int, t: TipoAssenza, min: Int = 0) = Assenza(g.toLong(), LocalDate.of(2026, 12, g), t, "", min)

    @Test fun codiciETipi() {
        assertEquals(TipoAssenza.FERIE, GiustificativoConfronto.tipoDiRiga(RigaImportata(1, 1, "a003", "")))
        assertEquals(TipoAssenza.PERMESSO_ORARIO, GiustificativoConfronto.tipoDiRiga(RigaImportata(1, 1, "A203", "PERM. ORE")))
        assertEquals(TipoAssenza.PERMESSO, GiustificativoConfronto.tipoDiRiga(RigaImportata(9, 9, "", "AG RETRIB.")))
        assertNull(GiustificativoConfronto.tipoDiRiga(RigaImportata(3, 3, "", "OMESSA TIMBRATURA")))
    }

    @Test fun orari() {
        assertEquals(115, GiustificativoConfronto.minutiTra("10.00", "11.30"))
        assertEquals(185, GiustificativoConfronto.minutiTra("09:15", "12:20"))
        assertNull(GiustificativoConfronto.minutiTra("x", "16.21"))
    }

    @Test fun tuttoUguale() {
        val r = listOf(RigaImportata(3, 4, "A018", "EX FEST"))
        val a = listOf(ass(3, TipoAssenza.PERMESSO_EX_FESTIVITA), ass(4, TipoAssenza.PERMESSO_EX_FESTIVITA))
        assertTrue(GiustificativoConfronto.confronta(r, mese, a, null).isEmpty())
    }

    @Test fun mancaETipoDiversoESoloInAgenda() {
        val r = listOf(RigaImportata(9, 9, "", "AG RETRIB."), RigaImportata(14, 15, "A204", "PERM."))
        val a = listOf(ass(14, TipoAssenza.PERMESSO), ass(15, TipoAssenza.FERIE), ass(22, TipoAssenza.CHIUSURA_AZIENDALE))
        val x = GiustificativoConfronto.confronta(r, mese, a, null)
        assertEquals(3, x.size)
        assertEquals(TipoAssenza.PERMESSO, x.first { it.dal.dayOfMonth == 9 }.correzione?.tipo)
        assertEquals(TipoAssenza.PERMESSO, x.first { it.dal.dayOfMonth == 15 }.correzione?.tipo)
        assertNull(x.first { it.dal.dayOfMonth == 22 }.correzione)
    }

    @Test fun permessoAOre() {
        val r = listOf(RigaImportata(16, 16, "A203", "PERM. ORE", "10.00", "11.30"))
        val x = GiustificativoConfronto.confronta(r, mese, listOf(ass(7, TipoAssenza.PERMESSO_ORARIO, 60)), null)
        assertEquals(90, x.single().correzione?.minuti)
    }

    @Test fun daCampi() {
        val c = mapOf("mese" to "dicembre", "anno" to "2026", "dal_1" to "9", "al_1" to "9", "codice_1" to "A204", "descrizione_1" to "Permesso")
        val (m, righe) = Giustificativo.righeDaCampi(c)!!
        assertEquals(YearMonth.of(2026, 12), m)
        assertEquals("A204", righe.single().codice)
        assertNull(Giustificativo.righeDaCampi(emptyMap()))
    }
}
