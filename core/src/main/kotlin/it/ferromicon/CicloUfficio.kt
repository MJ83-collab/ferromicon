package it.ferromicon

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Una giornata del ciclo: di lavoro con entrata e uscita, oppure di riposo (entrata e uscita vuote). */
data class GiornataCiclo(val entrata: LocalTime? = null, val uscita: LocalTime? = null) {
    val riposo: Boolean get() = entrata == null || uscita == null
}

/** Turni in terza dell'ufficio: il ciclo di giornate si ripete sempre uguale, a partire da [partenza]. */
data class CicloUfficio(val giornate: List<GiornataCiclo>, val partenza: LocalDate) {
    /** La giornata che cade in [data], o null se la data è prima della partenza o il ciclo è vuoto. */
    fun giornataIl(data: LocalDate): GiornataCiclo? {
        if (giornate.isEmpty() || data.isBefore(partenza)) return null
        val i = ChronoUnit.DAYS.between(partenza, data).toInt() % giornate.size
        return giornate[i]
    }
}

/** Genera in agenda i servizi (giornate di lavoro) e i riposi di un ciclo, per un anno dalla partenza. */
object CicloUfficioGen {
    /** Origine dei servizi generati: così si riconoscono e si sostituiscono alla prossima generazione. */
    const val ORIGINE = "Ciclo ufficio"
    /** Nota dei riposi generati: il prefisso "turno " li fa riconoscere come generati. */
    const val NOTA = "turno ciclo ufficio"
    const val GIORNI = 365L

    /**
     * Mette in agenda il ciclo e salva il ciclo nelle impostazioni. Da [CicloUfficio.partenza] in poi
     * sostituisce i turni generati; i servizi inseriti a mano restano, e in quel giorno non si mette il turno.
     */
    fun genera(d: Dati, c: CicloUfficio, idBase: Long): Dati {
        var id = idBase
        val servizi = mutableListOf<Servizio>()
        val assenze = mutableListOf<Assenza>()
        for (i in 0 until GIORNI) {
            val giorno = c.partenza.plusDays(i)
            val g = c.giornataIl(giorno) ?: continue
            if (g.riposo) {
                assenze += Assenza(id++, giorno, TipoAssenza.RIPOSO, NOTA)
            } else {
                val turno = Turno(LocalDateTime.of(giorno, g.entrata!!), LocalDateTime.of(giorno, g.uscita!!), Profilo.UFFICIO)
                servizi += Servizio(id++, turno, origineTurno = ORIGINE)
            }
        }
        val con = d.copy(impostazioni = d.impostazioni.copy(cicloUfficio = c))
        return Rigenera.calendario(con, servizi, assenze, c.partenza)
    }
}
