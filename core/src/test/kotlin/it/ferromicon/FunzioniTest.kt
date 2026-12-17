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
