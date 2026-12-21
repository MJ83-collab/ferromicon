package it.ferromicon

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast

/** Wiki Ferrovia: la pagina sta dentro l'app (assets/wiki.html) e funziona senza connessione. */
class WikiActivity : Activity() {

    private lateinit var pdf: WikiPdf

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Wiki Ferrovia"
        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
        }
        pdf = WikiPdf(this, web)
        web.addJavascriptInterface(pdf.Ponte(), "Android")
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                pdf.aggiornaStato()
            }
        }
        setContentView(web)
        web.loadUrl("file:///android_asset/wiki.html")
    }

    @Deprecated("API di sistema semplice, senza librerie aggiuntive")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            WikiPdf.RICHIESTA_IMPORTA -> {
                Toast.makeText(this, "Importazione in corso…", Toast.LENGTH_SHORT).show()
                pdf.importaDa(uri) { messaggio -> Toast.makeText(this, messaggio, Toast.LENGTH_LONG).show() }
            }
            WikiPdf.RICHIESTA_ESPORTA -> {
                Toast.makeText(this, pdf.esportaIn(uri), Toast.LENGTH_LONG).show()
            }
            else -> return
        }
    }
}
