package it.ferromicon

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Legge il testo di una domanda INPS (ricevuta o riepilogo) di congedo parentale.
 * Tiene solo tipo, protocollo, data di presentazione e periodi: i dati personali del PDF
 * (figlio, altro genitore, indirizzi, codici fiscali) non vengono letti né salvati.
 */
object CongedoInps {

    data class Domanda(
        val tipo: String,
        val protocollo: String?,
        val presentata: LocalDate?,
        val periodi: List<Pair<LocalDate, LocalDate>>
    ) {
        val parentale get() = tipo.contains("parentale", ignoreCase = true)
        val giorni get() = periodi.sumOf { (da, a) -> java.time.temporal.ChronoUnit.DAYS.between(da, a).toInt() + 1 }
        /** Nota da mettere nelle assenze: serve a riconoscere la domanda alle importazioni successive. */
        val nota get() = "Congedo parentale INPS" + (protocollo?.let { " prot. $it" } ?: "")
    }

    private val DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private const val D = """(\d{2}/\d{2}/\d{4})"""
    private val PERIODO = Regex("""Periodo richiesto:?\s*(?:dal\s*)?$D\s*(?:-|al|–)\s*$D""", RegexOption.IGNORE_CASE)
    private val TIPO = Regex("""(?:Tipo di domanda|Domanda di)\s*:\s*([^\n]+)""", RegexOption.IGNORE_CASE)
    private val PROTOCOLLO = Regex("""Numero di protocollo:?\s*(INPS\.[0-9./]+)""", RegexOption.IGNORE_CASE)
    private val PRESENTATA = Regex("""Data di presentazione:?\s*$D""", RegexOption.IGNORE_CASE)

    private fun data(s: String): LocalDate? = runCatching { LocalDate.parse(s, DATA) }.getOrNull()

    /** True se il testo sembra una domanda INPS di congedo (maternità, paternità o parentale). */
    fun riconosci(testo: String): Boolean =
        testo.contains("INPS", ignoreCase = true) && PERIODO.containsMatchIn(testo) &&
            (testo.contains("congedo", ignoreCase = true) || testo.contains("maternit", ignoreCase = true))

    /** Null se il testo non è una domanda INPS con almeno un periodo valido. */
    fun leggi(testo: String): Domanda? {
        if (!riconosci(testo)) return null
        val periodi = PERIODO.findAll(testo).mapNotNull { m ->
            val da = data(m.groupValues[1]); val a = data(m.groupValues[2])
            if (da != null && a != null && !a.isBefore(da)) da to a else null
        }.distinct().toList()
        if (periodi.isEmpty()) return null
        val tipi = TIPO.findAll(testo).map { it.groupValues[1].trim() }.toList()
        val tipo = tipi.firstOrNull { it.contains("parentale", ignoreCase = true) }
            ?: tipi.firstOrNull { it.contains("congedo", ignoreCase = true) || it.contains("maternit", ignoreCase = true) } ?: "Congedo"
        return Domanda(
            tipo = if (tipo.contains("parentale", ignoreCase = true)) "Congedo parentale" else tipo,
            protocollo = PROTOCOLLO.find(testo)?.groupValues?.get(1)?.trimEnd('.'),
            presentata = PRESENTATA.find(testo)?.groupValues?.get(1)?.let(::data),
            periodi = periodi
        )
    }
}
