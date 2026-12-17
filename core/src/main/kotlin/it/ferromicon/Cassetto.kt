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
    /** Entrata standard: se si timbra prima, il conto parte comunque da qui. */
    val entrataDa: LocalTime = LocalTime.of(8, 15),
    /** Ultima entrata consentita (flessibilità: i minuti dopo l'entrata standard si recuperano la sera). */
    val entrataA: LocalTime = LocalTime.of(9, 15),
    /** Limite del cassetto ore, in più o in meno, in minuti; 0 = nessun limite. */
    val limiteCassettoMinuti: Int = 0
)

/** Entrata e uscita di un giorno (badge). Possono essere cambiate a mano. */
data class Timbratura(val data: LocalDate, val entrata: LocalTime? = null, val uscita: LocalTime? = null)

/** Cassetto ore: le ore fatte in più dell'orario giornaliero si accumulano; le ore in meno sono un permesso a ore. */
object Cassetto {

    /** Entrata che vale per il conto: prima dell'entrata standard si parte dall'entrata standard. */
    fun entrataEffettiva(e: LocalTime, p: ParametriUfficio): LocalTime = if (e.isBefore(p.entrataDa)) p.entrataDa else e

    /** Minuti lavorati: presenza meno pausa. Null se manca l'entrata o l'uscita, o se l'uscita è prima dell'entrata. */
    fun lavorati(t: Timbratura, p: ParametriUfficio): Int? {
        val e = t.entrata?.let { entrataEffettiva(it, p) } ?: return null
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
            // Le ore mancanti di un giorno non vanno in negativo: sono un permesso a ore (vedi BadgeAgenda).
            val s = (saldoGiorno(t, p) ?: return@forEach).coerceAtLeast(0)
            tot += s
            if (p.limiteCassettoMinuti > 0) tot = tot.coerceIn(-p.limiteCassettoMinuti, p.limiteCassettoMinuti)
        }
        return tot
    }

    /** Permesso del giorno: minuti dell'orario non lavorati (la pausa, se tagliata, è già fuori). Null se il giorno è incompleto. */
    fun permessoGiorno(t: Timbratura, p: ParametriUfficio): Int? = lavorati(t, p)?.let { (p.orarioMinuti - it).coerceAtLeast(0) }

    /** Uscita ordinaria (fine turno): entrata effettiva + orario + pausa. Con entrata 08:15 è 16:21; ogni minuto di ritardo sposta la fine di un minuto. */
    fun uscitaOrdinaria(entrata: LocalTime, p: ParametriUfficio): LocalTime =
        entrataEffettiva(entrata, p).plusMinutes((p.orarioMinuti + p.pausaMinuti).toLong())

    /** Ora di uscita per prendere [permessoMinuti] di permesso nel pomeriggio (la pausa si taglia se la presenza supera [ParametriUfficio.pausaDaMinuti]; nei casi dubbi si sceglie l'uscita con la pausa, più tarda). */
    fun uscitaPerPermesso(entrata: LocalTime, permessoMinuti: Int, p: ParametriUfficio): LocalTime {
        val lavoro = (p.orarioMinuti - permessoMinuti).coerceIn(0, p.orarioMinuti)
        val presenza = if (lavoro + p.pausaMinuti > p.pausaDaMinuti) lavoro + p.pausaMinuti else lavoro
        return entrataEffettiva(entrata, p).plusMinutes(presenza.toLong())
    }

    /** Minuti lavorati fino a [adesso], con la pausa tolta se la presenza supera il limite. */
    fun lavoratiFinora(entrata: LocalTime, adesso: LocalTime, p: ParametriUfficio): Int {
        val presenza = (adesso.toSecondOfDay() - entrataEffettiva(entrata, p).toSecondOfDay()) / 60
        if (presenza <= 0) return 0
        return if (presenza > p.pausaDaMinuti) presenza - p.pausaMinuti else presenza
    }

    /** Prima uscita possibile usando il cassetto in positivo (non sotto la metà dell'orario); con il cassetto in negativo si esce più tardi. */
    fun uscitaConCassetto(entrata: LocalTime, p: ParametriUfficio, cassettoMinuti: Int): LocalTime {
        val da = (p.orarioMinuti - cassettoMinuti).coerceAtLeast(p.orarioMinuti / 2)
        return entrataEffettiva(entrata, p).plusMinutes((da + p.pausaMinuti).toLong())
    }

    /** Vero se l'entrata non è oltre l'ultima consentita. Prima dell'entrata standard va bene: conta da quell'ora. */
    fun entrataInFinestra(e: LocalTime, p: ParametriUfficio) = !e.isAfter(p.entrataA)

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
        val avviso = when {
            !entrataInFinestra(e, p) -> "Entrata fuori dalla finestra: oltre le ${hm.format(p.entrataA)}. "
            e.isBefore(p.entrataDa) -> "Entrata prima delle ${hm.format(p.entrataDa)}: conta dalle ${hm.format(p.entrataDa)}. "
            else -> ""
        }
        if (u == null) {
            val ordinaria = uscitaOrdinaria(e, p)
            val mancano = (ordinaria.toSecondOfDay() - adesso.toSecondOfDay()) / 60
            val resto = if (mancano > 0) "mancano ${Riepilogo.ore(mancano.toLong())}" else "puoi uscire"
            val conCassetto = if (ieri != 0) " · con il cassetto dalle ${hm.format(uscitaConCassetto(e, p, ieri))}" else ""
            return Stato("Esci alle ${hm.format(ordinaria)}", "Entrata ${hm.format(e)} · $resto$conCassetto",
                avviso + "Lavorate finora ${Riepilogo.ore(lavoratiFinora(e, adesso, p).toLong())}. Cassetto ore ${testo(ieri)}. Tocca \"Badge uscita\" quando esci.")
        }
        val s = saldoGiorno(t, p)
        val l = lavorati(t, p)
        if (l == null || s == null) return Stato("Controlla gli orari", "Entrata ${hm.format(e)} · uscita ${hm.format(u)}", "L'uscita è prima dell'entrata: correggi nell'app.")
        return Stato("Oggi ${Riepilogo.ore(l.toLong())}", "Entrata ${hm.format(e)} · uscita ${hm.format(u)} · " +
                (if (s < 0) "permesso ${Riepilogo.ore((-s).toLong())}" else "giorno ${testo(s)}"),
            avviso + (permessoGiorno(t, p)?.takeIf { it > 0 }?.let { "Permesso di oggi ${Riepilogo.ore(it.toLong())}, scalato dai permessi. " } ?: "") +
                "Cassetto ore ${testo(ieri + s.coerceAtLeast(0))}.")
    }
}
