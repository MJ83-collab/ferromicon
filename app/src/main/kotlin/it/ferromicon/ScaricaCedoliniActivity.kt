package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Year
import java.util.Base64

/**
 * Scarica tutti i cedolini e le CU dal portale in una cartella scelta dall'utente.
 * Il login (account aziendale e Authenticator) lo fa l'utente nella finestra del portale: l'app non salva
 * password e non vede i dati di accesso. Dopo il login si preme "Avvia": uno script (assets/scaricatore.js)
 * percorre i pulsanti della pagina e passa i PDF all'app, che li salva in <cartella>/<anno>/<mese>/.
 */
class ScaricaCedoliniActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var btnCartella: Button
    private lateinit var btnAvvia: Button
    private lateinit var btnFerma: Button
    private lateinit var chkCedolini: CheckBox
    private lateinit var chkCu: CheckBox
    private lateinit var chkTutto: CheckBox
    private lateinit var daAnno: Spinner
    private lateinit var daMese: Spinner
    private lateinit var aAnno: Spinner
    private lateinit var aMese: Spinner
    private lateinit var stato: TextView
    private lateinit var registro: TextView
    private lateinit var scorri: ScrollView

    private var albero: Uri? = null
    private var inCorso = false
    private var scriptCaricato = false

    private val parti = HashMap<String, ByteArrayOutputStream>()
    @Volatile private var scaricoNativo: ByteArray? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Scarica cedolini e CU"
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        albero = getSharedPreferences(PREFS, MODE_PRIVATE).getString("albero", null)?.let { Uri.parse(it) }
        if (albero != null && !permessoAncoraValido(albero!!)) albero = null

        val radice = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        radice.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(0, if (android.os.Build.VERSION.SDK_INT >= 30) insets.getInsets(android.view.WindowInsets.Type.statusBars()).top else insets.systemWindowInsetTop, 0, if (android.os.Build.VERSION.SDK_INT >= 30)
                insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom else 0)
            insets
        }

        val pannello = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(4))
        }
        pannello.addView(TextView(this).apply {
            text = "1) Fai il login nella pagina qui sotto (account aziendale e Authenticator).\n" +
                "2) Scegli la cartella.\n3) Premi Avvia.\n" +
                "Finché non compare \"Finito\": non toccare la pagina, non uscire dall'app e non spegnere lo schermo, " +
                "altrimenti Android ferma lo scaricamento."
            textSize = 12f
        })
        btnCartella = Button(this).apply { setOnClickListener { scegliCartella() } }
        pannello.addView(btnCartella, LinearLayout.LayoutParams(-1, -2))
        val tipi = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        chkCedolini = CheckBox(this).apply { text = "Cedolini"; isChecked = true }
        chkCu = CheckBox(this).apply { text = "CU"; isChecked = true }
        tipi.addView(chkCedolini); tipi.addView(chkCu)
        pannello.addView(tipi)
        chkTutto = CheckBox(this).apply { text = "Tutto il periodo"; isChecked = true }
        pannello.addView(chkTutto)
        val anni = (2015..Year.now().value).map { it.toString() }
        val mesi = listOf("Gennaio", "Febbraio", "Marzo", "Aprile", "Maggio", "Giugno", "Luglio",
            "Agosto", "Settembre", "Ottobre", "Novembre", "Dicembre", "13esima", "14esima")
        fun menu(voci: List<String>) = Spinner(this).apply {
            adapter = ArrayAdapter(this@ScaricaCedoliniActivity, android.R.layout.simple_spinner_dropdown_item, voci)
        }
        daMese = menu(mesi); daAnno = menu(anni); aMese = menu(mesi); aAnno = menu(anni)
        aAnno.setSelection(anni.size - 1); aMese.setSelection(mesi.size - 1)
        fun riga(etichetta: String, mese: Spinner, anno: Spinner) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(TextView(this@ScaricaCedoliniActivity).apply { text = etichetta; textSize = 13f })
            addView(mese, LinearLayout.LayoutParams(0, -2, 1f))
            addView(anno, LinearLayout.LayoutParams(0, -2, 1f))
        }
        pannello.addView(riga("Dal ", daMese, daAnno))
        pannello.addView(riga("Al   ", aMese, aAnno))
        val periodo = listOf(daMese, daAnno, aMese, aAnno)
        // I menu restano sempre toccabili: se si sceglie un mese o un anno, "Tutto il periodo" si spegne da solo.
        periodo.forEach { m ->
            m.alpha = 0.5f
            m.setOnTouchListener { _, ev ->
                if (ev.action == android.view.MotionEvent.ACTION_DOWN && chkTutto.isChecked) chkTutto.isChecked = false
                false
            }
        }
        chkTutto.setOnCheckedChangeListener { _, tutto -> periodo.forEach { it.alpha = if (tutto) 0.5f else 1f } }
        pannello.addView(Button(this).apply {
            text = "Solo quest'anno"
            setOnClickListener {
                chkTutto.isChecked = false
                daAnno.setSelection(anni.size - 1); aAnno.setSelection(anni.size - 1)
                daMese.setSelection(0); aMese.setSelection(mesi.size - 1)
            }
        })
        val comandi = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnAvvia = Button(this).apply { text = "Avvia"; setOnClickListener { avvia() } }
        btnFerma = Button(this).apply {
            text = "Ferma"; isEnabled = false
            setOnClickListener { web.evaluateJavascript("window.__dl && window.__dl.ferma()", null) }
        }
        comandi.addView(btnAvvia, LinearLayout.LayoutParams(0, -2, 1f))
        comandi.addView(btnFerma, LinearLayout.LayoutParams(0, -2, 1f))
        pannello.addView(comandi)
        stato = TextView(this).apply { textSize = 13f }
        pannello.addView(stato)
        registro = TextView(this).apply { textSize = 11f; typeface = android.graphics.Typeface.MONOSPACE }
        scorri = ScrollView(this).apply { addView(registro) }
        pannello.addView(scorri, LinearLayout.LayoutParams(-1, dp(80)))
        // I comandi stanno in un riquadro che si può nascondere: così resta spazio per la pagina del portale
        val comandiScorrevoli = ScrollView(this).apply { addView(pannello) }
        val altezzaComandi = (resources.displayMetrics.heightPixels * 0.4).toInt()
        val nascondi = Button(this).apply { text = "Nascondi comandi" }
        nascondi.setOnClickListener {
            val visibili = comandiScorrevoli.visibility == View.VISIBLE
            comandiScorrevoli.visibility = if (visibili) View.GONE else View.VISIBLE
            nascondi.text = if (visibili) "Mostra comandi" else "Nascondi comandi"
        }
        radice.addView(nascondi, LinearLayout.LayoutParams(-1, -2))
        radice.addView(comandiScorrevoli, LinearLayout.LayoutParams(-1, altezzaComandi))

        web = WebView(this)
        radice.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(radice)
        aggiornaCartella()
        preparaWeb()
        if (savedInstanceState == null) {
            val portale = Archivio.caricaTutto(this).impostazioni.portaleCedolini
            if (portale.startsWith("https://")) web.loadUrl(portale)
            else { stato.text = "Scrivi l'indirizzo del portale cedolini in Impostazioni."; return }
        }
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post { Stile.rifinisci(window.decorView) }
    }

    @Deprecated("API di sistema semplice")
    override fun onBackPressed() {
        when {
            inCorso -> AlertDialog.Builder(this)
                .setMessage("Lo scaricamento è in corso. Uscire e fermarlo?")
                .setPositiveButton("Esci") { _, _ -> finish() }
                .setNegativeButton("Continua", null).show()
            web.canGoBack() -> web.goBack()
            else -> super.onBackPressed()
        }
    }

    override fun onDestroy() {
        ScaricoServizio.ferma(this)
        web.stopLoading()
        web.destroy()
        super.onDestroy()
    }

    // ---------- finestra del portale ----------

    private fun preparaWeb() {
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(web, true)
        }
        web.addJavascriptInterface(Ponte(), "Ponte")
        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                scriptCaricato = false
                if (inCorso) {
                    // La pagina si è ricaricata: lo script è perso
                    inCorso = false
                    impostaComandi()
                    scrivi("⚠ La pagina si è ricaricata: premi di nuovo Avvia (i file già salvati vengono saltati).")
                }
            }
            override fun onPageFinished(view: WebView, url: String?) {
                CookieManager.getInstance().flush()
                val host = runCatching { Uri.parse(url).host }.getOrNull() ?: return
                val imp = Archivio.caricaTutto(this@ScaricaCedoliniActivity).impostazioni
                if (!imp.accessoAutomatico) return // accesso e scelta li fa l'utente a mano
                if (host == "login.microsoftonline.com") compilaAccesso(view)
                else if (host == Uri.parse(imp.portaleCedolini).host && !avvioAutomaticoFatto && albero != null && !inCorso) {
                    // Dopo l'accesso (anche con Authenticator) sceglie Cedolino o CU come da caselle.
                    avvioAutomaticoFatto = true
                    view.postDelayed({ if (!inCorso) avvia() }, 4000)
                }
            }
        }
        // Se il portale fa partire un download vero e proprio, lo scarico io con gli stessi cookie
        web.setDownloadListener { url, agente, _, _, _ ->
            if (url.startsWith("http")) Thread {
                try {
                    val c = URL(url).openConnection() as HttpURLConnection
                    c.setRequestProperty("User-Agent", agente)
                    CookieManager.getInstance().getCookie(url)?.let { c.setRequestProperty("Cookie", it) }
                    c.connectTimeout = 20000; c.readTimeout = 30000
                    if (c.responseCode == 200) scaricoNativo = c.inputStream.use { it.readBytes() }
                } catch (e: Exception) {
                    // nessun file: lo script segnerà il documento come mancante
                }
            }.start()
        }
    }

    // ---------- comandi ----------

    private var avvioAutomaticoFatto = false

    /**
     * Pagina di accesso: scrive solo «matricola@dominio» (la matricola è quella delle Impostazioni) e preme Avanti.
     * Password e Authenticator restano all'utente.
     */
    private fun compilaAccesso(view: WebView) {
        val imp = Archivio.caricaTutto(this).impostazioni
        val cid = imp.cid.trim()
        if (cid.isEmpty() || imp.dominioMail.isBlank()) { scrivi("Per l'accesso automatico inserisci matricola (CID) e dominio mail in Impostazioni."); return }
        val email = org.json.JSONObject.quote("$cid@${imp.dominioMail}")
        val js = """
            (function(){
              var c = document.querySelector('input[type=email], input[name=loginfmt]');
              if (!c || c.value) return;
              var set = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
              set.call(c, $email);
              c.dispatchEvent(new Event('input', {bubbles:true}));
              c.dispatchEvent(new Event('change', {bubbles:true}));
              setTimeout(function(){ var b = document.getElementById('idSIButton9'); if (b) b.click(); }, 400);
            })();
        """.trimIndent()
        view.postDelayed({ view.evaluateJavascript(js, null) }, 800)
    }

    private fun avvia() {
        val a = albero
        if (a == null) { scegliCartella(); return }
        if (!chkTutto.isChecked && daAnno.selectedItem.toString().toInt() * 100 + daMese.selectedItemPosition + 1 >
            aAnno.selectedItem.toString().toInt() * 100 + aMese.selectedItemPosition + 1) {
            stato.text = "La data di inizio è dopo quella di fine."
            return
        }
        inCorso = true
        registro.text = ""
        impostaComandi()
        ScaricoServizio.avvia(this)
        if (!scriptCaricato) {
            val js = assets.open("scaricatore.js").bufferedReader().use { it.readText() }
            web.evaluateJavascript(js, null)
            scriptCaricato = true
        }
        val opz = "{\"cedolini\":${chkCedolini.isChecked},\"cu\":${chkCu.isChecked}," +
            "\"tutto\":${chkTutto.isChecked},\"daAnno\":${daAnno.selectedItem},\"daMese\":${daMese.selectedItemPosition + 1}," +
            "\"aAnno\":${aAnno.selectedItem},\"aMese\":${aMese.selectedItemPosition + 1}}"
        web.evaluateJavascript("window.__dl && window.__dl.avvia($opz)", null)
    }

    private fun impostaComandi() {
        btnAvvia.isEnabled = !inCorso
        btnFerma.isEnabled = inCorso
        btnCartella.isEnabled = !inCorso
    }

    private fun scrivi(t: String) {
        registro.append(t + "\n")
        scorri.post { scorri.fullScroll(View.FOCUS_DOWN) }
    }

    private fun aggiornaCartella() {
        btnCartella.text = albero?.let { "Cartella: " + nomeCartella(it) } ?: "Scegli la cartella dove salvare"
    }

    private fun nomeCartella(a: Uri): String =
        DocumentsContract.getTreeDocumentId(a).substringAfter(':').ifBlank { "memoria del telefono" }

    private fun scegliCartella() {
        val intento = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intento, RICHIESTA_CARTELLA)
    }

    @Deprecated("API di sistema semplice, senza librerie aggiuntive")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != RICHIESTA_CARTELLA || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        contentResolver.takePersistableUriPermission(uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("albero", uri.toString()).apply()
        albero = uri
        aggiornaCartella()
    }

    private fun permessoAncoraValido(u: Uri) =
        contentResolver.persistedUriPermissions.any { it.uri == u && it.isWritePermission }

    private fun fineLavoro(ok: Int, gia: Int, mancanti: Int, fermato: Boolean) {
        inCorso = false
        impostaComandi()
        val msg = "${if (fermato) "Fermato" else "Finito"}: scaricati $ok, già presenti $gia, mancanti $mancanti." +
            if (mancanti > 0) "\nI mancanti si possono riprovare: premi Avvia, i file già salvati vengono saltati." else ""
        stato.text = msg
        val d = AlertDialog.Builder(this).setTitle("Scaricamento").setMessage(msg).setPositiveButton("OK", null)
        val a = albero
        if (a != null && ok + gia > 0) d.setNeutralButton("Carica tutto nel lettore") { _, _ ->
            startActivity(Intent(this, CedoliniActivity::class.java)
                .putExtra(CedoliniActivity.EXTRA_CARTELLA, a.toString()))
        }
        ScaricoServizio.ferma(this)
        d.mostraSicuro(this)
    }

    // ---------- ponte con lo script della pagina (i metodi girano su un thread a parte) ----------

    private inner class Ponte {
        @JavascriptInterface fun log(t: String, cls: String) { runOnUiThread { scrivi(t) } }
        @JavascriptInterface fun stato(t: String) { runOnUiThread { this@ScaricaCedoliniActivity.stato.text = t } }

        @JavascriptInterface fun esiste(perc: String, nome: String): Boolean {
            val a = albero ?: return false
            val cartella = Saf.cartella(this@ScaricaCedoliniActivity, a, perc.split("/"), false) ?: return false
            return Saf.figlio(this@ScaricaCedoliniActivity, a, cartella, nome) != null
        }

        @JavascriptInterface fun parte(id: String, base64: String) {
            synchronized(parti) {
                parti.getOrPut(id) { ByteArrayOutputStream() }.write(Base64.getDecoder().decode(base64))
            }
        }

        @JavascriptInterface fun fine(id: String, perc: String, nome: String): Boolean {
            val dati = synchronized(parti) { parti.remove(id) }?.toByteArray() ?: return false
            return salva(dati, perc, nome)
        }

        @JavascriptInterface fun azzeraScaricoNativo() { scaricoNativo = null }
        @JavascriptInterface fun scaricoNativo(): Boolean = scaricoNativo != null
        @JavascriptInterface fun salvaScaricoNativo(perc: String, nome: String): Boolean {
            val dati = scaricoNativo ?: return false
            scaricoNativo = null
            return salva(dati, perc, nome)
        }

        @JavascriptInterface fun finito(ok: Int, gia: Int, mancanti: Int, fermato: Boolean) {
            runOnUiThread { fineLavoro(ok, gia, mancanti, fermato) }
        }

        private fun salva(dati: ByteArray, perc: String, nome: String): Boolean {
            // Un PDF vero inizia con "%PDF": altrimenti è una pagina di errore o di login
            if (dati.size < 5 || String(dati, 0, 4, Charsets.ISO_8859_1) != "%PDF") return false
            val a = albero ?: return false
            val ctx = this@ScaricaCedoliniActivity
            val cartella = Saf.cartella(ctx, a, perc.split("/"), true) ?: return false
            val uri = Saf.nuovoFile(ctx, a, cartella, nome) ?: return false
            ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(dati) } ?: return false
            return true
        }
    }

    // ---------- cartelle e file nella cartella scelta (Storage Access Framework) ----------

    private object Saf {
        fun figlio(ctx: Context, albero: Uri, genitore: String, nome: String): String? {
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(albero, genitore)
            ctx.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                while (c.moveToNext()) if (c.getString(1) == nome) return c.getString(0)
            }
            return null
        }

        /** Restituisce l'id della cartella indicata dal percorso, creandola se serve. */
        fun cartella(ctx: Context, albero: Uri, percorso: List<String>, crea: Boolean): String? {
            var id = DocumentsContract.getTreeDocumentId(albero)
            for (p in percorso.filter { it.isNotBlank() }) {
                id = figlio(ctx, albero, id, p) ?: run {
                    if (!crea) return null
                    val nuovo = DocumentsContract.createDocument(ctx.contentResolver,
                        DocumentsContract.buildDocumentUriUsingTree(albero, id),
                        DocumentsContract.Document.MIME_TYPE_DIR, p) ?: return null
                    DocumentsContract.getDocumentId(nuovo)
                }
            }
            return id
        }

        fun nuovoFile(ctx: Context, albero: Uri, cartella: String, nome: String): Uri? {
            figlio(ctx, albero, cartella, nome)?.let { return DocumentsContract.buildDocumentUriUsingTree(albero, it) }
            return DocumentsContract.createDocument(ctx.contentResolver,
                DocumentsContract.buildDocumentUriUsingTree(albero, cartella), "application/pdf", nome)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val PREFS = "scarico_cedolini"
        private const val RICHIESTA_CARTELLA = 41
    }
}
