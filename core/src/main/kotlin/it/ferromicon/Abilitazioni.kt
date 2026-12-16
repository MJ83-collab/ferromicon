package it.ferromicon

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Tratta (linea) con le sue stazioni principali e i numeri dei treni che la percorrono.
 * [treni]: numeri esatti ("10523"), intervalli ("24000-24999") o serie ("25xxx" o "25*").
 * Un treno conta per la tratta se le sue fermate reali (ViaggiaTreno) passano per la tratta;
 * se le fermate non si conoscono, conta solo se il numero è in [treni].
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

    private fun norma(x: String) = x.lowercase().replace("p.ta", "porta").replace("c.le", "centrale")
        .replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun stessa(fermata: String, stazione: String): Boolean {
        val f = norma(fermata); val s = norma(stazione)
        if (f.isEmpty() || s.isEmpty()) return false
        // "Milano" vale per tutte le stazioni di Milano; "Milano Bovisa" solo per Bovisa
        return f == s || f.startsWith("$s ")
    }

    /**
     * Vero se il tratto di treno fatto (da [da] ad [a], sulle fermate reali) percorre la tratta:
     * tocca almeno due stazioni della tratta e ferma anche in tutte quelle che stanno in mezzo.
     * Così Varese–Milano via Saronno non vale per la linea via Gallarate.
     */
    fun percorreFermate(fermate: List<String>, da: String, a: String, t: Tratta): Boolean {
        if (fermate.size < 2 || t.stazioni.size < 2) return false
        val i = fermate.indexOfFirst { stessa(it, da) || stessa(da, it) }
        val j = fermate.indexOfLast { stessa(it, a) || stessa(a, it) }
        val tratto = if (i >= 0 && j >= 0 && i != j) fermate.subList(minOf(i, j), maxOf(i, j) + 1) else fermate
        val pos = t.stazioni.map { st -> tratto.indexOfFirst { stessa(it, st) } }
        val toccate = pos.withIndex().filter { it.value >= 0 }
        if (toccate.size < 2) return false
        val primo = toccate.first().index; val ultimo = toccate.last().index
        val dentro = pos.subList(primo, ultimo + 1)
        if (dentro.any { it < 0 }) return false
        // stesso ordine (in un senso o nell'altro)
        return dentro.zipWithNext().all { (x, y) -> x < y } || dentro.zipWithNext().all { (x, y) -> x > y }
    }

    /**
     * Vero se la riga (treno in condotta o scorta) è di questa tratta. Con le fermate reali decide il percorso;
     * senza, decide solo il numero del treno. In dubbio non conta.
     */
    fun percorre(r: RigaTreno, t: Tratta, fermate: List<String>? = null): Boolean {
        if (r.tipo != TipoRiga.CONDOTTA && r.tipo != TipoRiga.SCORTA || r.vettura) return false
        if (!fermate.isNullOrEmpty()) return percorreFermate(fermate, r.da, r.a, t)
        return numeroIn(r.numero, t.treni)
    }

    /** Fermate reali di un treno per numero (dalla cache di ViaggiaTreno); null = non note. */
    fun interface Fermate { fun di(numero: String): List<String>? }
    val NESSUNA = Fermate { null }

    private fun giorni(servizi: List<Servizio>, t: Tratta, f: Fermate) =
        servizi.filter { s -> s.righe.any { percorre(it, t, f.di(it.numero)) } }.map { it.turno.inizio.toLocalDate() }

    /** Ultima volta che la tratta è stata fatta davvero: servizi in agenda già iniziati. */
    fun ultimaFatta(servizi: List<Servizio>, t: Tratta, adesso: LocalDateTime, f: Fermate = NESSUNA): LocalDate? =
        giorni(servizi.filter { !it.turno.inizio.isAfter(adesso) }, t, f).maxOrNull()

    /** Prossima volta prevista dal turno scaricato (servizi futuri generati dal turno). */
    fun prossimaPrevista(servizi: List<Servizio>, t: Tratta, adesso: LocalDateTime, f: Fermate = NESSUNA): LocalDate? =
        giorni(servizi.filter { it.turno.inizio.isAfter(adesso) && it.origineTurno.isNotBlank() }, t, f).minOrNull()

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
    fun ultima(dati: Dati, t: Tratta, adesso: LocalDateTime, f: Fermate = NESSUNA): LocalDate? =
        listOfNotNull(dati.impostazioni.ultimoViaggio["L:${t.nome}"], ultimaFatta(dati.servizi, t, adesso, f)).maxOrNull()

    private val F = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")
}
