package it.ferromicon

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.view.Gravity
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Visore dei manuali dentro l'app: una pagina alla volta, con avanti, indietro e ingrandimento.
 * Usa il lettore PDF di Android (PdfRenderer), senza librerie in più. Le pagine si disegnano in un thread a parte.
 */
class ManualeVisoreActivity : Activity() {

    companion object {
        const val EXTRA_FILE = "file"
        const val EXTRA_TITOLO = "titolo"
        const val EXTRA_PAGINA = "pagina"
        private val ZOOM = floatArrayOf(1f, 1.5f, 2f)
    }

    private var fd: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private val lavoro = HandlerThread("visore").apply { start() }
    private val disegna = Handler(lavoro.looper)
    private lateinit var immagine: ImageView
    private lateinit var numero: TextView
    private var pagina = 0
    private var zoom = 0
    private var totale = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = intent.getStringExtra(EXTRA_TITOLO) ?: "Manuale"
        val d = resources.displayMetrics.density
        fun dp(x: Int) = (x * d).toInt()

        val f = File(intent.getStringExtra(EXTRA_FILE) ?: "")
        try {
            val p = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
            fd = p
            renderer = PdfRenderer(p).also { totale = it.pageCount }
        } catch (e: Exception) {
            Toast.makeText(this, "Non riesco ad aprire questo PDF (forse è protetto).", Toast.LENGTH_LONG).show()
            finish(); return
        }
        pagina = ((savedInstanceState?.getInt("pagina") ?: intent.getIntExtra(EXTRA_PAGINA, 1)) - 1).coerceIn(0, maxOf(0, totale - 1))
        zoom = savedInstanceState?.getInt("zoom") ?: 0

        val barra = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        fun pulsante(t: String, azione: () -> Unit) = Button(this).apply { text = t; setOnClickListener { azione() } }
        barra.addView(pulsante("◀") { vai(pagina - 1) })
        numero = TextView(this).apply { gravity = Gravity.CENTER; textSize = 16f }
        barra.addView(numero, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        barra.addView(pulsante("▶") { vai(pagina + 1) })
        barra.addView(pulsante("🔍") { zoom = (zoom + 1) % ZOOM.size; vai(pagina) })

        immagine = ImageView(this).apply { adjustViewBounds = true; setBackgroundColor(Color.WHITE) }
        val orizzontale = HorizontalScrollView(this).apply { addView(immagine) }
        val verticale = ScrollView(this).apply { addView(orizzontale) }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(barra)
            addView(verticale, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        })
        vai(pagina)
    }

    private fun vai(p: Int) {
        if (totale == 0) return
        pagina = p.coerceIn(0, totale - 1)
        numero.text = "Pagina ${pagina + 1} di $totale"
        val larghezza = (resources.displayMetrics.widthPixels * ZOOM[zoom]).toInt()
        val richiesta = pagina
        disegna.removeCallbacksAndMessages(null)
        disegna.post {
            val r = renderer ?: return@post
            val bmp = try {
                r.openPage(richiesta).use { pg ->
                    val altezza = (larghezza.toFloat() * pg.height / pg.width).toInt().coerceAtLeast(1)
                    Bitmap.createBitmap(larghezza, altezza, Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE)
                        pg.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            } catch (e: Throwable) { null }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (bmp == null) Toast.makeText(this, "Non riesco a mostrare questa pagina.", Toast.LENGTH_SHORT).show()
                else if (richiesta == pagina) immagine.setImageBitmap(bmp)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("pagina", pagina + 1)
        outState.putInt("zoom", zoom)
    }

    override fun onDestroy() {
        super.onDestroy()
        disegna.removeCallbacksAndMessages(null)
        disegna.post {
            try { renderer?.close() } catch (_: Exception) { }
            try { fd?.close() } catch (_: Exception) { }
            lavoro.quitSafely()
        }
    }
}
