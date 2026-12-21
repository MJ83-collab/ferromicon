package it.ferromicon

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Welfare della propria azienda: consigli, circolari, richieste e scadenze. Gli indirizzi li sceglie l'utente.
 * L'elenco delle circolari si legge dal sito ogni volta che si apre la pagina; se il sito non risponde si usa
 * l'ultimo elenco salvato.
 */
class WelfareActivity : Activity() {

    private lateinit var contenuto: LinearLayout
    private lateinit var schedaCircolari: LinearLayout
    private lateinit var nota: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val welfare = "Welfare " + Archivio.caricaTutto(this).impostazioni.nomeAzienda.ifBlank { "AZIENDA" }
        title = welfare
        val radice = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        radice.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(0, if (android.os.Build.VERSION.SDK_INT >= 30) insets.getInsets(android.view.WindowInsets.Type.statusBars()).top else insets.systemWindowInsetTop, 0, if (android.os.Build.VERSION.SDK_INT >= 30)
                insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom else 0)
            insets
        }
        contenuto = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
        }
        radice.addView(ScrollView(this).apply { addView(contenuto) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(radice)
        costruisci()
        if (Archivio.caricaTutto(this).impostazioni.paginaCircolari.startsWith("https://")) caricaCircolari()
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post { Stile.rifinisci(window.decorView) }
    }

    private fun costruisci() {
        contenuto.addView(testo(title.toString(), 22f, Stile.testo, true))
        contenuto.addView(testo("Sussidi e iniziative di welfare per i lavoratori: bussola, circolari, richieste e scadenze.", 13f, Stile.secondario))

        contenuto.addView(titolo("Documenti"))
        contenuto.addView(testo("Fotografa o carica fatture, referti e ricevute: l'app li trasforma in PDF e li mette in ordine nella tua cartella.", 13f, Stile.secondario))
        contenuto.addView(pulsante("Scansiona o carica documenti") { startActivity(Intent(this, WelfareScannerActivity::class.java)) })

        contenuto.addView(titolo("Bussola welfare"))
        contenuto.addView(testo("La guida la carichi tu da un file (.json): cerca per parola, schede, regole e domande frequenti. " +
            "Il contenuto è tuo: l'app non lo scrive e non lo controlla. Funziona senza connessione.", 13f, Stile.secondario))
        contenuto.addView(pulsante("Apri la bussola welfare") {
            startActivity(Intent(this, WelfareGuidaActivity::class.java))
        })
        contenuto.addView(pulsante("Importa la guida (file)") { scegliGuida() })
        if (WelfareGuidaFile.esiste(this)) {
            contenuto.addView(pulsante("Esporta la guida (file)") { esportaGuida() })
            contenuto.addView(pulsante("Cancella la guida") {
                AlertDialog.Builder(this).setTitle("Cancellare la guida?")
                    .setMessage("Si cancella solo la copia nell'app. Se l'hai esportata, il tuo file resta dov'è.")
                    .setPositiveButton("Cancella") { _, _ -> WelfareGuidaFile.cancella(this); recreate() }
                    .setNegativeButton("Annulla", null).show()
            })
        }

        val imp = Archivio.caricaTutto(this).impostazioni
        if (imp.paginaCircolari.startsWith("https://")) {
            contenuto.addView(titolo("Circolari"))
            schedaCircolari = scheda()
            contenuto.addView(schedaCircolari)
            nota = testo("", 12f, Stile.secondario)
            contenuto.addView(nota)
            contenuto.addView(pulsante("Apri la pagina delle circolari") { apri(imp.paginaCircolari) })
        }

        contenuto.addView(titolo("Le mie richieste"))
        contenuto.addView(testo("Segna le spese da rimborsare: ti avviso prima della scadenza dei 120 giorni.", 13f, Stile.secondario))
        contenuto.addView(pulsante("Richieste e scadenze") { startActivity(Intent(this, WelfareRichiesteActivity::class.java)) })

        contenuto.addView(titolo("Siti ufficiali"))
        if (imp.sitoWelfare.startsWith("https://")) contenuto.addView(pulsante("Sito $title") { apri(imp.sitoWelfare) })
        if (imp.portaleRichieste.startsWith("https://")) contenuto.addView(pulsante("Portale delle richieste") { apri(imp.portaleRichieste) })
        if (!imp.sitoWelfare.startsWith("https://") && !imp.portaleRichieste.startsWith("https://"))
            contenuto.addView(testo("Scrivi gli indirizzi del welfare della tua azienda in Impostazioni.", 13f, Stile.secondario))
        contenuto.addView(testo("Ferromicon non è un'app ufficiale: i link aprono il sito ufficiale.", 12f, Stile.secondario))
    }

    // ---------- guida (file) ----------

    private fun scegliGuida() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }, RICHIESTA_IMPORTA)
    }

    private fun esportaGuida() {
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "application/json"; putExtra(Intent.EXTRA_TITLE, "guida_welfare.json")
        }, RICHIESTA_ESPORTA)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            RICHIESTA_IMPORTA -> {
                val esito = WelfareGuidaFile.importa(this, uri)
                Toast.makeText(this, esito ?: "Guida caricata.", Toast.LENGTH_LONG).show()
                if (esito == null) recreate()
            }
            RICHIESTA_ESPORTA -> {
                val ok = WelfareGuidaFile.esporta(this, uri)
                Toast.makeText(this, if (ok) "Guida esportata." else "Non sono riuscito a salvare il file.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private companion object {
        const val RICHIESTA_IMPORTA = 7101
        const val RICHIESTA_ESPORTA = 7102
    }

    // ---------- circolari ----------

    private fun caricaCircolari() {
        mostraCircolari(letteSalvate() ?: emptyList(), "Sto cercando le circolari più recenti…")
        Thread {
            val trovate = try { WelfareSito.leggi(Archivio.caricaTutto(this).impostazioni.paginaCircolari) } catch (e: Exception) { emptyList() }
            runOnUiThread {
                if (!vivo()) return@runOnUiThread
                if (trovate.isNotEmpty()) {
                    salva(trovate)
                    WelfareSito.segnaVista(this, trovate.first().url)
                    mostraCircolari(trovate, "Elenco letto ora dal sito ufficiale.")
                } else {
                    nota.text = "Il sito non risponde: sono mostrate le ultime circolari salvate nell'app."
                }
            }
        }.start()
    }

    private fun mostraCircolari(lista: List<CircolareWelfare>, testoNota: String) {
        schedaCircolari.removeAllViews()
        lista.forEachIndexed { i, c ->
            if (i > 0) schedaCircolari.addView(riga())
            val etichetta = if (i == 0) "Ultima: ${c.etichetta}" else c.etichetta
            schedaCircolari.addView(TextView(this).apply {
                text = etichetta
                textSize = 15f
                setTextColor(Stile.primario)
                if (i == 0) setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(10), 0, dp(10))
                setOnClickListener { apri(c.url) }
            })
        }
        nota.text = testoNota
    }

    private fun salva(lista: List<CircolareWelfare>) {
        WelfareDati.prefs(this).edit()
            .putString("circolari", lista.joinToString("\n") { it.etichetta.replace("|", " ") + "|" + it.url }).apply()
    }

    private fun letteSalvate(): List<CircolareWelfare>? {
        val t = WelfareDati.prefs(this).getString("circolari", null) ?: return null
        val l = t.lines().mapNotNull { r -> r.split("|").takeIf { it.size == 2 }?.let { CircolareWelfare(it[0], it[1]) } }
        return l.ifEmpty { null }
    }

    private fun apri(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (e: ActivityNotFoundException) { Toast.makeText(this, "Nessun programma per aprire il link", Toast.LENGTH_LONG).show() }
    }

    // ---------- elementi grafici ----------

    private fun pulsante(t: String, azione: () -> Unit) = Button(this).apply {
        text = t
        setOnClickListener { azione() }
    }.also { it.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) } }

    private fun testo(t: String, dimensione: Float, colore: Int, grassetto: Boolean = false) = TextView(this).apply {
        text = t; textSize = dimensione; setTextColor(colore)
        setPadding(0, dp(2), 0, dp(2))
        if (grassetto) setTypeface(typeface, Typeface.BOLD)
    }

    private fun titolo(t: String) = TextView(this).apply {
        text = t
        textSize = 17f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Stile.testo)
        setPadding(dp(4), dp(18), 0, dp(6))
    }

    private fun scheda() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = Stile.scheda()
        setPadding(dp(14), dp(4), dp(14), dp(4))
    }

    private fun riga() = View(this).apply {
        setBackgroundColor(Stile.linea)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

}
