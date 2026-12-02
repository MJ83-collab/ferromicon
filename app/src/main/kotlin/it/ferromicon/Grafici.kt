package it.ferromicon

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import java.util.Locale

class SerieGrafico(val nome: String, val colore: Int, val valori: List<Double?>)

val COLORI_GRAFICO = intArrayOf(0xFF3987E5.toInt(), 0xFFD95926.toInt(), 0xFF199E70.toInt(), 0xFFC98500.toInt(), 0xFFD55181.toInt())

private fun etichettaAsse(v: Double): String {
    val a = Math.abs(v)
    return if (a >= 10000) String.format(Locale.ITALIAN, "%,.0f", v) else if (a >= 100) String.format(Locale.ITALIAN, "%.0f", v) else String.format(Locale.ITALIAN, "%.1f", v)
}

/** Base comune: assi, tocco per scegliere il punto. */
abstract class GraficoBase(ctx: Context, protected val etichette: List<String>, protected val serie: List<SerieGrafico>,
                           private val alTocco: (Int) -> Unit) : View(ctx) {
    protected val d = resources.displayMetrics.density
    protected val pTesto = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Stile.secondario; textSize = 10f * resources.displayMetrics.scaledDensity }
    protected val pLinea = Paint().apply { color = Stile.linea; strokeWidth = 1f * d }
    protected val pSel = Paint().apply { color = Stile.testo; strokeWidth = 1.5f * d; alpha = 140 }
    protected var scelto = -1
    protected val sinistra get() = pTesto.measureText("00.000") + 6 * d
    protected val sotto get() = pTesto.textSize * 1.6f
    protected val sopra get() = 6 * d

    protected abstract fun massimo(): Double
    protected abstract fun minimo(): Double

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (220 * d).toInt())
    }

    protected fun passo(): Float = if (etichette.isEmpty()) 1f else (width - sinistra - 4 * d) / etichette.size

    protected fun yDi(v: Double, mn: Double, mx: Double): Float {
        val alto = height - sotto - sopra
        return (sopra + alto - ((v - mn) / (if (mx - mn == 0.0) 1.0 else mx - mn) * alto)).toFloat()
    }

    protected fun disegnaAssi(c: Canvas, mn: Double, mx: Double) {
        for (i in 0..4) {
            val v = mn + (mx - mn) * i / 4
            val y = yDi(v, mn, mx)
            c.drawLine(sinistra, y, width.toFloat(), y, pLinea)
            c.drawText(etichettaAsse(v), 0f, y + pTesto.textSize / 3, pTesto)
        }
        if (etichette.isNotEmpty()) {
            c.drawText(etichette.first(), sinistra, height - 3 * d, pTesto)
            val u = etichette.last()
            c.drawText(u, width - pTesto.measureText(u), height - 3 * d, pTesto)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (etichette.isEmpty()) return false
        parent?.requestDisallowInterceptTouchEvent(true)
        val i = ((e.x - sinistra) / passo()).toInt().coerceIn(0, etichette.size - 1)
        if (i != scelto) { scelto = i; invalidate(); alTocco(i) }
        if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) parent?.requestDisallowInterceptTouchEvent(false)
        return true
    }
}

/** Linee: una o più serie nel tempo. */
class GraficoLinee(ctx: Context, etichette: List<String>, serie: List<SerieGrafico>, alTocco: (Int) -> Unit = {}) :
    GraficoBase(ctx, etichette, serie, alTocco) {
    override fun massimo() = serie.flatMap { it.valori }.filterNotNull().maxOrNull()?.let { if (it <= 0) 1.0 else it } ?: 1.0
    override fun minimo() = serie.flatMap { it.valori }.filterNotNull().minOrNull()?.let { minOf(it, 0.0) } ?: 0.0

    override fun onDraw(c: Canvas) {
        if (etichette.isEmpty()) return
        val mx = massimo(); val mn = minimo()
        disegnaAssi(c, mn, mx)
        val passo = passo()
        serie.forEach { s ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.colore; style = Paint.Style.STROKE; strokeWidth = 2f * d }
            val path = Path(); var aperto = false
            s.valori.forEachIndexed { i, v ->
                if (v == null) { aperto = false; return@forEachIndexed }
                val x = sinistra + passo * (i + 0.5f); val y = yDi(v, mn, mx)
                if (!aperto) { path.moveTo(x, y); aperto = true } else path.lineTo(x, y)
            }
            c.drawPath(path, p)
            if (etichette.size <= 30) {
                val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.colore }
                s.valori.forEachIndexed { i, v -> if (v != null) c.drawCircle(sinistra + passo * (i + 0.5f), yDi(v, mn, mx), 2.5f * d, q) }
            }
        }
        if (scelto >= 0) { val x = sinistra + passo * (scelto + 0.5f); c.drawLine(x, sopra, x, height - sotto, pSel) }
    }
}

/** Barre impilate (una sola serie = barre semplici). */
class GraficoBarre(ctx: Context, etichette: List<String>, serie: List<SerieGrafico>, alTocco: (Int) -> Unit = {}) :
    GraficoBase(ctx, etichette, serie, alTocco) {
    private fun totale(i: Int) = serie.sumOf { (it.valori.getOrNull(i) ?: 0.0).coerceAtLeast(0.0) }
    override fun massimo() = (etichette.indices.maxOfOrNull { totale(it) } ?: 1.0).let { if (it <= 0) 1.0 else it }
    override fun minimo() = 0.0

    override fun onDraw(c: Canvas) {
        if (etichette.isEmpty()) return
        val mx = massimo()
        disegnaAssi(c, 0.0, mx)
        val passo = passo()
        etichette.indices.forEach { i ->
            var base = 0.0
            serie.forEach { s ->
                val v = (s.valori.getOrNull(i) ?: 0.0).coerceAtLeast(0.0)
                if (v > 0) {
                    val p = Paint().apply { color = s.colore; alpha = if (scelto >= 0 && scelto != i) 120 else 255 }
                    c.drawRect(sinistra + passo * i + passo * 0.15f, yDi(base + v, 0.0, mx), sinistra + passo * (i + 1) - passo * 0.15f, yDi(base, 0.0, mx), p)
                }
                base += v
            }
        }
    }
}
