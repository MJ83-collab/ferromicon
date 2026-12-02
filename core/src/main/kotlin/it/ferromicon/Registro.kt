package it.ferromicon

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Calcoli del Registro cedolini: serie, tabelle per anno, ferie, TFR, fondo, CU e straordinario. Tutto sul telefono. */
object Registro {

    val MESI = listOf("", "Gennaio", "Febbraio", "Marzo", "Aprile", "Maggio", "Giugno", "Luglio", "Agosto",
        "Settembre", "Ottobre", "Novembre", "Dicembre", "13ª", "14ª")

    fun nome(mese: Int?) = MESI.getOrElse(mese ?: 0) { "Mese $mese" }
    fun breve(mese: Int?) = nome(mese).take(3)
    fun r2(v: Double) = (v * 100).roundToInt() / 100.0
    fun eur(v: Double?) = if (v == null) "—" else String.format(Locale.ITALIAN, "%,.2f €", v)
    fun n2(v: Double?) = if (v == null) "" else String.format(Locale.ITALIAN, "%,.2f", v)
    fun n0(v: Double?) = if (v == null) "—" else String.format(Locale.ITALIAN, "%,.0f", v)
    fun pct(v: Double) = String.format(Locale.ITALIAN, "%.1f%%", v * 100)

    private fun indice(c: Cedolino) = (c.anno ?: 0) * 100 + (c.mese ?: 0)

    fun ordina(ced: List<Cedolino>) = ced.filter { it.anno != null && it.mese != null }.sortedBy { indice(it) }

    /** Filtro generale: anni da/a (null = tutti) e se mostrare le mensilità aggiuntive. */
    fun filtra(ced: List<Cedolino>, da: Int?, a: Int?, con13: Boolean) =
        ordina(ced).filter { (da == null || it.anno!! >= da) && (a == null || it.anno!! <= a) && (con13 || it.ordinario) }

    fun irpefTrattenuta(c: Cedolino) = (c.n("irpef") ?: 0.0) + (c.n("tassSep") ?: 0.0)

    // ---------- panoramica ----------

    class Totali(val n: Int, val lordo: Double, val netto: Double, val trattenute: Double, val nettoMedio: Double,
                 val migliore: Cedolino?, val peggiore: Cedolino?)

    fun totali(ced: List<Cedolino>): Totali {
        val ord = ced.filter { it.ordinario }
        val medio = if (ord.isEmpty()) 0.0 else ord.sumOf { it.netto ?: 0.0 } / ord.size
        return Totali(ced.size, ced.sumOf { it.lordo }, ced.sumOf { it.netto ?: 0.0 }, ced.sumOf { it.trattenute }, medio,
            ord.maxByOrNull { it.netto ?: 0.0 }, ord.minByOrNull { it.netto ?: Double.MAX_VALUE })
    }

    /** Dove va il lordo, anno per anno: netto, IRPEF, INPS e altre trattenute. */
    class RipartoAnno(val anno: Int, val netto: Double, val irpef: Double, val inps: Double, val altre: Double, val lordo: Double)

    fun riparto(ced: List<Cedolino>): List<RipartoAnno> = ced.groupBy { it.anno!! }.toSortedMap().map { (anno, l) ->
        val netto = l.sumOf { it.netto ?: 0.0 }
        val irpef = l.sumOf { irpefTrattenuta(it) }
        val inps = l.sumOf { it.n("inps") ?: 0.0 }
        val tratt = l.sumOf { it.trattenute }
        RipartoAnno(anno, netto, irpef, inps, max(0.0, tratt - irpef - inps), l.sumOf { it.lordo })
    }

    // ---------- voci ----------

    class Voce(val codice: String, val descrizione: String)

    private fun importo(v: VoceCedolino) = if ((v.competenza ?: 0.0) != 0.0) v.competenza!! else -(v.trattenuta ?: 0.0)

    private fun chiave(v: VoceCedolino) = v.codice.trim() + "|" + v.descrizione.trim().replace(Regex("\\s+\\d{2}/\\d{2}$"), "")

    fun elencoVoci(ced: List<Cedolino>): List<Voce> {
        val m = linkedMapOf<String, Pair<Voce, Int>>()
        for (c in ced) for (v in c.voci) {
            val k = chiave(v)
            val p = m[k]
            m[k] = (p?.first ?: Voce(v.codice.trim(), v.descrizione.trim().replace(Regex("\\s+\\d{2}/\\d{2}$"), ""))) to ((p?.second ?: 0) + 1)
        }
        return m.values.sortedWith(compareByDescending<Pair<Voce, Int>> { it.second }.thenBy { it.first.descrizione }).map { it.first }
    }

    /** Importo della voce in ogni cedolino (competenze positive, trattenute negative). */
    fun serieVoce(ced: List<Cedolino>, voce: Voce): List<Pair<Cedolino, Double>> = ced.mapNotNull { c ->
        val l = c.voci.filter { chiave(it) == voce.codice + "|" + voce.descrizione }
        if (l.isEmpty()) null else c to r2(l.sumOf { importo(it) })
    }

    class RigaPivot(val voce: Voce, val tipo: String, val perAnno: Map<Int, Double>, val totale: Double)

    /** Somma degli importi per voce e anno, da gennaio a dicembre (la 13ª è esclusa). tipo: "all", "Competenza", "Trattenuta". */
    fun pivot(ced: List<Cedolino>, tipo: String): List<RigaPivot> {
        val m = linkedMapOf<String, Triple<Voce, MutableMap<Int, Double>, String>>()
        for (c in ced.filter { it.ordinario }) for (v in c.voci) {
            val comp = (v.competenza ?: 0.0) != 0.0
            val t = if (comp) "Competenza" else if ((v.trattenuta ?: 0.0) != 0.0) "Trattenuta" else continue
            if (tipo != "all" && tipo != t) continue
            val k = chiave(v) + "|" + t
            val e = m.getOrPut(k) { Triple(Voce(v.codice.trim(), v.descrizione.trim().replace(Regex("\\s+\\d{2}/\\d{2}$"), "")), mutableMapOf(), t) }
            e.second[c.anno!!] = r2((e.second[c.anno!!] ?: 0.0) + abs(importo(v)))
        }
        return m.values.map { RigaPivot(it.first, it.third, it.second, r2(it.second.values.sum())) }
            .sortedByDescending { it.totale }
    }

    // ---------- iscrizioni e quote ----------

    class Iscrizione(val codice: String, val descrizione: String, val primo: Cedolino, val ultimo: Cedolino,
                     val mesi: Int, val ultimaQuota: Double, val totale: Double, val attiva: Boolean)

    private val RE_ISCR = Regex("ORSA|CISL|CGIL|\\bUIL|\\bUGL|FAST|SINDAC|\\bCRA\\b|CRAL|CIRCOL|DLF|DOPOLAV|CASSA INTEGR|WELFARE|ALMA", RegexOption.IGNORE_CASE)

    fun iscrizioni(ced: List<Cedolino>): List<Iscrizione> {
        val ord = ced.filter { it.ordinario }
        val ultimoP = ord.maxOfOrNull { indice(it) } ?: 0
        class Acc(val codice: String, val d: String, var primo: Cedolino, var ultimo: Cedolino, var n: Int = 0, var tot: Double = 0.0, var q: Double = 0.0)
        val m = linkedMapOf<String, Acc>()
        for (c in ord) for (v in c.voci) {
            val t = v.trattenuta ?: continue
            if (t == 0.0 || !(RE_ISCR.containsMatchIn(v.descrizione) || v.codice.trim().startsWith("5S"))) continue
            val d = v.descrizione.trim().replace(Regex("\\s+\\d{2}/\\d{2}$"), "")
            val a = m.getOrPut(d) { Acc(v.codice.trim(), d, c, c) }
            a.n++; a.tot = r2(a.tot + t); a.ultimo = c; a.q = t
        }
        return m.values.map { Iscrizione(it.codice, it.d, it.primo, it.ultimo, it.n, it.q, it.tot, indice(it.ultimo) >= ultimoP - 1) }
            .sortedWith(compareByDescending<Iscrizione> { indice(it.ultimo) }.thenByDescending { it.mesi })
    }

    // ---------- ferie, assenze, TFR ----------

    class FerieAnno(val anno: Int, val mesi: Int, val ultimoMese: Int, val ferie: Double, val assRetr: Double,
                    val assNr: Double, val malattie: Double, val infortuni: Double, val resAC: Double?, val resAP: Double?)

    fun ferieAnni(ced: List<Cedolino>): List<FerieAnno> = ced.filter { it.ordinario }.groupBy { it.anno!! }.toSortedMap().map { (anno, l) ->
        fun s(k: String) = l.sumOf { it.presenze[k] ?: 0.0 }
        FerieAnno(anno, l.size, l.last().mese!!, s("ferie"), s("ass.retr."), s("ass.nr."), s("malattie"), s("infortuni"),
            l.mapNotNull { it.presenze["res.ferie ac"] }.lastOrNull(), l.mapNotNull { it.presenze["res.ferie ap"] }.lastOrNull())
    }

    fun ultimoConFerie(ced: List<Cedolino>) = ced.lastOrNull { it.ordinario && (it.presenze["res.ferie ac"] != null || it.presenze["res.ferie ap"] != null) }

    fun ultimoConTfr(ced: List<Cedolino>) = ced.lastOrNull { it.ordinario && it.tfr.isNotEmpty() }

    /** TFR nel fondo accumulato (quota TFR + azienda + base + volontaria, mese per mese, senza rendimenti). */
    fun fondoAccumulato(ced: List<Cedolino>): Double {
        var tot = 0.0
        for (c in ced.filter { it.ordinario }) {
            val f = c.fondoMese
            tot += (f["tfr"] ?: 0.0) + (f["azienda"] ?: 0.0) + (f["base"] ?: 0.0) + (f["volontaria"] ?: 0.0)
        }
        return r2(tot)
    }

    // ---------- CU ----------

    class ConfrontoCu(val cu: CertificazioneUnica, val mesi: Int, val impCed: Double, val impCu: Double, val dImp: Double,
                      val inpsCed: Double, val dInps: Double?)

    fun confrontoCu(cu: CertificazioneUnica, ced: List<Cedolino>): ConfrontoCu {
        val c = ced.filter { it.anno == cu.anno && it.ordinario }
        val impCed = r2(c.sumOf { irpefTrattenuta(it) })
        val inpsCed = r2(c.sumOf { it.n("inps") ?: 0.0 })
        val impCu = r2((cu.numeri["ritenuteIrpef"] ?: 0.0) + (cu.numeri["premioImpostaSost"] ?: 0.0) + (cu.numeri["ritenuteArretrati"] ?: 0.0))
        return ConfrontoCu(cu, c.size, impCed, impCu, r2(impCed - impCu), inpsCed, cu.numeri["contributiInps"]?.let { r2(inpsCed - it) })
    }

    // ---------- anno su anno ----------

    class AnnoSuAnno(val mese: Int, val attuale: Cedolino?, val precedente: Cedolino?)

    fun annoSuAnno(ced: List<Cedolino>, anno: Int): List<AnnoSuAnno> = (1..12).map { m ->
        AnnoSuAnno(m, ced.firstOrNull { it.anno == anno && it.mese == m }, ced.firstOrNull { it.anno == anno - 1 && it.mese == m })
    }

    // ---------- straordinario ----------

    class Tipo(val chiave: String, val etichetta: String, val magg: Double)

    val TIPI = listOf(Tipo("diurno", "Feriale diurno (+18%)", 0.18),
        Tipo("notturno", "Feriale notturno o festivo diurno (+35%)", 0.35),
        Tipo("festnott", "Festivo notturno (+50%)", 0.50))

    private const val ORE_SETT = 38.0
    private const val FESTIVITA = 12.0
    private const val ORE_GIORNO = 7.6

    class AnnoStr(val anno: Int, val mesi: Int, val reddito: Double?, val fonte: String, val ore: Double, val lordoStr: Double,
                  val marginale: Double?, val nettoStr: Double?, val netto: Double, val oreLav: Int, val nettoOra: Double?, val ferie: Double)

    class DatiStr(val base: Double, val quota: Double, val inps: Double, val comPct: Double, val perAnno: List<AnnoStr>) {
        val corrente get() = perAnno.last()
    }

    fun datiStraordinario(tutti: List<Cedolino>, cu: List<CertificazioneUnica>): DatiStr? {
        val ced = ordina(tutti)
        val ordinari = ced.filter { it.ordinario }
        if (ordinari.isEmpty()) return null
        val ult = ordinari.last()
        val base = ult.componenti.values.sum()
        val impInps = ult.n("imponibileMese_inps") ?: ult.n("imponibile_inps")
        val inps = if (ult.n("inps") != null && impInps != null && impInps > 0) ult.n("inps")!! / impInps else 0.0919
        val cuCom = cu.sortedByDescending { it.anno ?: 0 }.firstOrNull { (it.addComunale ?: 0.0) > 0 && (it.reddito ?: 0.0) > 0 }
        val comPct = if (cuCom != null) (cuCom.addComunale!! / cuCom.reddito!! * 10000).roundToInt() / 100.0 else 0.8
        val anni = ced.map { it.anno!! }.toSortedSet()
        val per = anni.map { anno ->
            val cc = ced.filter { it.anno == anno }
            val ord = cc.filter { it.ordinario }
            val cuA = cu.firstOrNull { it.anno == anno }
            val dic = ord.firstOrNull { it.mese == 12 && it.n("imponibileAnno_irpef") != null }
            var reddito: Double? = null
            var fonte = ""
            if (cuA?.reddito != null) { reddito = cuA.reddito; fonte = "CU" }
            else if (dic != null) { reddito = dic.n("imponibileAnno_irpef"); fonte = "cedolino di dicembre" }
            else {
                val conAnno = ord.filter { it.n("imponibileAnno_irpef") != null }
                val u = conAnno.lastOrNull()
                if (u != null) {
                    val ultimi = conAnno.takeLast(3).map { it.n("imponibileMese_irpef") ?: 0.0 }.filter { it > 0 }
                    val media = if (ultimi.isEmpty()) 0.0 else ultimi.average()
                    val baseC = u.componenti.values.sum() * (1 - inps)
                    val tredicesima = cc.firstOrNull { it.mese == 13 }
                    reddito = u.n("imponibileAnno_irpef")!! + (12 - u.mese!!) * media +
                        (tredicesima?.n("imponibileMese_tassSep") ?: baseC) + (if (u.mese!! < 7) baseC else 0.0)
                    fonte = "stima da ${nome(u.mese).lowercase()}"
                }
            }
            var ore = 0.0
            var lordoStr = 0.0
            for (c in cc) for (v in c.voci) if (Regex("STRAOR", RegexOption.IGNORE_CASE).containsMatchIn(v.descrizione) && (v.competenza ?: 0.0) != 0.0) {
                ore += v.param ?: 0.0; lordoStr += v.competenza!!
            }
            val ferie = ord.sumOf { it.presenze["ferie"] ?: 0.0 }
            val mesi = ord.size
            val oreLav = max(0.0, ORE_SETT * 52 * mesi / 12 - (ferie + FESTIVITA * mesi / 12) * ORE_GIORNO)
            val netto = cc.sumOf { it.netto ?: 0.0 }
            val nI = ord.sumOf { it.n("inps") ?: 0.0 }
            val dI = ord.sumOf { it.n("imponibileMese_inps") ?: it.n("imponibile_inps") ?: 0.0 }
            val inpsA = if (dI > 0) nI / dI else inps
            val par = Fisco.Parametri(inpsA, comPct, null)
            val marg = reddito?.let { Fisco.marginale(it, anno, par) }
            val nettoStr = marg?.let { lordoStr * (1 - inpsA) * (1 - it) }
            AnnoStr(anno, mesi, reddito?.let { r2(it) }, fonte, ore, r2(lordoStr), marg, nettoStr?.let { r2(it) }, r2(netto),
                oreLav.roundToInt(), if (oreLav > 0) r2((netto - (nettoStr ?: 0.0)) / oreLav) else null, ferie)
        }
        return DatiStr(r2(base), base / 160, inps, comPct, per)
    }

    class FasciaStr(val da: Double, val a: Double, val m: Double)

    fun fasce(da: Double, a: Double, anno: Int, p: Fisco.Parametri): List<FasciaStr> {
        val out = mutableListOf<FasciaStr>()
        var r = da
        while (r < a) {
            val m = (Fisco.marginale(r + 50, anno, p) * 1000).roundToInt() / 1000.0
            val last = out.lastOrNull()
            if (last != null && abs(last.m - m) < 0.002) out[out.size - 1] = FasciaStr(last.da, r + 100, last.m) else out += FasciaStr(r, r + 100, m)
            r += 100
        }
        return out.filter { it.a - it.da >= 300 || out.size == 1 }
    }

    class RisultatoStr(val lordoOra: Double, val lordo: Double, val inps: Double, val tasse: Double, val netto: Double,
                       val nettoOra: Double, val nettoOrdOra: Double, val marginale: Double, val nettoMedioOra: Double,
                       val oreEquivalenti: Double, val oreAlGradino: Double?, val prossimoGradinoReddito: Double?, val segmenti: String)

    fun simulaStraordinario(anno: Int, reddito: Double, ore: Double, tipo: Tipo, quota: Double, oreOrd: Double, p: Fisco.Parametri): RisultatoStr {
        val lordoOra = quota * (1 + tipo.magg)
        val tot = Fisco.nettoExtra(reddito, lordoOra * ore, anno, p)
        val una = Fisco.nettoExtra(reddito, lordoOra, anno, p)
        val nettoAnnuo = reddito - Fisco.tasse(reddito, anno, p)
        val ordOra = if (oreOrd > 0) nettoAnnuo / oreOrd else 0.0
        val marg = Fisco.marginale(reddito, anno, p)
        class Seg(val da: Int, var a: Int, val v: Double)
        val seg = mutableListOf<Seg>()
        var r = reddito
        for (h in 1..max(1, ore.roundToInt())) {
            val n = Fisco.nettoExtra(r, lordoOra, anno, p)
            val v = (n.netto * 100).roundToInt() / 100.0
            val last = seg.lastOrNull()
            if (last != null && abs(last.v - v) < 0.06) last.a = h else seg += Seg(h, h, v)
            r += n.imponibile
        }
        val fa = fasce(20000.0, 60000.0, anno, p)
        val prossima = fa.firstOrNull { it.da > reddito + 1 && abs(it.m - marg) > 0.005 }
        val oreAlGradino = prossima?.let { (it.da - reddito) / (lordoOra * (1 - p.inps)) }
        val media = if (oreOrd + ore > 0) (nettoAnnuo + tot.netto) / (oreOrd + ore) else 0.0
        val segTxt = if (ore > 0) seg.joinToString("; ") {
            if (it.da == it.a) "l'ora ${it.da} rende ${eur(it.v)}" else "le ore ${it.da}–${it.a} rendono ${eur(it.v)} l'una"
        } else ""
        return RisultatoStr(lordoOra, tot.lordo, tot.inps, tot.tasse, tot.netto, una.netto, ordOra, marg, media,
            if (ordOra > 0) tot.netto / ordOra else 0.0, oreAlGradino, prossima?.da, segTxt)
    }

    // ---------- fondo pensione contro TFR ----------

    const val DEDUCIBILE_MAX = 5164.57

    class SimFondo(val anni: Int, val versTfr: Double, val versAz: Double, val versTuo: Double, val rivTfr: Double, val rend: Double,
                   val montanteAz: Double, val montanteFo: Double, val mediaAliq: Double, val aliqFondo: Double,
                   val nettoAz: Double, val nettoFo: Double, val costoTuo: Double, val vantaggio: Double)

    fun simulaFondo(anni: Int, rend: Double, infl: Double, base0: Double, tfr0: Double, tuoPct: Double, azPct: Double,
                    vol0: Double, iscr0: Double, reddito: Double, annoFiscale: Int, p: Fisco.Parametri): SimFondo {
        val marg = if (reddito > 0) Fisco.marginale(reddito, annoFiscale, p) else 0.35
        val media = if (reddito > 0) Fisco.irpef(reddito, annoFiscale).netta / reddito else 0.23
        val rivTfr = 0.015 + 0.75 * infl
        var az = 0.0; var fo = 0.0; var versTfr = 0.0; var versAz = 0.0; var versTuo = 0.0; var costoTuo = 0.0
        for (t in 0 until max(1, anni)) {
            val g = (1 + infl).pow(t)
            val tfr = tfr0 * g; val b = base0 * g; val tuo = b * tuoPct + vol0 * g; val azi = b * azPct
            val dedu = min(DEDUCIBILE_MAX, tuo + azi)
            az = az * (1 + rivTfr * (1 - 0.17)) + tfr
            fo = fo * (1 + rend) + tfr + tuo + azi
            versTfr += tfr; versAz += azi; versTuo += tuo; costoTuo += tuo - min(tuo, dedu) * marg
        }
        val aliq = max(0.09, 0.15 - 0.003 * max(0.0, iscr0 + anni - 15))
        val nettoAz = az - versTfr * media
        val nettoFo = fo - (versTfr + versAz + versTuo) * aliq
        return SimFondo(anni, versTfr, versAz, versTuo, rivTfr, rend, az, fo, media, aliq, nettoAz, nettoFo, costoTuo, nettoFo - nettoAz - costoTuo)
    }
}
