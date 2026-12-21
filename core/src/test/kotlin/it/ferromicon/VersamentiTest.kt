package it.ferromicon

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VersamentiTest {
    private val v = listOf(
        Versamento(1, LocalDate.of(2026, 3, 5), 100.0, 25.0),
        Versamento(2, LocalDate.of(2026, 3, 20), 50.0, 12.5),
        Versamento(3, LocalDate.of(2026, 4, 2), 80.0, 20.0),
        Versamento(4, LocalDate.of(2025, 12, 31), 10.0, 2.5)
    )

    @Test fun totaliMese() {
        val t = Versamenti.totaliMese(v, YearMonth.of(2026, 3))
        assertEquals(2, t.numero); assertEquals(150.0, t.emesso, 0.001); assertEquals(37.5, t.premio, 0.001)
    }

    @Test fun totaliAnno() {
        val t = Versamenti.totaliAnno(v, 2026)
        assertEquals(3, t.numero); assertEquals(230.0, t.emesso, 0.001); assertEquals(57.5, t.premio, 0.001)
    }

    @Test fun mesiOrdinati() {
        assertEquals(listOf(1L, 2L), Versamenti.delMese(v, YearMonth.of(2026, 3)).map { it.id })
    }

    @Test fun suggerito() { assertEquals(25.0, Versamenti.premioSuggerito(100.0), 0.001) }

    @Test fun confronto() {
        assertTrue(Versamenti.confronto(10.0, null).contains("non ci sono"))
        assertTrue(Versamenti.confronto(10.0, 10.0).contains("coincidono"))
        assertTrue(Versamenti.confronto(10.0, 12.0).contains("in più"))
        assertTrue(Versamenti.confronto(10.0, 8.0).contains("in meno"))
    }
}
