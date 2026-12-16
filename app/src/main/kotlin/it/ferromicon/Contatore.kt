package it.ferromicon

import android.content.Context
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/**
 * "Già N colleghi usano l'app": una stima dai download dell'APK su GitHub. Questo conteggio non invia
 * nessun dato del telefono (le statistiche anonime, solo con consenso, sono in [Statistiche]). Si prende la versione scaricata più volte; chi aggiorna dall'app
 * scarica di nuovo, quindi il numero è approssimato.
 */
object Contatore {
    private fun p(ctx: Context) = ctx.getSharedPreferences("contatore", Context.MODE_PRIVATE)

    fun testo(ctx: Context): String? {
        val n = p(ctx).getInt("n", -1)
        return when {
            n < 0 -> null
            n < 2 -> null
            else -> "Già circa $n colleghi usano l'app"
        }
    }

    /** Aggiorna il numero al massimo una volta al giorno e poi chiama [fatto] sul thread principale. */
    fun aggiorna(a: android.app.Activity, fatto: () -> Unit) {
        val ora = System.currentTimeMillis()
        if (ora - p(a).getLong("quando", 0L) < 24L * 3600 * 1000) { fatto(); return }
        val app = a.applicationContext
        Thread {
            try {
                val conn = URL("https://api.github.com/repos/${Aggiornamenti.REPO}/releases?per_page=100")
                    .openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "Ferromicon")
                val json = try { conn.inputStream.bufferedReader().use { it.readText() } } finally { conn.disconnect() }
                val rel = JSONArray(json)
                var massimo = 0
                for (i in 0 until rel.length()) {
                    val assets = rel.getJSONObject(i).optJSONArray("assets") ?: continue
                    for (j in 0 until assets.length()) {
                        val x = assets.getJSONObject(j)
                        if (x.optString("name") == "ferromicon.apk") massimo = maxOf(massimo, x.optInt("download_count"))
                    }
                }
                p(app).edit().putInt("n", massimo).putLong("quando", System.currentTimeMillis()).apply()
            } catch (_: Exception) { }
            a.runOnUiThread { if (a.vivo()) fatto() }
        }.start()
    }
}
