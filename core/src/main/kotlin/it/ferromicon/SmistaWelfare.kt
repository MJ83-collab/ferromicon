package it.ferromicon

import java.text.Normalizer
import java.time.LocalDate

enum class CartellaWelfare(val nome: String) {
    RIMBORSI("Rimborsi"),
    SANITARI("Sanitari"),
    SCUOLA("Scuola e figli"),
    ALTRO("Trasporti e altro")
}

/** Quello che l'app propone per un documento: l'utente conferma o corregge sempre. */
data class PropostaWelfare(
    val cartella: CartellaWelfare,
    val nome: String,
    /** null se nel testo non c'è una data sicura. */
    val data: LocalDate?,
    /** Vero se sembra una spesa (fattura, ricevuta, scontrino). */
    val spesa: Boolean,
    /** Falso se nel testo non c'è niente che indichi la cartella. */
    val riconosciuto: Boolean
)

/** Propone cartella, nome e data di un documento del welfare leggendo il testo. Tutto sul telefono. */
object SmistaWelfare {

    // Parola (o inizio di parola) e peso.
    private val SANITARI = mapOf("farmaci" to 3, "medicinal" to 3, "ticket sanitari" to 3, "visita medic" to 3, "visita special" to 3,
        "specialistic" to 2, "ospedal" to 3, "clinic" to 2, "ambulator" to 3, "poliambulator" to 3, "odontoiatr" to 3, "dentist" to 3,
        "ortodon" to 3, "ottica" to 3, "occhiali" to 3, "lenti" to 2, "fisioterap" to 3, "referto" to 3, "diagnos" to 2, "ecograf" to 3,
        "radiograf" to 3, "risonanza" to 3, "medic[oa]\\b" to 2, "sanitari" to 2, "terapia" to 1, "psicolog" to 2, "asst\\b" to 2, "ssn\\b" to 2,
        "vaccin" to 2, "impegnativa" to 2, "analisi cliniche" to 3, "esami del sangue" to 3, "codice aic" to 2)
    private val SCUOLA = mapOf("scuola" to 3, "scolastic" to 3, "istituto comprensivo" to 3, "mensa" to 2, "retta" to 2, "asilo" to 3,
        "nido" to 2, "infanzia" to 2, "universit" to 3, "libri di testo" to 3, "centro estivo" to 3, "doposcuola" to 3, "alunn" to 3,
        "student" to 2, "liceo" to 3, "ludoteca" to 2, "baby ?sitter" to 3, "gita" to 1)
    private val ALTRO = mapOf("abbonamento" to 3, "trasporto pubblico" to 3, "biglietto" to 2, "treno" to 1, "autobus" to 2, "palestra" to 3,
        "piscina" to 3, "sportiv" to 2, "cinema" to 2, "teatro" to 2, "albergo" to 2, "hotel" to 2, "viaggi" to 1)
    private val SPESA = listOf("fattura", "ricevuta", "scontrino", "documento commerciale", "quietanza", "parcella", "totale complessivo", "importo pagato")

    // Nome breve proposto: vince la prima che si trova.
    private val NOMI = listOf("farmaci" to "Farmacia", "odontoiatr|dentist|ortodon" to "Dentista", "ottica|occhiali" to "Ottica",
        "fisioterap" to "Fisioterapia", "referto" to "Referto", "ecograf" to "Ecografia", "radiograf" to "Radiografia",
        "analisi cliniche|esami del sangue" to "Esami", "visita medic|visita special" to "Visita medica", "psicolog" to "Psicologo",
        "libri di testo" to "Libri scolastici", "centro estivo" to "Centro estivo", "mensa" to "Mensa", "asilo|nido\\b" to "Asilo",
        "universit" to "Università", "scuola|scolastic" to "Scuola", "abbonamento" to "Abbonamento", "palestra|piscina|sportiv" to "Sport")

    private val MESI = listOf("gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio", "agosto", "settembre",
        "ottobre", "novembre", "dicembre")

    private fun pulisci(t: String) = Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        .lowercase().replace(Regex("[ \\t]+"), " ")

    private fun ha(t: String, parola: String) = Regex("(?<![a-z])(?:$parola)").containsMatchIn(t)
    private fun punti(t: String, parole: Map<String, Int>) = parole.entries.sumOf { (p, peso) -> if (ha(t, p)) peso else 0 }

    /** [nomeFile] è il nome originale del file caricato, se c'è: serve quando il testo dice poco. */
    fun proponi(testo: String, oggi: LocalDate, nomeFile: String = ""): PropostaWelfare {
        val nomeBase = nomeFile.substringBeforeLast('.').replace('_', ' ').trim()
        val t = pulisci("$testo\n$nomeBase")
        val spesa = SPESA.any { ha(t, it) }
        val voti = listOf(CartellaWelfare.SANITARI to punti(t, SANITARI), CartellaWelfare.SCUOLA to punti(t, SCUOLA),
            CartellaWelfare.ALTRO to punti(t, ALTRO))
        val primo = voti.maxByOrNull { it.second }!!
        val deciso = primo.second >= 2
        val cartella = when {
            deciso -> primo.first
            spesa -> CartellaWelfare.RIMBORSI
            else -> CartellaWelfare.ALTRO
        }
        // Il nome viene dal contenuto; se dice poco, si tiene quello del file caricato.
        val dentro = pulisci(testo)
        val tipo = when {
            ha(dentro, "scontrino|documento commerciale") -> "Scontrino"
            ha(dentro, "fattura|parcella") -> "Fattura"
            ha(dentro, "ricevuta|quietanza") -> "Ricevuta"
            else -> ""
        }
        val argomento = if (deciso) NOMI.firstOrNull { ha(dentro, it.first) }?.second.orEmpty() else ""
        val nome = when {
            argomento.isNotEmpty() -> "$tipo $argomento".trim()
            nomeBase.isNotBlank() -> nomeBase
            tipo.isNotEmpty() -> tipo
            else -> "Documento"
        }
        return PropostaWelfare(cartella, nome, data(t, oggi), spesa, deciso || spesa)
    }

    /** La data del documento: meglio quella accanto a «data», «del» o «fattura»; mai nascita, scadenze o date future. */
    fun data(testo: String, oggi: LocalDate): LocalDate? {
        val t = pulisci(testo)
        val re = Regex("(?<![\\d/.-])(\\d{1,2}) ?([/.-]| (?:${MESI.joinToString("|")}) ) ?(?:(\\d{1,2}) ?[/.-] ?)?(\\d{4}|\\d{2})(?![\\d/])")
        var migliore: LocalDate? = null
        var voto = Int.MIN_VALUE
        for (m in re.findAll(t)) {
            val mese = MESI.indexOf(m.groupValues[2].trim()) + 1
            val numeroMese = if (mese > 0) { if (m.groupValues[3].isNotEmpty()) continue else mese } else m.groupValues[3].toIntOrNull() ?: continue
            val anno = m.groupValues[4].toInt().let { if (it < 100) 2000 + it else it }
            val d = try { LocalDate.of(anno, numeroMese, m.groupValues[1].toInt()) } catch (e: Exception) { continue }
            if (d.isAfter(oggi) || d.isBefore(oggi.minusYears(5))) continue
            val prima = t.substring(maxOf(0, m.range.first - 30), m.range.first).substringAfterLast('\n')
            if (Regex("\\bnat[oa]\\b|nascita|scaden|scade|\\bentro\\b").containsMatchIn(prima)) continue
            val v = if (Regex("data|\\bdel\\b|fattura|emess|ricevuta|documento").containsMatchIn(prima)) 1 else 0
            if (v > voto) { voto = v; migliore = d }
        }
        return migliore
    }

    /** Nome del file, in ordine di data: «2026-12-21 Fattura Dentista.pdf». */
    fun nomeFile(data: LocalDate, nome: String): String {
        val pulito = nome.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().trim('.').take(80).trim()
        return "$data ${pulito.ifBlank { "Documento" }}.pdf"
    }

    /** Sottocartelle in cui va il documento, dentro la cartella Welfare. */
    fun percorso(data: LocalDate, cartella: CartellaWelfare) = listOf(data.year.toString(), cartella.nome)
}
