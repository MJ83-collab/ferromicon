package it.ferromicon

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Stato di idoneità alla mansione. L'infortunio non è uno stato: si segna in agenda come assenza.
 * - IDONEO: capotreno o macchinista con i turni di sempre.
 * - INIDONEO_TEMPORANEO: resta capotreno (livello e retribuzione fissa della figura, art. 15 punto 6 del contratto
 *   aziendale) ma lavora in ufficio con orario d'ufficio; senza le voci legate ai turni (scorta, condotta, notturno...).
 * - INIDONEO_DEFINITIVO: passa a ufficio/staff, mantiene il livello (B1) ma non ha le indennità di capotreno o macchinista.
 */
enum class StatoIdoneita(val etichetta: String) {
    IDONEO("Idoneo"),
    INIDONEO_TEMPORANEO("Inidoneo temporaneo (capotreno in ufficio)"),
    INIDONEO_DEFINITIVO("Inidoneo definitivo (ufficio/staff)")
}

/** Avviso prima della visita al sanitario. */
object VisitaMedica {
    const val GIORNI_AVVISO = 7L

    /** Giorno dell'avviso (una settimana prima). */
    fun giornoAvviso(visita: LocalDate): LocalDate = visita.minusDays(GIORNI_AVVISO)

    /** Giorni che mancano alla visita; negativo se è passata. */
    fun giorniAllaVisita(visita: LocalDate, oggi: LocalDate): Long = ChronoUnit.DAYS.between(oggi, visita)

    fun testo(visita: LocalDate, oggi: LocalDate): String = when (val g = giorniAllaVisita(visita, oggi)) {
        0L -> "Visita medica: oggi."
        1L -> "Visita medica: domani."
        in 2L..GIORNI_AVVISO -> "Visita medica tra $g giorni."
        in 8L..Long.MAX_VALUE -> "Prossima visita medica tra $g giorni."
        else -> "Visita medica passata da ${-g} giorni: aggiorna la data in Impostazioni."
    }
}

/**
 * Perdita stipendiale mensile rispetto a quando si è idonei. Il riferimento è la media delle voci ordinarie
 * (lordo senza mensilità extra, premio, arretrati, rimborsi e indennizzi di malattia, infortunio e maternità)
 * degli ultimi 12 cedolini fino al mese dell'evento. La perdita di un mese è riferimento meno lo stesso lordo ordinario.
 */
object PerditaStipendio {
    /** Voci che non fanno parte della paga ordinaria di un mese. */
    val VOCI_ESCLUSE = setOf(
        "0226", "1100", "1200", "5Z59", "87ZD",
        "5J30", "5J58", "5J85", "5JA2", "5JA3", "5JA9", "5WGC"
    )

    data class Riferimento(val media: Double, val mesi: Int)
    data class Mese(val anno: Int, val mese: Int, val ordinario: Double, val riferimento: Double, val netto: Double? = null) {
        val perdita: Double get() = (riferimento - ordinario).coerceAtLeast(0.0)
    }

    /** Lordo ordinario: totale competenze senza le voci escluse. */
    fun ordinario(c: Cedolino): Double =
        c.lordo - c.voci.filter { it.codice in VOCI_ESCLUSE }.sumOf { it.competenza ?: 0.0 }

    private fun chiave(c: Cedolino) = (c.anno ?: 0) * 100 + (c.mese ?: 0)

    /** Media degli ultimi 12 cedolini ordinari fino al mese di [evento]; null con meno di 3 cedolini. */
    fun riferimento(cedolini: List<Cedolino>, evento: LocalDate): Riferimento? {
        val limite = evento.year * 100 + evento.monthValue
        val prima = cedolini.filter { it.ordinario && it.anno != null && chiave(it) <= limite }
            .sortedBy { chiave(it) }.takeLast(12)
        if (prima.size < 3) return null
        return Riferimento(prima.sumOf { ordinario(it) } / prima.size, prima.size)
    }

    /** Perdita di ogni cedolino ordinario dopo il mese dell'evento. */
    fun perMese(cedolini: List<Cedolino>, evento: LocalDate): List<Mese> {
        val rif = riferimento(cedolini, evento) ?: return emptyList()
        val limite = evento.year * 100 + evento.monthValue
        return cedolini.filter { it.ordinario && it.anno != null && chiave(it) > limite }
            .sortedBy { chiave(it) }
            .map { Mese(it.anno!!, it.mese!!, ordinario(it), rif.media, it.netto) }
    }
}
