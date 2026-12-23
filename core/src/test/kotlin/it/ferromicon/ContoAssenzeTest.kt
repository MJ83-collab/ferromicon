package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class ContoAssenzeTest {

    private fun g(n: Int, testo: String) = GiornoDiario(LocalDate.of(2026, 3, n), testo, testo)
    private fun a(n: Int, mese: Int, t: TipoAssenza) = Assenza(n * 100L + mese, LocalDate.of(2026, mese, n), t)

    private val diari = listOf(Diario("1", "X", "", "", YearMonth.of(2026, 3), listOf(g(2, "Ferie"), g(3, "Malattia"))))
    private val dati = Dati(emptyList(), listOf(
        a(2, 3, TipoAssenza.FERIE), a(3, 3, TipoAssenza.FERIE), a(5, 2, TipoAssenza.FERIE), a(20, 12, TipoAssenza.FERIE)))
    private val oggi = LocalDate.of(2026, 6, 1)

    @Test
    fun passato_dal_diario_futuro_dall_agenda() {
        val r = ContoAssenze.anno(dati, diari, 2026, oggi)
        assertEquals(ContoAssenze.Riga(fatti = 1, daConfermare = 1, programmati = 1), r[TipoAssenza.FERIE])
        assertEquals(1, r[TipoAssenza.MALATTIA]?.fatti)
    }

    @Test
    fun segnala_le_differenze() {
        val d = ContoAssenze.differenze(dati, diari, 2026, oggi)
        assertEquals(listOf(LocalDate.of(2026, 3, 3)), d.map { it.data })
    }

    @Test
    fun riconosce_i_nuovi_tipi() {
        assertEquals(TipoAssenza.PARENTALE, DiarioBordo.tipoDaTesto("Congedo parentale"))
        assertEquals(TipoAssenza.LUTTO, DiarioBordo.tipoDaTesto("Permesso lutto"))
        assertEquals(TipoAssenza.DONAZIONE_SANGUE, DiarioBordo.tipoDaTesto("Donazione sangue"))
    }
}
