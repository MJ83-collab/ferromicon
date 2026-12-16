package it.ferromicon

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews

/**
 * Aspetto scelto dall'utente: tema (automatico, chiaro, scuro, alto contrasto), colore principale
 * e dimensione del testo. Vale per l'app e per i widget.
 */
object Aspetto {
    val TEMI = listOf("Automatico (come il telefono)", "Chiaro", "Scuro", "Alto contrasto")
    val ACCENTI = listOf("Verde (predefinito)", "Blu", "Rosso", "Arancione", "Viola")
    private val ACCENTO = intArrayOf(0, 0xFF1565C0.toInt(), 0xFFC8102E.toInt(), 0xFFD84315.toInt(), 0xFF6A1B9A.toInt())

    private fun mescola(a: Int, b: Int, q: Float): Int = Color.rgb(
        (Color.red(a) * (1 - q) + Color.red(b) * q).toInt(),
        (Color.green(a) * (1 - q) + Color.green(b) * q).toInt(),
        (Color.blue(a) * (1 - q) + Color.blue(b) * q).toInt()
    )

    /** Risorse con il tema chiaro o scuro scelto; con "automatico" quelle del telefono. */
    private fun risorse(ctx: Context, tema: Int): Context {
        val modo = when (tema) {
            1 -> Configuration.UI_MODE_NIGHT_NO
            2, 3 -> Configuration.UI_MODE_NIGHT_YES
            else -> return ctx
        }
        val cfg = Configuration(ctx.resources.configuration)
        cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or modo
        return ctx.createConfigurationContext(cfg)
    }

    fun scuro(ctx: Context): Boolean = when (Extra.tema(ctx)) {
        1 -> false
        2, 3 -> true
        else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    /** Colore della risorsa [id] secondo tema e colore principale. */
    fun colore(ctx: Context, id: Int): Int {
        val tema = Extra.tema(ctx)
        val acc = Extra.accento(ctx)
        if (tema == 3) alto(id)?.let { return it }
        val base = risorse(ctx, tema).getColor(id)
        if (acc == 0) return base
        val colore = ACCENTO[acc]
        val scuro = scuro(ctx)
        val chiaro = if (scuro) mescola(colore, Color.WHITE, 0.45f) else colore
        return when (id) {
            R.color.primario, R.color.accento, R.color.primario_scuro -> chiaro
            R.color.primario_testo -> chiaro
            R.color.primario_chiaro -> mescola(if (scuro) Color.BLACK else Color.WHITE, colore, if (scuro) 0.30f else 0.12f)
            else -> base
        }
    }

    private fun alto(id: Int): Int? = when (id) {
        R.color.sfondo, R.color.superficie -> Color.BLACK
        R.color.testo -> Color.WHITE
        R.color.testo_secondario -> 0xFFE0E0E0.toInt()
        R.color.linea -> Color.WHITE
        R.color.primario, R.color.accento, R.color.primario_scuro, R.color.primario_testo -> 0xFFFFD600.toInt()
        R.color.primario_chiaro -> 0xFF3A3300.toInt()
        R.color.ok -> 0xFF69F0AE.toInt()
        R.color.attenzione -> 0xFFFFD600.toInt()
        R.color.errore -> 0xFFFF8A80.toInt()
        R.color.ok_chiaro, R.color.attenzione_chiaro, R.color.errore_chiaro, R.color.info_chiaro, R.color.neutro_chiaro -> 0xFF262626.toInt()
        else -> null
    }

    /** Imposta sfondo, colori e dimensione del testo di un widget (da chiamare a widget finito). */
    fun widget(ctx: Context, v: RemoteViews) {
        val scala = Extra.scalaTesto(ctx)
        val primario = Aspetto.colore(ctx, R.color.primario_testo)
        val testo = colore(ctx, R.color.testo)
        val secondario = colore(ctx, R.color.testo_secondario)
        if (Extra.tema(ctx) != 0) v.setInt(R.id.widget_radice, "setBackgroundColor", colore(ctx, R.color.superficie))
        fun stile(id: Int, colore: Int, sp: Float) {
            v.setTextColor(id, colore)
            v.setTextViewTextSize(id, android.util.TypedValue.COMPLEX_UNIT_SP, sp * scala)
        }
        when (v.layoutId) {
            R.layout.widget_settimana -> { stile(R.id.w_etichetta, secondario, 12f); stile(R.id.w_dettaglio, testo, 13f) }
            R.layout.widget_badge -> {
                stile(R.id.w_etichetta, secondario, 12f); stile(R.id.w_titolo, primario, 22f)
                stile(R.id.w_dettaglio, testo, 13f); stile(R.id.w_nota, secondario, 12f)
            }
            R.layout.widget_treno -> {
                stile(R.id.w_etichetta, secondario, 12f); stile(R.id.w_conto, primario, 30f)
                stile(R.id.w_titolo, primario, 22f); stile(R.id.w_dettaglio, testo, 14f); stile(R.id.w_nota, secondario, 12f)
            }
            else -> {
                stile(R.id.w_etichetta, secondario, 12f); stile(R.id.w_titolo, primario, 22f)
                stile(R.id.w_dettaglio, testo, 14f); stile(R.id.w_nota, secondario, 12f)
            }
        }
    }
}
