package it.ferromicon

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * File di backup delle tessere, protetto da una password scelta dall'utente.
 * La password non viene salvata: senza, il file non si apre.
 */
object TessereBackup {
    const val PASSWORD_MINIMA = 8
    private val FIRMA = "FMTESS1\n".toByteArray(Charsets.US_ASCII)
    private const val GIRI = 210_000
    private const val SALE = 16
    private const val IV = 12

    class NonValido(messaggio: String) : Exception(messaggio)

    fun cifra(file: Map<String, ByteArray>, password: CharArray): ByteArray {
        val chiaro = ByteArrayOutputStream()
        DataOutputStream(chiaro).use { o ->
            o.writeInt(file.size)
            file.forEach { (nome, dati) -> o.writeUTF(nome); o.writeInt(dati.size); o.write(dati) }
        }
        val caso = SecureRandom()
        val sale = ByteArray(SALE).also(caso::nextBytes)
        val iv = ByteArray(IV).also(caso::nextBytes)
        return FIRMA + sale + iv + cifrario(Cipher.ENCRYPT_MODE, password, sale, iv).doFinal(chiaro.toByteArray())
    }

    fun decifra(dati: ByteArray, password: CharArray): Map<String, ByteArray> {
        val inizio = FIRMA.size + SALE + IV
        if (dati.size <= inizio || !dati.copyOf(FIRMA.size).contentEquals(FIRMA))
            throw NonValido("Non è un backup delle tessere.")
        val sale = dati.copyOfRange(FIRMA.size, FIRMA.size + SALE)
        val iv = dati.copyOfRange(FIRMA.size + SALE, inizio)
        val chiaro = try {
            cifrario(Cipher.DECRYPT_MODE, password, sale, iv).doFinal(dati, inizio, dati.size - inizio)
        } catch (e: java.security.GeneralSecurityException) {
            throw NonValido("Password sbagliata o file rovinato.")
        }
        return DataInputStream(ByteArrayInputStream(chiaro)).use { i ->
            (0 until i.readInt()).associate {
                val nome = i.readUTF()
                nome to ByteArray(i.readInt()).also(i::readFully)
            }
        }
    }

    private fun cifrario(modo: Int, password: CharArray, sale: ByteArray, iv: ByteArray): Cipher {
        val spec = PBEKeySpec(password, sale, GIRI, 256)
        val chiave = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(modo, SecretKeySpec(chiave, "AES"), GCMParameterSpec(128, iv)) }
    }
}
