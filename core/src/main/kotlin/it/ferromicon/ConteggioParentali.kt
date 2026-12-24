package it.ferromicon

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Conteggio del congedo parentale incrociando agenda e diari di bordo, con le regole della circolare INPS 130/2026
 * (da riassunti di stampa). Non modifica l'agenda: restituisce le assenze da usare per i conteggi.
 */
object ConteggioParentali {

    private enum class Stato { PARENTALE, LAVORO, RIPOSO, FERIE_MALATTIA, ALTRA_ASSENZA, IGNOTO }

    data class Esito(
        /** Assenze dell'agenda più i giorni parentali ricavati. */
        val assenze: List<Assenza>,
        /** Riposi e festivi dentro il periodo, contati come parentale. */
        val riposi: List<LocalDate>,
        val avvisi: List<String>
    )

    private val RIPOSI = setOf(TipoAssenza.RIPOSO, TipoAssenza.RIPOSO_SETTIMANALE)

    private fun data(d: LocalDate) = "%02d/%02d/%d".format(d.dayOfMonth, d.monthValue, d.year)

    fun calcola(dati: Dati, diari: List<Diario>): Esito {
        val giorni = diari.flatMap { it.giorni }.groupBy { it.data }
        val agenda = dati.assenze.groupBy { it.data }
        val servizi = dati.servizi.map { it.turno.inizio.toLocalDate() }.toSet()
        val avvisi = mutableListOf<String>()

        fun daCertificare(d: LocalDate) = dati.impostazioni.figli.isNotEmpty() &&
            giorni[d].orEmpty().any { it.daGiustificare } &&
            agenda[d].orEmpty().all { it.tipo == TipoAssenza.PARENTALE || (it.tipo == TipoAssenza.ALTRO && it.note.contains("da certifi", true)) }

        fun stato(d: LocalDate): Stato {
            val g = giorni[d]
            // Il diario dice cosa è successo davvero: vale più di quello previsto in agenda.
            if (g != null && g.any { it.èServizio }) return Stato.LAVORO
            val inAgenda = agenda[d].orEmpty().map { it.tipo }
            val tipi = inAgenda + g.orEmpty().mapNotNull { it.tipoAssenza }
            // Una correzione a mano in agenda vale più dell'automatismo.
            if (daCertificare(d)) return Stato.PARENTALE
            return when {
                TipoAssenza.PARENTALE in tipi -> Stato.PARENTALE
                g == null && d in servizi -> Stato.LAVORO
                tipi.any { it == TipoAssenza.FERIE || it == TipoAssenza.MALATTIA } -> Stato.FERIE_MALATTIA
                tipi.any { it in RIPOSI } -> Stato.RIPOSO
                tipi.isNotEmpty() -> Stato.ALTRA_ASSENZA
                // In ufficio sabato, domenica e festivi sono riposo anche se non segnati.
                dati.impostazioni.profiloIl(d) == Profilo.UFFICIO && (d.dayOfWeek == DayOfWeek.SATURDAY ||
                    d.dayOfWeek == DayOfWeek.SUNDAY || Festivi.èFestivoContrattuale(d)) -> Stato.RIPOSO
                else -> Stato.IGNOTO
            }
        }

        val segnati = (dati.assenze.filter { it.tipo == TipoAssenza.PARENTALE }.map { it.data } +
            diari.flatMap { it.giorni }.filter { it.tipoAssenza == TipoAssenza.PARENTALE || daCertificare(it.data) }.map { it.data })
            .distinct().sorted()
        val lavorati = segnati.filter { stato(it) == Stato.LAVORO }
        lavorati.forEach { avvisi += "${data(it)}: segnato parentale ma il diario riporta un servizio. Non lo conto." }
        val certi = segnati - lavorati.toSet()

        fun figlio(d: LocalDate) = agenda[d].orEmpty().firstOrNull { it.tipo == TipoAssenza.PARENTALE }?.figlio ?: 0L

        val riposi = mutableListOf<LocalDate>()
        val extra = mutableListOf<Assenza>()
        var id = -1L
        var figlioBlocco = 0L
        certi.forEachIndexed { i, d ->
            figlio(d).takeIf { it != 0L }?.let { figlioBlocco = it }
            if (agenda[d].orEmpty().none { it.tipo == TipoAssenza.PARENTALE })
                extra += Assenza(id--, d, TipoAssenza.PARENTALE, "Dal diario", figlio = figlioBlocco)
            val prossimo = certi.getOrNull(i + 1) ?: return@forEachIndexed
            val n = ChronoUnit.DAYS.between(d, prossimo)
            if (n < 2 || n > 62) return@forEachIndexed
            val mezzo = (1 until n).map { d.plusDays(it) }
            val stati = mezzo.map { stato(it) }
            if (Stato.LAVORO in stati) return@forEachIndexed
            if (Stato.IGNOTO in stati) {
                avvisi += "Tra ${data(d)} e ${data(prossimo)} mancano dati (diario o agenda): non aggiungo riposi."
                return@forEachIndexed
            }
            var k = 0
            while (k < mezzo.size) {
                if (stati[k] != Stato.RIPOSO) { k++; continue }
                var j = k
                while (j + 1 < mezzo.size && stati[j + 1] == Stato.RIPOSO) j++
                val chiuso = k > 0 && j < mezzo.size - 1 &&
                    stati[k - 1] == Stato.FERIE_MALATTIA && stati[j + 1] == Stato.FERIE_MALATTIA
                if (!chiuso) (k..j).forEach {
                    riposi += mezzo[it]
                    extra += Assenza(id--, mezzo[it], TipoAssenza.PARENTALE, "Riposo nel periodo", figlio = figlioBlocco)
                }
                k = j + 1
            }
        }

        // Riposi attaccati a un periodo ma non racchiusi: si segnalano, non si contano.
        val contati = (certi + riposi).toSet()
        val bordo = contati.flatMap { listOf(it.minusDays(1), it.plusDays(1)) }
            .filter { it !in contati && stato(it) == Stato.RIPOSO }.distinct().sorted()
        if (bordo.isNotEmpty()) avvisi += "Riposi all'inizio o alla fine di un periodo, da verificare (non contati): " +
            bordo.joinToString(", ") { data(it) }

        val sigle = diari.flatMap { it.giorni }.filter { it.tipoAssenza == TipoAssenza.ALTRO && !it.daGiustificare }
            .map { it.descrizione.ifEmpty { it.turno } }.distinct()
        if (sigle.isNotEmpty()) avvisi += "Voci del diario che non riconosco (se una è parentale, segnala): " + sigle.joinToString(", ")

        val tolti = lavorati.toSet()
        val daDiario = extra.map { it.data }.toSet()
        val base = dati.assenze.filterNot { (it.tipo == TipoAssenza.PARENTALE && it.data in tolti) || it.data in riposi || it.data in daDiario }
        return Esito(base + extra, riposi.sorted(), avvisi)
    }

    /** Giorni usati: un mese di calendario intero vale 30 giorni, le frazioni si sommano. */
    fun giorniContati(date: Collection<LocalDate>): Int =
        date.distinct().groupBy { YearMonth.from(it) }.entries.sumOf { (m, v) -> if (v.size == m.lengthOfMonth()) 30 else v.size }
}
