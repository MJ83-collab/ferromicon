package it.ferromicon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class Tessera(val id: Long, val tipo: String, val titolare: String, val scadenza: LocalDate?, val nota: String)

/**
 * Archivio delle tessere: dati e foto cifrati nella memoria privata dell'app.
 * La chiave è protetta dal Keystore del telefono e non esce da lì: i file copiati altrove non si aprono.
 */
object Tessere {
    val TIPI = listOf("CLC", "Free pass", "Patente PdM (treni)", "Altra tessera")
    private const val ALIAS = "ferromicon_tessere"
    private const val INDICE = "indice"
    private const val IV = 12
    private const val LATO_MASSIMO = 2000

    private fun cartella(ctx: Context) = File(ctx.filesDir, "tessere").apply { mkdirs() }
    private fun nomeFoto(id: Long, retro: Boolean) = "$id-${if (retro) "r" else "f"}"

    // ---------- cifratura ----------

    private fun chiaveTelefono(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }

    private fun cifra(chiave: SecretKey, dati: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, chiave) }
        return c.iv + c.doFinal(dati)
    }

    private fun decifra(chiave: SecretKey, dati: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, chiave, GCMParameterSpec(128, dati, 0, IV))
        return c.doFinal(dati, IV, dati.size - IV)
    }

    /** Chiave dei file, a sua volta cifrata con quella del telefono. Solleva eccezione se non si può più aprire. */
    @Synchronized
    private fun chiave(ctx: Context): SecretKey {
        val f = File(cartella(ctx), "chiave")
        if (f.exists()) return SecretKeySpec(decifra(chiaveTelefono(), f.readBytes()), "AES")
        val nuova = ByteArray(32).also { SecureRandom().nextBytes(it) }
        f.writeBytes(cifra(chiaveTelefono(), nuova))
        return SecretKeySpec(nuova, "AES")
    }

    private fun scrivi(ctx: Context, nome: String, dati: ByteArray) {
        val tmp = File(cartella(ctx), "$nome.tmp")
        tmp.writeBytes(cifra(chiave(ctx), dati))
        if (!tmp.renameTo(File(cartella(ctx), nome))) throw java.io.IOException("scrittura non riuscita")
    }

    private fun leggi(ctx: Context, nome: String): ByteArray? =
        File(cartella(ctx), nome).takeIf { it.exists() }?.let { decifra(chiave(ctx), it.readBytes()) }

    // ---------- elenco ----------

    fun presenti(ctx: Context) = File(File(ctx.filesDir, "tessere"), INDICE).exists()

    private fun daIndice(b: ByteArray): List<Tessera> {
        val a = JSONArray(String(b, Charsets.UTF_8))
        return (0 until a.length()).map { i ->
            a.getJSONObject(i).let { o ->
                Tessera(o.getLong("id"), o.optString("tipo"), o.optString("titolare"),
                    o.optString("scadenza").takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it) }, o.optString("nota"))
            }
        }
    }

    private fun aIndice(l: List<Tessera>) = JSONArray().apply {
        l.forEach { t ->
            put(JSONObject().put("id", t.id).put("tipo", t.tipo).put("titolare", t.titolare)
                .put("scadenza", t.scadenza?.toString() ?: "").put("nota", t.nota))
        }
    }.toString().toByteArray(Charsets.UTF_8)

    /** Solleva eccezione se i file non si possono decifrare. */
    fun elenco(ctx: Context): List<Tessera> = if (!presenti(ctx)) emptyList() else daIndice(leggi(ctx, INDICE)!!)

    private fun salvaElenco(ctx: Context, l: List<Tessera>) {
        if (l.isEmpty()) File(cartella(ctx), INDICE).delete() else scrivi(ctx, INDICE, aIndice(l))
    }

    fun salva(ctx: Context, t: Tessera) {
        val l = elenco(ctx)
        salvaElenco(ctx, if (l.any { it.id == t.id }) l.map { if (it.id == t.id) t else it } else l + t)
    }

    fun elimina(ctx: Context, id: Long) {
        salvaElenco(ctx, elenco(ctx).filter { it.id != id })
        togliFoto(ctx, id, false); togliFoto(ctx, id, true)
    }

    /** Cancella tutto, chiave compresa. */
    fun azzera(ctx: Context) {
        cartella(ctx).deleteRecursively()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) }
    }

    // ---------- foto ----------

    fun haFoto(ctx: Context, id: Long, retro: Boolean) = File(cartella(ctx), nomeFoto(id, retro)).exists()

    fun togliFoto(ctx: Context, id: Long, retro: Boolean) { File(cartella(ctx), nomeFoto(id, retro)).delete() }

    fun foto(ctx: Context, id: Long, retro: Boolean, riduzione: Int = 1): Bitmap? {
        val b = leggi(ctx, nomeFoto(id, retro)) ?: return null
        return BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = riduzione })
    }

    /** Raddrizza, riduce e cifra una foto. I dati nascosti (posizione, telefono) non vengono conservati. */
    fun salvaFoto(ctx: Context, id: Long, retro: Boolean, originale: ByteArray) {
        val misure = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(originale, 0, originale.size, misure)
        val lato = maxOf(misure.outWidth, misure.outHeight)
        require(lato > 0) { "Immagine non leggibile" }
        var riduzione = 1
        while (lato / (riduzione * 2) >= LATO_MASSIMO) riduzione *= 2
        val b = BitmapFactory.decodeByteArray(originale, 0, originale.size,
            BitmapFactory.Options().apply { inSampleSize = riduzione }) ?: throw IllegalArgumentException("Immagine non leggibile")
        val giri = runCatching {
            when (ExifInterface(originale.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        val scala = minOf(1f, LATO_MASSIMO.toFloat() / maxOf(b.width, b.height))
        scriviFoto(ctx, id, retro, trasforma(b, giri, scala))
    }

    fun ruotaFoto(ctx: Context, id: Long, retro: Boolean) {
        val b = foto(ctx, id, retro) ?: return
        scriviFoto(ctx, id, retro, trasforma(b, 90f, 1f))
    }

    fun trasforma(b: Bitmap, gradi: Float, scala: Float): Bitmap =
        if (gradi == 0f && scala == 1f) b
        else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postScale(scala, scala); postRotate(gradi) }, true)

    private fun scriviFoto(ctx: Context, id: Long, retro: Boolean, b: Bitmap) {
        val o = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.JPEG, 88, o)
        scrivi(ctx, nomeFoto(id, retro), o.toByteArray())
    }

    // ---------- backup protetto da password ----------

    fun esporta(ctx: Context, password: CharArray): ByteArray {
        val l = elenco(ctx)
        val file = linkedMapOf(INDICE to aIndice(l))
        l.forEach { t -> listOf(false, true).forEach { r -> leggi(ctx, nomeFoto(t.id, r))?.let { file[nomeFoto(t.id, r)] = it } } }
        return TessereBackup.cifra(file, password)
    }

    /** Aggiunge le tessere del file; quelle con lo stesso id vengono sostituite. Restituisce quante sono. */
    fun importa(ctx: Context, dati: ByteArray, password: CharArray): Int {
        val file = TessereBackup.decifra(dati, password)
        val nuove = daIndice(file[INDICE] ?: throw TessereBackup.NonValido("Il file non contiene tessere."))
        nuove.forEach { t ->
            listOf(false, true).forEach { r ->
                val b = file[nomeFoto(t.id, r)]
                if (b != null) scrivi(ctx, nomeFoto(t.id, r), b) else togliFoto(ctx, t.id, r)
            }
        }
        val id = nuove.map { it.id }.toSet()
        salvaElenco(ctx, elenco(ctx).filter { it.id !in id } + nuove)
        return nuove.size
    }
}
