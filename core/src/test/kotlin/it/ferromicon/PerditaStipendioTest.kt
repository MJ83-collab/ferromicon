package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class PerditaStipendioTest {
    private fun voce(cod: String, v: Double) = VoceCedolino(cod, "", cod, null, null, null, null, v)

    private fun ced(anno: Int, mese: Int, lordo: Double, vararg extra: VoceCedolino) = Cedolino(
        file = "", anno = anno, mese = mese, periodoTesto = "", valuta = "", livello = "B1", profilo = "",
        presenze = emptyMap(), componenti = emptyMap(), voci = extra.toList(),
        numeri = mapOf("totCompetenze" to lordo), tfr = emptyMap(), fondoMese = emptyMap(), fondoAnno = emptyMap(),
        sommaCompetenze = lordo, sommaTrattenute = 0.0, controlloOk = true)

    private val evento = LocalDate.of(2026, 3, 28)

    private fun prima(): List<Cedolino> =
        (0 until 14).map { k -> // da gennaio 2025 a febbraio 2026
            val a = 2025 + k / 12; val m = k % 12 + 1
            ced(a, m, if (m == 7) 6500.0 else 3800.0, voce("1200", if (m == 7) 2700.0 else 0.0))
        } + ced(2026, 3, 3800.0)

    @Test fun mediaIgnoraLeVociStraordinarie() {
        val c = (1..12).map { ced(2025, it, if (it == 7) 6500.0 else 3800.0, voce("1200", if (it == 7) 2700.0 else 0.0)) }
        val r = PerditaStipendio.riferimento(c, evento)!!
        assertEquals(3800.0, r.media, 0.001)
        assertEquals(12, r.mesi)
    }

    @Test fun usaGliUltimiDodiciFinoAlMeseDellEvento() {
        val r = PerditaStipendio.riferimento(prima() + ced(2026, 4, 1000.0), evento)!!
        assertEquals(12, r.mesi)
        assertEquals(3800.0, r.media, 0.001)
    }

    @Test fun troppoPochiCedoliniNonBastano() {
        assertNull(PerditaStipendio.riferimento(listOf(ced(2026, 2, 3800.0), ced(2026, 3, 3800.0)), evento))
    }

    @Test fun perditaMensile() {
        val dopo = listOf(
            ced(2026, 5, 6000.0, voce("5JA3", 3000.0)),            // indennizzo INAIL escluso: ordinario 3000
            ced(2026, 9, 2905.74),
            ced(2026, 7, 5657.0, voce("1200", 2757.0)))            // quattordicesima esclusa: ordinario 2900
        val mesi = PerditaStipendio.perMese(prima() + dopo, evento)
        assertEquals(listOf(5, 7, 9), mesi.map { it.mese })
        assertEquals(800.0, mesi[0].perdita, 0.001)
        assertEquals(900.0, mesi[1].perdita, 0.001)
        assertEquals(3800.0 - 2905.74, mesi[2].perdita, 0.001)
    }

    @Test fun nessunaPerditaSeSiGuadagnaDiPiu() {
        val mesi = PerditaStipendio.perMese(prima() + ced(2026, 8, 4000.0), evento)
        assertEquals(0.0, mesi.single().perdita, 0.001)
    }

    @Test fun statoIdoneitaPerData() {
        val imp = Impostazioni(profilo = Profilo.CAPOTRENO, cambiProfilo = listOf(
            CambioProfilo(LocalDate.of(2026, 6, 16), Profilo.UFFICIO, "Inidoneo temporaneo"),
            CambioProfilo(LocalDate.of(2027, 2, 1), Profilo.UFFICIO, "Inidoneo definitivo")))
        assertEquals(StatoIdoneita.IDONEO, imp.statoIdoneitaIl(LocalDate.of(2026, 6, 15)))
        assertEquals(StatoIdoneita.INIDONEO_TEMPORANEO, imp.statoIdoneitaIl(LocalDate.of(2026, 12, 1)))
        assertEquals(StatoIdoneita.INIDONEO_DEFINITIVO, imp.statoIdoneitaIl(LocalDate.of(2027, 3, 1)))
    }

    @Test fun avvisoVisita() {
        val v = LocalDate.of(2027, 1, 11)
        assertEquals(LocalDate.of(2027, 1, 4), VisitaMedica.giornoAvviso(v))
        assertEquals("Visita medica tra 7 giorni.", VisitaMedica.testo(v, LocalDate.of(2027, 1, 4)))
        assertEquals("Visita medica: domani.", VisitaMedica.testo(v, LocalDate.of(2027, 1, 10)))
        assertEquals("Prossima visita medica tra 30 giorni.", VisitaMedica.testo(v, LocalDate.of(2026, 12, 12)))
    }
}
