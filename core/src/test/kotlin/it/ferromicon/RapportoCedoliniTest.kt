package it.ferromicon

import org.junit.Assert.assertEquals
import org.junit.Test

class RapportoCedoliniTest {
    private fun voce(desc: String, v: Double) = VoceCedolino("X", "", desc, null, null, null, null, v)

    private fun ced(anno: Int, mese: Int, lordo: Double, netto: Double, vararg extra: VoceCedolino) = Cedolino(
        file = "", anno = anno, mese = mese, periodoTesto = "", valuta = "", livello = "B1", profilo = "",
        presenze = emptyMap(), componenti = emptyMap(), voci = extra.toList(),
        numeri = mapOf("totCompetenze" to lordo, "netto" to netto), tfr = emptyMap(), fondoMese = emptyMap(),
        fondoAnno = emptyMap(), sommaCompetenze = lordo, sommaTrattenute = 0.0, controlloOk = true)

    @Test fun righeOrdinateEConVociPrincipali() {
        val r = RapportoCedolini.righe(listOf(
            ced(2026, 2, 3000.0, 2200.0),
            ced(2025, 12, 3500.0, 2500.0, voce("Indennita scorta treno", 200.0), voce("Lav. notturno", 50.0),
                voce("Straordinario", 100.0), voce("Indennita residenza", 30.0)),
            ced(2025, 13, 3000.0, 2300.0)))
        assertEquals(2, r.size)
        assertEquals(2025, r[0].anno)
        assertEquals(200.0, r[0].scorta, 0.001)
        assertEquals(50.0, r[0].notturno, 0.001)
        assertEquals(100.0, r[0].straordinario, 0.001)
        assertEquals(30.0, r[0].indennita, 0.001)
    }

    @Test fun totaliPerAnnoComprendonoLeMensilitaAggiuntive() {
        val t = RapportoCedolini.perAnno(listOf(
            ced(2025, 1, 3000.0, 2000.0), ced(2025, 2, 3200.0, 2100.0), ced(2025, 13, 3000.0, 2300.0),
            ced(2026, 1, 2900.0, 2000.0)))
        assertEquals(2, t.size)
        assertEquals(3, t[0].cedolini)
        assertEquals(9200.0, t[0].lordo, 0.001)
        assertEquals(6400.0, t[0].netto, 0.001)
        assertEquals(3100.0, t[0].mediaOrdinaria, 0.001)
    }
}
