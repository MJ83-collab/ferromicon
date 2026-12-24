package it.ferromicon

import java.time.YearMonth

/**
 * Incrocia i giorni di congedo parentale in agenda con le voci dei cedolini.
 * Il nome della voce cambia da azienda ad azienda: si cerca per parole chiave e si mostra cosa si è trovato,
 * così l'utente controlla. Le assenze di un mese spesso compaiono nel cedolino del mese dopo: si guardano tutti e due.
 */
object ParentaliCedolini {

    private val PAROLE = Regex("""PARENTAL|CONG\.?\s*PAR|CONGEDO\s*PAR|ASTENS\w*\s*FACOLT|ASTENS\w*\s*FAC\b|CONG\.?\s*FAC""", RegexOption.IGNORE_CASE)

    data class Riga(val voce: VoceCedolino, val cedolino: YearMonth)
    data class Mese(val mese: YearMonth, val giorniAgenda: Int, val voci: List<Riga>) {
        /** Quantità letta nelle voci (di solito giorni o ore, secondo il cedolino). */
        val quantita get() = voci.mapNotNull { it.voce.param ?: it.voce.valFig }.sum()
    }

    fun èVoceParentale(v: VoceCedolino) = PAROLE.containsMatchIn(v.descrizione)

    fun confronta(assenze: List<Assenza>, cedolini: List<Cedolino>): List<Mese> {
        val perMese = assenze.filter { it.tipo == TipoAssenza.PARENTALE }.groupingBy { YearMonth.from(it.data) }.eachCount()
        // tredicesima e quattordicesima (mese 13 e 14) non sono mesi di calendario
        val ced = cedolini.filter { it.anno != null && it.ordinario }
        val conVoce = ced.associate { c -> YearMonth.of(c.anno!!, c.mese!!) to c.voci.filter(::èVoceParentale) }
            .filterValues { it.isNotEmpty() }
        val mesi = (perMese.keys + conVoce.keys.map { it.minusMonths(1) } + conVoce.keys).toSortedSet()
        return mesi.mapNotNull { m ->
            val voci = listOf(m, m.plusMonths(1)).flatMap { cm -> conVoce[cm].orEmpty().map { Riga(it, cm) } }
            val g = perMese[m] ?: 0
            if (g == 0 && voci.isEmpty()) null else Mese(m, g, voci)
        }.filter { it.giorniAgenda > 0 || it.voci.any { r -> r.cedolino == it.mese } }
    }
}
