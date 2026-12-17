package it.ferromicon

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Dati per i widget della schermata Home: solo calcoli, senza Android (si provano sulla JVM). */
object WidgetDati {

    /** Il prossimo impegno da mostrare nel conto alla rovescia. */
    data class Prossimo(
        /** Treno o attività (es. "10523"); vuoto se si conosce solo l'inizio del servizio. */
        val numero: String,
        val da: String,
        val a: String,
        val partenza: LocalDateTime,
        /** Vero se è l'inizio del servizio (non c'è un elenco di treni). */
        val inizioServizio: Boolean,
        val vettura: Boolean
    )

    /**
     * Prossimo treno da fare dopo [adesso]: il primo tra le righe dei servizi (esclusa l'attività generica)
     * che parte dopo l'ora indicata, con l'orario reale se c'è. Se nessun servizio ha l'elenco dei treni,
     * si usa l'inizio del prossimo servizio.
     */
    fun prossimo(servizi: List<Servizio>, adesso: LocalDateTime): Prossimo? {
        val treni = servizi.flatMap { it.righe }
            .filter { it.tipo != TipoRiga.ALTRO && it.inizioEffettivo.isAfter(adesso) }
            .map { Prossimo(it.numero, it.da, it.a, it.inizioEffettivo, false, it.vettura || it.tipo == TipoRiga.VETTURA) }
        val inizi = servizi.filter { it.righe.isEmpty() && it.turno.inizio.isAfter(adesso) }
            .map { Prossimo("", "", "", it.turno.inizio, true, false) }
        return (treni + inizi).minByOrNull { it.partenza }
    }

    private val ORA = DateTimeFormatter.ofPattern("HH:mm")
    private val GIORNO = DateTimeFormatter.ofPattern("EEE d", Locale.ITALIAN)

    /** Riga di testo per un giorno: servizio con orari, oppure assenza o riposo, oppure trattino. */
    fun testoGiorno(dati: Dati, giorno: LocalDate): String {
        val servizi = dati.servizi.filter { it.turno.inizio.toLocalDate() == giorno }.sortedBy { it.turno.inizio }
        if (servizi.isNotEmpty()) {
            val giornata = servizi.first().origineTurno.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
            return "${ORA.format(servizi.first().turno.inizio)}–${ORA.format(servizi.last().turno.fine)}$giornata"
        }
        val assenza = dati.assenze.firstOrNull { it.data == giorno }
        return assenza?.let { "${it.tipo.simbolo} ${it.tipo.etichetta}" } ?: "—"
    }

    /** Righe "gio 17: 05:12–13:40" per i prossimi [giorni] giorni, a partire da [oggi]. */
    fun settimana(dati: Dati, oggi: LocalDate, giorni: Int = 7): List<String> =
        (0 until giorni).map { i ->
            val g = oggi.plusDays(i.toLong())
            GIORNO.format(g).replaceFirstChar { it.uppercase() } + ": " + testoGiorno(dati, g)
        }

    /** Ferie e permessi dell'anno: usati fino a oggi, già programmati, ancora da programmare. */
    data class SituazioneFerie(
        val ferieUsate: Int, val ferieProgrammate: Int, val ferieDaProgrammare: Int, val ferieSpettanti: Int,
        val permessiUsati: Int, val permessiProgrammati: Int, val permessiDaUsare: Int,
        /** Minuti di permesso che restano (monte in ore meno giornate e ore usate). */
        val permessiRimanentiMinuti: Int = 0
    )

    fun ferie(dati: Dati, oggi: LocalDate): SituazioneFerie {
        val anno = oggi.year
        val finora = Ferie.saldo(dati, anno, oggi)
        val tutto = Ferie.saldo(dati, anno)
        fun permessi(s: SaldoFerie) = s.permessiExFestivitaGoduti + s.altriPermessiGoduti
        val spettanti = tutto.permessiExFestivitaSpettanti + tutto.permessiAggiuntivi
        return SituazioneFerie(
            ferieUsate = finora.ferieGodute,
            ferieProgrammate = tutto.ferieGodute - finora.ferieGodute,
            ferieDaProgrammare = tutto.ferieResidue.coerceAtLeast(0),
            ferieSpettanti = tutto.ferieSpettanti + tutto.ferieAnnoPrecedente,
            permessiUsati = permessi(finora),
            permessiProgrammati = permessi(tutto) - permessi(finora),
            permessiDaUsare = (spettanti - permessi(tutto)).coerceAtLeast(0),
            permessiRimanentiMinuti = tutto.permessiRimanentiMinuti
        )
    }
}
