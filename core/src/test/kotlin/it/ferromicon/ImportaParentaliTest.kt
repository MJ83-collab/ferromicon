package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

class ImportaParentaliTest {
    private fun richiesta(nascita: String, da: String, a: String, stato: String = "Accettata") =
        "M2049 - Prova - 2023\nRossi\n123\nSede\nBimbo\n$nascita\n1 maggio 2023\n$da\n$a\n10\nAltro\n$stato\n01/01/2023\n01/01/2023\n"

    @Test
    fun elencoSenzaDoppioniEConNascitaPiuFrequente() {
        val testo = richiesta("02/02/2020", "01/03/2023", "03/03/2023") + richiesta("02/02/2023", "01/03/2023", "03/03/2023") +
            richiesta("02/02/2020", "10/03/2023", "10/03/2023") + richiesta("02/02/2020", "20/03/2023", "21/03/2023", "Rifiutata")
        val p = ImportaParentali.leggi(testo)
        assertEquals(2, p.size)
        val dati = Dati(servizi = emptyList(), assenze = emptyList(), impostazioni = Impostazioni(
            figli = listOf(Figlio(7, "Bimbo", LocalDate.of(2020, 2, 2), usatiPrima = 30))))
        val e = ImportaParentali.applica(dati, p, 100, LocalDateTime.of(2026, 1, 1, 0, 0))
        assertEquals(4, e.giorniNuovi)
        val f = e.dati.impostazioni.figli.single()
        assertEquals(26, f.usatiPrima)
        assertEquals(LocalDate.of(2023, 3, 10), f.ultimoGiorno)
        assertEquals(4, e.dati.assenze.count { it.figlio == 7L })
        assertEquals(0, ImportaParentali.applica(e.dati, p, 200, LocalDateTime.of(2026, 1, 1, 0, 0)).giorniNuovi)
    }

    @Test
    fun domandaInpsConFiglio() {
        val p = ImportaParentali.leggi("INPS\nTipo di domanda: Congedo parentale\nPeriodo richiesto: dal 01/03/2023 al 02/03/2023\n" +
            "Dati del minore per il quale si richiede\nCognome: ROSSI Nome: BIMBO\nNato il: 02/02/2020\n").single()
        assertEquals("BIMBO", p.nome)
        assertEquals(LocalDate.of(2020, 2, 2), p.nascita)
    }

    @Test
    fun a999DiventaParentaleMaLaCorrezioneAManoResta() {
        val g = LocalDate.of(2025, 9, 1)
        val diario = Diario("", "", "", "", YearMonth.of(2025, 9),
            listOf(GiornoDiario(g, "A999", "Assenza da Assenza da certifi")), null)
        val figli = Impostazioni(figli = listOf(Figlio(7, "Bimbo", LocalDate.of(2020, 2, 2))))
        val dalDiario = Dati(emptyList(), listOf(Assenza(1, g, TipoAssenza.ALTRO, "Assenza da Assenza da certifi")), figli)
        assertEquals(TipoAssenza.PARENTALE, ControlloDiario.parentaliAutomatici(listOf(diario), dalDiario, true)!!.assenze.single().tipo)
        val aMano = Dati(emptyList(), listOf(Assenza(1, g, TipoAssenza.MALATTIA)), figli)
        assertNull(ControlloDiario.parentaliAutomatici(listOf(diario), aMano, false))
        assertEquals(0, ConteggioParentali.calcola(aMano, listOf(diario)).assenze.count { it.tipo == TipoAssenza.PARENTALE })
    }
}
