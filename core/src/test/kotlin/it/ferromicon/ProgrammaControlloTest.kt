package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgrammaControlloTest {
    private val ora = 1_000_000_000L

    @Test fun dodiciOreDopoUltimoControllo() {
        assertEquals(ora - 2 * 3600_000L + ProgrammaControllo.INTERVALLO_MS,
            ProgrammaControllo.quando(ora - 2 * 3600_000L, ora, false))
    }

    @Test fun controlloInRitardoParteSubito() {
        assertEquals(ora + 60_000L, ProgrammaControllo.quando(ora - 20 * 3600_000L, ora, false))
        assertEquals(ora + 60_000L, ProgrammaControllo.quando(0L, ora, false))
    }

    @Test fun dopoErroreSiRiprovaTraUnOra() {
        assertEquals(ora + ProgrammaControllo.RIPROVA_MS, ProgrammaControllo.quando(0L, ora, true))
    }
}
