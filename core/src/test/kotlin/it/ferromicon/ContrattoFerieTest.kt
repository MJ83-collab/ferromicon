package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ContrattoFerieTest {
    private fun d(a: Int, m: Int, g: Int) = LocalDate.of(a, m, g)

    @Test fun permessiAnzianitaAssuntoPrima2003() {
        assertEquals(3.0, Ferie.permessiAnzianita(d(1999, 5, 1), 2026), 0.0)
    }

    @Test fun permessiAnzianitaDopo2003() {
        val ass = d(2010, 3, 1)
        assertEquals(0.0, Ferie.permessiAnzianita(ass, 2017), 0.0)
        assertEquals(1.0, Ferie.permessiAnzianita(ass, 2018), 0.0)   // 8 anni a marzo 2018: primo semestre
        assertEquals(1.0, Ferie.permessiAnzianita(ass, 2019), 0.0)
        assertEquals(2.0, Ferie.permessiAnzianita(ass, 2020), 0.0)   // 10 anni a marzo 2020
        assertEquals(3.0, Ferie.permessiAnzianita(ass, 2022), 0.0)   // 12 anni
        assertEquals(3.0, Ferie.permessiAnzianita(ass, 2030), 0.0)
    }

    @Test fun permessiAnzianitaSecondoSemestreMeta() {
        assertEquals(0.5, Ferie.permessiAnzianita(d(2010, 9, 1), 2018), 0.0)
        assertEquals(1.0, Ferie.permessiAnzianita(d(2010, 9, 1), 2019), 0.0)
        assertEquals(0.0, Ferie.permessiAnzianita(null, 2026), 0.0)
    }

    @Test fun ferieContinuative() {
        val ferie = (20..26).map { Assenza(it.toLong(), d(2026, 7, it), TipoAssenza.FERIE) }
        assertEquals(7, Ferie.ferieContinuative(ferie, 2026))
        val conRiposi = ferie + listOf(Assenza(90, d(2026, 7, 27), TipoAssenza.RIPOSO_SETTIMANALE),
            Assenza(91, d(2026, 7, 28), TipoAssenza.RIPOSO_SETTIMANALE)) +
            (29..31).map { Assenza(it.toLong(), d(2026, 7, it), TipoAssenza.FERIE) }
        assertEquals(12, Ferie.ferieContinuative(conRiposi, 2026))
        // solo riposi: non conta
        assertEquals(0, Ferie.ferieContinuative(listOf(Assenza(1, d(2026, 7, 5), TipoAssenza.RIPOSO)), 2026))
        // ferie fuori dalla finestra
        assertEquals(0, Ferie.ferieContinuative((10..20).map { Assenza(it.toLong(), d(2026, 2, it), TipoAssenza.FERIE) }, 2026))
    }

    @Test fun nuoviPermessiNonSonoFerie() {
        val dati = Dati(emptyList(), listOf(
            Assenza(1, d(2026, 3, 2), TipoAssenza.LUTTO), Assenza(2, d(2026, 3, 3), TipoAssenza.LUTTO),
            Assenza(3, d(2026, 4, 1), TipoAssenza.GRAVE_INFERMITA), Assenza(4, d(2026, 5, 5), TipoAssenza.DONAZIONE_SANGUE)),
            Impostazioni(profilo = Profilo.CAPOTRENO, dataAssunzione = d(2010, 3, 1)))
        val s = Ferie.saldo(dati, 2026)
        assertEquals(2, s.lutto); assertEquals(1, s.graveInfermita); assertEquals(1, s.donazioneSangue)
        assertEquals(0, s.ferieGodute)
        assertEquals(3, s.permessiAggiuntivi)
        assertTrue(s.note.any { it.contains("Permessi per anzianità") })
    }

    @Test fun permessoScrittoAManoPrevale() {
        val dati = Dati(emptyList(), emptyList(), Impostazioni(profilo = Profilo.CAPOTRENO, dataAssunzione = d(1990, 1, 1), permessiAggiuntivi = 2))
        assertEquals(2, Ferie.saldo(dati, 2026).permessiAggiuntivi)
    }

    @Test fun riposiDovutiPerFestaLavorata() {
        assertEquals(1.0, RecuperoFestivi.riposiDovuti(4 * 60, false), 0.0)
        assertEquals(0.5, RecuperoFestivi.riposiDovuti(3 * 60, false), 0.0)
        assertEquals(2.0, RecuperoFestivi.riposiDovuti(5 * 60, true), 0.0)
    }

    @Test fun scadenzaNelTurno() {
        val s = RecuperoFestivi.stati(2026, d(2026, 1, 2)).first { it.data == d(2026, 1, 1) }
        assertEquals(d(2026, 1, 31), s.scadenzaNelTurno)
        assertEquals(d(2026, 4, 1), s.scadenza)
    }

    @Test fun codiciAssenzaUnici() {
        assertEquals(TipoAssenza.values().size, TipoAssenza.values().map { it.codice }.toSet().size)
    }
}
