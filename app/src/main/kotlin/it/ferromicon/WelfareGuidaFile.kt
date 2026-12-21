package it.ferromicon

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File

/** La guida welfare dell'utente: un file .json che importa, esporta o cancella lui. L'app non contiene nessun testo di guida. */
object WelfareGuidaFile {
    const val FORMATO = "ferromicon-guida-welfare"
    private const val MAX_BYTE = 2_000_000
    private fun file(ctx: Context) = File(ctx.filesDir, "guida_welfare.json")

    fun esiste(ctx: Context) = file(ctx).exists()
    fun leggi(ctx: Context): String? = try { file(ctx).takeIf { it.exists() }?.readText(Charsets.UTF_8) } catch (e: Exception) { null }
    fun cancella(ctx: Context) { file(ctx).delete() }

    /** Importa il file scelto. Restituisce null se va tutto bene, altrimenti il motivo in italiano. */
    fun importa(ctx: Context, uri: Uri): String? {
        return try {
            val byte = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return "Non riesco ad aprire il file."
            if (byte.size > MAX_BYTE) return "Il file è troppo grande (massimo 2 MB)."
            val testo = String(byte, Charsets.UTF_8)
            val o = JSONObject(testo)
            if (o.optString("formato") != FORMATO) return "Non è un file di guida di Ferromicon (manca il campo «formato»)."
            file(ctx).writeText(testo, Charsets.UTF_8)
            null
        } catch (e: Exception) { "Il file non è leggibile: controlla che sia un .json valido." }
    }

    fun esporta(ctx: Context, uri: Uri): Boolean = try {
        val testo = leggi(ctx) ?: return false
        ctx.contentResolver.openOutputStream(uri)?.use { it.write(testo.toByteArray(Charsets.UTF_8)) } != null
    } catch (e: Exception) { false }
}
