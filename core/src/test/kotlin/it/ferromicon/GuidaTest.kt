package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

class GuidaTest {
    @Test fun guidaAggiornataAllaVersione() {
        val f = listOf(File("../app/build.gradle.kts"), File("app/build.gradle.kts")).first { it.exists() }
        val v = Regex("versionName = \"([^\"]+)\"").find(f.readText())!!.groupValues[1]
        assertEquals("Aggiorna Guida.VERSIONE e le voci della guida per la $v", v, Guida.VERSIONE)
    }

    @Test fun ricerca() {
        assertTrue(Guida.cerca("m2040").any { it.titolo == "Modulo M2040" })
        assertTrue(Guida.cerca("disponibilita").isNotEmpty())
        assertEquals(Guida.VOCI.size, Guida.cerca("").size)
    }

    @Test fun righeM2040() {
        val g = { d: Int -> LocalDate.of(2027, 3, d) }
        val a = listOf(Assenza(1, g(3), TipoAssenza.FERIE), Assenza(2, g(4), TipoAssenza.FERIE), Assenza(3, g(6), TipoAssenza.FERIE),
            Assenza(4, g(5), TipoAssenza.RIPOSO), Assenza(5, g(9), TipoAssenza.PERMESSO_EX_FESTIVITA))
        assertEquals(listOf(Modulo2040.Riga(3, 4, "Ferie", "A003"), Modulo2040.Riga(6, 6, "Ferie", "A003"),
            Modulo2040.Riga(9, 9, "Festività Soppresse", "A018")), Modulo2040.righe(a, YearMonth.of(2027, 3)))
        val c = Modulo2040.campi(Impostazioni(cid = "0000000", nome = "Prova", impianto = "X"), YearMonth.of(2027, 3),
            Modulo2040.righe(a, YearMonth.of(2027, 3)), g(31))
        assertEquals("marzo", c["mese"]); assertEquals("A018", c["codice_3"]); assertEquals("31 marzo 2027", c["data"])
    }
}
