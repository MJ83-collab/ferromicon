package it.ferromicon

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** Una riga letta dal giustificativo (dal PDF dell'utente): giorni, codice e descrizione, orari e motivo. */
data class RigaImportata(
    val dal: Int, val al: Int, val codice: String, val descrizione: String,
    val dalle: String = "", val alle: String = "", val motivo: String = ""
)

/** Cosa fare per allinearsi al giustificativo: mettere in agenda [tipo] (con [minuti] se è un permesso a ore). */
data class Correzione(val tipo: TipoAssenza, val minuti: Int = 0)

/** Una differenza trovata. Se [correzione] è null è solo una segnalazione (non si cambia nulla). */
data class Incongruenza(
    val titolo: String,
    val spiegazione: String,
    val dal: LocalDate,
    val al: LocalDate,
    val correzione: Correzione? = null,
    val etichettaCorrezione: String = ""
)

/** Confronto fra un giustificativo importato, l'agenda e il diario di bordo. Nessun dato lascia il telefono. */
object GiustificativoConfronto {

    private const val CODICE_PERMESSO_ORE = "A203"

    /** Tipo di assenza dichiarato dalla riga; null se la riga non è un'assenza (per esempio una timbratura omessa). */
    fun tipoDiRiga(r: RigaImportata): TipoAssenza? {
        val c = r.codice.trim().uppercase().replace(" ", "")
        if (c == CODICE_PERMESSO_ORE) return TipoAssenza.PERMESSO_ORARIO
        Giustificativo.VOCI.entries.firstOrNull { it.value.second == c }?.let { return it.key }
        if (c.isEmpty()) {
            val d = r.descrizione.uppercase()
            if ("RETRIB" in d || d.trim() == "AG") return TipoAssenza.PERMESSO // AG retribuita (art. 42 p.1)
        }
        return null
    }

    /** Minuti fra due orari scritti come 8.15, 8:15 o 0815; null se non leggibili. */
    fun minutiTra(dalle: String, alle: String): Int? {
        fun m(s: String): Int? {
            val t = s.trim().replace('.', ':').replace(',', ':')
            val p = if (':' in t) t.split(':') else if (t.length == 4) listOf(t.take(2), t.drop(2)) else return null
            val h = p.getOrNull(0)?.trim()?.toIntOrNull() ?: return null
            val mi = p.getOrNull(1)?.trim()?.toIntOrNull() ?: return null
            return if (h in 0..47 && mi in 0..59) h * 60 + mi else null
        }
        val a = m(dalle) ?: return null
        val b = m(alle) ?: return null
        return if (b >= a) b - a else null
    }

    private fun ore(min: Int) = "${min / 60} h ${"%02d".format(min % 60)}'"

    private data class Cand(val data: LocalDate, val chiave: String, val titolo: String, val spiegazione: String, val corr: Correzione?, val etichetta: String)

    fun confronta(righe: List<RigaImportata>, mese: YearMonth, assenze: List<Assenza>, diario: Diario?): List<Incongruenza> {
        val cand = ArrayList<Cand>()
        val coperti = HashSet<LocalDate>()
        val ignorate = ArrayList<RigaImportata>()

        for (r in righe) {
            val tipo = tipoDiRiga(r)
            if (tipo == null) { ignorate += r; continue }
            val minuti = if (tipo == TipoAssenza.PERMESSO_ORARIO) minutiTra(r.dalle, r.alle) else null
            for (g in r.dal..r.al) {
                if (g < 1 || g > mese.lengthOfMonth()) continue
                val data = mese.atDay(g)
                coperti += data
                val agenda = assenze.firstOrNull { it.data == data }
                val giornoDiario = diario?.takeIf { it.mese == mese }?.giorni?.firstOrNull { it.data == data }
                val corr = Correzione(tipo, minuti ?: 0)
                val nomeTipo = tipo.etichetta.lowercase(Locale.ITALIAN)
                when {
                    agenda == null -> cand += Cand(data, "manca", "In agenda manca l'assenza",
                        "Il giustificativo indica «$nomeTipo» (${r.codice.ifBlank { "senza codice" }}), ma in agenda questo giorno non c'è nessuna assenza. " +
                            "Se il giustificativo è giusto, aggiungila.", corr, "Aggiungi «${tipo.etichetta}» in agenda")
                    agenda.tipo != tipo -> cand += Cand(data, "tipo-${agenda.tipo}", "In agenda il tipo è diverso",
                        "Il giustificativo indica «$nomeTipo», ma in agenda c'è «${agenda.tipo.etichetta.lowercase(Locale.ITALIAN)}». " +
                            "Una delle due è sbagliata: scegli quale tenere.", corr, "Cambia in «${tipo.etichetta}»")
                    tipo == TipoAssenza.PERMESSO_ORARIO && minuti != null && agenda.minuti > 0 && agenda.minuti != minuti ->
                        cand += Cand(data, "ore-${agenda.minuti}", "Le ore del permesso sono diverse",
                            "Il giustificativo ha ${ore(minuti)} (${r.dalle}–${r.alle}), l'agenda ${ore(agenda.minuti)}. " +
                                "Controlla gli orari: se sono giusti sul giustificativo, aggiorna l'agenda.", corr, "Usa ${ore(minuti)}")
                }
                if (giornoDiario != null && tipo != TipoAssenza.PERMESSO_ORARIO) {
                    if (giornoDiario.èServizio) cand += Cand(data, "diario-servizio", "Il diario riporta un servizio",
                        "Il giustificativo dichiara un'assenza, ma il diario di bordo mostra un servizio (turno ${giornoDiario.turno}). " +
                            "Controlla se hai lavorato davvero o se il giustificativo è sbagliato. Qui non cambio niente.", null, "")
                    else giornoDiario.tipoAssenza?.let { td ->
                        if (td != tipo && td != TipoAssenza.ALTRO) cand += Cand(data, "diario-${td}", "Il diario indica un'altra assenza",
                            "Il giustificativo dice «$nomeTipo», il diario di bordo «${td.etichetta.lowercase(Locale.ITALIAN)}». " +
                                "Il diario è quello dell'azienda: se è diverso, chiedi chiarimenti. Qui non cambio niente.", null, "")
                    }
                }
            }
        }

        // assenze del mese giustificabili che non compaiono nel giustificativo
        val giustificabili = Giustificativo.VOCI.keys + TipoAssenza.PERMESSO_ORARIO
        assenze.filter { YearMonth.from(it.data) == mese && it.tipo in giustificabili && it.data !in coperti }.forEach {
            cand += Cand(it.data, "assente-${it.tipo}", "Non c'è nel giustificativo",
                "In agenda c'è «${it.tipo.etichetta.lowercase(Locale.ITALIAN)}», ma il giustificativo non la riporta. " +
                    "Aggiungila al giustificativo, oppure controlla se in agenda è sbagliata. Qui non cambio niente.", null, "")
        }

        val unite = ArrayList<Incongruenza>()
        for ((_, gruppo) in cand.sortedWith(compareBy({ it.chiave }, { it.data })).groupBy { it.chiave + "|" + it.titolo }) {
            var inizio = gruppo.first()
            var fine = inizio.data
            fun chiudi() {
                val quando = if (inizio.data == fine) "${fmt(inizio.data)}" else "${fmt(inizio.data)} – ${fmt(fine)}"
                unite += Incongruenza("$quando · ${inizio.titolo}", inizio.spiegazione, inizio.data, fine, inizio.corr, inizio.etichetta)
            }
            for (c in gruppo.drop(1)) {
                if (c.data == fine.plusDays(1) && c.corr == inizio.corr) fine = c.data else { chiudi(); inizio = c; fine = c.data }
            }
            chiudi()
        }
        ignorate.forEach {
            unite += Incongruenza("Giorni ${it.dal}–${it.al} · riga non confrontata",
                "«${it.descrizione.ifBlank { it.codice }}» non è un'assenza che conosco (per esempio una timbratura omessa): non la confronto con l'agenda. " +
                    "Controlla a mano che timbrature e orari siano giusti.",
                mese.atDay(it.dal.coerceIn(1, mese.lengthOfMonth())), mese.atDay(it.al.coerceIn(1, mese.lengthOfMonth())))
        }
        return unite.sortedBy { it.dal }
    }

    private fun fmt(d: LocalDate) = "${d.dayOfMonth}/${d.monthValue}"

    private operator fun Int.rangeTo(o: Int) = IntRange(this, o)
}
