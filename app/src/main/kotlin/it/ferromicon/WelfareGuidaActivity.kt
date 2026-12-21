package it.ferromicon

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/** Guida alle prestazioni del proprio ente: il contenuto è il file che ha caricato l'utente. Funziona senza connessione. */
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
        val html = assets.open("bussola_welfare.html").bufferedReader().use { it.readText() }
            .replace("/*GUIDA*/null", WelfareGuidaFile.leggi(this)?.replace("</", "<\\/") ?: "null")
        web.loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null)
    }
}
