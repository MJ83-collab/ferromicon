package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

class OreAssenzeTest {
    private val giorno = LocalDate.of(2027, 3, 10)
    private fun servizio(origine: String, ore: Long = 6) = Servizio(1, Turno(
        giorno.atTime(6, 0), giorno.atTime(6, 0).plusHours(ore).plusMinutes(12), Profilo.CAPOTRENO, 0, 0, false), origineTurno = origine)

    @Test fun ferieSuGiornataDiTurnoPrendeLeOreDelTurno() {
        val d = Rigenera.assenzeSuGiorni(Dati(listOf(servizio("3")), emptyList()), giorno, giorno,
            TipoAssenza.FERIE, "", 10, LocalDateTime.now())
        assertEquals(372, d.assenze.single().minuti)
        assertEquals(0, d.servizi.size)
        assertEquals(1, d.cestino.size)
    }

    @Test fun senzaTurnoRestano736() {
        val d = Rigenera.assenzeSuGiorni(Dati(emptyList(), emptyList()), giorno, giorno, TipoAssenza.FERIE, "", 10, LocalDateTime.now())
        assertEquals(456L, Analisi.minutiAssenza(d.assenze.single(), Profilo.CAPOTRENO))
    }

        @Test fun ufficio736Sempre() {
        val a = Assenza(1, giorno, TipoAssenza.FERIE, "", 372)
        assertEquals(456L, Analisi.minutiAssenza(a, Profilo.UFFICIO))
        assertEquals(372L, Analisi.minutiAssenza(a, Profilo.MACCHINISTA))
    }

    @Test fun riposoNonSostituisceIlServizio() {
        val d = Rigenera.assenzeSuGiorni(Dati(listOf(servizio("3")), emptyList()), giorno, giorno, TipoAssenza.RIPOSO, "", 10, LocalDateTime.now())
        assertEquals(1, d.servizi.size)
    }

    @Test fun contatori() {
        val d = Dati(listOf(servizio("")), listOf(Assenza(2, giorno.plusDays(1), TipoAssenza.FERIE, "", 360),
            Assenza(3, giorno.plusDays(2), TipoAssenza.RIPOSO)),
            Impostazioni(profilo = Profilo.CAPOTRENO))
        val c = Riepilogo.contatori(d, giorno, YearMonth.from(giorno))
        assertEquals(372L + 360, c.settimana)
        assertEquals(372L + 360, c.mese)
        assertEquals(372L + 360, c.anno)
    }

    @Test fun oreAManoRestanoDopoNuovoCalendario() {
        val d0 = Dati(emptyList(), listOf(Assenza(1, giorno, TipoAssenza.DISPONIBILITA, "turno")))
        val d1 = Rigenera.oreAMano(d0, 1, 372)
        assertEquals(372L, Analisi.minutiAssenza(d1.assenze.single(), Profilo.CAPOTRENO))
        val d2 = Rigenera.calendario(d1, emptyList(), listOf(Assenza(9, giorno, TipoAssenza.DISPONIBILITA, "turno")), giorno)
        assertEquals(listOf(1L), d2.assenze.map { it.id })
    }

    @Test fun leggiOre() {
        assertEquals(372, Rigenera.leggiOre("6:12")); assertEquals(372, Rigenera.leggiOre("612"))
        assertEquals(456, Rigenera.leggiOre("7.36")); assertEquals(null, Rigenera.leggiOre("25:00"))
    }

    @Test fun ferieDelPeriodoPrendonoOreDelTurno() {
        val lun = LocalDate.of(2027, 3, 8)
        val cal = CalendarioTurnoAgenti("T", "Scorta", lun, lun.plusDays(6),
            listOf(RigaAgente(1, "X", "0000000", listOf("R", "T1", "T1", "D", "T1", "GRS", "R"), 0)), 1)
        val g = GiornataDefinita("T", "Scorta", "1", TipoGiorno.FERIALE, java.time.LocalTime.of(6, 0), java.time.LocalTime.of(12, 12),
            372, 0, 0, false, 0, false, emptyList())
        val gen = CalendarioAgente.genera(cal, cal.righe[0], listOf(g), lun, lun.plusDays(6),
            listOf(PeriodoFerie("Estivo X", lun, lun.plusDays(6))), 1)
        val ferie = gen.assenze.filter { it.tipo == TipoAssenza.FERIE }.associate { it.data.dayOfWeek.value to it.minuti }
        assertEquals(mapOf(2 to 372, 3 to 372, 4 to 0, 5 to 372), ferie)
        val d = Dati(emptyList(), gen.assenze, Impostazioni(profilo = Profilo.CAPOTRENO))
        assertEquals(372L * 3 + 456, Riepilogo.contatori(d, lun, YearMonth.from(lun)).settimana)
    }
}
