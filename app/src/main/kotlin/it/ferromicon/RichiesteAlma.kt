package it.ferromicon

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

class RichiestaAlma(val id: Long, val descrizione: String, val fattura: LocalDate, val fatta: Boolean)

/** Le richieste di rimborso ALMA da caricare sul portale entro 120 giorni dalla fattura a saldo. */
object RichiesteAlma {
    const val GIORNI = 120

    private fun p(ctx: Context) = ctx.getSharedPreferences("alma", Context.MODE_PRIVATE)

    fun scadenza(r: RichiestaAlma): LocalDate = r.fattura.plusDays(GIORNI.toLong())

    fun carica(ctx: Context): List<RichiestaAlma> = try {
        val a = JSONArray(p(ctx).getString("richieste", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            RichiestaAlma(o.getLong("id"), o.getString("descrizione"), LocalDate.parse(o.getString("fattura")), o.optBoolean("fatta"))
        }
    } catch (e: Exception) { emptyList() }

    fun salva(ctx: Context, lista: List<RichiestaAlma>) {
        val a = JSONArray()
        lista.forEach { r ->
            a.put(JSONObject().put("id", r.id).put("descrizione", r.descrizione)
                .put("fattura", r.fattura.toString()).put("fatta", r.fatta))
        }
        p(ctx).edit().putString("richieste", a.toString()).apply()
        Avvisi.riprogramma(ctx)
    }
}
