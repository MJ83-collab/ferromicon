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

    @Test fun ferieALettereNonValgonoDaInidoneo() {
        val d = Dati(emptyList(), listOf(
            Assenza(1, g(3, 14), TipoAssenza.FERIE, "Estivo D"),
            Assenza(2, g(3, 20), TipoAssenza.FERIE, "Estivo D"),
            Assenza(3, g(3, 21), TipoAssenza.FERIE, ""),
            Assenza(4, g(6, 2), TipoAssenza.FERIE, "Invernale A (x)")), imp)
        assertEquals(listOf(1L, 3L, 4L), Rigenera.togliFerieDaInidoneo(d).assenze.map { it.id })
    }

    @Test fun calendarioSenzaFerieNeiGiorniDaInidoneo() {
        val lun = LocalDate.of(2027, 3, 8)
        val cal = CalendarioTurnoAgenti("T", "Scorta", lun, lun.plusDays(6),
            listOf(RigaAgente(1, "X", "0000000", listOf("R", "T1", "T1", "T1", "T1", "GRS", "R"), 0)), 1)
        val gen = CalendarioAgente.genera(cal, cal.righe[0], emptyList(), lun, lun.plusDays(6),
            listOf(PeriodoFerie("Estivo X", lun, lun.plusDays(6))), 1, null) { !it.isBefore(lun.plusDays(3)) }
        assertEquals(listOf(9, 10), gen.assenze.filter { it.tipo == TipoAssenza.FERIE }.map { it.data.dayOfMonth })
    }
}
