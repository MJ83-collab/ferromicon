package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RigeneraTest {
    private fun g(m: Int, d: Int) = LocalDate.of(2027, m, d)

    @Test fun dicembre2027SequenzaC() {
        val giorni = Rigenera.riposiAnno('C', 2027).filter { it.first.monthValue == 12 }.map { it.first.dayOfMonth }
        assertEquals(listOf(2, 3, 9, 10, 16, 17, 24, 25, 31), giorni)
    }

    @Test fun sequenzaDaGiornoNoto() {
        assertEquals('C', Rigenera.sequenzaDa(g(12, 11), 1))
        assertEquals('C', Rigenera.sequenzaDa(g(12, 11), 16))
    }

    @Test fun vecchiGeneratiViaManualiRestano() {
        val d = Dati(emptyList(), listOf(
            Assenza(1, g(3, 1), TipoAssenza.RIPOSO, "turno"),
            Assenza(2, g(3, 2), TipoAssenza.MALATTIA, ""),
            Assenza(3, g(5, 1), TipoAssenza.RIPOSO, "turno")
        ))
        val nuovo = Rigenera.calendario(d, emptyList(), listOf(Assenza(4, g(3, 2), TipoAssenza.RIPOSO, "turno")), g(3, 1))
        assertEquals(listOf(2L), nuovo.assenze.map { it.id })
    }

    @Test fun riposiNonToccanoPassatoNeSpostati() {
        val d = Dati(emptyList(), listOf(
            Assenza(1, g(12, 1), TipoAssenza.RIPOSO, "turno"),
            Assenza(2, g(12, 8), TipoAssenza.RIPOSO, "spostato dal 2027-12-09")
        ))
        val nuovo = Rigenera.riposi(d, 'C', 2027, g(12, 5), 100)
        val date = nuovo.assenze.filter { it.data.monthValue == 12 }.map { it.data.dayOfMonth }
        assertEquals(listOf(1, 2, 3, 8, 10, 16, 17, 24, 25, 31), date)
    }
}
