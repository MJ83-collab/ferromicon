package it.ferromicon

import java.util.Locale

/** Tutti i cedolini letti in un file CSV da aprire con Excel (separatore ; e virgola decimale). */
object CedoliniCsv {

    private fun n(v: Double?, cifre: Int = 2): String = if (v == null) "" else String.format(Locale.ITALIAN, "%.${cifre}f", v)
    private fun t(s: String) = s.replace(";", ",").replace("\n", " ")

    fun crea(cedolini: List<Cedolino>): String {
        val sb = StringBuilder("Anno;Mese;Codice;Descrizione;Parametri;Comp. unitari;Trattenuta;Competenza\r\n")
        for (c in cedolini.sortedWith(compareBy({ it.anno ?: 0 }, { it.mese ?: 0 }))) {
            val a = c.anno ?: ""
            val m = c.mese ?: ""
            for (v in c.voci)
                sb.append("$a;$m;${t(v.codice)};${t(v.descrizione)};${n(v.param)};${n(v.compUnit, 5)};${n(v.trattenuta)};${n(v.competenza)}\r\n")
            sb.append("$a;$m;RIEPILOGO;Lordo;;;;${n(c.lordo)}\r\n")
            sb.append("$a;$m;RIEPILOGO;Trattenute;;;${n(c.trattenute)};\r\n")
            c.netto?.let { sb.append("$a;$m;RIEPILOGO;Netto;;;;${n(it)}\r\n") }
        }
        return sb.toString()
    }
}
