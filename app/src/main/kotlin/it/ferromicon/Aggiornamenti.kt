package it.ferromicon

import android.app.Activity
import android.Manifest
import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Aggiornamento automatico: l'app guarda sulle release di GitHub se esiste una versione più recente,
 * la scarica e la fa installare dal sistema (Android chiede sempre una conferma).
 * Per funzionare la repo deve essere pubblica e la release deve contenere `versione.json` e `ferromicon.apk`.
 */
object Aggiornamenti {

    const val REPO = "MJ83-collab/ferromicon"
    private const val BASE = "https://github.com/$REPO/releases/latest/download/"
    private const val PREFS = "aggiornamenti"
    const val AZIONE = "it.ferromicon.INSTALLAZIONE"

    sealed class Esito {
        data class Nuova(val nome: String, val codice: Long) : Esito()
        data class Aggiornato(val nomeOnline: String, val piuRecente: Boolean = false) : Esito()
        data class Errore(val messaggio: String) : Esito()
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun automatico(ctx: Context) = prefs(ctx).getBoolean("auto", true)

    fun impostaAutomatico(ctx: Context, attivo: Boolean) {
        prefs(ctx).edit().putBoolean("auto", attivo).apply()
    }

    /** Nome e numero della versione installata. */
    fun versioneAttuale(ctx: Context): Pair<String, Long> {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        @Suppress("DEPRECATION")
        val codice = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
        return (pi.versionName ?: "") to codice
    }

    /** Riga della home: versione installata e se è l'ultima. [vera] = true se la versione nuova va evidenziata. */
    fun statoHome(ctx: Context): Pair<String, Boolean> {
        val (nome, _) = versioneAttuale(ctx)
        val p = prefs(ctx)
        val nuova = novitaDisponibile(ctx)
        val quando = p.getLong("ultimo", 0L)
        return when {
            nuova != null -> "Ferromicon $nome · disponibile la $nuova: tocca per scaricarla" to true
            quando > 0 -> "Ferromicon $nome · è l'ultima versione ✓ (controllata alle " +
                java.text.SimpleDateFormat("HH:mm", java.util.Locale.ITALIAN).format(java.util.Date(quando)) + "). Tocca per ricontrollare" to false
            else -> "Ferromicon $nome · tocca per cercare aggiornamenti" to false
        }
    }

    /** Testo per la voce Strumenti: versione installata e, se già trovata, quella nuova da installare. */
    fun riga(ctx: Context): String {
        val (nome, codice) = versioneAttuale(ctx)
        val nuova = novitaDisponibile(ctx)
        return if (nuova != null) "Installata $nome · DISPONIBILE $nuova: tocca per installare"
        else "Installata $nome (codice $codice) · tocca per controllare"
    }

    private fun apri(indirizzo: String): HttpURLConnection {
        var url = URL(indirizzo)
        repeat(6) {
            val c = url.openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.instanceFollowRedirects = false
            val codice = c.responseCode
            if (codice in 300..399) {
                url = URL(url, c.getHeaderField("Location"))
                c.disconnect()
            } else {
                if (codice == 404) throw FileNotFoundException(indirizzo)
                if (codice !in 200..299) throw IOException("risposta $codice")
                return c
            }
        }
        throw IOException("troppi reindirizzamenti")
    }

    /** Cerca una versione nuova. Con [forza] false si ferma se l'ultimo controllo è di meno di 12 ore fa. */
    fun controlla(ctx: Context, forza: Boolean, risultato: (Esito) -> Unit) {
        val app = ctx.applicationContext
        val p = prefs(app)
        if (!forza && System.currentTimeMillis() - p.getLong("ultimo", 0L) < 12 * 3600_000L) return
        Thread {
            val esito: Esito = try {
                val conn = apri(BASE + "versione.json")
                val testo = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                conn.disconnect()
                val o = JSONObject(testo)
                val codice = o.getLong("versionCode")
                val nome = o.optString("versionName", codice.toString())
                p.edit().putLong("ultimo", System.currentTimeMillis()).apply()
                val installata = versioneAttuale(app).second
                if (codice > installata) {
                    p.edit().putString("nuova", nome).putLong("nuovaCodice", codice).apply()
                    notificaUnaVolta(app, nome)
                    Esito.Nuova(nome, codice)
                } else {
                    p.edit().remove("nuova").remove("nuovaCodice").apply()
                    Esito.Aggiornato(nome, piuRecente = codice < installata)
                }
            } catch (e: FileNotFoundException) {
                Esito.Errore("Non trovo la versione online. Per l'aggiornamento automatico la repo su GitHub " +
                    "deve essere pubblica e avere una release con versione.json.")
            } catch (e: Exception) {
                Esito.Errore("Controllo non riuscito: ${e.message ?: e.javaClass.simpleName}")
            }
            Handler(Looper.getMainLooper()).post { risultato(esito) }
        }.start()
    }

    /**
     * Scarica l'APK in una cartella che il gestore file del telefono vede, poi apre l'installazione
     * classica di Android sul file. Non usa più la sessione dell'installatore, che con l'app aperta
     * veniva rifiutata («deve essere chiuso durante l'aggiornamento»).
     * [fine] riceve null se l'installazione si è aperta, altrimenti il motivo.
     */
    fun scaricaEInstalla(ctx: Context, fine: (String?) -> Unit) {
        val app = ctx.applicationContext
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            fine("Consenti a Ferromicon di installare app (interruttore nella schermata che si è aperta), poi riprova.")
            return
        }
        Thread {
            var scaricato: File? = null
            var errore: String? = null
            try {
                val conn = apri(BASE + "ferromicon.apk")
                val cartella = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: app.filesDir
                cartella.mkdirs()
                val destinazione = File(cartella, "ferromicon.apk")
                conn.inputStream.use { entrata -> destinazione.outputStream().use { uscita -> entrata.copyTo(uscita) } }
                conn.disconnect()
                scaricato = destinazione
            } catch (e: FileNotFoundException) {
                errore = "Non trovo l'APK online (la repo deve essere pubblica)."
            } catch (e: Exception) {
                errore = "Download non riuscito: ${e.javaClass.simpleName} ${e.message ?: ""}".trim()
            }
            val file = scaricato
            Handler(Looper.getMainLooper()).post {
                fine(if (file == null) errore else apriInstallatore(app, file))
            }
        }.start()
    }

    /** Apre la schermata di installazione di Android sul file. Restituisce null se si è aperta. */
    private fun apriInstallatore(app: Context, apk: File): String? = try {
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.aggiornamenti", apk)
        app.startActivity(Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        null
    } catch (e: Exception) {
        "APK scaricato in ${apk.absolutePath}, ma non riesco ad aprire l'installazione (${e.javaClass.simpleName}). " +
            "Aprilo con il gestore file del telefono."
    }

    /** Finestra «nuova versione» con il pulsante per installare. */
    @Volatile private var finestraAperta = false

    fun proponi(a: Activity, nuova: Esito.Nuova) {
        if (a.isFinishing || finestraAperta) return
        finestraAperta = true
        AlertDialog.Builder(a)
            .setOnDismissListener { finestraAperta = false }
            .setTitle("Nuova versione ${nuova.nome}")
            .setMessage("Hai la versione ${versioneAttuale(a).first}: è disponibile la ${nuova.nome}. Vuoi scaricarla e installarla? " +
                "I tuoi dati restano nell'app. Android ti chiederà di confermare l'installazione.")
            .setPositiveButton("Scarica e installa") { _, _ ->
                Toast.makeText(a, "Scarico l'aggiornamento…", Toast.LENGTH_SHORT).show()
                scaricaEInstalla(a) { errore -> if (errore != null) Toast.makeText(a, errore, Toast.LENGTH_LONG).show() }
            }
            .setNegativeButton("Più tardi", null)
            .show()
    }

    /** Versione nuova da installare, o null se l'app è aggiornata. Usata dal banner della home. */
    fun novitaDisponibile(ctx: Context): String? {
        val p = prefs(ctx)
        val nome = p.getString("nuova", null) ?: return null
        val codice = p.getLong("nuovaCodice", 0L)
        val (installataNome, installata) = versioneAttuale(ctx)
        // Già installata (o più vecchia): l'avviso non serve più e si cancella.
        if ((codice > 0 && codice <= installata) || nome == installataNome) {
            p.edit().remove("nuova").remove("nuovaCodice").putBoolean("daProporre", false).apply()
            return null
        }
        return nome
    }

    private const val CANALE_AGGIORNAMENTI = "aggiornamenti"
    private const val ID_NOTIFICA_AGGIORNAMENTI = 4401

    /** Notifica di sistema per una versione nuova: una sola volta per ogni versione. */
    private fun notificaUnaVolta(app: Context, nome: String) {
        val p = prefs(app)
        if (p.getString("notificata", null) == nome) return
        if (Build.VERSION.SDK_INT >= 33 &&
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = app.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CANALE_AGGIORNAMENTI, "Aggiornamenti",
            NotificationManager.IMPORTANCE_DEFAULT))
        val apri = PendingIntent.getActivity(app, 0,
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notifica = Notification.Builder(app, CANALE_AGGIORNAMENTI)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Nuova versione $nome di Ferromicon")
            .setContentText("Tocca per scaricarla e installarla. I tuoi dati restano nell'app.")
            .setContentIntent(apri)
            .setAutoCancel(true)
            .build()
        nm.notify(ID_NOTIFICA_AGGIORNAMENTI, notifica)
        p.edit().putString("notificata", nome).apply()
    }

    private const val ID_ALLARME_CONTROLLO = 5

    /**
     * Programma il prossimo controllo in background (anche con l'app chiusa): ogni 12 ore, e dopo il riavvio
     * del telefono. Se si trova una versione nuova parte la notifica. Non fa nulla se il controllo automatico è spento.
     */
    fun programmaControlloInBackground(ctx: Context, dopoErrore: Boolean = false) {
        val app = ctx.applicationContext
        val am = app.getSystemService(android.app.AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(app, ID_ALLARME_CONTROLLO,
            Intent(app, AggiornamentiReceiver::class.java).setAction(AggiornamentiReceiver.AZIONE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (!automatico(app)) { am.cancel(pi); return }
        val quando = ProgrammaControllo.quando(prefs(app).getLong("ultimo", 0L), System.currentTimeMillis(), dopoErrore)
        // Allarme non esatto: non serve un permesso speciale, può tardare di qualche minuto.
        am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, quando, pi)
    }

    /** Controllo fatto dall'allarme: se c'è una versione nuova ricorda di proporla alla prossima apertura. */
    internal fun controlloDaAllarme(app: Context, fine: () -> Unit) {
        controlla(app, true) { esito ->
            if (esito is Esito.Nuova) prefs(app).edit().putBoolean("daProporre", true).apply()
            programmaControlloInBackground(app, dopoErrore = esito is Esito.Errore)
            fine()
        }
    }

    /**
     * Alla riapertura dell'app (anche senza riavvio): se un controllo in background ha trovato una versione nuova,
     * mostra subito la finestra per scaricarla. Restituisce true se l'ha mostrata.
     */
    fun proponiSeTrovataInBackground(a: Activity): Boolean {
        val p = prefs(a)
        if (!p.getBoolean("daProporre", false)) return false
        p.edit().putBoolean("daProporre", false).apply()
        val nome = novitaDisponibile(a) ?: return false
        proponi(a, Esito.Nuova(nome, 0L))
        return true
    }

    @Volatile private var controlloAperturaInCorso = false

    /**
     * A ogni apertura dell'app (da chiusa o dallo sfondo): controlla se è l'ultima versione e, se non lo è,
     * chiede di aggiornare. Se il controllo è stato fatto meno di 2 minuti fa, o la rete manca, usa l'ultimo esito noto.
     */
    fun controllaAllaApertura(a: Activity, dopo: () -> Unit = {}) {
        if (!automatico(a) || controlloAperturaInCorso) return
        if (proponiSeTrovataInBackground(a)) return
        // Controllo fatto da meno di 2 minuti (es. si torna da un'altra schermata): niente rete, si riusa l'esito noto.
        if (System.currentTimeMillis() - prefs(a).getLong("ultimo", 0L) < 2 * 60_000L) {
            novitaDisponibile(a)?.let { proponi(a, Esito.Nuova(it, 0L)) }
            return
        }
        controlloAperturaInCorso = true
        controlla(a, true) { esito ->
            controlloAperturaInCorso = false
            if (a.isFinishing) return@controlla
            val nuova = (esito as? Esito.Nuova)?.nome ?: if (esito is Esito.Errore) novitaDisponibile(a) else null
            if (nuova != null) proponi(a, Esito.Nuova(nuova, 0L))
            dopo()
        }
    }

    fun controllaInSilenzio(a: Activity, dopo: () -> Unit = {}) {
        if (!automatico(a)) return
        controlla(a, false) { if (!a.isFinishing) { if (it is Esito.Nuova) proponi(a, it); dopo() } }
    }

    /** All'apertura dell'app: controllo sempre, senza attendere le 12 ore; propone solo se c'è una versione nuova. */
    fun controllaAllAvvio(a: Activity, dopo: () -> Unit = {}) {
        if (!automatico(a)) return
        controlla(a, true) { if (!a.isFinishing) { if (it is Esito.Nuova) proponi(a, it); dopo() } }
    }

    /** Voce «Aggiornamenti» degli Strumenti: controllo subito e risposta in ogni caso. */
    fun controllaSubito(a: Activity) {
        Toast.makeText(a, "Cerco aggiornamenti…", Toast.LENGTH_SHORT).show()
        controlla(a, true) { esito ->
            if (a.isFinishing) return@controlla
            when (esito) {
                is Esito.Nuova -> proponi(a, esito)
                is Esito.Aggiornato -> AlertDialog.Builder(a)
                    .setTitle("Sei aggiornato")
                    .setMessage("Versione installata: ${versioneAttuale(a).first} (codice ${versioneAttuale(a).second}).\n" +
                        (if (esito.piuRecente) "Questa versione è più recente dell'ultima pubblicata online (${esito.nomeOnline}): è una versione in sviluppo."
                         else "Ultima versione online: ${esito.nomeOnline}."))
                    .setPositiveButton("OK", null)
                    .setNeutralButton(if (automatico(a)) "Disattiva controllo automatico" else "Attiva controllo automatico") { _, _ ->
                        impostaAutomatico(a, !automatico(a))
                    }
                    .show()
                is Esito.Errore -> AlertDialog.Builder(a)
                    .setTitle("Aggiornamenti")
                    .setMessage(esito.messaggio)
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }
}

/** Riceve l'allarme del controllo in background (ogni 12 ore) e il riavvio del telefono. */
class AggiornamentiReceiver : BroadcastReceiver() {
    companion object { const val AZIONE = "it.ferromicon.CONTROLLO_AGGIORNAMENTI" }

    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext
        if (intent.action == AZIONE) {
            if (!Aggiornamenti.automatico(app)) return
            val r = goAsync()
            Aggiornamenti.controlloDaAllarme(app) { r.finish() }
        } else Aggiornamenti.programmaControlloInBackground(app)
    }
}

/** Riceve dal sistema l'esito dell'installazione e mostra la richiesta di conferma. */
class InstallazioneReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val stato = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        when (stato) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val conferma = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (conferma == null) {
                    Toast.makeText(ctx, "Installazione in attesa: il sistema non ha inviato la conferma.", Toast.LENGTH_LONG).show()
                    return
                }
                try {
                    conferma.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(conferma)
                } catch (e: Exception) {
                    Toast.makeText(ctx, "Conferma non aperta: ${e.javaClass.simpleName} ${e.message ?: ""}".trim(), Toast.LENGTH_LONG).show()
                }
            }
            PackageInstaller.STATUS_SUCCESS ->
                Toast.makeText(ctx, "Aggiornamento installato.", Toast.LENGTH_LONG).show()
            else -> Toast.makeText(ctx,
                "Installazione non riuscita (codice $stato): ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "errore"}",
                Toast.LENGTH_LONG).show()
        }
    }
}
