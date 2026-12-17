package it.ferromicon

/** Rapporto di tutti i cedolini letti: tabella mese per mese, totali per anno e voci principali. */
object RapportoCedolini {
    data class RigaMese(
        val anno: Int, val mese: Int, val lordo: Double, val ordinario: Double, val netto: Double?,
        val scorta: Double, val notturno: Double, val straordinario: Double, val indennita: Double
    )

    data class TotaleAnno(
        val anno: Int, val cedolini: Int, val lordo: Double, val netto: Double, val ordinario: Double, val mediaOrdinaria: Double
    )

    private fun somma(c: Cedolino, pezzo: String) =
        c.voci.filter { it.descrizione.contains(pezzo, ignoreCase = true) }.sumOf { it.competenza ?: 0.0 }

    /** Un cedolino ordinario (mesi 1-12) per riga, dal più vecchio. */
    fun righe(cedolini: List<Cedolino>): List<RigaMese> =
        cedolini.filter { it.ordinario && it.anno != null }
            .sortedBy { it.anno!! * 100 + it.mese!! }
            .map { c ->
                val altri = c.voci.filter { v ->
                    val d = v.descrizione.lowercase()
                    d.contains("indenn") && !d.contains("scort") && !d.contains("nott") && !d.contains("straord")
                }.sumOf { it.competenza ?: 0.0 }
                RigaMese(c.anno!!, c.mese!!, c.lordo, PerditaStipendio.ordinario(c), c.netto,
                    somma(c, "scort"), somma(c, "nott"), somma(c, "straord"), altri)
            }

    /** Totali di ogni anno: comprendono anche tredicesima e quattordicesima. */
    fun perAnno(cedolini: List<Cedolino>): List<TotaleAnno> =
        cedolini.filter { it.anno != null }.groupBy { it.anno!! }.toSortedMap().map { (anno, lista) ->
            val ord = lista.filter { it.ordinario }
            TotaleAnno(anno, lista.size, lista.sumOf { it.lordo }, lista.sumOf { it.netto ?: 0.0 },
                ord.sumOf { PerditaStipendio.ordinario(it) },
                if (ord.isEmpty()) 0.0 else ord.sumOf { PerditaStipendio.ordinario(it) } / ord.size)
        }
}
