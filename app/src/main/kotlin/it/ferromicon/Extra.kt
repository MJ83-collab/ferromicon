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

    /** Vero se l'utente vuole poter salvare le tessere anche in un file protetto da password. */
    fun backupTessere(ctx: Context) = p(ctx).getBoolean("backup_tessere", false)
    fun impostaBackupTessere(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("backup_tessere", v).apply()

    /** Strumenti preferiti, nell'ordine in cui sono stati aggiunti. */
    fun preferitiMenu(ctx: Context): List<Int> = p(ctx).getString("preferiti_menu", null)
        ?.split(",")?.mapNotNull { it.toIntOrNull() } ?: Funzioni.PREFERITI_INIZIALI
    fun impostaPreferitiMenu(ctx: Context, v: List<Int>) = p(ctx).edit().putString("preferiti_menu", v.joinToString(",")).apply()

    /** Dimensione del testo: 1,0 normale, 1,15 grande, 1,3 molto grande. */
    fun scalaTesto(ctx: Context) = p(ctx).getFloat("scala_testo", 1f)
    fun impostaScalaTesto(ctx: Context, v: Float) = p(ctx).edit().putFloat("scala_testo", v).apply()

    /** Tema: 0 automatico, 1 chiaro, 2 scuro, 3 alto contrasto. */
    fun tema(ctx: Context) = p(ctx).getInt("tema", 0)
    fun impostaTema(ctx: Context, v: Int) = p(ctx).edit().putInt("tema", v).apply()

    /** Colore principale: 0 verde (predefinito), 1 blu, 2 rosso, 3 arancione, 4 viola. */
    fun accento(ctx: Context) = p(ctx).getInt("accento", 0)
    fun impostaAccento(ctx: Context, v: Int) = p(ctx).edit().putInt("accento", v).apply()

    /** Applica la dimensione del testo scelta a una schermata (da chiamare appena creata). */
    @Suppress("DEPRECATION")
    fun applicaScala(a: Activity) {
        val s = scalaTesto(a)
        val tema = tema(a)
        if (s == 1f && tema == 0) return
        val cfg = android.content.res.Configuration(a.resources.configuration)
        cfg.fontScale = s
        if (tema != 0) {
            val notte = if (tema == 1) android.content.res.Configuration.UI_MODE_NIGHT_NO else android.content.res.Configuration.UI_MODE_NIGHT_YES
            cfg.uiMode = (cfg.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or notte
        }
        a.resources.updateConfiguration(cfg, a.resources.displayMetrics)
        if (tema != 0) a.window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Stile.sfondo))
    }

    private val CON_MARGINI_PROPRI = setOf("MainActivity", "CedoliniActivity", "DiarioActivity", "WelfareActivity", "WelfareRichiesteActivity",
        "BenvenutoActivity", "ScaricaCedoliniActivity", "RegistroActivity")

    /** Margini delle schermate che non li gestiscono da sole: barra del titolo in alto, navigazione e tastiera in basso. */
    @Suppress("DEPRECATION")
    fun margini(a: Activity) {
        if (a.javaClass.simpleName in CON_MARGINI_PROPRI) return
        val c = a.findViewById<android.view.View>(android.R.id.content) ?: return
        c.setOnApplyWindowInsetsListener { v, ins ->
            val basso = if (android.os.Build.VERSION.SDK_INT >= 30)
                maxOf(ins.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom, ins.getInsets(android.view.WindowInsets.Type.ime()).bottom)
            else ins.systemWindowInsetBottom
            // Da Android 15 il contenuto finisce sotto la barra del titolo: senza margine in alto resta coperto.
            val alto = if (android.os.Build.VERSION.SDK_INT >= 35)
                ins.getInsets(android.view.WindowInsets.Type.statusBars()).top else 0
            v.setPadding(0, alto, 0, basso)
            ins
        }
        c.requestApplyInsets()
    }
}
