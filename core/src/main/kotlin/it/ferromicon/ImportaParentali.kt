package it.ferromicon

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Legge i periodi di congedo parentale da un testo incollato, da un TXT o da un PDF: domanda INPS
 * oppure elenco delle richieste aziendali. Tiene solo nome e data di nascita del figlio e i periodi.
 */
object ImportaParentali {

    data class Periodo(val nome: String?, val nascita: LocalDate?, val da: LocalDate, val a: LocalDate, val nota: String)

    data class Esito(val dati: Dati, val giorniNuovi: Int, val righe: List<String>)

    private val FORMATO = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val DATA = Regex("""\b\d{2}/\d{2}/\d{4}\b""")
    private val INIZIO_RICHIESTA = Regex("""(?m)^\s*M2049\b""")
    private val SCARTATA = Regex("rifiutat|annullat|respint|revocat", RegexOption.IGNORE_CASE)
    private val MINORE = Regex("""Dati del minore""", RegexOption.IGNORE_CASE)
    private val NOME = Regex("""\bNome:\s*(\p{L}+)""")
    private val NATO = Regex("""Nat[oa] il:\s*(\d{2}/\d{2}/\d{4})""", RegexOption.IGNORE_CASE)

    private fun data(s: String): LocalDate? = runCatching { LocalDate.parse(s, FORMATO) }.getOrNull()

    fun leggi(testo: String): List<Periodo> {
        val domanda = CongedoInps.leggi(testo)
        if (domanda != null) {
            if (!domanda.parentale) return emptyList()
            val minore = MINORE.find(testo)?.let { testo.substring(it.range.last + 1) }.orEmpty()
            val nome = NOME.find(minore)?.groupValues?.get(1)
            val nascita = NATO.find(minore)?.groupValues?.get(1)?.let(::data)
            return domanda.periodi.map { (da, a) -> Periodo(nome, nascita, da, a, domanda.nota) }
        }
        val inizi = INIZIO_RICHIESTA.findAll(testo).map { it.range.first }.toList()
        return inizi.mapIndexedNotNull { i, inizio ->
            val blocco = testo.substring(inizio, inizi.getOrElse(i + 1) { testo.length })
            if (SCARTATA.containsMatchIn(blocco)) return@mapIndexedNotNull null
            val date = DATA.findAll(blocco).toList()
            if (date.size < 3) return@mapIndexedNotNull null
            val nascita = data(date[0].value)
            val da = data(date[1].value) ?: return@mapIndexedNotNull null
            val a = data(date[2].value) ?: return@mapIndexedNotNull null
            if (a.isBefore(da) || a.isAfter(da.plusYears(1))) return@mapIndexedNotNull null
            val nome = blocco.substring(0, date[0].range.first).lines().map { it.trim() }.lastOrNull { it.isNotEmpty() }
            Periodo(nome, nascita, da, a, "Richiesta aziendale di congedo parentale")
        }.distinctBy { listOf(it.nome?.lowercase(), it.da, it.a) }
    }

    fun applica(dati: Dati, periodi: List<Periodo>, idBase: Long, adesso: LocalDateTime): Esito {
        var d = dati
        var figli = dati.impostazioni.figli
        var id = idBase
        var totale = 0
        val righe = mutableListOf<String>()
        for ((chiave, gruppo) in periodi.groupBy { it.nome?.lowercase() }) {
            // Nei moduli può esserci una data di nascita sbagliata: vale la più frequente.
            val nascita = gruppo.mapNotNull { it.nascita }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            val nome = gruppo.first().nome?.lowercase()?.replaceFirstChar { it.uppercase() }
            var figlio = figli.firstOrNull { chiave != null && it.nome.trim().lowercase() == chiave }
                ?: figli.firstOrNull { nascita != null && it.nascita == nascita }
            val nuovoFiglio = figlio == null && nome != null && nascita != null
            if (nuovoFiglio) {
                figlio = Figlio(id++, nome!!, nascita!!)
                figli = figli + figlio
            }
            val idFiglio = figlio?.id ?: 0L
            val nuovi = sortedSetOf<LocalDate>()
            var ultimo: LocalDate? = figlio?.ultimoGiorno
            for (p in gruppo.sortedBy { it.da }) {
                val giorni = generateSequence(p.da) { it.plusDays(1) }.takeWhile { !it.isAfter(p.a) }.toList()
                for (g in giorni) {
                    val gia = d.assenze.firstOrNull { it.data == g && it.tipo == TipoAssenza.PARENTALE }
                    if (gia == null) {
                        d = Rigenera.assenzeSuGiorni(d, g, g, TipoAssenza.PARENTALE, p.nota, id++, adesso)
                        d = d.copy(assenze = d.assenze.map { if (it.data == g) it.copy(figlio = idFiglio) else it })
                        nuovi += g
                    } else if (gia.figlio == 0L && idFiglio != 0L) {
                        d = d.copy(assenze = d.assenze.map { if (it.id == gia.id) it.copy(figlio = idFiglio) else it })
                    }
                }
                if (ultimo == null || p.a.isAfter(ultimo)) ultimo = p.a
            }
            totale += nuovi.size
            var riga = "${figlio?.let { CongedoFigli.nome(it) } ?: "Figlio da assegnare"}: ${nuovi.size} giorni nuovi"
            if (figlio != null) {
                // I giorni ora in agenda erano forse già dentro «usati e non in agenda»: si tolgono da lì.
                val tolti = minOf(figlio.usatiPrima, ConteggioParentali.giorniContati(nuovi))
                val aggiornato = figlio.copy(usatiPrima = figlio.usatiPrima - tolti, ultimoGiorno = ultimo)
                figli = figli.map { if (it.id == aggiornato.id) aggiornato else it }
                if (tolti > 0) riga += " (tolti $tolti dai «già usati e non in agenda», ora ${aggiornato.usatiPrima})"
                if (nuovoFiglio) riga += " (figlio aggiunto)"
            }
            righe += riga
        }
        return Esito(d.copy(impostazioni = d.impostazioni.copy(figli = figli)), totale, righe)
    }
}
