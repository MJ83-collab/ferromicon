package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class SuggerimentoIdoneitaTest {
    private fun ced(anno: Int, mese: Int, ordinario: Double) = Cedolino(
        file = "", anno = anno, mese = mese, periodoTesto = "", valuta = "", livello = "B1", profilo = "",
        presenze = emptyMap(), componenti = emptyMap(), voci = emptyList(),
        numeri = mapOf("totCompetenze" to ordinario), tfr = emptyMap(), fondoMese = emptyMap(), fondoAnno = emptyMap(),
        sommaCompetenze = ordinario, sommaTrattenute = 0.0, controlloOk = true)

    @Test fun proponeIlPrimoMeseSottoSoglia() {
        val c = listOf(ced(2026, 1, 3800.0), ced(2026, 2, 3800.0), ced(2026, 3, 3800.0),
            ced(2026, 4, 3800.0), ced(2026, 5, 2900.0), ced(2026, 6, 2900.0))
        val p = SuggerimentoIdoneita.daCedolini(c, emptyList())!!
        assertEquals(LocalDate.of(2026, 5, 1), p.dal)
        assertEquals(23, p.calo)
    }

    @Test fun niente SeLaPagaRestaStabile() {
        val c = (1..8).map { ced(2026, it, 3800.0) }
        assertNull(SuggerimentoIdoneita.daCedolini(c, emptyList()))
    }

    @Test fun niente SeGiaRegistratoNelMese() {
        val c = listOf(ced(2026, 1, 3800.0), ced(2026, 2, 3800.0), ced(2026, 3, 3800.0), ced(2026, 4, 3800.0), ced(2026, 5, 2900.0))
        val cambi = listOf(CambioProfilo(LocalDate.of(2026, 5, 10), Profilo.UFFICIO, "x", StatoIdoneita.INIDONEO_TEMPORANEO))
        assertNull(SuggerimentoIdoneita.daCedolini(c, cambi))
    }
}
