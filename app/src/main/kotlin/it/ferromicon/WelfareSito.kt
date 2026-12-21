package it.ferromicon

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL

class CircolareWelfare(val etichetta: String, val url: String)

/** Legge dalla pagina indicata dall'utente l'elenco delle circolari (PDF) e avvisa quando ne esce una nuova. */
object WelfareSito {
    fun leggi(pagina: String): List<CircolareWelfare> {
        val conn = URL(pagina).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("User-Agent", "Ferromicon")
        val html = try { conn.inputStream.bufferedReader().use { it.readText() } } finally { conn.disconnect() }
        val trovate = linkedMapOf<String, String>()
        val re = Regex("<a\\s[^>]*href=[\"']([^\"']+\\.pdf)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        for (m in re.findAll(html)) {
            val url = m.groupValues[1]
            if (!url.contains("circolare", ignoreCase = true)) continue
            val testoLink = m.groupValues[2].replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()
            val nome = url.substringAfterLast('/').removeSuffix(".pdf").replace('-', ' ')
            if (url !in trovate) trovate[url] = if (testoLink.length in 4..80) testoLink else nome
        }
        return trovate.map { (u, e) -> CircolareWelfare(e, u) }.take(8)
    }

    private fun p(ctx: Context) = WelfareDati.prefs(ctx)

    /** Ricorda l'ultima circolare vista, così non arriva l'avviso per una già letta. */
    fun segnaVista(ctx: Context, url: String) = p(ctx).edit().putString("vista", url).apply()

    /** Una volta al giorno, all'apertura dell'app, controlla se c'è una circolare nuova. */
    fun controllaNovita(ctx: Context) {
        val pagina = Archivio.caricaTutto(ctx).impostazioni.paginaCircolari
        if (!pagina.startsWith("https://")) return
        val ora = System.currentTimeMillis()
        if (ora - p(ctx).getLong("controllo", 0L) < 24L * 3600 * 1000) return
        p(ctx).edit().putLong("controllo", ora).apply()
        val app = ctx.applicationContext
        Thread {
            try {
                val prima = leggi(pagina).firstOrNull() ?: return@Thread
                val vista = p(app).getString("vista", null)
                p(app).edit().putString("vista", prima.url).apply()
                if (vista != null && vista != prima.url)
                    Avvisi.mostra(app, 50100, "Nuova circolare welfare", prima.etichetta, "welfare")
            } catch (_: Exception) { }
        }.start()
    }
}

/** Dati del welfare (circolari e richieste). Sposta una volta sola i dati salvati con il vecchio nome del file. */
object WelfareDati {
    fun prefs(ctx: Context): android.content.SharedPreferences {
        val nuove = ctx.getSharedPreferences("welfare", Context.MODE_PRIVATE)
        val vecchie = ctx.getSharedPreferences("alma", Context.MODE_PRIVATE)
        if (vecchie.all.isNotEmpty()) {
            val e = nuove.edit()
            vecchie.all.forEach { (k, v) ->
                when (v) {
                    is String -> e.putString(k, v)
                    is Boolean -> e.putBoolean(k, v)
                    is Int -> e.putInt(k, v)
                    is Long -> e.putLong(k, v)
                    is Float -> e.putFloat(k, v)
                }
            }
            e.apply()
            vecchie.edit().clear().apply()
        }
        return nuove
    }
}
