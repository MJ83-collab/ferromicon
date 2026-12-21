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
        assertEquals(TipoAssenza.PERMESSO, GiustificativoConfronto.tipoDiRiga(RigaImportata(18, 18, "", "AG RETRIB.")))
        assertNull(GiustificativoConfronto.tipoDiRiga(RigaImportata(3, 3, "", "OMESSA TIMBRATURA")))
    }

    @Test fun orari() {
        assertEquals(115, GiustificativoConfronto.minutiTra("14.26", "16.21"))
        assertEquals(182, GiustificativoConfronto.minutiTra("13:21", "16:23"))
        assertNull(GiustificativoConfronto.minutiTra("x", "16.21"))
    }

    @Test fun tuttoUguale() {
        val r = listOf(RigaImportata(21, 22, "A018", "EX FEST"))
        val a = listOf(ass(21, TipoAssenza.PERMESSO_EX_FESTIVITA), ass(22, TipoAssenza.PERMESSO_EX_FESTIVITA))
        assertTrue(GiustificativoConfronto.confronta(r, mese, a, null).isEmpty())
    }

    @Test fun mancaETipoDiversoESoloInAgenda() {
        val r = listOf(RigaImportata(18, 18, "", "AG RETRIB."), RigaImportata(29, 30, "A204", "PERM."))
        val a = listOf(ass(29, TipoAssenza.PERMESSO), ass(30, TipoAssenza.FERIE), ass(24, TipoAssenza.CHIUSURA_AZIENDALE))
        val x = GiustificativoConfronto.confronta(r, mese, a, null)
        assertEquals(3, x.size)
        assertEquals(TipoAssenza.PERMESSO, x.first { it.dal.dayOfMonth == 18 }.correzione?.tipo)
        assertEquals(TipoAssenza.PERMESSO, x.first { it.dal.dayOfMonth == 30 }.correzione?.tipo)
        assertNull(x.first { it.dal.dayOfMonth == 24 }.correzione)
    }

    @Test fun permessoAOre() {
        val r = listOf(RigaImportata(16, 16, "A203", "PERM. ORE", "14.26", "16.21"))
        val x = GiustificativoConfronto.confronta(r, mese, listOf(ass(16, TipoAssenza.PERMESSO_ORARIO, 90)), null)
        assertEquals(115, x.single().correzione?.minuti)
    }

    @Test fun daCampi() {
        val c = mapOf("mese" to "dicembre", "anno" to "2026", "dal_1" to "18", "al_1" to "18", "codice_1" to "A204", "descrizione_1" to "Permesso")
        val (m, righe) = Giustificativo.righeDaCampi(c)!!
        assertEquals(YearMonth.of(2026, 12), m)
        assertEquals("A204", righe.single().codice)
        assertNull(Giustificativo.righeDaCampi(emptyMap()))
    }
}
