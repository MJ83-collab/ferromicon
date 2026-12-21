package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs

/** Testi e immagini inventati: nessun dato personale. */
class ScannerWelfareTest {
    private val oggi = LocalDate.of(2026, 12, 21)

    private fun dentro(a: FloatArray, x: Int, y: Int): Boolean = (0 until 4).all { i ->
        val j = (i + 1) % 4
        (a[j * 2] - a[i * 2]) * (y - a[i * 2 + 1]) - (a[j * 2 + 1] - a[i * 2 + 1]) * (x - a[i * 2]) >= 0
    }

    private fun foto(w: Int, h: Int, foglio: FloatArray): IntArray = IntArray(w * h) { p ->
        val x = p % w; val y = p / w
        val rumore = (x * 31 + y * 17) % 13 - 6
        when {
            !dentro(foglio, x, y) -> 70 + x / 10 + rumore          // tavolo con luce non uniforme
            y % 12 < 3 && x % 7 < 4 -> 60 + rumore                 // righe di testo
            else -> 215 - y / 10 + rumore                          // carta con un po' d'ombra
        }.coerceIn(0, 255)
    }

    @Test fun trovaIlFoglioStorto() {
        val vero = floatArrayOf(30f, 25f, 170f, 40f, 160f, 240f, 20f, 225f)
        val t = BordiFoglio.trova(foto(200, 270, vero), 200, 270)
        assertNotNull(t)
        t!!
        for (i in 0 until 8) assertTrue("angolo $i: ${t[i]} invece di ${vero[i]}", abs(t[i] - vero[i]) <= 6f)
    }

    @Test fun senzaFoglioNonInventa() {
        assertNull(BordiFoglio.trova(IntArray(200 * 200) { 128 }, 200, 200))
    }

    @Test fun angoliIncrociatiNonValidi() {
        assertTrue(BordiFoglio.valido(floatArrayOf(0f, 0f, 10f, 0f, 10f, 10f, 0f, 10f)))
        assertFalse(BordiFoglio.valido(floatArrayOf(0f, 0f, 10f, 10f, 10f, 0f, 0f, 10f)))
    }

    @Test fun sfondoBiancoTestoScuro() {
        val w = 100; val h = 100
        val px = IntArray(w * h) { p -> val v = if (p % w % 10 < 2 && p / w % 10 < 5) 40 else 170; (255 shl 24) or (v shl 16) or (v shl 8) or v }
        SfondoChiaro.applica(px, w, h)
        assertTrue(SfondoChiaro.luce(px[5 + 7 * w]) >= 240)
        assertTrue(SfondoChiaro.luce(px[0]) <= 90)
    }

    @Test fun fatturaDentista() {
        val p = SmistaWelfare.proponi("STUDIO DENTISTICO ESEMPIO\nPaziente nato il 03/02/2024\nFattura n. 12 del 15/11/2026\nTotale 100,00", oggi)
        assertEquals(CartellaWelfare.SANITARI, p.cartella)
        assertEquals("Fattura Dentista", p.nome)
        assertEquals(LocalDate.of(2026, 11, 15), p.data)
        assertTrue(p.spesa)
    }

    @Test fun mensaScolastica() {
        val p = SmistaWelfare.proponi("Ricevuta di pagamento\nMensa scolastica, scuola primaria\nMilano, 4 ottobre 2026", oggi)
        assertEquals(CartellaWelfare.SCUOLA, p.cartella)
        assertEquals("Ricevuta Mensa", p.nome)
        assertEquals(LocalDate.of(2026, 10, 4), p.data)
    }

    @Test fun abbonamentoESpesaGenerica() {
        assertEquals(CartellaWelfare.ALTRO, SmistaWelfare.proponi("Abbonamento annuale trasporto pubblico", oggi).cartella)
        assertEquals(CartellaWelfare.RIMBORSI, SmistaWelfare.proponi("Fattura n. 3\nTotale 20,00", oggi).cartella)
    }

    @Test fun testoVuotoNonRiconosciuto() {
        val p = SmistaWelfare.proponi("", oggi)
        assertFalse(p.riconosciuto)
        assertNull(p.data)
        assertEquals("Documento", p.nome)
    }

    @Test fun nomeDelFileCaricato() {
        val p = SmistaWelfare.proponi("", oggi, "referto_ginocchio.pdf")
        assertEquals("referto ginocchio", p.nome)
        assertEquals(CartellaWelfare.SANITARI, p.cartella)
    }

    @Test fun dateFutureEScadenzeScartate() {
        assertNull(SmistaWelfare.data("Scadenza 10/12/2026", oggi))
        assertNull(SmistaWelfare.data("Data 10/01/2027", oggi))
        assertNull(SmistaWelfare.data("Data 45/13/2026", oggi))
        assertEquals(LocalDate.of(2026, 3, 1), SmistaWelfare.data("01/02/2026\nData: 01.03.26", oggi))
    }

    @Test fun nomeFileEPercorso() {
        assertEquals("2026-12-21 Visita A B.pdf", SmistaWelfare.nomeFile(oggi, " Visita: A/B. "))
        assertEquals("2026-12-21 Documento.pdf", SmistaWelfare.nomeFile(oggi, "//"))
        assertEquals(listOf("2026", "Scuola e figli"), SmistaWelfare.percorso(oggi, CartellaWelfare.SCUOLA))
    }
}
