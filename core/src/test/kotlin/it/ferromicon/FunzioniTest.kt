package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FunzioniTest {
    @Test fun ufficioNonVedeIlTreno() {
        assertFalse(Funzioni.visibile(44, Profilo.UFFICIO))
        assertFalse(Funzioni.visibile(50, Profilo.UFFICIO))
        assertTrue(Funzioni.visibile(49, Profilo.UFFICIO))
        assertTrue(Funzioni.visibile(51, Profilo.UFFICIO))
    }

    @Test fun ogniStrumentoStaInUnaSolaSezione() {
        val id = Funzioni.SEZIONI.flatMap { it.second }
        assertEquals(id.size, id.toSet().size)
        assertTrue(id.containsAll(Funzioni.PREFERITI_INIZIALI + Funzioni.SOLO_UFFICIO + Funzioni.SOLO_CAPOTRENO + Funzioni.SOLO_TRENO))
        // Gli strumenti definiti nel menu devono essere tutti in una sezione, e viceversa.
        val f = listOf(java.io.File("../app/src/main/kotlin/it/ferromicon/MainActivity.kt"),
            java.io.File("app/src/main/kotlin/it/ferromicon/MainActivity.kt")).first { it.exists() }
        val nelMenu = Regex("""(?m)^\s+Strumento\(.*, (\d+)\),?$""").findAll(f.readText()).map { it.groupValues[1].toInt() }.toList()
        assertEquals(id.sorted(), nelMenu.sorted())
    }

    @Test fun capotreno() {
        assertTrue(Funzioni.visibile(50, Profilo.CAPOTRENO))
        assertTrue(Funzioni.visibile(44, Profilo.CAPOTRENO))
        assertFalse(Funzioni.visibile(49, Profilo.CAPOTRENO))
    }

    @Test fun macchinistaNonVedeLeFunzioniDiUfficioNeCapotreno() {
        assertFalse(Funzioni.visibile(50, Profilo.MACCHINISTA))
        assertFalse(Funzioni.visibile(41, Profilo.MACCHINISTA))
        assertEquals(true, Funzioni.visibile(44, Profilo.MACCHINISTA))
    }
}
