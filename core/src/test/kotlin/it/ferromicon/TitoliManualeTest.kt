package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TitoliManualeTest {
    private val pagine = listOf(
        "MANUALE DI PROVA\nIntestazione ripetuta\nINDICE\n1. Primo argomento _ _ _ _ _ 2\n2. Secondo argomento _ _ _ _ _ 3",
        "Intestazione ripetuta\n1. Primo argomento\nTesto normale della pagina, con una frase lunga.\n• PUNTO ELENCO\n38 Ore medie\nArt. 17.2.2",
        "Intestazione ripetuta\n2. Secondo argomento\n2.1 Dettaglio del secondo\nCapitolo 3: NORME FINALI\nNELL'OTTICA DI\nUN TITOLO SPEZZATO",
        "Intestazione ripetuta\n3. Ultimo argomento:\nALLEGATO A"
    )

    @Test fun trovaTitoli() {
        val t = TitoliManuale.trova(pagine)
        val testi = t.map { it.testo }
        assertTrue(testi.contains("1. Primo argomento"))
        assertEquals(2, t.first { it.testo == "1. Primo argomento" }.pagina)
        assertTrue(testi.contains("2.1 Dettaglio del secondo"))
        assertTrue(testi.contains("Capitolo 3: NORME FINALI"))
        assertTrue(testi.contains("NELL'OTTICA DI UN TITOLO SPEZZATO"))
        assertTrue(testi.contains("ALLEGATO A"))
    }

    @Test fun scartaRigheNonTitoli() {
        val testi = TitoliManuale.trova(pagine).map { it.testo }
        assertFalse(testi.any { it.contains("_ _") })
        assertFalse(testi.contains("Intestazione ripetuta"))
        assertFalse(testi.contains("• PUNTO ELENCO"))
        assertFalse(testi.contains("38 Ore medie"))
        assertFalse(testi.contains("Art. 17.2.2"))
        assertFalse(testi.contains("3. Ultimo argomento:"))
    }

    @Test fun pdfSenzaTesto() {
        assertTrue(TitoliManuale.trova(listOf("", "")).isEmpty())
    }
}
