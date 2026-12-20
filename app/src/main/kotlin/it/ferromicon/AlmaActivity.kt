package it.ferromicon

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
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
class AlmaActivity : Activity() {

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
        contenuto.addView(testo("Sussidi e iniziative di welfare per i lavoratori: consigli pratici, circolari, richieste e scadenze.", 13f, Stile.secondario))

        contenuto.addView(titolo("Consigli welfare"))
        contenuto.addView(testo("Riassunto della circolare del 17 novembre 2026: cerca per parola, schede delle " +
            "prestazioni, regole, domande frequenti e calcolatori. Funziona senza connessione.", 13f, Stile.secondario))
        contenuto.addView(pulsante("Apri i consigli welfare") {
            startActivity(Intent(this, AlmaGuidaActivity::class.java))
        })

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
        contenuto.addView(pulsante("Richieste e scadenze") { startActivity(Intent(this, AlmaRichiesteActivity::class.java)) })

        contenuto.addView(titolo("Siti ufficiali"))
        if (imp.sitoWelfare.startsWith("https://")) contenuto.addView(pulsante("Sito $title") { apri(imp.sitoWelfare) })
        if (imp.portaleRichieste.startsWith("https://")) contenuto.addView(pulsante("Portale delle richieste") { apri(imp.portaleRichieste) })
        if (!imp.sitoWelfare.startsWith("https://") && !imp.portaleRichieste.startsWith("https://"))
            contenuto.addView(testo("Scrivi gli indirizzi del welfare della tua azienda in Impostazioni.", 13f, Stile.secondario))
        contenuto.addView(testo("Ferromicon non è un'app ufficiale: i link aprono il sito ufficiale.", 12f, Stile.secondario))
    }

    // ---------- circolari ----------

    private fun caricaCircolari() {
        mostraCircolari(letteSalvate() ?: emptyList(), "Sto cercando le circolari più recenti…")
        Thread {
            val trovate = try { AlmaSito.leggi(Archivio.caricaTutto(this).impostazioni.paginaCircolari) } catch (e: Exception) { emptyList() }
            runOnUiThread {
                if (!vivo()) return@runOnUiThread
                if (trovate.isNotEmpty()) {
                    salva(trovate)
                    AlmaSito.segnaVista(this, trovate.first().url)
                    mostraCircolari(trovate, "Elenco letto ora dal sito ufficiale.")
                } else {
                    nota.text = "Il sito non risponde: sono mostrate le ultime circolari salvate nell'app."
                }
            }
        }.start()
    }

    private fun mostraCircolari(lista: List<CircolareAlma>, testoNota: String) {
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

    private fun salva(lista: List<CircolareAlma>) {
        getSharedPreferences("alma", Context.MODE_PRIVATE).edit()
            .putString("circolari", lista.joinToString("\n") { it.etichetta.replace("|", " ") + "|" + it.url }).apply()
    }

    private fun letteSalvate(): List<CircolareAlma>? {
        val t = getSharedPreferences("alma", Context.MODE_PRIVATE).getString("circolari", null) ?: return null
        val l = t.lines().mapNotNull { r -> r.split("|").takeIf { it.size == 2 }?.let { CircolareAlma(it[0], it[1]) } }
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
