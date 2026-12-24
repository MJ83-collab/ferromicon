package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ParentaliTredicesimaTest {
    private fun ced(anno: Int, mese: Int) = Cedolino(
        file = "prova.pdf", anno = anno, mese = mese, periodoTesto = "", valuta = "EUR", livello = "", profilo = "",
        presenze = emptyMap(), componenti = emptyMap(), voci = emptyList(), numeri = emptyMap(), tfr = emptyMap(),
        fondoMese = emptyMap(), fondoAnno = emptyMap(), sommaCompetenze = 0.0, sommaTrattenute = 0.0, controlloOk = true
    )

    @Test fun tredicesimaEQuattordicesimaNonBloccanoIlConfronto() {
        val giorni = listOf(Assenza(1, LocalDate.parse("2026-01-02"), TipoAssenza.PARENTALE))
        assertEquals(1, ParentaliCedolini.confronta(giorni, listOf(ced(2025, 13), ced(2026, 14))).size)
    }
}
