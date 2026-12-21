package it.ferromicon

import android.app.Activity
import android.app.AlertDialog

/** Dopo un aggiornamento mostra, una volta sola, cosa c'è di nuovo (testo in assets/novita.txt). */
object Novita {
    fun mostraSeNuova(a: Activity) {
        val p = a.getSharedPreferences("novita", Activity.MODE_PRIVATE)
        val (nome, codice) = Aggiornamenti.versioneAttuale(a)
        val visto = p.getLong("codice", -1L)
        if (visto == codice) return
        p.edit().putLong("codice", codice).apply()
        if (visto < 0) return   // prima installazione: niente
        val testo = try { a.assets.open("novita.txt").bufferedReader().use { it.readText() }.trim() } catch (_: Exception) { return }
        if (testo.isBlank()) return
        AlertDialog.Builder(a).setTitle("Novità della versione $nome").setMessage(testo)
            .setPositiveButton("OK", null).mostraSicuro(a)
    }
}
