package it.ferromicon

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/** La foto con i quattro angoli del foglio da trascinare. [angoli] è in punti della foto. */
@SuppressLint("ViewConstructor")
class RitaglioView(ctx: Context, private val foto: Bitmap, val angoli: FloatArray) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val area = RectF()
    private var scala = 1f
    private var preso = -1
    private val pennaFoto = Paint(Paint.FILTER_BITMAP_FLAG)
    private val linea = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0, 200, 110); style = Paint.Style.STROKE; strokeWidth = 3 * d }
    private val pallino = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 0, 200, 110) }
    private val forma = Path()

    init { contentDescription = "Foto del documento: trascina i quattro angoli sui bordi del foglio" }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        val m = 24 * d
        scala = minOf((width - 2 * m) / foto.width, (height - 2 * m) / foto.height).coerceAtLeast(0.01f)
        val w = foto.width * scala
        val h = foto.height * scala
        area.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        // Il gesto «indietro» dal bordo non deve rubare il trascinamento degli angoli.
        if (android.os.Build.VERSION.SDK_INT >= 29) systemGestureExclusionRects = listOf(Rect(0, 0, width, height))
    }

    private fun sx(i: Int) = area.left + angoli[i * 2] * scala
    private fun sy(i: Int) = area.top + angoli[i * 2 + 1] * scala

    override fun onDraw(canvas: Canvas) {
        canvas.drawBitmap(foto, null, area, pennaFoto)
        forma.reset()
        for (i in 0 until 4) if (i == 0) forma.moveTo(sx(i), sy(i)) else forma.lineTo(sx(i), sy(i))
        forma.close()
        canvas.drawPath(forma, linea)
        for (i in 0 until 4) canvas.drawCircle(sx(i), sy(i), 14 * d, pallino)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                preso = (0 until 4).minByOrNull { hypot(e.x - sx(it), e.y - sy(it)) } ?: -1
                if (preso >= 0 && hypot(e.x - sx(preso), e.y - sy(preso)) > 56 * d) preso = -1
            }
            MotionEvent.ACTION_MOVE -> if (preso >= 0) {
                angoli[preso * 2] = ((e.x - area.left) / scala).coerceIn(0f, foto.width.toFloat())
                angoli[preso * 2 + 1] = ((e.y - area.top) / scala).coerceIn(0f, foto.height.toFloat())
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> preso = -1
        }
        return true
    }

    fun tuttaLaFoto() {
        ImmaginiScanner.angoliInteri(foto).copyInto(angoli)
        invalidate()
    }
}
