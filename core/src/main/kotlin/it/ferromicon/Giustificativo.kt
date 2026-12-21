package it.ferromicon

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Giustificativi di assenza: righe precompilate dalle assenze del mese. I dati restano sul telefono. */
object Giustificativo {

    /** Una riga del modulo: giorni dal..al dello stesso mese, voce del menu "Descrizione" e codice. */
    data class Riga(val dal: Int, val al: Int, val descrizione: String, val codice: String)

    const val RIGHE_MAX = 15

    /** Voce del modulo per ogni tipo di assenza; i tipi assenti non vanno nel modulo. */
    val VOCI: Map<TipoAssenza, Pair<String, String>> = mapOf(
        TipoAssenza.FERIE to ("Ferie" to "A003"),
        TipoAssenza.PERMESSO to ("Permesso a giornata intera" to "A204"),
        TipoAssenza.PERMESSO_EX_FESTIVITA to ("Festività Soppresse" to "A018"),
        TipoAssenza.CHIUSURA_AZIENDALE to ("Chiusura aziendale" to "A004"),
        TipoAssenza.RECUPERO_FESTIVO to ("Recupero festivo lavorato" to "A813")
    )

    /** Righe del mese: giorni consecutivi dello stesso tipo diventano una riga sola (dal–al). */
    fun righe(assenze: List<Assenza>, mese: YearMonth): List<Riga> {
        val del = assenze.filter { YearMonth.from(it.data) == mese && it.tipo in VOCI }.sortedBy { it.data }
        val out = ArrayList<Riga>()
        var inizio: Assenza? = null
        var fine: LocalDate? = null
        fun chiudi() {
            val i = inizio ?: return
            val (d, c) = VOCI.getValue(i.tipo)
            out += Riga(i.data.dayOfMonth, fine!!.dayOfMonth, d, c)
        }
        for (a in del) {
            if (inizio != null && a.tipo == inizio!!.tipo && a.data == fine!!.plusDays(1)) fine = a.data
            else { chiudi(); inizio = a; fine = a.data }
        }
        chiudi()
        return out
    }

    /** Valori dei campi del PDF (nomi dei campi del modulo). */
    fun campi(imp: Impostazioni, mese: YearMonth, righe: List<Riga>, oggi: LocalDate): Map<String, String> {
        val it = Locale.ITALIAN
        val m = LinkedHashMap<String, String>()
        m["mese"] = mese.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, it)
        m["anno"] = mese.year.toString()
        m["impianto"] = imp.impianto
        m["data"] = DateTimeFormatter.ofPattern("d MMMM yyyy", it).format(oggi)
        righe.take(RIGHE_MAX).forEachIndexed { i, r ->
            val n = i + 1
            m["cid_$n"] = imp.cid; m["nome_$n"] = imp.nome
            m["dal_$n"] = r.dal.toString(); m["al_$n"] = r.al.toString()
            m["codice_$n"] = r.codice; m["descrizione_$n"] = r.descrizione
        }
        return m
    }

    private val MESI = listOf("gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio", "agosto",
        "settembre", "ottobre", "novembre", "dicembre")

    /** Legge i campi di un PDF creato da Ferromicon (mese, anno e righe). Null se non è un nostro modulo compilato. */
    fun righeDaCampi(c: Map<String, String>): Pair<YearMonth?, List<RigaImportata>>? {
        val righe = (1..RIGHE_MAX).mapNotNull { n ->
            val dal = c["dal_$n"]?.trim()?.toIntOrNull() ?: return@mapNotNull null
            val al = c["al_$n"]?.trim()?.toIntOrNull() ?: dal
            RigaImportata(dal, al, c["codice_$n"].orEmpty().trim(), c["descrizione_$n"].orEmpty().trim())
        }
        if (righe.isEmpty()) return null
        val mese = c["mese"]?.trim()?.lowercase(Locale.ITALIAN)?.let { m -> MESI.indexOf(m).takeIf { it >= 0 }?.plus(1) ?: m.toIntOrNull() }
        val anno = c["anno"]?.trim()?.toIntOrNull()
        return (if (mese != null && anno != null && mese in 1..12) YearMonth.of(anno, mese) else null) to righe
    }
}
