package it.ferromicon

import java.time.LocalDate
import java.time.YearMonth

/**
 * Conteggio delle assenze di un anno. Per il passato comanda il diario di bordo, per oggi e il futuro
 * comandano agenda e calendari. Un giorno passato senza diario resta «da confermare».
 */
object ContoAssenze {

    data class Riga(val fatti: Int = 0, val daConfermare: Int = 0, val programmati: Int = 0) {
        val totale get() = fatti + daConfermare + programmati
    }

    /** Un giorno passato in cui diario e agenda dicono cose diverse. */
    data class Differenza(val data: LocalDate, val diario: String, val agenda: String)

    private fun giorniDiario(diari: List<Diario>): Map<LocalDate, GiornoDiario> =
        diari.flatMap { it.giorni }.associateBy { it.data }

    /** Il tipo scritto nel diario, se l'app lo capisce: «Altra assenza» non dice nulla. */
    private fun tipoNoto(g: GiornoDiario): TipoAssenza? = g.tipoAssenza?.takeIf { it != TipoAssenza.ALTRO }

    /** Riposi e permessi a ore non si contano qui. */
    private fun conta(t: TipoAssenza) = !t.riposo && t != TipoAssenza.PERMESSO_ORARIO

    fun anno(dati: Dati, diari: List<Diario>, anno: Int, oggi: LocalDate): Map<TipoAssenza, Riga> {
        val diario = giorniDiario(diari)
        val agenda = dati.assenze.filter { it.data.year == anno }.groupBy { it.data }
        val date = (agenda.keys + diario.keys.filter { it.year == anno }).sorted()
        val righe = LinkedHashMap<TipoAssenza, Riga>()
        fun aggiungi(t: TipoAssenza, cambia: (Riga) -> Riga) {
            if (conta(t)) righe[t] = cambia(righe[t] ?: Riga())
        }
        for (d in date) {
            val inAgenda = agenda[d].orEmpty().map { it.tipo }.distinct()
            if (!d.isBefore(oggi)) {
                inAgenda.forEach { t -> aggiungi(t) { it.copy(programmati = it.programmati + 1) } }
                continue
            }
            val g = diario[d]
            when {
                g != null && g.èServizio -> Unit   // ha lavorato: l'assenza in agenda non vale
                g != null && tipoNoto(g) != null -> aggiungi(tipoNoto(g)!!) { it.copy(fatti = it.fatti + 1) }
                else -> inAgenda.forEach { t -> aggiungi(t) { it.copy(daConfermare = it.daConfermare + 1) } }
            }
        }
        return righe
    }

    fun differenze(dati: Dati, diari: List<Diario>, anno: Int, oggi: LocalDate): List<Differenza> {
        val assenze = dati.assenze.groupBy { it.data }
        val servizi = dati.servizi.map { it.turno.inizio.toLocalDate() }.toSet()
        return giorniDiario(diari).values.filter { it.data.year == anno && it.data.isBefore(oggi) }
            .sortedBy { it.data }.mapNotNull { g ->
                val inAgenda = assenze[g.data].orEmpty().map { it.tipo }
                val lavora = g.data in servizi
                val descrizione = (inAgenda.map { it.etichetta } + if (lavora) listOf("servizio") else emptyList())
                    .joinToString(" + ")
                if (g.èServizio) {
                    if (inAgenda.any { !it.riposo && it != TipoAssenza.PERMESSO_ORARIO } || (inAgenda.any { it.riposo } && !lavora))
                        Differenza(g.data, "servizio", descrizione) else null
                } else {
                    val t = tipoNoto(g) ?: return@mapNotNull null
                    if (inAgenda.isEmpty() && !lavora) return@mapNotNull null   // giorno vuoto: lo riempie l'importazione
                    val uguale = !lavora && inAgenda.all { it == t || (it.riposo && t.riposo) }
                    if (uguale) null else Differenza(g.data, t.etichetta, descrizione)
                }
            }
    }

    /** Mesi dell'anno già conclusi per cui manca un documento. */
    fun mesiMancanti(presenti: Set<YearMonth>, anno: Int, oggi: LocalDate): List<Int> =
        (1..12).filter { YearMonth.of(anno, it).isBefore(YearMonth.from(oggi)) && YearMonth.of(anno, it) !in presenti }

    fun ferieSpettanti(imp: Impostazioni, anno: Int, oggi: LocalDate): Int =
        Ferie.ferieAnnue(imp, anno) + if (anno == oggi.year) imp.ferieResidueAnnoPrecedente else 0

    fun permessiSpettanti(dati: Dati, anno: Int): Int =
        Ferie.saldo(dati, anno).let { it.permessiExFestivitaSpettanti + it.permessiAggiuntivi }

    val PERMESSI = listOf(TipoAssenza.PERMESSO_EX_FESTIVITA, TipoAssenza.PERMESSO)

    fun somma(righe: Map<TipoAssenza, Riga>, tipi: List<TipoAssenza>): Riga =
        tipi.mapNotNull { righe[it] }.fold(Riga()) { a, b ->
            Riga(a.fatti + b.fatti, a.daConfermare + b.daConfermare, a.programmati + b.programmati)
        }

    /** Avviso dopo aver messo in agenda ferie o permessi per giorni non ancora fatti; null se non serve. */
    fun avviso(dati: Dati, diari: List<Diario>, tipo: TipoAssenza, anno: Int, oggi: LocalDate): String? {
        val ferie = tipo == TipoAssenza.FERIE
        if (!ferie && tipo !in PERMESSI) return null
        val riga = somma(anno(dati, diari, anno, oggi), if (ferie) listOf(TipoAssenza.FERIE) else PERMESSI)
        if (riga.programmati == 0) return null
        val restano = (if (ferie) ferieSpettanti(dati.impostazioni, anno, oggi) else permessiSpettanti(dati, anno)) - riga.totale
        val nome = if (ferie) "ferie" else "permessi"
        return "$anno: ${riga.programmati} giorni di $nome programmati, non ancora fatti. " +
            if (restano >= 0) "Te ne restano $restano." else "Attenzione: superi di ${-restano} quelli che ti spettano."
    }
}
