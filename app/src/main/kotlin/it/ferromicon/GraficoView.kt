package it.ferromicon

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.view.View
import java.util.Locale
import kotlin.math.ceil

/**
 * Grafico semplice: barre (paga ordinaria + perdita fino al riferimento) oppure linea nel tempo,
 * con la linea tratteggiata del riferimento. Nessuna libreria.
 */
class GraficoView(
    ctx: Context,
    private val etichette: List<String>,
    private val valori: List<Double>,
    private val perdite: List<Double>? = null,
    private val riferimento: Double? = null,
    private val barre: Boolean = true,
    private val netti: List<Double?>? = null
) : View(ctx) {
    companion object {
        const val COLORE_LORDO = 0xFFF6D64A.toInt()
        const val COLORE_PERDITA = 0xFFE5534B.toInt()
        const val COLORE_NETTO = 0xFF4FC3F7.toInt()
    }

    private val d = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (230 * d).toInt())
    }

    private fun k(v: Double) = String.format(Locale.ITALIAN, "%.1fk", v / 1000)

    override fun onDraw(c: Canvas) {
        if (valori.isEmpty()) return
        val sx = 44 * d; val dx = 6 * d; val su = 10 * d; val giu = 28 * d
        val larg = width - sx - dx; val alt = height - su - giu
        val tetto = maxOf(valori.zip(perdite ?: valori.map { 0.0 }) { a, b -> a + b }.maxOrNull()!!, riferimento ?: 0.0) * 1.05
        val base = if (barre) 0.0 else (minOf(valori.minOrNull()!!, riferimento ?: Double.MAX_VALUE) * 0.9)
        fun y(v: Double) = (su + alt - ((v - base) / (tetto - base).coerceAtLeast(1.0)) * alt).toFloat()

        p.textSize = 10 * sp; p.color = Stile.secondario; p.strokeWidth = 1f
        p.textAlign = Paint.Align.RIGHT
        c.drawText(k(tetto), sx - 4 * d, su + 8 * d, p)
        c.drawText(k(base), sx - 4 * d, su + alt, p)
        c.drawLine(sx, su + alt, sx + larg, su + alt, p)

        val n = valori.size
        val passo = larg / n
        valori.forEachIndexed { i, v ->
            val x0 = sx + i * passo
            if (barre) {
                val doppia = netti != null
                val b = passo * (if (doppia) 0.38f else 0.7f)
                val xs = if (doppia) x0 + passo * 0.08f else x0 + (passo - b) / 2
                p.style = Paint.Style.FILL; p.color = COLORE_LORDO
                c.drawRect(xs, y(v), xs + b, y(0.0), p)
                val per = perdite?.getOrNull(i) ?: 0.0
                if (per > 0) { p.color = COLORE_PERDITA; c.drawRect(xs, y(v + per), xs + b, y(v), p) }
                netti?.getOrNull(i)?.let { nt ->
                    p.color = COLORE_NETTO
                    c.drawRect(xs + b + passo * 0.04f, y(nt), xs + 2 * b + passo * 0.04f, y(0.0), p)
                }
            }
        }
        if (!barre) {
            p.style = Paint.Style.STROKE; p.strokeWidth = 3 * d; p.color = Stile.primario
            for (i in 1 until n) c.drawLine(sx + (i - 1) * passo + passo / 2, y(valori[i - 1]), sx + i * passo + passo / 2, y(valori[i]), p)
            p.style = Paint.Style.FILL
            valori.forEachIndexed { i, v -> c.drawCircle(sx + i * passo + passo / 2, y(v), 3 * d, p) }
        }
        riferimento?.let { r ->
            p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.color = Stile.testo
            p.pathEffect = DashPathEffect(floatArrayOf(10 * d, 6 * d), 0f)
            c.drawLine(sx, y(r), sx + larg, y(r), p)
            p.pathEffect = null
        }
        p.style = Paint.Style.FILL; p.color = Stile.secondario; p.strokeWidth = 1f; p.textAlign = Paint.Align.CENTER
        val ogni = ceil(n / 7.0).toInt().coerceAtLeast(1)
        etichette.forEachIndexed { i, e -> if (i % ogni == 0) c.drawText(e, sx + i * passo + passo / 2, height - 8 * d, p) }
    }
}
