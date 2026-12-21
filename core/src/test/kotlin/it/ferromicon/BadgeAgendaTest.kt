package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class BadgeAgendaTest {
    private val g = LocalDate.of(2026, 5, 12)
    private val imp = Impostazioni(profilo = Profilo.UFFICIO)

    private fun t(giorno: LocalDate, e: String, u: String) = Timbratura(giorno, LocalTime.parse(e), LocalTime.parse(u))
    private fun dati(vararg tim: Timbratura, assenze: List<Assenza> = emptyList()) =
        Dati(servizi = emptyList(), assenze = assenze, impostazioni = imp, timbrature = tim.toList())

    @Test fun giornataCortaDiventaPermessoAOre() {
        val d = BadgeAgenda.sincronizza(dati(t(g, "08:17", "13:21")))
        val s = d.servizi.single()
        assertEquals(BadgeAgenda.ORIGINE, s.origineTurno)
        assertEquals(LocalTime.of(8, 17), s.turno.inizio.toLocalTime())
        val a = d.assenze.single()
        assertEquals(TipoAssenza.PERMESSO_ORARIO, a.tipo)
        assertEquals(152, a.minuti)
    }

    @Test fun giornataCompletaNonHaPermesso() {
        val d = BadgeAgenda.sincronizza(dati(t(g, "08:15", "16:21")))
        assertEquals(1, d.servizi.size)
        assertTrue(d.assenze.isEmpty())
    }

    @Test fun giornataIncompletaNonSiMetteInAgenda() {
        val d = BadgeAgenda.sincronizza(dati(Timbratura(g, LocalTime.of(8, 15), null)))
        assertTrue(d.servizi.isEmpty() && d.assenze.isEmpty())
    }

    @Test fun modificaVecchiaRicalcolaTutto() {
        val primo = BadgeAgenda.sincronizza(dati(t(g, "08:17", "13:21"), t(g.plusDays(1), "08:15", "15:21")))
        assertEquals(listOf(152, 60), primo.assenze.map { it.minuti })
        // correggo il primo giorno: ora ha lavorato tutto
        val corretto = BadgeAgenda.sincronizza(primo.copy(timbrature = listOf(t(g, "08:15", "16:21"), t(g.plusDays(1), "08:15", "15:21"))))
        assertEquals(listOf(60), corretto.assenze.map { it.minuti })
        assertEquals(2, corretto.servizi.size)
        // togliere la timbratura toglie servizio e permesso
        val senza = BadgeAgenda.sincronizza(corretto.copy(timbrature = emptyList()))
        assertTrue(senza.servizi.isEmpty() && senza.assenze.isEmpty())
    }

    @Test fun sincronizzareDueVolteNonCambiaNulla() {
        val una = BadgeAgenda.sincronizza(dati(t(g, "08:17", "13:21")))
        assertEquals(una, BadgeAgenda.sincronizza(una))
    }

    @Test fun assenzaAMano_resta_enonSiDuplica() {
        val ferie = Assenza(1, g, TipoAssenza.FERIE)
        val d = BadgeAgenda.sincronizza(dati(t(g, "08:17", "13:21"), assenze = listOf(ferie)))
        assertEquals(listOf(ferie), d.assenze)
        assertTrue(d.servizi.isEmpty())
    }

    @Test fun permessoAManoSuGiornoTimbratoSiSostituisce() {
        val manuale = Assenza(5, g, TipoAssenza.PERMESSO_ORARIO, "2:32")
        val d = BadgeAgenda.sincronizza(dati(t(g, "08:17", "13:21"), assenze = listOf(manuale)))
        assertEquals(1, d.servizi.size)
        val a = d.assenze.single()
        assertEquals(BadgeAgenda.NOTA, a.note)
        assertEquals(152, a.minuti)
    }

    @Test fun permessoAManoSenzaTimbraturaVaLettoDallaNota() {
        val manuale = Assenza(5, g, TipoAssenza.PERMESSO_ORARIO, "2:32")
        assertEquals(152, BadgeAgenda.minutiPermesso(manuale))
        assertEquals(90, BadgeAgenda.minutiPermesso(Assenza(6, g, TipoAssenza.PERMESSO_ORARIO, minuti = 90)))
        assertEquals(0, BadgeAgenda.minutiPermesso(Assenza(7, g, TipoAssenza.PERMESSO_ORARIO, "visita")))
        val s = Ferie.saldo(Dati(emptyList(), listOf(manuale), imp), 2026)
        assertEquals(152, s.permessiOrariMinuti)
        assertEquals(s.monteMinuti - 152, s.permessiRimanentiMinuti)
    }

    @Test fun permessoScalaDalMonte() {
        val d = BadgeAgenda.sincronizza(dati(t(g, "08:17", "13:21")))
        val s = Ferie.saldo(d, 2026)
        assertEquals(1, s.permessiOrari.size)
        assertEquals(152, s.permessiOrariMinuti)
        assertEquals(s.monteMinuti - 152, s.permessiRimanentiMinuti)
        assertEquals(4 * 456, s.monteMinuti)
    }

    @Test fun cassettoNonVaInNegativoPerIlPermesso() {
        val tim = listOf(t(g, "08:15", "16:45"), t(g.plusDays(1), "08:17", "13:21"))
        assertEquals(24, Cassetto.saldo(tim, ParametriUfficio()))
    }

    @Test fun recuperiAnticipatiSiContanoComeRecuperi() {
        val dati = Dati(emptyList(), listOf(Assenza(1, g, TipoAssenza.RECUPERO_FESTIVO_ANTICIPATO),
            Assenza(2, g.plusDays(1), TipoAssenza.RECUPERO_RIPOSO_ANTICIPATO)), imp)
        val s = Ferie.saldo(dati, 2026)
        assertEquals(1, s.recuperiFestiviGoduti)
        assertEquals(-1.0, s.recuperiFestiviResidui, 0.0)
        assertEquals(TipoAssenza.values().size, TipoAssenza.values().map { it.codice }.toSet().size)
        assertTrue(TipoAssenza.RECUPERO_RIPOSO_ANTICIPATO.riposo)
    }
}
