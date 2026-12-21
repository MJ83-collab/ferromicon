package it.ferromicon

import java.time.LocalDateTime
import java.time.LocalDate

/**
 * Collega il badge (timbrature) all'agenda. Ogni salvataggio rifà da zero ciò che deriva dalle timbrature:
 * per ogni giorno d'ufficio con entrata e uscita mette in agenda il servizio con gli orari timbrati e, se si è
 * lavorato meno dell'orario, un "Permesso a ore" con i minuti mancanti. Cambiando una timbratura vecchia, le
 * impostazioni dell'orario o il profilo, tutto si ricalcola. I servizi e le assenze inseriti a mano restano.
 */
object BadgeAgenda {
    const val ORIGINE = "Badge"
    /** Servizio d'ufficio previsto (08:15–16:21) generato dal calendario: lo sostituisce la timbratura quando c'è. */
    const val ORIGINE_UFFICIO = "Ufficio"
    const val NOTA = "permesso da badge"

    private const val BASE_SERVIZI = 9_000_000_000_000L
    private const val BASE_ASSENZE = 9_100_000_000_000L

    fun èGenerata(a: Assenza) = a.tipo == TipoAssenza.PERMESSO_ORARIO && a.note == NOTA

    private val ORE_NELLA_NOTA = Regex("""(\d{1,2})[:.](\d{2})""")

    /** Minuti di un permesso a ore: quelli salvati, oppure quelli scritti nella nota a mano ("2:32"). 0 se non si capiscono. */
    fun minutiPermesso(a: Assenza): Int {
        if (a.minuti > 0) return a.minuti
        val m = ORE_NELLA_NOTA.find(a.note) ?: return 0
        return m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
    }

    fun sincronizza(d: Dati): Dati {
        val p = d.impostazioni.ufficio
        // Nei giorni con entrata e uscita timbrate vale la timbratura: un permesso a ore scritto a mano lì sopra si sostituisce.
        val timbrati = d.timbrature.filter {
            d.impostazioni.profiloIl(it.data) == Profilo.UFFICIO && Cassetto.lavorati(it, p) != null
        }.map { it.data }.toSet()
        // Via i servizi derivati dal badge (si rifanno) e gli orari previsti d'ufficio nei giorni già timbrati.
        val serviziManuali = d.servizi.filterNot {
            it.origineTurno == ORIGINE || (it.origineTurno == ORIGINE_UFFICIO && it.turno.inizio.toLocalDate() in timbrati)
        }
        val assenzeManuali = d.assenze.filterNot { èGenerata(it) || (it.tipo == TipoAssenza.PERMESSO_ORARIO && it.data in timbrati) }
        val giorniConServizio = serviziManuali.map { it.turno.inizio.toLocalDate() }.toSet()
        val giorniConAssenza = assenzeManuali.map { it.data }.toSet()
        val nuoviServizi = mutableListOf<Servizio>()
        val nuoveAssenze = mutableListOf<Assenza>()
        d.timbrature.forEach { t ->
            if (d.impostazioni.profiloIl(t.data) != Profilo.UFFICIO) return@forEach
            val e = t.entrata ?: return@forEach
            val u = t.uscita ?: return@forEach
            if (Cassetto.lavorati(t, p) == null) return@forEach
            val epoca = t.data.toEpochDay()
            if (t.data !in giorniConServizio && t.data !in giorniConAssenza)
                nuoviServizi += Servizio(BASE_SERVIZI + epoca,
                    Turno(LocalDateTime.of(t.data, e), LocalDateTime.of(t.data, u), Profilo.UFFICIO), origineTurno = ORIGINE)
            val permesso = Cassetto.permessoGiorno(t, p) ?: 0
            if (permesso > 0 && t.data !in giorniConAssenza)
                nuoveAssenze += Assenza(BASE_ASSENZE + epoca, t.data, TipoAssenza.PERMESSO_ORARIO, NOTA, minuti = permesso)
        }
        val servizi = (serviziManuali + nuoviServizi).sortedBy { it.turno.inizio }
        val assenze = (assenzeManuali + nuoveAssenze).sortedBy { it.data }
        return if (servizi == d.servizi && assenze == d.assenze) d else d.copy(servizi = servizi, assenze = assenze)
    }
}
