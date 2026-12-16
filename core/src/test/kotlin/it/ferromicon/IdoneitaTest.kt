package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class IdoneitaTest {
    private fun g(m: Int, d: Int) = LocalDate.of(2027, m, d)
    private val imp = Impostazioni(profilo = Profilo.CAPOTRENO, cambiProfilo = listOf(
        CambioProfilo(g(3, 15), Profilo.UFFICIO, "Inidoneo temporaneo"),
        CambioProfilo(g(6, 1), Profilo.CAPOTRENO, "Di nuovo idoneo")))

    @Test fun profiloPerData() {
        assertEquals(Profilo.CAPOTRENO, imp.profiloIl(g(3, 14)))
        assertEquals(Profilo.UFFICIO, imp.profiloIl(g(3, 15)))
        assertEquals(Profilo.UFFICIO, imp.profiloIl(g(5, 31)))
        assertEquals(Profilo.CAPOTRENO, imp.profiloIl(g(6, 1)))
        val definitivo = imp.copy(cambiProfilo = imp.cambiProfilo + CambioProfilo(g(9, 1), Profilo.UFFICIO, "Inidoneo definitivo"))
        assertEquals(Profilo.UFFICIO, definitivo.profiloIl(g(12, 31)))
    }

    @Test fun meseACavallo() {
        // Ferie da 6:12 il 14 marzo (capotreno) e il 16 marzo (ufficio: 7:36).
        val d = Dati(emptyList(), listOf(Assenza(1, g(3, 14), TipoAssenza.FERIE, "", 372),
            Assenza(2, g(3, 16), TipoAssenza.FERIE, "", 372)), imp)
        assertEquals(372L + 456, Riepilogo.contatori(d, g(3, 16), YearMonth.of(2027, 3)).mese)
    }
}
