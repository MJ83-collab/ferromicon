package it.ferromicon

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Note legali e privacy: cosa fa e cosa non fa l'app. Testo informativo, non è un parere legale. */
class NoteLegaliActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Note legali e privacy"
        val nome = Archivio.caricaTutto(this).impostazioni.nomeAzienda.ifBlank { "AZIENDA" }

        val sezioni = listOf(
            "Non ufficiale" to "Ferromicon è un'app personale e indipendente. Non è affiliata, sponsorizzata o approvata da $nome, da altre aziende o dai gestori dei loro portali. I nomi citati appartengono ai rispettivi proprietari.",
            "Solo informativa" to "Le informazioni nell'app sono di supporto personale. Non sostituiscono ordini di servizio, comunicazioni interne, contratti o supporti ufficiali. In caso di dubbio o differenza prevalgono sempre le fonti ufficiali: verificale sempre. Possono esserci errori.",
            "Portali aziendali" to "Per i portali l'accesso lo fai tu, dalla loro pagina di accesso. Password e codici di Authenticator li scrivi sempre tu: l'app non li legge e non li salva. " +
                "Scaricare cedolini e CU parte solo quando lo chiedi tu. L'accesso automatico (matricola e Avanti) è facoltativo, spento di default e lo attivi tu in Impostazioni dopo un avviso. " +
                "Controlla che le regole della tua azienda lo permettano: l'uso è sotto la tua responsabilità.",
            "I tuoi dati" to "I dati (turni, timbrature, cedolini, note) restano sul tuo telefono e, se lo scegli, nella cartella di copia di sicurezza che indichi tu. Non c'è un account e non vengono inviati ai nostri server. " +
                "I cedolini e gli altri documenti sono tuoi: non condividerli e proteggi il telefono. Non inserire dati di colleghi.",
            "Nessun documento aziendale" to "L'app non include documenti riservati dell'azienda. Contratti e norme pubbliche sono citati come riferimento: per il testo valido guarda la fonte ufficiale.",
            "Contatti" to "Per privacy, contenuti o segnalazioni scrivi nella pagina Issues del progetto su GitHub (MJ83-collab/ferromicon). L'informativa completa è qui sotto."
        )

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        sezioni.forEach { (titolo, testo) ->
            col.addView(TextView(this).apply { text = titolo; textSize = 16f; setPadding(0, dp(14), 0, dp(2)); setTypeface(typeface, android.graphics.Typeface.BOLD) })
            col.addView(TextView(this).apply { text = testo; textSize = 14f })
        }
        // Informativa privacy completa (copia di PRIVACY.md in assets/privacy.md).
        col.addView(TextView(this).apply { text = "Informativa sulla privacy"; textSize = 18f; setPadding(0, dp(24), 0, dp(2)); setTypeface(typeface, android.graphics.Typeface.BOLD) })
        val informativa = try { assets.open("privacy.md").bufferedReader(Charsets.UTF_8).use { it.readText() } } catch (e: Exception) { "" }
        informativa.lines().forEach { riga ->
            when {
                riga.isBlank() || riga.startsWith("# ") -> Unit
                riga.startsWith("## ") -> col.addView(TextView(this).apply { text = riga.removePrefix("## "); textSize = 16f; setPadding(0, dp(14), 0, dp(2)); setTypeface(typeface, android.graphics.Typeface.BOLD) })
                else -> col.addView(TextView(this).apply {
                    text = riga.replace("**", "").replaceFirst("- ", "• "); textSize = 14f; setPadding(0, dp(2), 0, 0)
                })
            }
        }
        setContentView(ScrollView(this).apply { addView(col) })
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
