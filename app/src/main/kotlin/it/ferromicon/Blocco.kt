package it.ferromicon

import android.app.Activity
import android.app.KeyguardManager

/** Blocco con il PIN, la sequenza o l'impronta del telefono. Ferromicon non vede né salva nulla. */
object Blocco {
    fun attivo(a: Activity) = Extra.bloccoCedolini(a)

    /** Apre la richiesta del telefono. Vero se è partita; falso se il telefono non ha un blocco schermo. */
    fun richiedi(a: Activity, codice: Int, titolo: String = "Cedolini e CU"): Boolean {
        val km = a.getSystemService(KeyguardManager::class.java) ?: return false
        if (!km.isDeviceSecure) return false
        @Suppress("DEPRECATION")
        val intento = km.createConfirmDeviceCredentialIntent(titolo, "Conferma che sei tu") ?: return false
        @Suppress("DEPRECATION")
        a.startActivityForResult(intento, codice)
        return true
    }
}
