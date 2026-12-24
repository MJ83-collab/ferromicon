package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CongedoFigliTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun a(id: Long, data: String, figlio: Long = 0) = Assenza(id, d(data), TipoAssenza.PARENTALE, figlio = figlio)

    @Test fun limitiPerRuolo() {
        assertEquals(210, CongedoFigli.spettanti(RuoloGenitore.PADRE, 0))
        assertEquals(150, CongedoFigli.spettanti(RuoloGenitore.PADRE, 180))
        assertEquals(180, CongedoFigli.spettanti(RuoloGenitore.MADRE, 0))
        assertEquals(120, CongedoFigli.spettanti(RuoloGenitore.MADRE, 210))
        assertEquals(330, CongedoFigli.spettanti(RuoloGenitore.SOLO, 0))
    }

    @Test fun unSoloFiglioPrendeIGiorniNonAssegnati() {
        val f = Figlio(1, "Prova", d("2020-05-10"), usatiPrima = 10)
        val s = CongedoFigli.stato(f, listOf(f), listOf(a(1, "2026-01-02"), a(2, "2019-01-02")), RuoloGenitore.PADRE, d("2026-06-01"))
        assertEquals(11, s.usati)
        assertEquals(199, s.residui)
        assertEquals(d("2034-05-10"), s.compie14)
    }

    @Test fun conDueFigliServeAssegnare() {
        val f = Figlio(1, "Uno", d("2015-01-01"))
        val g = Figlio(2, "Due", d("2018-01-01"))
        val giorni = listOf(a(1, "2026-01-02", 1), a(2, "2026-01-03"))
        assertEquals(1, CongedoFigli.stato(f, listOf(f, g), giorni, RuoloGenitore.MADRE, d("2026-06-01")).usati)
        assertEquals(1, CongedoFigli.daAssegnare(listOf(f, g), giorni).size)
    }

    @Test fun aQuattordiciAnniScade() {
        val f = Figlio(1, "", d("2012-03-01"))
        assertEquals(0, CongedoFigli.stato(f, listOf(f), emptyList(), RuoloGenitore.PADRE, d("2026-03-01")).residui)
    }
}
