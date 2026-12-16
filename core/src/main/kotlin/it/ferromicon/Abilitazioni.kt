package it.ferromicon

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Tratta (linea) con le sue stazioni principali e i numeri dei treni che la percorrono.
 * [treni]: numeri esatti ("10523"), intervalli ("24000-24999") o serie ("25xxx" o "25*").
 * Un treno conta per la tratta solo se il suo numero è tra questi: le stazioni servono solo a orientarsi.
 */
data class Tratta(val nome: String, val stazioni: List<String>, val treni: List<String> = emptyList())

/** Abilitazioni su tratte e patente B1: date, scadenze e soglie degli avvisi. */
object Abilitazioni {

    /** Una tratta non percorsa per 365 giorni fa perdere l'abilitazione (capotreno e macchinista). */
    const val GIORNI_TRATTA = 365L

    private fun t(nome: String) = Tratta(nome, nome.substringAfter(' ').split('-').map { it.trim() }.filter { it.isNotEmpty() })

    /** Tratte dei quadri dell'orario Trenord (pagina "Orario ferroviario"); l'utente può cambiarle o aggiungerne. */
    val TRATTE_TRENORD: List<Tratta> = listOf(
        "11 Torino-Novara-Milano", "12 Milano-Treviglio-Brescia-Verona", "26 Genova-Voghera-Pavia-Milano",
        "27 Milano-Como-Chiasso", "40 Domodossola-Arona-Gallarate-Milano", "45 Milano-Lodi-Piacenza-Bologna",
        "50 Brennero-Verona-Bologna", "133 Arona-Novara", "134 Laveno-Sesto Calende", "136 Novara-Mortara-Alessandria",
        "140 Alessandria-Mortara-Milano", "141 Alessandria-Pavia", "142 Alessandria-Voghera-Piacenza",
        "150 Pavia-Mortara-Vercelli", "154 Pavia-Codogno", "155 Milano-Codogno-Cremona-Mantova",
        "156 Milano-Pavia-Stradella", "160 Bellinzona-Luino-Gallarate-Milano", "165 Porto Ceresio-Varese-Gallarate-Milano",
        "166 Milano-Saronno-Varese-Laveno", "167 Milano-Saronno-Como", "168 Milano-Saronno-Malpensa-Novara",
        "169 Milano-Seveso-Camnago-Mariano-Asso", "170 Lecco-Como", "171 Milano-Besana-Lecco", "172 Milano-Carnate-Bergamo",
        "173 Seregno-Carnate", "180 Milano-Lecco-Sondrio-Tirano", "181 Colico-Chiavenna", "185 Milano-Treviglio-Bergamo",
        "186 Lecco-Bergamo", "187 Edolo-Iseo-Brescia", "188 Bergamo-Brescia", "190 Treviglio-Cremona",
        "194 Brescia-Cremona", "195 Cremona-Fidenza", "196 Brescia-Piadena-Parma", "200 Mantova-Monselice",
        "202 Verona-Mantova-Modena", "435 Suzzara-Guastalla-Parma", "439 Suzzara-Poggio Rusco-Ferrara",
        "MXP Milano-Malpensa Aeroporto-Gallarate", "S1 Saronno-Milano-Lodi", "S2 Mariano-Seveso-Milano",
        "S3 Saronno-Milano Cadorna", "S4 Camnago-Seveso-Milano", "S5 Varese-Gallarate-Milano-Treviglio",
        "S6 Novara-Rho-Milano-Treviglio", "S8 Lecco-Carnate-Milano", "S9 Saronno-Seregno-Milano-Albairate",
        "S11 Chiasso-Como-Milano", "S12 Cormano-Milano-Melegnano", "S13 Garbagnate-Milano Bovisa-Pavia",
        "S19 Albairate-Milano Rogoredo", "FMV Mendrisio-Varese"
    ).map { t(it) }

    /** Vero se il numero del treno rientra in una delle voci (numero, intervallo "a-b", serie "25xxx" o "25*"). */
    fun numeroIn(numero: String, voci: List<String>): Boolean {
        val n = numero.filter { it.isDigit() }
        if (n.isEmpty()) return false
        return voci.any { v0 ->
            val v = v0.trim().lowercase()
            when {
                v.isEmpty() -> false
                v.contains('-') -> {
                    val (x, y) = v.split('-', limit = 2).map { it.trim().toLongOrNull() }
                    val k = n.toLongOrNull()
                    x != null && y != null && k != null && k in minOf(x, y)..maxOf(x, y)
                }
                v.endsWith("*") -> n.startsWith(v.dropLast(1))
                v.contains('x') -> v.length == n.length && v.zip(n).all { (c, d) -> c == 'x' || c == d }
                else -> v == n
            }
        }
    }

    /** Vero se la riga (treno in condotta o scorta) è di questa tratta: decide solo il numero del treno. */
    fun percorre(r: RigaTreno, t: Tratta): Boolean {
        if (r.tipo != TipoRiga.CONDOTTA && r.tipo != TipoRiga.SCORTA || r.vettura) return false
        return numeroIn(r.numero, t.treni)
    }

    private fun giorni(servizi: List<Servizio>, t: Tratta) =
        servizi.filter { s -> s.righe.any { percorre(it, t) } }.map { it.turno.inizio.toLocalDate() }

    /** Ultima volta che la tratta è stata fatta davvero: servizi in agenda già iniziati. */
    fun ultimaFatta(servizi: List<Servizio>, t: Tratta, adesso: LocalDateTime): LocalDate? =
        giorni(servizi.filter { !it.turno.inizio.isAfter(adesso) }, t).maxOrNull()

    /** Prossima volta prevista dal turno scaricato (servizi futuri generati dal turno). */
    fun prossimaPrevista(servizi: List<Servizio>, t: Tratta, adesso: LocalDateTime): LocalDate? =
        giorni(servizi.filter { it.turno.inizio.isAfter(adesso) && it.origineTurno.isNotBlank() }, t).minOrNull()

    fun scadenzaTratta(ultima: LocalDate): LocalDate = ultima.plusDays(GIORNI_TRATTA)

    /** Date degli avvisi prima di una scadenza: 2 mesi, 1 mese, 1 settimana. */
    fun dateAvviso(scadenza: LocalDate): List<Pair<String, LocalDate>> = listOf(
        "tra 2 mesi" to scadenza.minusMonths(2),
        "tra 1 mese" to scadenza.minusMonths(1),
        "tra 1 settimana" to scadenza.minusWeeks(1)
    )

    /** Stato in parole di una tratta, confrontando il fatto (agenda) con il previsto (turno scaricato). */
    fun stato(ultima: LocalDate?, prevista: LocalDate?, oggi: LocalDate): String {
        if (ultima == null) return "nessun treno di questa tratta in agenda · inserisci la data a mano o i numeri dei treni" +
            (prevista?.let { " · il turno la prevede il ${it.format(F)}" } ?: "")
        val scad = scadenzaTratta(ultima)
        val mancano = java.time.temporal.ChronoUnit.DAYS.between(oggi, scad)
        val base = "fatta il ${ultima.format(F)} · " +
            if (mancano < 0) "ABILITAZIONE SCADUTA il ${scad.format(F)}" else "scade il ${scad.format(F)} (tra $mancano giorni)"
        val turno = when {
            prevista == null -> " · il turno scaricato non la prevede"
            prevista.isAfter(scad) -> " · il turno la prevede il ${prevista.format(F)}, DOPO la scadenza"
            else -> " · il turno la prevede il ${prevista.format(F)}: si rinnova"
        }
        return base + turno
    }

    /** Tratta con quel nome: quella modificata dall'utente, altrimenti quella del catalogo, altrimenti senza stazioni. */
    fun tratta(imp: Impostazioni, nome: String): Tratta =
        imp.tratte.firstOrNull { it.nome == nome } ?: TRATTE_TRENORD.firstOrNull { it.nome == nome } ?: Tratta(nome, emptyList())

    /** Tratte per cui l'utente è abilitato. */
    fun scelte(imp: Impostazioni): List<Tratta> = imp.abilitazioniLinee.map { tratta(imp, it) }

    /** Ultima volta: la più recente tra la data scritta a mano e quella trovata nei servizi fatti. */
    fun ultima(dati: Dati, t: Tratta, adesso: LocalDateTime): LocalDate? =
        listOfNotNull(dati.impostazioni.ultimoViaggio["L:${t.nome}"], ultimaFatta(dati.servizi, t, adesso)).maxOrNull()

    private val F = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")
}
