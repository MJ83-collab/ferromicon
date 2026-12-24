package it.ferromicon

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Un figlio per il conteggio del congedo parentale. I giorni "prima" sono quelli usati e non segnati in agenda. */
data class Figlio(
    val id: Long,
    val nome: String,
    val nascita: LocalDate,
    val usatiPrima: Int = 0,
    val usatiAltroGenitore: Int = 0,
    /** Ultimo giorno di congedo parentale già preso (facoltativo, solo sul telefono). */
    val ultimoGiorno: LocalDate? = null
)

enum class RuoloGenitore(val etichetta: String) { PADRE("Padre"), MADRE("Madre"), SOLO("Genitore solo") }

/**
 * Congedo parentale dei dipendenti, figlio per figlio (D.lgs. 151/2001 artt. 32 e 34, limite a 14 anni dal 2026).
 * A giorni, 30 giorni valgono un mese. Coppia 10 mesi (11 se il padre ne fa almeno 3), ciascuno 6 (padre 7), genitore solo 11.
 */
object CongedoFigli {
    private val GMA = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    data class Stato(val spettanti: Int, val usati: Int, val residui: Int, val compie14: LocalDate, val scaduto: Boolean)

    /** Quanti giorni può usare in tutto questo genitore, visto quello che ha usato l'altro. */
    fun spettanti(ruolo: RuoloGenitore, altro: Int): Int = when (ruolo) {
        RuoloGenitore.PADRE -> minOf(210, 330 - altro).let { if (it >= 90) it else minOf(180, 300 - altro) }
        RuoloGenitore.MADRE -> minOf(180, (if (altro >= 90) 330 else 300) - altro)
        RuoloGenitore.SOLO -> 330 - altro
    }.coerceAtLeast(0)

    /** Il giorno di agenda conta per [f]: assegnato a lui, oppure non assegnato e il figlio è uno solo. */
    private fun conta(a: Assenza, f: Figlio, figli: List<Figlio>) =
        a.tipo == TipoAssenza.PARENTALE && !a.data.isBefore(f.nascita) && a.data.isBefore(f.nascita.plusYears(14)) &&
            (a.figlio == f.id || (figli.size == 1 && figli.none { it.id == a.figlio }))

    fun stato(f: Figlio, figli: List<Figlio>, assenze: List<Assenza>, ruolo: RuoloGenitore, oggi: LocalDate): Stato {
        val tot = spettanti(ruolo, f.usatiAltroGenitore)
        val usati = f.usatiPrima + ConteggioParentali.giorniContati(assenze.filter { conta(it, f, figli) }.map { it.data })
        val compie14 = f.nascita.plusYears(14)
        val scaduto = !oggi.isBefore(compie14)
        return Stato(tot, usati, if (scaduto) 0 else (tot - usati).coerceAtLeast(0), compie14, scaduto)
    }

    /** Giorni parentali in agenda da assegnare a un figlio (solo quando i figli sono più di uno). */
    fun daAssegnare(figli: List<Figlio>, assenze: List<Assenza>): List<Assenza> =
        if (figli.size < 2) emptyList()
        else assenze.filter { a -> a.tipo == TipoAssenza.PARENTALE && figli.none { it.id == a.figlio } }

    fun nome(f: Figlio) = f.nome.ifBlank { "Figlio nato il " + f.nascita.format(GMA) }

    fun riga(f: Figlio, s: Stato): String =
        if (s.scaduto) "Parentali ${nome(f)}: usati ${s.usati}, scaduti (14 anni il ${s.compie14.format(GMA)})"
        else "Parentali ${nome(f)}: spettanti ${s.spettanti}, usati ${s.usati}, restano ${s.residui} " +
            "(prima del ${s.compie14.format(GMA)})" + (if (s.usati > s.spettanti) " ⚠️ oltre il limite" else "") +
            (f.ultimoGiorno?.let { "\nUltimo giorno preso: ${it.format(GMA)}" } ?: "")

    /** Righe per il riepilogo; vuote se mancano i figli o il ruolo. */
    fun righe(assenze: List<Assenza>, imp: Impostazioni, oggi: LocalDate): List<String> {
        val ruolo = imp.ruoloGenitore ?: return emptyList()
        if (imp.figli.isEmpty()) return emptyList()
        val out = imp.figli.sortedBy { it.nascita }.map { riga(it, stato(it, imp.figli, assenze, ruolo, oggi)) }
        val n = daAssegnare(imp.figli, assenze).size
        return if (n > 0) out + "⚠️ $n giorni parentali da assegnare a un figlio (Assenze: conteggi e regole)." else out
    }
}
