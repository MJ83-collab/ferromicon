package it.ferromicon

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Trova i quattro angoli di un foglio chiaro fotografato su un piano più scuro. Lavora su un'immagine in grigio già rimpicciolita. */
object BordiFoglio {

    /**
     * [grigi] ha un valore 0-255 per punto, riga per riga. Restituisce x,y dei quattro angoli (alto sinistra, alto destra,
     * basso destra, basso sinistra) oppure null se il foglio non si distingue con sicurezza.
     */
    fun trova(grigi: IntArray, w: Int, h: Int): FloatArray? {
        if (w < 20 || h < 20 || grigi.size < w * h) return null
        val g = sfoca(grigi, w, h)
        val soglia = otsu(g)
        val visto = BooleanArray(w * h)
        val coda = IntArray(w * h)
        var migliore: FloatArray? = null
        var massimo = 0
        for (inizio in 0 until w * h) {
            if (visto[inizio] || g[inizio] <= soglia) continue
            var testa = 0
            var fine = 0
            coda[fine++] = inizio
            visto[inizio] = true
            var minS = Int.MAX_VALUE; var maxS = Int.MIN_VALUE; var minD = Int.MAX_VALUE; var maxD = Int.MIN_VALUE
            val a = FloatArray(8)
            while (testa < fine) {
                val p = coda[testa++]
                val x = p % w
                val y = p / w
                if (x + y < minS) { minS = x + y; a[0] = x.toFloat(); a[1] = y.toFloat() }
                if (x - y > maxD) { maxD = x - y; a[2] = x.toFloat(); a[3] = y.toFloat() }
                if (x + y > maxS) { maxS = x + y; a[4] = x.toFloat(); a[5] = y.toFloat() }
                if (x - y < minD) { minD = x - y; a[6] = x.toFloat(); a[7] = y.toFloat() }
                if (x > 0 && !visto[p - 1] && g[p - 1] > soglia) { visto[p - 1] = true; coda[fine++] = p - 1 }
                if (x < w - 1 && !visto[p + 1] && g[p + 1] > soglia) { visto[p + 1] = true; coda[fine++] = p + 1 }
                if (y > 0 && !visto[p - w] && g[p - w] > soglia) { visto[p - w] = true; coda[fine++] = p - w }
                if (y < h - 1 && !visto[p + w] && g[p + w] > soglia) { visto[p + w] = true; coda[fine++] = p + w }
            }
            if (fine > massimo) { massimo = fine; migliore = a }
        }
        val angoli = migliore ?: return null
        val area = area(angoli)
        val totale = (w * h).toFloat()
        // Il foglio deve essere abbastanza grande e la macchia chiara deve riempire davvero il quadrilatero.
        if (area < totale * 0.12f || area > totale * 0.97f) return null
        if (massimo < area * 0.65f || massimo > area * 1.15f) return null
        return if (valido(angoli)) angoli else null
    }

    /** Vero se i quattro angoli formano una figura senza lati incrociati. */
    fun valido(a: FloatArray): Boolean {
        if (a.size != 8) return false
        for (i in 0 until 4) {
            val x0 = a[i * 2]; val y0 = a[i * 2 + 1]
            val x1 = a[(i + 1) % 4 * 2]; val y1 = a[(i + 1) % 4 * 2 + 1]
            val x2 = a[(i + 2) % 4 * 2]; val y2 = a[(i + 2) % 4 * 2 + 1]
            if ((x1 - x0) * (y2 - y1) - (y1 - y0) * (x2 - x1) <= 0f) return false
        }
        return true
    }

    private fun area(a: FloatArray): Float {
        var s = 0f
        for (i in 0 until 4) {
            val j = (i + 1) % 4
            s += a[i * 2] * a[j * 2 + 1] - a[j * 2] * a[i * 2 + 1]
        }
        return abs(s) / 2f
    }

    private fun sfoca(g: IntArray, w: Int, h: Int): IntArray {
        val r = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0
            var n = 0
            for (yy in max(0, y - 1)..min(h - 1, y + 1)) for (xx in max(0, x - 1)..min(w - 1, x + 1)) { s += g[yy * w + xx]; n++ }
            r[y * w + x] = s / n
        }
        return r
    }

    /** Soglia che separa meglio chiaro e scuro (metodo di Otsu). */
    private fun otsu(g: IntArray): Int {
        val isto = IntArray(256)
        g.forEach { isto[it.coerceIn(0, 255)]++ }
        var somma = 0.0
        for (i in 0..255) somma += i.toDouble() * isto[i]
        var sommaB = 0.0
        var pesoB = 0
        var meglio = -1.0
        var soglia = 127
        for (i in 0..255) {
            pesoB += isto[i]
            if (pesoB == 0) continue
            val pesoF = g.size - pesoB
            if (pesoF == 0) break
            sommaB += i.toDouble() * isto[i]
            val d = sommaB / pesoB - (somma - sommaB) / pesoF
            val v = pesoB.toDouble() * pesoF * d * d
            if (v > meglio) { meglio = v; soglia = i }
        }
        return soglia
    }
}

/** Rende bianco lo sfondo del foglio e toglie le ombre morbide, lasciando scuro il testo. */
object SfondoChiaro {
    /** [px] sono colori ARGB e vengono modificati sul posto. */
    fun applica(px: IntArray, w: Int, h: Int) {
        if (w < 2 || h < 2) return
        val lato = max(16, max(w, h) / 40)
        val nx = (w + lato - 1) / lato
        val ny = (h + lato - 1) / lato
        val fondo = FloatArray(nx * ny)
        val isto = IntArray(256)
        for (by in 0 until ny) for (bx in 0 until nx) {
            isto.fill(0)
            var n = 0
            for (y in by * lato until min(h, (by + 1) * lato)) for (x in bx * lato until min(w, (bx + 1) * lato)) {
                isto[luce(px[y * w + x])]++
                n++
            }
            var resto = n / 5   // l'80% più scuro sta sotto: questo è il colore della carta
            var v = 255
            while (v > 0 && resto >= isto[v]) { resto -= isto[v]; v-- }
            fondo[by * nx + bx] = v.toFloat()
        }
        for (y in 0 until h) {
            val fy = ((y + 0.5f) / lato - 0.5f).coerceIn(0f, (ny - 1).toFloat())
            val y0 = fy.toInt()
            val y1 = min(ny - 1, y0 + 1)
            val ty = fy - y0
            for (x in 0 until w) {
                val fx = ((x + 0.5f) / lato - 0.5f).coerceIn(0f, (nx - 1).toFloat())
                val x0 = fx.toInt()
                val x1 = min(nx - 1, x0 + 1)
                val tx = fx - x0
                val b = (fondo[y0 * nx + x0] * (1 - tx) + fondo[y0 * nx + x1] * tx) * (1 - ty) +
                    (fondo[y1 * nx + x0] * (1 - tx) + fondo[y1 * nx + x1] * tx) * ty
                val k = (250f / max(b, 1f)).coerceIn(1f, 2.2f)
                val p = px[y * w + x]
                val r = min(255, ((p shr 16 and 255) * k).toInt())
                val g = min(255, ((p shr 8 and 255) * k).toInt())
                val bl = min(255, ((p and 255) * k).toInt())
                px[y * w + x] = (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or bl
            }
        }
    }

    fun luce(p: Int): Int = ((p shr 16 and 255) * 77 + (p shr 8 and 255) * 150 + (p and 255) * 29) shr 8
}
