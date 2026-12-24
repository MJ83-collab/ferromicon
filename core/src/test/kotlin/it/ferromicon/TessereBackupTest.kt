package it.ferromicon

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class TessereBackupTest {
    private val file = mapOf("indice" to "Prova".toByteArray(), "1-f" to ByteArray(5000) { it.toByte() })
    private val password get() = "password-prova".toCharArray()

    @Test fun andataERitorno() {
        val b = TessereBackup.cifra(file, password)
        assertFalse(String(b, Charsets.ISO_8859_1).contains("Prova"))
        val r = TessereBackup.decifra(b, password)
        assertEquals(file.keys, r.keys)
        file.forEach { (k, v) -> assertArrayEquals(v, r[k]) }
    }

    @Test fun passwordSbagliataOFileDiverso() {
        val b = TessereBackup.cifra(file, password)
        assertThrows(TessereBackup.NonValido::class.java) { TessereBackup.decifra(b, "altra-password".toCharArray()) }
        b[b.size - 1] = (b[b.size - 1] + 1).toByte()
        assertThrows(TessereBackup.NonValido::class.java) { TessereBackup.decifra(b, password) }
        assertThrows(TessereBackup.NonValido::class.java) { TessereBackup.decifra("{}".toByteArray(), password) }
    }
}
