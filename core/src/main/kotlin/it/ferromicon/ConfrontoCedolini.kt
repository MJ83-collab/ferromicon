package it.ferromicon

import java.util.Locale
import kotlin.math.abs

/** Confronto tra cedolini: cosa cambia da un mese all'altro e quali variazioni sembrano strane. */
object ConfrontoCedolini {

    private val MESI = listOf("gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio",
        "agosto", "settembre", "ottobre", "novembre", "dicembre")

    fun euro(v: Double): String = String.format(Locale.ITALIAN, "%,.2f", v)

    private fun con(v: Double): String = (if (v > 0.004) "+" else "") + euro(v)

    fun nomeMese(c: Cedolino): String {
        val m = c.mese ?: 0
        val nome = when {
            m in 1..12 -> MESI[m - 1].replaceFirstChar { it.uppercase() }
            m == 13 -> "Tredicesima"
            m == 14 -> "Quattordicesima"
            else -> "Mese $m"
        }
        return "$nome ${c.anno ?: ""}".trim()
    }

    /** Importo con segno di una voce: le competenze sono positive, le trattenute negative. */
    private fun importo(v: VoceCedolino) = (v.competenza ?: 0.0) - (v.trattenuta ?: 0.0)

    private class Riga(val descrizione: String, val importo: Double)

    private fun perCodice(c: Cedolino): Map<String, Riga> {
        val m = linkedMapOf<String, Riga>()
        for (v in c.voci) {
            val prec = m[v.codice]
            m[v.codice] = Riga(prec?.descrizione ?: v.descrizione, (prec?.importo ?: 0.0) + importo(v))
        }
        return m
    }

    /** Differenze tra [a] (prima) e [b] (dopo), voce per voce, con le più grandi in alto. */
    fun confronta(a: Cedolino, b: Cedolino): String {
        val ma = perCodice(a)
        val mb = perCodice(b)
        val sb = StringBuilder()
        sb.appendLine("${nomeMese(a)}  →  ${nomeMese(b)}")
        sb.appendLine()
        fun testata(nome: String, x: Double?, y: Double?) {
            if (x != null && y != null) sb.appendLine("$nome: ${euro(x)} → ${euro(y)} (${con(y - x)})")
        }
        testata("Netto", a.netto, b.netto)
        testata("Lordo", a.lordo, b.lordo)
        testata("Trattenute", a.trattenute, b.trattenute)

        class Diff(val testo: String, val peso: Double)
        val diff = mutableListOf<Diff>()
        for (codice in (ma.keys + mb.keys).distinct()) {
            val x = ma[codice]
            val y = mb[codice]
            when {
                x != null && y != null -> if (abs(y.importo - x.importo) >= 0.005)
                    diff += Diff("$codice ${y.descrizione}: ${euro(x.importo)} → ${euro(y.importo)} (${con(y.importo - x.importo)})",
                        abs(y.importo - x.importo))
                y != null -> diff += Diff("NUOVA $codice ${y.descrizione}: ${euro(y.importo)}", abs(y.importo))
                x != null -> diff += Diff("SPARITA $codice ${x.descrizione}: era ${euro(x.importo)}", abs(x.importo))
            }
        }
        sb.appendLine()
        if (diff.isEmpty()) sb.appendLine("Le voci sono uguali.")
        else {
            sb.appendLine("Voci che cambiano (le più grandi in alto):")
            diff.sortedByDescending { it.peso }.take(40).forEach { sb.appendLine("• ${it.testo}") }
            if (diff.size > 40) sb.appendLine("… e altre ${diff.size - 40}.")
        }
        return sb.toString().trimEnd()
    }

    /** Variazioni da guardare: netto che cambia di più del 20% e voci fisse che spariscono. */
    fun anomalie(cedolini: List<Cedolino>): List<String> {
        val mensili = cedolini.filter { it.ordinario && it.anno != null }
            .sortedWith(compareBy({ it.anno }, { it.mese }))
        val out = mutableListOf<String>()
        fun indice(c: Cedolino) = (c.anno ?: 0) * 12 + (c.mese ?: 0)
        for (i in 1 until mensili.size) {
            val prec = mensili[i - 1]
            val c = mensili[i]
            if (indice(c) - indice(prec) != 1) continue
            val n0 = prec.netto
            val n1 = c.netto
            if (n0 != null && n1 != null && n0 > 0 && abs(n1 - n0) > 100 && abs(n1 - n0) / n0 > 0.20) {
                out += "${nomeMese(c)}: netto ${euro(n1)} contro ${euro(n0)} del mese prima (${con(n1 - n0)})"
            }
            if (i >= 2) {
                val prec2 = mensili[i - 2]
                if (indice(prec) - indice(prec2) != 1) continue
                val m2 = perCodice(prec2)
                val m1 = perCodice(prec)
                val m0 = perCodice(c)
                for ((codice, r1) in m1) {
                    val r2 = m2[codice] ?: continue
                    if (m0.containsKey(codice)) continue
                    if (abs(r1.importo) > 0.005 && abs(r1.importo - r2.importo) < 0.005)
                        out += "${nomeMese(c)}: manca la voce fissa $codice ${r1.descrizione} (${euro(r1.importo)} nei due mesi prima)"
                }
            }
        }
        return out
    }
}
