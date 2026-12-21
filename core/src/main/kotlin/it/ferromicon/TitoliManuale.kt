package it.ferromicon

/**
 * Trova i titoli nel testo di un manuale PDF, pagina per pagina, per costruire un indice automatico.
 * È una stima: riconosce righe come "2.1 Titolo", "Capitolo 3: Titolo", "Art. 12 Titolo" e righe tutte in maiuscolo.
 * Le righe che si ripetono su molte pagine (intestazioni e piè di pagina) non contano.
 */
object TitoliManuale {

    data class Titolo(val pagina: Int, val testo: String)

    private const val MASSIMO = 300
    private val PAROLA = Regex("""^(Capitolo|CAPITOLO|Art\.|ART\.|Articolo|ARTICOLO|Sezione|SEZIONE|Titolo|TITOLO|Allegato|ALLEGATO|Parte|PARTE)\s*[0-9IVXLC]+[.\d]*\s*[:.\-–]?\s*(.*)$""")
    private val SEMPRE = setOf("CAPITOLO", "ALLEGATO", "SEZIONE", "PARTE", "TITOLO")
    private val NUMERO = Regex("""^(\d{1,2}\.(\d{1,2}\.?){0,3}|0\d)\s+(\S.{2,90})$""")
    private val LEADER = Regex("""(_\s?){3,}|\.{4,}|…{2,}""")
    private val SOLO_NUMERI = Regex("""[\d\s./-]+""")
    private val SPAZI = Regex("""\s+""")
    private const val PUNTI_ELENCO = "•-–*·▪●"

    private enum class Tipo { NUMERATO, MAIUSCOLO }

    private fun maiuscola(r: String): Boolean {
        val lettere = r.filter { it.isLetter() }
        return lettere.length >= 5 && r.length <= 70 && lettere.count { it.isUpperCase() }.toDouble() / lettere.length >= 0.9
    }

    private fun tipo(r: String): Tipo? {
        if (r.length < 4 || LEADER.containsMatchIn(r) || SOLO_NUMERI.matches(r) || r[0] in PUNTI_ELENCO) return null
        PAROLA.find(r)?.let { m ->
            val titolo = m.groupValues[2].count { it.isLetter() } >= 3
            val primo = r.substringBefore(' ').trimEnd('.', ':').uppercase()
            return if (titolo || primo in SEMPRE) Tipo.NUMERATO else null
        }
        NUMERO.find(r)?.let { m ->
            val dopo = m.groupValues[3]
            val ok = dopo.first().isUpperCase() && !r.endsWith('.') && !r.endsWith(';') && !r.endsWith(',') && !r.endsWith(':') &&
                dopo.split(' ').size <= 12
            return if (ok) Tipo.NUMERATO else null
        }
        return if (maiuscola(r)) Tipo.MAIUSCOLO else null
    }

    /** [pagine]: il testo di ogni pagina, nell'ordine (la prima è la pagina 1). */
    fun trova(pagine: List<String>): List<Titolo> {
        val righe = pagine.map { p -> p.lines().map { it.trim().replace(SPAZI, " ") }.filter { it.isNotEmpty() } }
        val conta = HashMap<String, Int>()
        righe.forEach { p -> p.toSet().forEach { conta[it] = (conta[it] ?: 0) + 1 } }
        val soglia = maxOf(2.0, pagine.size * 0.3)
        val trovati = ArrayList<Titolo>()
        righe.forEachIndexed { i, p ->
            var prec: Tipo? = null
            for (r in p) {
                val t = if ((conta[r] ?: 0) < soglia) tipo(r) else null
                val ultimo = trovati.lastOrNull()
                if (t == Tipo.MAIUSCOLO && prec == Tipo.MAIUSCOLO && ultimo != null && ultimo.pagina == i + 1 && ultimo.testo.length + r.length <= 80) {
                    trovati[trovati.size - 1] = Titolo(i + 1, ultimo.testo + " " + r)   // titolo spezzato su due righe
                } else if (t != null) {
                    trovati += Titolo(i + 1, r)
                }
                prec = t
            }
        }
        // Tiene l'ultima comparsa di ogni titolo: l'indice iniziale del documento ripete i titoli del testo.
        val visti = HashSet<String>()
        val fine = ArrayList<Titolo>()
        for (t in trovati.asReversed()) if (visti.add(t.testo.lowercase())) fine += t
        return fine.asReversed().take(MASSIMO)
    }
}
