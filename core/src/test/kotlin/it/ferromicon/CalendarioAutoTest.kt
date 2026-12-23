package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CalendarioAutoTest {

    private fun ev(titolo: String, inizio: Long, link: String) =
        EventoCalendario(1, titolo, "", inizio, inizio + 1, false, link)

    @Test
    fun tocca_solo_cio_che_cambia() {
        val presenti = listOf(10L to ev("A", 1, "x/1"), 11L to ev("B", 2, "x/2"), 12L to ev("A", 1, "x/3"))
        val m = AllineaCalendario.differenze(presenti, listOf(ev("A", 1, "x/9"), ev("C", 3, "x/4")))
        assertEquals(listOf(ev("C", 3, "x/4")), m.daInserire)
        assertEquals(2, m.daCancellare.size)
        assertEquals(listOf("x/9"), m.daRicollegare.map { it.second })
    }

    @Test
    fun ufficio_weekend_di_riposo_e_giorni_occupati_intatti() {
        val dati = Dati(emptyList(), listOf(Assenza(1, LocalDate.of(2026, 12, 28), TipoAssenza.FERIE)),
            Impostazioni(profilo = Profilo.UFFICIO))
        // lunedì 28 (ferie), 29 e 30 feriali, poi 1/1 festivo e 2-3 gennaio weekend
        val r = UfficioFuturo.completa(dati, LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3))
        assertEquals(listOf(29, 30, 31), r.servizi.map { it.turno.inizio.dayOfMonth })
        assertEquals(listOf(2, 3), r.assenze.filter { it.note == UfficioFuturo.NOTA }.map { it.data.dayOfMonth })
    }
}
