package it.ferromicon

import java.security.MessageDigest

/** CID per le statistiche: controllo del formato, impronta cifrata e verifica sugli elenchi caricati. */
object VerificaCid {

    enum class Esito(val testo: String) {
        VERIFICATO("verificato"),
        NON_TROVATO("il CID non compare nel calendario agenti né nell'elenco CID caricati"),
        PROFILO_DIVERSO("il CID nel calendario agenti è di un altro profilo (capotreno o macchinista)"),
        NESSUN_ELENCO("nessun calendario agenti o elenco CID caricato per controllarlo")
    }

    /** Il CID ha 7 cifre. */
    fun valido(cid: String) = Regex("""^\d{7}$""").matches(cid.trim())

    /** Impronta non reversibile del CID (SHA-256): è l'unica cosa che lascia il telefono. */
    fun impronta(cid: String): String = MessageDigest.getInstance("SHA-256")
        .digest("ferromicon-statistiche-v1:${cid.trim()}".toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    /** Il CID compare negli elenchi caricati e, nel calendario agenti, con lo stesso profilo scelto nell'app. */
    fun verifica(cid: String, profilo: Profilo?, calendari: List<CalendarioTurnoAgenti>, elenco: List<VoceCid>): Esito {
        val c = cid.trim()
        val turni = calendari.filter { cal -> cal.righe.any { it.cid == c } }
        if (turni.isNotEmpty()) {
            val condotta = turni.all { it.profilo.equals("Condotta", true) }
            val scorta = turni.none { it.profilo.equals("Condotta", true) }
            if ((profilo == Profilo.CAPOTRENO && condotta) || (profilo == Profilo.MACCHINISTA && scorta)) return Esito.PROFILO_DIVERSO
            return Esito.VERIFICATO
        }
        if (elenco.any { it.cid.toString() == c.trimStart('0') || it.cid.toString().padStart(7, '0') == c }) return Esito.VERIFICATO
        return if (calendari.isEmpty() && elenco.isEmpty()) Esito.NESSUN_ELENCO else Esito.NON_TROVATO
    }
}
