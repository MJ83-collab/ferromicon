package it.ferromicon

import java.time.LocalDate
import java.time.YearMonth

/** Un versamento dei biglietti emessi a bordo (capotreno): data, totale emesso e premio. */
data class Versamento(
    val id: Long,
    val data: LocalDate,
    /** Totale dei biglietti emessi in questo versamento, in euro. */
    val totaleEmesso: Double,
    /** Premio del versamento, in euro (scritto dall'utente; di partenza il 25% del totale). */
    val premio: Double,
    val note: String = ""
)

/** Totali dei versamenti per mese e per anno, e confronto con le voci del cedolino. */
object Versamenti {

    /** Voci del cedolino che compongono il premio biglietti. */
    val CODICI_PREMIO = listOf("1A28", "1A86", "1A87", "1A99")

    data class Totali(val numero: Int, val emesso: Double, val premio: Double)

    /** Premio suggerito: 25% del totale emesso (voce 1A86). */
    fun premioSuggerito(totaleEmesso: Double): Double = Math.round(totaleEmesso * PremioBiglietti.PERCENTUALE_BIGLIETTO * 100) / 100.0

    private fun somma(l: List<Versamento>) = Totali(l.size, l.sumOf { it.totaleEmesso }, l.sumOf { it.premio })

    fun delMese(v: List<Versamento>, mese: YearMonth): List<Versamento> =
        v.filter { YearMonth.from(it.data) == mese }.sortedBy { it.data }

    fun totaliMese(v: List<Versamento>, mese: YearMonth): Totali = somma(delMese(v, mese))

    fun totaliAnno(v: List<Versamento>, anno: Int): Totali = somma(v.filter { it.data.year == anno })

    /** Somma delle voci del premio biglietti presenti nel cedolino (null se non ce n'è nessuna). */
    fun premioInCedolino(c: Cedolino): Double? {
        val l = c.voci.filter { it.codice.trim().uppercase() in CODICI_PREMIO }.mapNotNull { it.competenza }
        return if (l.isEmpty()) null else l.sum()
    }

    /** Cedolino di un mese, se importato. */
    fun cedolinoDel(cedolini: List<Cedolino>, mese: YearMonth): Cedolino? =
        cedolini.firstOrNull { it.anno == mese.year && it.mese == mese.monthValue }

    /** Testo di confronto tra il premio dei versamenti e quello nel cedolino. */
    fun confronto(premioVersamenti: Double, premioCedolino: Double?): String {
        if (premioCedolino == null) return "Nel cedolino di questo mese non ci sono voci di premio biglietti (1A28, 1A86, 1A87, 1A99)."
        val d = premioCedolino - premioVersamenti
        val verso = when {
            Math.abs(d) < 0.005 -> "I due importi coincidono."
            d > 0 -> "Il cedolino ha ${Competenze.euro(d)} in più."
            else -> "Il cedolino ha ${Competenze.euro(-d)} in meno."
        }
        return "Cedolino: ${Competenze.euro(premioCedolino)} · Versamenti: ${Competenze.euro(premioVersamenti)}. $verso " +
            "Il premio può essere pagato in un mese diverso da quello del versamento: controlla anche i mesi vicini."
    }
}
