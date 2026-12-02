package it.ferromicon

import android.app.Activity
import android.app.AlertDialog

/** Vero se la schermata è ancora attiva: serve prima di mostrare una finestra dopo un lavoro lungo. */
fun Activity.vivo(): Boolean = !(isFinishing || isDestroyed)

/** Mostra la finestra solo se la schermata è ancora attiva, così l'app non si chiude. */
fun AlertDialog.Builder.mostraSicuro(attivita: Activity) {
    if (!attivita.vivo()) return
    try { show() } catch (_: Exception) { }
}
