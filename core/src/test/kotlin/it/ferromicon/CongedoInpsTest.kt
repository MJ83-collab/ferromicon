package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CongedoInpsTest {
    // Testi inventati: nessun dato personale.
    private val ricevuta = """
        RICEVUTA
        Domanda di maternita' on line
        Sede INPS: ESEMPIO
        Richiedente: MARIO ROSSI
        Domanda di: Congedo parentale domanda per i lavoratori dipendenti
        Periodo richiesto: 03/02/2026 - 05/02/2026
        Numero di protocollo: INPS.0000.01/01/2026.0000001
        Data di presentazione: 20/01/2026
    """.trimIndent()

    private val riepilogo = """
        RIEPILOGO DATI
        Sede INPS: ESEMPIO
        Numero di protocollo: INPS.0000.01/01/2026.0000002
        Data di presentazione: 20/01/2026
        Tipo di domanda: Congedo parentale
        Periodo richiesto: dal 10/03/2026 al 10/03/2026
        Periodo richiesto: dal 01/04/2026 al 02/04/2026
    """.trimIndent()

    @Test fun ricevuta() {
        val d = CongedoInps.leggi(ricevuta)!!
        assertTrue(d.parentale)
        assertEquals("INPS.0000.01/01/2026.0000001", d.protocollo)
        assertEquals(LocalDate.of(2026, 1, 20), d.presentata)
        assertEquals(listOf(LocalDate.of(2026, 2, 3) to LocalDate.of(2026, 2, 5)), d.periodi)
        assertEquals(3, d.giorni)
    }

    @Test fun riepilogoConPiuPeriodi() {
        val d = CongedoInps.leggi(riepilogo)!!
        assertEquals(2, d.periodi.size)
        assertEquals(3, d.giorni)
        assertTrue(d.nota.contains("0000002"))
    }

    @Test fun nonDomanda() {
        assertNull(CongedoInps.leggi("Cedolino di gennaio 2026"))
        assertNull(CongedoInps.leggi("INPS congedo Periodo richiesto: 05/02/2026 - 03/02/2026"))
    }
}
