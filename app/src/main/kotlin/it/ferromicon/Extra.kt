package it.ferromicon

import android.app.Activity
import android.content.Context

/** Impostazioni aggiunte in seguito, salvate a parte (non toccano l'archivio dei servizi). */
object Extra {
    private fun p(ctx: Context) = ctx.getSharedPreferences("extra", Context.MODE_PRIVATE)

    /** Ora (18–22) dell'avviso "domani hai servizio" la sera prima; -1 = spento. */
    fun seraPrima(ctx: Context) = p(ctx).getInt("sera_prima", -1)
    fun impostaSeraPrima(ctx: Context, v: Int) = p(ctx).edit().putInt("sera_prima", v).apply()

    /** Giorno del mese del promemoria "controlla il nuovo cedolino"; 0 = spento. */
    fun giornoCedolino(ctx: Context) = p(ctx).getInt("giorno_cedolino", 0)
    fun impostaGiornoCedolino(ctx: Context, v: Int) = p(ctx).edit().putInt("giorno_cedolino", v).apply()

    /** Chiede il PIN, la sequenza o l'impronta del telefono per aprire cedolini e CU. */
    fun bloccoCedolini(ctx: Context) = p(ctx).getBoolean("blocco_cedolini", false)
    fun impostaBloccoCedolini(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("blocco_cedolini", v).apply()

    /** Dimensione del testo: 1,0 normale, 1,15 grande, 1,3 molto grande. */
    fun scalaTesto(ctx: Context) = p(ctx).getFloat("scala_testo", 1f)
    fun impostaScalaTesto(ctx: Context, v: Float) = p(ctx).edit().putFloat("scala_testo", v).apply()

    /** Applica la dimensione del testo scelta a una schermata (da chiamare appena creata). */
    @Suppress("DEPRECATION")
    fun applicaScala(a: Activity) {
        val s = scalaTesto(a)
        if (s == 1f) return
        val cfg = android.content.res.Configuration(a.resources.configuration)
        cfg.fontScale = s
        a.resources.updateConfiguration(cfg, a.resources.displayMetrics)
    }

    private val CON_MARGINI_PROPRI = setOf("MainActivity", "CedoliniActivity", "DiarioActivity", "AlmaActivity", "AlmaRichiesteActivity",
        "BenvenutoActivity", "ScaricaCedoliniActivity", "RegistroActivity")

    /** Lascia sotto la barra di navigazione e la tastiera il fondo delle schermate che non gestiscono i margini da sole. */
    @Suppress("DEPRECATION")
    fun margini(a: Activity) {
        if (a.javaClass.simpleName in CON_MARGINI_PROPRI) return
        val c = a.findViewById<android.view.View>(android.R.id.content) ?: return
        c.setOnApplyWindowInsetsListener { v, ins ->
            val basso = if (android.os.Build.VERSION.SDK_INT >= 30)
                maxOf(ins.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom, ins.getInsets(android.view.WindowInsets.Type.ime()).bottom)
            else ins.systemWindowInsetBottom
            v.setPadding(0, 0, 0, basso)
            ins
        }
        c.requestApplyInsets()
    }
}
