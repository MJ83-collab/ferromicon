package it.ferromicon

/** Una persona dell'elenco CID: CID, nominativo e impianto (vuoto se non noto). */
data class VoceCid(val cid: Long, val nominativo: String, val impianto: String)

/** Elenco CID in CSV con colonne CID;Cognome e nome;Impianto (prima riga di intestazione). */
object ElencoCid {

    fun leggi(testo: String): List<VoceCid> = testo.lines().drop(1).mapNotNull { riga ->
        val c = riga.split(';')
        if (c.size < 3) return@mapNotNull null
        val cid = c[0].trim().toLongOrNull() ?: return@mapNotNull null
        val nominativo = c[1].trim()
        if (nominativo.isEmpty()) return@mapNotNull null
        VoceCid(cid, nominativo, c[2].trim())
    }

    /**
     * Persone lette dai calendari dei turni già caricati nell'app (nome e CID di ogni riga).
     * L'impianto si ricava dal nome del turno (es. VARESE_UN → Varese UN) se corrisponde a uno noto; altrimenti resta vuoto
     * e lo sceglie l'utente alla conferma.
     */
    fun daCalendari(calendari: List<CalendarioTurnoAgenti>): List<VoceCid> =
        calendari.flatMap { c ->
            val imp = Impianti.tutti.firstOrNull { it.equals(c.turno.replace('_', ' ').trim(), ignoreCase = true) } ?: ""
            c.righe.mapNotNull { r ->
                val cid = r.cid.trim().toLongOrNull() ?: return@mapNotNull null
                if (r.nome.isBlank()) null else VoceCid(cid, r.nome.trim(), imp)
            }
        }
            .distinctBy { it.cid }

    /** Unisce due elenchi: se un CID è in entrambi vale il primo (di solito il CSV, che ha anche l'impianto). */
    fun unisci(principale: List<VoceCid>, altro: List<VoceCid>): List<VoceCid> =
        (principale + altro).distinctBy { it.cid }

    /** Cerca per CID (inizio) o per parte del nominativo, senza distinguere maiuscole. */
    fun cerca(elenco: List<VoceCid>, query: String, massimo: Int = 50): List<VoceCid> {
        val q = query.trim().uppercase()
        if (q.isEmpty()) return emptyList()
        return elenco.filter { it.cid.toString().startsWith(q) || it.nominativo.uppercase().contains(q) }.take(massimo)
    }
}
