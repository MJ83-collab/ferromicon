package it.ferromicon

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/** Guida pratica alle prestazioni del proprio ente: la pagina sta dentro l'app, senza connessione. Il nome è quello scelto in Impostazioni. */
class WelfareGuidaActivity : Activity() {

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Bussola welfare"
        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            webViewClient = object : WebViewClient() {
                // i link esterni si aprono nel browser del telefono
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val u = request.url
                    if (u.scheme == "http" || u.scheme == "https" || u.scheme == "mailto" || u.scheme == "tel") {
                        try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: Exception) { }
                        return true
                    }
                    return false
                }
            }
        }
        setContentView(web)
        val html = adatta(assets.open("bussola_welfare.html").bufferedReader().use { it.readText() }, Archivio.caricaTutto(this).impostazioni)
        web.loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null)
    }

    /** Nome dell'ente scritto dall'utente; se manca, ricavato dal sito del welfare (per esempio www.esempio.it dà «Esempio»). */
    private fun nomeEnte(imp: Impostazioni): String {
        if (imp.nomeEnteWelfare.isNotBlank()) return imp.nomeEnteWelfare
        val host = try { Uri.parse(imp.sitoWelfare).host } catch (_: Exception) { null } ?: return ""
        val parti = host.removePrefix("www.").split(".")
        val base = if (parti.size >= 2) parti[parti.size - 2] else parti.firstOrNull().orEmpty()
        return base.replaceFirstChar { it.uppercase() }
    }

    /** Sostituisce le parole generiche della guida con i nomi e i dati che ha scritto l'utente. Nessun nome o dato è scritto nell'app. */
    private fun adatta(html: String, imp: Impostazioni): String {
        fun h(x: String) = android.text.TextUtils.htmlEncode(x)
        val ente = nomeEnte(imp)
        val portale = imp.nomePortaleRichieste
        var r = html
        if (ente.isNotBlank()) r = r.replace("Welfare aziendale", "Welfare ${h(ente)}").replace("all'ente welfare", "a ${h(ente)}")
            .replace("L'ente welfare", h(ente)).replace("l'ente welfare", h(ente))
        if (portale.isNotBlank()) r = r.replace("sul portale richieste", "su ${h(portale)}").replace("portale delle richieste", h(portale))
            .replace("portale richieste", h(portale))
        if (imp.nomeCra.isNotBlank()) r = r.replace("CRA aziendale", h(imp.nomeCra))
        if (imp.emailCra.isNotBlank()) r = r.replace("all'email del CRA (vedi il sito ufficiale)", h(imp.emailCra))
        if (imp.codiceSconto.isNotBlank()) r = r.replace("il codice indicato dal CRA", "il codice ${h(imp.codiceSconto)}")
        return r
    }
}
