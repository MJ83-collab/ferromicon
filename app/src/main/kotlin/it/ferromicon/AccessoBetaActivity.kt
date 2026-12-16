package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate

/**
 * Accesso alla versione beta: CID (7 cifre) e consenso alle statistiche. Senza, l'app non si usa,
 * ma si può sempre salvare un backup dei propri dati.
 */
class AccessoBetaActivity : Activity() {

    private lateinit var campo: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Stile.inizializza(this)
        title = "Ferromicon beta"
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(32), dp(20), dp(24)) }
        fun testo(t: String, size: Float) = TextView(this).apply { text = t; textSize = size; setTextColor(Stile.testo); setPadding(0, dp(6), 0, dp(6)) }
        col.addView(testo("Condizioni d'uso della versione beta", 20f))
        col.addView(testo(Statistiche.TESTO, 15f))

        val imp = Archivio.caricaTutto(this).impostazioni
        val bloccato = Statistiche.cidBloccato(this)
        // Chi aveva già un CID valido lo tiene: risulta verificato e non si cambia.
        val giaPresente = bloccato ?: imp.cid.trim().takeIf { VerificaCid.valido(it) }
        col.addView(testo("Il tuo CID (7 cifre)", 15f))
        campo = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER; hint = "Es. 1234567"
            setText(giaPresente ?: imp.cid)
            isEnabled = giaPresente == null
        }
        col.addView(campo)
        if (giaPresente != null) col.addView(testo("CID già impostato: non si può cambiare (solo reinstallando l'app).", 12f))
        val accetto = CheckBox(this).apply { text = "Ho letto e accetto"; setTextColor(Stile.testo) }
        col.addView(accetto)
        col.addView(Button(this).apply {
            text = "Accetto e continuo"
            setOnClickListener {
                val cid = campo.text.toString().trim()
                when {
                    !accetto.isChecked -> Toast.makeText(this@AccessoBetaActivity, "Spunta \"Ho letto e accetto\".", Toast.LENGTH_LONG).show()
                    !VerificaCid.valido(cid) -> Toast.makeText(this@AccessoBetaActivity, "Il CID deve avere 7 cifre.", Toast.LENGTH_LONG).show()
                    giaPresente != null -> entra(cid, VerificaCid.Esito.VERIFICATO)
                    else -> controllaEdEntra(cid)
                }
            }
        })
        col.addView(Button(this).apply {
            text = "Non accetto: salva un backup dei miei dati"
            setOnClickListener {
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE); type = "application/json"
                    putExtra(Intent.EXTRA_TITLE, "ferromicon-${LocalDate.now()}.json")
                }, RICHIESTA_BACKUP)
            }
        })
        col.addView(Button(this).apply { text = "Chiudi l'app"; setOnClickListener { finishAffinity() } })
        setContentView(ScrollView(this).apply { setBackgroundColor(Stile.superficie); addView(col) })
    }

    /** CID nuovo: si controlla sugli elenchi caricati; se non quadra si chiede di correggerlo. */
    private fun controllaEdEntra(cid: String) {
        val esito = Statistiche.verificaCid(this, cid)
        if (esito == VerificaCid.Esito.NON_TROVATO || esito == VerificaCid.Esito.PROFILO_DIVERSO) {
            AlertDialog.Builder(this).setTitle("Controlla il CID")
                .setMessage("Il CID $cid non quadra: ${esito.testo}.\n\nCorreggilo. Se è giusto, puoi continuare: " +
                    "risulterà \"non verificato\". Dopo la conferma non si potrà più cambiare.")
                .setPositiveButton("Correggo") { _, _ -> campo.requestFocus() }
                .setNegativeButton("È giusto, continua") { _, _ -> entra(cid, esito) }
                .show()
        } else entra(cid, esito)
    }

    private fun entra(cid: String, esito: VerificaCid.Esito) {
        val d = Archivio.caricaTutto(this)
        Archivio.salvaImpostazioni(this, d.impostazioni.copy(cid = cid))
        Statistiche.accedi(this, cid, esito)
        Statistiche.registraApertura(this)
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    @Deprecated("API di sistema")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != RICHIESTA_BACKUP || resultCode != RESULT_OK || uri == null) return
        try {
            contentResolver.openOutputStream(uri)?.use { it.write(Archivio.aTesto(Archivio.caricaTutto(this)).toByteArray()) }
            Toast.makeText(this, "Backup salvato.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Backup non riuscito: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    companion object { private const val RICHIESTA_BACKUP = 71 }
}
