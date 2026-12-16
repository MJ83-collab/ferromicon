package it.ferromicon

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId

/**
 * Fermate reali dei treni, dai dati liberi di ViaggiaTreno (RFI), come nell'app Binario.
 * Si salvano sul telefono per numero di treno: servono a capire su quale tratta (linea) è passato un treno.
 * Si invia solo il numero del treno. ViaggiaTreno conosce solo i treni del giorno; alcune linee
 * (rete FerrovieNord) possono mancare: in quel caso valgono i numeri dei treni scritti a mano.
 */
object Percorsi {
    private const val VT = "http://www.viaggiatreno.it/infomobilita/resteasy/viaggiatreno/"
    private const val MAX_PER_VOLTA = 30
    private const val VALIDITA_GIORNI = 60L

    private fun p(ctx: Context) = ctx.getSharedPreferences("percorsi", Context.MODE_PRIVATE)

    private fun chiave(numero: String) = numero.filter { it.isDigit() }

    fun fermate(ctx: Context, numero: String): List<String>? {
        val k = chiave(numero).ifEmpty { return null }
        val v = p(ctx).getString("f_$k", null) ?: return null
        return v.split('|').filter { it.isNotBlank() }.takeIf { it.size >= 2 }
    }

    fun fonte(ctx: Context): Abilitazioni.Fermate {
        val tutto = p(ctx).all
        return Abilitazioni.Fermate { n ->
            val k = chiave(n)
            (tutto["f_$k"] as? String)?.split('|')?.filter { it.isNotBlank() }?.takeIf { it.size >= 2 }
        }
    }

    private fun get(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000; readTimeout = 15000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Ferromicon")
        }
        try {
            if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    /** Scarica le fermate di un treno che circola oggi. Null se ViaggiaTreno non lo conosce. */
    fun scarica(numero: String): List<String>? {
        val n = chiave(numero).ifEmpty { return null }
        val righe = get(VT + "cercaNumeroTrenoTrenoAutocomplete/" + URLEncoder.encode(n, "UTF-8")).lines()
        val mezzanotte = LocalDate.now().atStartOfDay(ZoneId.of("Europe/Rome")).toInstant().toEpochMilli()
        for (riga in righe) {
            val parti = riga.split('|').getOrNull(1)?.split('-') ?: continue
            if (parti.size < 2 || parti[0].trim() != n) continue
            val data = parti.getOrNull(2)?.trim()?.toLongOrNull() ?: mezzanotte
            val o = JSONObject(get(VT + "andamentoTreno/" + parti[1].trim() + "/" + n + "/" + data))
            val f = o.optJSONArray("fermate") ?: continue
            val nomi = (0 until f.length()).map { f.getJSONObject(it).optString("stazione").trim() }.filter { it.isNotEmpty() }
            if (nomi.size >= 2) return nomi
        }
        return null
    }

    /**
     * Aggiorna in background le fermate dei treni dei servizi di ieri, oggi e domani che non sono già salvate
     * (o sono vecchie). [fatto] riceve quanti treni sono stati aggiornati.
     */
    fun aggiornaInBackground(ctx: Context, tutti: Boolean = false, fatto: ((Int) -> Unit)? = null) {
        val app = ctx.applicationContext
        Thread {
            var n = 0
            runCatching {
                val oggi = LocalDate.now()
                val numeri = Archivio.caricaTutto(app).servizi
                    .filter { tutti || it.turno.inizio.toLocalDate() in oggi.minusDays(1)..oggi.plusDays(1) }
                    .flatMap { it.righe }.filter { !it.vettura && it.tipo != TipoRiga.ALTRO }
                    .map { chiave(it.numero) }.filter { it.isNotEmpty() }.distinct()
                val sp = p(app)
                val limite = System.currentTimeMillis() - VALIDITA_GIORNI * 86_400_000L
                numeri.filter { sp.getLong("t_$it", 0) < limite }.take(MAX_PER_VOLTA).forEach { num ->
                    val f = runCatching { scarica(num) }.getOrNull()
                    if (f != null) {
                        sp.edit().putString("f_$num", f.joinToString("|")).putLong("t_$num", System.currentTimeMillis()).apply()
                        n++
                    }
                }
            }
            if (n > 0) runCatching { Avvisi.riprogramma(app) }
            fatto?.invoke(n)
        }.start()
    }
}
