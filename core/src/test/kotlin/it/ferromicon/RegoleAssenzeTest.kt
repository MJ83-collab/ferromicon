package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class RegoleAssenzeTest {
    private fun a(id: Long, g: String, t: TipoAssenza) = Assenza(id, LocalDate.parse(g), t)

    @Test fun ogniTipoHaUnaScheda() {
        TipoAssenza.values().forEach { RegoleAssenze.scheda(it) }
    }

    @Test fun conteggioEAvvisi() {
        val as_ = listOf(
            a(1, "2026-03-01", TipoAssenza.GRAVE_INFERMITA), a(2, "2026-03-02", TipoAssenza.GRAVE_INFERMITA),
            a(3, "2026-05-01", TipoAssenza.GRAVE_INFERMITA), a(4, "2026-05-02", TipoAssenza.GRAVE_INFERMITA),
            a(5, "2025-05-02", TipoAssenza.GRAVE_INFERMITA)
        )
        assertEquals(4, RegoleAssenze.conteggio(as_, 2026)[TipoAssenza.GRAVE_INFERMITA])
        val righe = RegoleAssenze.righe(RegoleAssenze.scheda(TipoAssenza.LUTTO), as_, 2026, Impostazioni())
        assertTrue(righe.any { it.startsWith("⚠️") })
    }

    @Test fun periodiDiFila() {
        val as_ = listOf(a(1, "2026-01-01", TipoAssenza.PARENTALE), a(2, "2026-01-02", TipoAssenza.PARENTALE), a(3, "2026-01-05", TipoAssenza.PARENTALE))
        assertEquals(2, RegoleAssenze.periodi(as_, TipoAssenza.PARENTALE).size)
    }

    @Test fun incrocioCedolini() {
        val voce = VoceCedolino("X1", "", "CONGEDO PARENTALE", null, 2.0, null, 10.0, null)
        val ced = cedolino(2026, 2, listOf(voce))
        val as_ = listOf(a(1, "2026-01-20", TipoAssenza.PARENTALE), a(2, "2026-01-21", TipoAssenza.PARENTALE))
        val m = ParentaliCedolini.confronta(as_, listOf(ced))
        assertEquals(YearMonth.of(2026, 1), m.first().mese)
        assertEquals(2, m.first().giorniAgenda)
        assertEquals(2.0, m.first().quantita, 0.001)
    }

    private fun cedolino(anno: Int, mese: Int, voci: List<VoceCedolino>) = Cedolino(
        file = "prova.pdf", anno = anno, mese = mese, periodoTesto = "", valuta = "EUR", livello = "", profilo = "",
        presenze = emptyMap(), componenti = emptyMap(), voci = voci, numeri = emptyMap(), tfr = emptyMap(),
        fondoMese = emptyMap(), fondoAnno = emptyMap(), sommaCompetenze = 0.0, sommaTrattenute = 0.0, controlloOk = true
    )
}
