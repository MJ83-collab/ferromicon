package it.ferromicon

import java.time.LocalDate
import java.time.LocalTime

/**
 * Parametri dell'orario flessibile del profilo ufficio. Sono valori di partenza: ognuno si cambia
 * nelle impostazioni, perché dipendono dal contratto e dall'accordo della propria sede.
 */
data class ParametriUfficio(
    /** Orario giornaliero, in minuti (7 h 36'). */
    val orarioMinuti: Int = Analisi.GIORNATA_CONVENZIONALE.toInt(),
    /** Pausa detratta quando la presenza supera [pausaDaMinuti]. */
    val pausaMinuti: Int = 30,
    val pausaDaMinuti: Int = 360,
    /** Finestra di entrata flessibile. */
    val entrataDa: LocalTime = LocalTime.of(7, 30),
    val entrataA: LocalTime = LocalTime.of(9, 0),
    /** Limite del cassetto ore, in più o in meno, in minuti; 0 = nessun limite. */
    val limiteCassettoMinuti: Int = 0
)

/** Entrata e uscita di un giorno (badge). Possono essere cambiate a mano. */
data class Timbratura(val data: LocalDate, val entrata: LocalTime? = null, val uscita: LocalTime? = null)

/** Cassetto ore: la differenza tra le ore fatte e l'orario giornaliero si accumula giorno dopo giorno. */
object Cassetto {

    /** Minuti lavorati: presenza meno pausa. Null se manca l'entrata o l'uscita, o se l'uscita è prima dell'entrata. */
    fun lavorati(t: Timbratura, p: ParametriUfficio): Int? {
        val e = t.entrata ?: return null
        val u = t.uscita ?: return null
        val presenza = (u.toSecondOfDay() - e.toSecondOfDay()) / 60
        if (presenza <= 0) return null
        return if (presenza > p.pausaDaMinuti) presenza - p.pausaMinuti else presenza
    }

    /** Differenza del giorno rispetto all'orario: positiva = ore in più, negativa = ore da recuperare. */
    fun saldoGiorno(t: Timbratura, p: ParametriUfficio): Int? = lavorati(t, p)?.minus(p.orarioMinuti)

    /** Saldo del cassetto: somma dei giorni completi fino a [fino] (compreso), tenendo il limite se c'è. */
    fun saldo(timbrature: List<Timbratura>, p: ParametriUfficio, fino: LocalDate = LocalDate.MAX): Int {
        var tot = 0
        timbrature.filter { !it.data.isAfter(fino) }.sortedBy { it.data }.forEach { t ->
            val s = saldoGiorno(t, p) ?: return@forEach
            tot += s
            if (p.limiteCassettoMinuti > 0) tot = tot.coerceIn(-p.limiteCassettoMinuti, p.limiteCassettoMinuti)
        }
        return tot
    }

    /** Uscita ordinaria: entrata + orario + pausa. */
    fun uscitaOrdinaria(entrata: LocalTime, p: ParametriUfficio): LocalTime =
        entrata.plusMinutes((p.orarioMinuti + p.pausaMinuti).toLong())

    /** Prima uscita possibile usando il cassetto in positivo (non sotto la metà dell'orario); con il cassetto in negativo si esce più tardi. */
    fun uscitaConCassetto(entrata: LocalTime, p: ParametriUfficio, cassettoMinuti: Int): LocalTime {
        val da = (p.orarioMinuti - cassettoMinuti).coerceAtLeast(p.orarioMinuti / 2)
        return entrata.plusMinutes((da + p.pausaMinuti).toLong())
    }

    fun entrataInFinestra(e: LocalTime, p: ParametriUfficio) = !e.isBefore(p.entrataDa) && !e.isAfter(p.entrataA)

    /** "+1:05" o "-0:20". */
    fun testo(min: Int): String = (if (min < 0) "-" else "+") + Riepilogo.ore(kotlin.math.abs(min).toLong())

    /** Testo del widget "Badge": cosa mostrare ora. */
    data class Stato(val titolo: String, val dettaglio: String, val nota: String)

    fun stato(oggi: LocalDate, adesso: LocalTime, timbrature: List<Timbratura>, p: ParametriUfficio): Stato {
        val ieri = Cassetto.saldo(timbrature, p, oggi.minusDays(1))
        val t = timbrature.firstOrNull { it.data == oggi }
        val e = t?.entrata
        val u = t?.uscita
        val hm = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
        if (e == null) return Stato("Non hai timbrato", "Cassetto ore ${testo(ieri)}", "Tocca \"Badge entrata\" quando entri.")
        val avviso = if (entrataInFinestra(e, p)) "" else "Entrata fuori dalla finestra ${hm.format(p.entrataDa)}–${hm.format(p.entrataA)}. "
        if (u == null) {
            val ordinaria = uscitaOrdinaria(e, p)
            val mancano = (ordinaria.toSecondOfDay() - adesso.toSecondOfDay()) / 60
            val resto = if (mancano > 0) "mancano ${Riepilogo.ore(mancano.toLong())}" else "puoi uscire"
            val conCassetto = if (ieri != 0) " · con il cassetto dalle ${hm.format(uscitaConCassetto(e, p, ieri))}" else ""
            return Stato("Esci alle ${hm.format(ordinaria)}", "Entrata ${hm.format(e)} · $resto$conCassetto",
                avviso + "Cassetto ore ${testo(ieri)}. Tocca \"Badge uscita\" quando esci.")
        }
        val s = saldoGiorno(t, p)
        val l = lavorati(t, p)
        if (l == null || s == null) return Stato("Controlla gli orari", "Entrata ${hm.format(e)} · uscita ${hm.format(u)}", "L'uscita è prima dell'entrata: correggi nell'app.")
        return Stato("Oggi ${Riepilogo.ore(l.toLong())}", "Entrata ${hm.format(e)} · uscita ${hm.format(u)} · giorno ${testo(s)}",
            avviso + "Cassetto ore ${testo(ieri + s)}.")
    }
}
