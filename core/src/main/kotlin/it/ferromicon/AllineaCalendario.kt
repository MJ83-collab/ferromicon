package it.ferromicon

/** Un evento del calendario del telefono, per quello che conta nel confronto. Orari in millisecondi. */
data class EventoCalendario(
    val calendario: Long,
    val titolo: String,
    val descrizione: String,
    val inizio: Long,
    val fine: Long,
    val tuttoIlGiorno: Boolean,
    /** Collegamento all'evento dentro l'app: cambia se i servizi vengono rigenerati. */
    val collegamento: String
)

/** Cosa fare per portare il calendario da quello che c'è a quello che serve, toccando solo ciò che cambia. */
data class ModificheCalendario(
    val daCancellare: List<Long>,
    val daInserire: List<EventoCalendario>,
    val daRicollegare: List<Pair<Long, String>>
) {
    val cambiati: Int get() = daCancellare.size + daInserire.size
}

object AllineaCalendario {

    fun differenze(presenti: List<Pair<Long, EventoCalendario>>, voluti: List<EventoCalendario>): ModificheCalendario {
        val liberi = presenti.groupByTo(HashMap()) { it.second.copy(collegamento = "") }
        val inserire = mutableListOf<EventoCalendario>()
        val ricollegare = mutableListOf<Pair<Long, String>>()
        for (v in voluti) {
            val uguali = liberi[v.copy(collegamento = "")]
            if (uguali.isNullOrEmpty()) { inserire += v; continue }
            val i = uguali.indexOfFirst { it.second.collegamento == v.collegamento }.coerceAtLeast(0)
            val (id, vecchio) = uguali.removeAt(i)
            if (vecchio.collegamento != v.collegamento) ricollegare += id to v.collegamento
        }
        return ModificheCalendario(liberi.values.flatten().map { it.first }, inserire, ricollegare)
    }
}
