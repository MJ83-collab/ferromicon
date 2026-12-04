package it.ferromicon

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Una striscia di giornate di lavoro di fila che supera il limite. */
data class StrisciaFuoriNorma(
    val turno: String,
    val profilo: String,
    val agente: RigaAgente,
    val dal: LocalDate,
    val al: LocalDate,
    val giorni: Int,
    /** La striscia tocca il bordo del periodo letto: fuori dal PDF può essere ancora più lunga. */
    val almenoCosi: Boolean
) {
    fun spiegazione(): String {
        val f = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN)
        return "$giorni giornate di lavoro di fila, dal ${f.format(dal)} al ${f.format(al)}" +
            (if (almenoCosi) " (almeno: la striscia continua fuori dal periodo del PDF)" else "") + ".\n\n" +
            "Perché è fuori norma: il riposo settimanale va dato almeno ogni 7 giorni, quindi tra due riposi ci sono " +
            "al massimo ${NormeCalendario.MAX_LAVORO} giornate di lavoro (D.Lgs. 66/2003 art. 9). Per il personale mobile " +
            "il riposo settimanale è di 62 ore consecutive con 2 giornate intere (Altarail art. 17.6.2).\n\n" +
            "Nel conteggio la D (disponibilità) vale come giornata di lavoro; non contano R e GRS."
    }
}

object NormeCalendario {
    const val MAX_LAVORO = 6

    /** Codici che interrompono la striscia di lavoro: riposi e ferie. */
    private val NON_LAVORO = setOf("R", "GRS", "F", "FE", "FER")

    fun èLavoro(codice: String) = codice.uppercase() !in NON_LAVORO

    /** Controlla ogni agente del calendario: le strisce lavorative oltre [MAX_LAVORO] giornate. */
    fun controlla(cal: CalendarioTurnoAgenti): List<StrisciaFuoriNorma> {
        val out = ArrayList<StrisciaFuoriNorma>()
        for (r in cal.righe) {
            val c = r.codici
            var i = 0
            while (i < c.size) {
                if (!èLavoro(c[i])) { i++; continue }
                var j = i
                while (j < c.size && èLavoro(c[j])) j++
                val n = j - i
                if (n > MAX_LAVORO) out += StrisciaFuoriNorma(cal.turno, cal.profilo, r,
                    cal.dal.plusDays(i.toLong()), cal.dal.plusDays((j - 1).toLong()), n, i == 0 || j == c.size)
                i = j
            }
        }
        return out
    }

    /** Tutti i calendari; prima le strisce dell'agente con il CID indicato, poi le altre per turno e posizione. */
    fun controllaTutti(cal: List<CalendarioTurnoAgenti>, cidProprio: String?): List<StrisciaFuoriNorma> =
        cal.flatMap { controlla(it) }.sortedWith(compareBy({ it.agente.cid != cidProprio }, { it.turno }, { it.agente.posizione }, { it.dal }))
}
