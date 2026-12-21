package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class VerificaCidTest {
    private val lun = LocalDate.of(2027, 3, 8)
    private fun cal(profilo: String) = CalendarioTurnoAgenti("T", profilo, lun, lun.plusDays(6),
        listOf(RigaAgente(1, "PROVA", "0000001", List(7) { "R" }, 0)), 1)

    @Test fun formatoEImpronta() {
        assertTrue(VerificaCid.valido("0000001")); assertFalse(VerificaCid.valido("12345")); assertFalse(VerificaCid.valido("abcdefg"))
        assertEquals(64, VerificaCid.impronta("0000001").length)
        assertEquals(VerificaCid.impronta("0000001"), VerificaCid.impronta(" 0000001 "))
        assertNotEquals(VerificaCid.impronta("0000001"), VerificaCid.impronta("0000002"))
    }

    @Test fun verifica() {
        assertEquals(VerificaCid.Esito.VERIFICATO, VerificaCid.verifica("0000001", Profilo.CAPOTRENO, listOf(cal("Scorta")), emptyList()))
        assertEquals(VerificaCid.Esito.PROFILO_DIVERSO, VerificaCid.verifica("0000001", Profilo.CAPOTRENO, listOf(cal("Condotta")), emptyList()))
        assertEquals(VerificaCid.Esito.NON_TROVATO, VerificaCid.verifica("0000009", Profilo.CAPOTRENO, listOf(cal("Scorta")), emptyList()))
        assertEquals(VerificaCid.Esito.VERIFICATO, VerificaCid.verifica("0000009", null, emptyList(), listOf(VoceCid(9, "X", ""))))
        assertEquals(VerificaCid.Esito.NESSUN_ELENCO, VerificaCid.verifica("0000009", null, emptyList(), emptyList()))
    }
}
