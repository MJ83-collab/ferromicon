package it.ferromicon

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

/** Netto di ogni mese (ultimi 24), barre semplici. Pochi numeri: minimo, massimo e ultimo mese. */
class GraficoNetto(ctx: Context, private val punti: List<Pair<String, Double>>) : View(ctx) {
    private val barra = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Stile.primario }
    private val testo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Stile.secondario; textSize = 10f * resources.displayMetrics.scaledDensity }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (150 * resources.displayMetrics.density).toInt())
    }

    override fun onDraw(c: Canvas) {
        if (punti.isEmpty()) return
        val max = punti.maxOf { it.second }.coerceAtLeast(1.0)
        val min = punti.minOf { it.second }
        val alto = height - testo.textSize * 2.2f
        val largo = width.toFloat() / punti.size
        punti.forEachIndexed { i, (_, v) ->
            val h = (v / max * alto).toFloat().coerceAtLeast(2f)
            c.drawRect(i * largo + largo * 0.15f, alto - h + testo.textSize, (i + 1) * largo - largo * 0.15f, alto + testo.textSize, barra)
        }
        c.drawText("max ${"%,.0f".format(java.util.Locale.ITALIAN, max)} €", 0f, testo.textSize, testo)
        c.drawText("min ${"%,.0f".format(java.util.Locale.ITALIAN, min)} €  ·  ${punti.first().first} → ${punti.last().first}",
            0f, height - 2f, testo)
    }
}
