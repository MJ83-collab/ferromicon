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
import java.net.HttpURLConnection
import java.net.URL

/**
 * ALMA FNM, il welfare del Gruppo FNM: link utili e circolari delle prestazioni.
 * L'elenco delle circolari si legge dal sito ogni volta che si apre la pagina; se il sito non risponde si usa
 * l'ultimo elenco salvato, e in mancanza di quello un elenco di riserva scritto qui.
 */
class AlmaActivity : Activity() {

    class Circolare(val etichetta: String, val url: String)

    private lateinit var contenuto: LinearLayout
    private lateinit var schedaCircolari: LinearLayout
    private lateinit var nota: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Welfare ALMA FNM"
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
        caricaCircolari()
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post { Stile.rifinisci(window.decorView) }
    }

    private fun costruisci() {
        contenuto.addView(testo("ALMA FNM", 22f, Stile.testo, true))
        contenuto.addView(testo("Il welfare FNM per le persone. ALMA è l'ente bilaterale del Gruppo FNM e delle " +
            "organizzazioni sindacali: definisce ed eroga sussidi e iniziative di welfare per i lavoratori.", 13f, Stile.secondario))

        contenuto.addView(titolo("Guida pratica"))
        contenuto.addView(testo("Riassunto della circolare del 17 novembre 2026: cerca per parola, schede delle " +
            "prestazioni, regole, domande frequenti e calcolatori. Funziona senza connessione.", 13f, Stile.secondario))
        contenuto.addView(pulsante("Apri la guida alle prestazioni") {
            startActivity(Intent(this, AlmaGuidaActivity::class.java))
        })

        contenuto.addView(titolo("Circolare delle prestazioni"))
        schedaCircolari = scheda()
        contenuto.addView(schedaCircolari)
        nota = testo("", 12f, Stile.secondario)
        contenuto.addView(nota)
        contenuto.addView(pulsante("Apri la pagina delle circolari") { apri(PAGINA_CIRCOLARI) })

        contenuto.addView(titolo("Servizi e moduli"))
        contenuto.addView(pulsante("Sito ALMA FNM") { apri("https://www.almafnm.it/") })
        contenuto.addView(pulsante("Novità (News)") { apri("https://www.almafnm.it/news/") })
        contenuto.addView(pulsante("ALMA per te: servizi e sussidi") {
            apri("https://www.almafnm.it/soluzioni-per-te-servizi-e-sussidi-pensati-per-te-vantaggi-per-te/")
        })
        contenuto.addView(pulsante("Modulistica") { apri("https://www.almafnm.it/modulistica/") })
        contenuto.addView(pulsante("Documentale: statuto, regolamenti, bilanci") { apri("https://www.almafnm.it/documentale/") })

        contenuto.addView(titolo("Richiedere un sussidio"))
        contenuto.addView(testo("Le richieste si fanno sul portale OneCare di Aon.", 13f, Stile.secondario))
        contenuto.addView(pulsante("Portale OneCare") { apri("http://portale.onecare.aon.it") })
        contenuto.addView(pulsante("Guida all'accesso al portale") {
            apri("https://www.almafnm.it/2025/01/29/accesso-al-portale-onecare-di-alma/")
        })

        contenuto.addView(titolo("Contatti"))
        val c = scheda()
        c.addView(testo("Piazzale Cadorna 14, 20123 Milano", 14f, Stile.testo))
        c.addView(testo("Dal lunedì al venerdì, 10:00–12:30", 14f, Stile.testo))
        c.addView(testo("Telefono: +39 02 8511 4911", 14f, Stile.testo))
        contenuto.addView(c)
        contenuto.addView(pulsante("Chiama ALMA") {
            try { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+390285114911"))) }
            catch (e: ActivityNotFoundException) { Toast.makeText(this, "Nessuna app per telefonare", Toast.LENGTH_LONG).show() }
        })
        contenuto.addView(pulsante("Pagina dei contatti") { apri("https://www.almafnm.it/contatti-2/") })
        contenuto.addView(testo("Ferromicon non è un'app di ALMA FNM: i link aprono il sito ufficiale.", 12f, Stile.secondario))
    }

    // ---------- circolari ----------

    private fun caricaCircolari() {
        mostraCircolari(letteSalvate() ?: RISERVA, "Sto cercando le circolari più recenti…")
        Thread {
            val trovate = try { leggiDalSito() } catch (e: Exception) { emptyList() }
            runOnUiThread {
                if (!vivo()) return@runOnUiThread
                if (trovate.isNotEmpty()) {
                    salva(trovate)
                    mostraCircolari(trovate, "Elenco letto ora dal sito ALMA.")
                } else {
                    nota.text = "Il sito non risponde: sono mostrate le ultime circolari salvate nell'app."
                }
            }
        }.start()
    }

    private fun mostraCircolari(lista: List<Circolare>, testoNota: String) {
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

    private fun leggiDalSito(): List<Circolare> {
        val conn = URL(PAGINA_CIRCOLARI).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("User-Agent", "Ferromicon")
        val html = try { conn.inputStream.bufferedReader().use { it.readText() } } finally { conn.disconnect() }
        val trovate = linkedMapOf<String, String>()
        val re = Regex("<a\\s[^>]*href=[\"']([^\"']+\\.pdf)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        for (m in re.findAll(html)) {
            val url = m.groupValues[1]
            if (!url.contains("circolare", ignoreCase = true)) continue
            val testoLink = m.groupValues[2].replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()
            val nome = url.substringAfterLast('/').removeSuffix(".pdf").replace('-', ' ')
            if (url !in trovate) trovate[url] = if (testoLink.length in 4..80) testoLink else nome
        }
        return trovate.map { (u, e) -> Circolare(e, u) }.take(8)
    }

    private fun salva(lista: List<Circolare>) {
        getSharedPreferences("alma", Context.MODE_PRIVATE).edit()
            .putString("circolari", lista.joinToString("\n") { it.etichetta.replace("|", " ") + "|" + it.url }).apply()
    }

    private fun letteSalvate(): List<Circolare>? {
        val t = getSharedPreferences("alma", Context.MODE_PRIVATE).getString("circolari", null) ?: return null
        val l = t.lines().mapNotNull { r -> r.split("|").takeIf { it.size == 2 }?.let { Circolare(it[0], it[1]) } }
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

    companion object {
        private const val PAGINA_CIRCOLARI = "https://www.almafnm.it/circolare-delle-prestazioni/"
        private val RISERVA = listOf(
            Circolare("Decorrenza 17 novembre 2026", "https://www.almafnm.it/wp-content/uploads/2026/12/ALMA-FNM-Circolare-2026-11.pdf"),
            Circolare("Decorrenza 1 ottobre 2026", "https://www.almafnm.it/wp-content/uploads/2026/10/ALMA-FNM-Circolare-2026-10.pdf"),
            Circolare("Decorrenza 1 maggio 2026", "https://www.almafnm.it/wp-content/uploads/2025/01/ALMA-FNM-Circolare-2026-1.pdf")
        )
    }
}
