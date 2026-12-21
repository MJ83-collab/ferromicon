package it.ferromicon

import java.time.LocalDate

/**
 * Propone la data di un cambio di idoneità guardando la paga ordinaria dei cedolini.
 * Non salva nulla: la data va confermata dall'utente, che sceglie anche lo stato.
 */
object SuggerimentoIdoneita {
    data class Proposta(val dal: LocalDate, val calo: Int, val mediaPrima: Double, val pagaDopo: Double, val fonte: String = "cedolini")

    /**
     * Dai diari: il primo mese con pochi giorni di servizio (meno di 3) dopo un mese pieno (almeno 10),
     * senza cambi già registrati in quel mese. Da confermare: un mese di ferie lungo può somigliarci.
     */
    fun daDiari(diari: List<Diario>, cambi: List<CambioProfilo>): Proposta? {
        val mesi = diari.mapNotNull { d -> d.mese?.let { it to d.riepilogo().giorniServizio } }
            .sortedBy { it.first }
        for (i in 1 until mesi.size) {
            val (m, servizi) = mesi[i]
            if (mesi[i - 1].second < 10 || servizi >= 3) continue
            val dal = m.atDay(1)
            if (cambi.any { !it.dal.isBefore(dal) && it.dal.isBefore(dal.plusMonths(1)) }) continue
            return Proposta(dal, 0, 0.0, 0.0, fonte = "diario")
        }
        return null
    }

    /** Soglia di calo: sotto l'85% della media dei 3 mesi precedenti. */
    const val SOGLIA = 0.85

    /**
     * Primo mese ordinario, dopo almeno 3 mesi di paga, in cui la paga ordinaria scende sotto la soglia
     * e non c'è già un cambio di idoneità in quel mese. Null se non c'è nulla da proporre.
     */
    fun daCedolini(cedolini: List<Cedolino>, cambi: List<CambioProfilo>): Proposta? {
        val ord = cedolini.filter { it.ordinario && it.anno != null }
            .sortedBy { it.anno!! * 100 + it.mese!! }
        for (i in 3 until ord.size) {
            val prima = ord.subList(i - 3, i).map { PerditaStipendio.ordinario(it) }
            val media = prima.average()
            val cur = PerditaStipendio.ordinario(ord[i])
            if (media <= 0.0 || cur >= media * SOGLIA) continue
            val dal = LocalDate.of(ord[i].anno!!, ord[i].mese!!, 1)
            if (cambi.any { !it.dal.isBefore(dal.withDayOfMonth(1)) && it.dal.isBefore(dal.plusMonths(1)) }) continue
            return Proposta(dal, ((1 - cur / media) * 100).toInt(), media, cur, fonte = "cedolini")
        }
        return null
    }
}
