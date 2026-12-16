package it.ferromicon

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Statistiche di utilizzo della versione beta, con il consenso dell'utente e il CID cifrato.
 * Si contano: aperture dell'app, funzioni usate, ricerche nella Guida, profilo (capotreno, macchinista, ufficio),
 * versione dell'app, modello del telefono e versione di Android, con un codice casuale per installazione.
 * Non si inviano mai nome, CID, agenda, servizi, ore, assenze, turni, PDF o cedolini.
 * L'indirizzo di raccolta arriva dalla compilazione (segreto FM_STAT_URL): se manca, non si raccoglie nulla.
 */
object Statistiche {
    private const val UN_GIORNO = 24 * 3600_000L
    private val lucchetto = Any()

    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences("statistiche", Context.MODE_PRIVATE)

    private val indirizzo: String get() = BuildConfig.STAT_URL

    /** La raccolta esiste in questa versione dell'app. */
    val disponibile: Boolean get() = indirizzo.isNotBlank()

    /** true = accettato, false = rifiutato o ritirato, null = non ancora scelto. */
    fun consenso(ctx: Context): Boolean? = p(ctx).let { if (it.contains("consenso")) it.getBoolean("consenso", false) else null }

    fun impostaConsenso(ctx: Context, si: Boolean) {
        val e = p(ctx).edit().putBoolean("consenso", si)
        if (!si) e.remove("conteggi")
        e.apply()
    }

    /** CID bloccato al primo accesso: si cambia solo disinstallando e reinstallando l'app. */
    fun cidBloccato(ctx: Context): String? = p(ctx).getString("cidBloccato", null)

    private fun cidUtente(ctx: Context) = Archivio.caricaTutto(ctx).impostazioni.cid.trim()

    /** In questa versione beta l'app si usa solo con CID valido (e bloccato) e consenso alle statistiche. */
    fun accessoConsentito(ctx: Context): Boolean {
        if (!disponibile) return true
        val cid = cidUtente(ctx)
        val bloccato = cidBloccato(ctx)
        return consenso(ctx) == true && VerificaCid.valido(cid) && (bloccato == null || bloccato == cid)
    }

    /** Esito del controllo del CID sugli elenchi caricati nell'app (calendario agenti ed elenco CID). */
    fun verificaCid(ctx: Context, cid: String): VerificaCid.Esito {
        val f = java.io.File(ctx.filesDir, "elenco_cid.csv")
        val elenco = if (f.exists()) runCatching { ElencoCid.leggi(f.readText()) }.getOrDefault(emptyList()) else emptyList()
        return VerificaCid.verifica(cid, Archivio.caricaTutto(ctx).impostazioni.let { if (it.profilo == null) null else it.profiloAttivo }, AgentiArchivio.caricaCalendari(ctx), elenco)
    }

    /** Accesso confermato: consenso, CID bloccato ed esito della verifica (chi aveva già il CID risulta verificato). */
    fun accedi(ctx: Context, cid: String, esito: VerificaCid.Esito) {
        p(ctx).edit().putBoolean("consenso", true).putString("cidBloccato", cid.trim())
            .putString("verifica", esito.name).apply()
    }

    const val TESTO = "Raccolta dati per statistica e miglioramento app.\n\n" +
        "Ferromicon è un'app sperimentale (versione beta). Per usarla servono il tuo CID e il consenso a inviare " +
        "statistiche di utilizzo, che servono solo a capire quali funzioni si usano e come migliorare l'app.\n\n" +
        "Cosa viene inviato, una volta al giorno: un codice cifrato ricavato dal tuo CID, quante volte apri l'app, " +
        "quali funzioni usi, cosa cerchi nella Guida, il profilo (capotreno, macchinista o ufficio), la versione " +
        "dell'app, il modello del telefono e la versione di Android.\n\n" +
        "Il CID viene cifrato sul telefono e non viene mai inviato: all'autore arriva solo il codice cifrato. " +
        "L'autore non vuole conoscere né usare il tuo CID e rispetta la tua privacy: il codice serve solo per " +
        "l'accuratezza della statistica, per non contare due volte chi usa l'app su più telefoni.\n\n" +
        "Non vengono mai inviati nome, CID, agenda, servizi, ore, assenze, turni, PDF o cedolini. " +
        "I dati raccolti si cancellano dopo 12 mesi.\n\n" +
        "Il CID, una volta confermato, non si può cambiare (solo disinstallando e reinstallando l'app). " +
        "Puoi ritirare il consenso in Impostazioni: in quel caso questa versione dell'app non si potrà più usare."

    /** Conta un evento ([tipo]: apertura, funzione, guida). Non fa nulla senza consenso. */
    fun registra(ctx: Context, tipo: String, nome: String) {
        if (!disponibile || consenso(ctx) != true || nome.isBlank()) return
        synchronized(lucchetto) {
            val pr = p(ctx)
            val tutti = runCatching { JSONObject(pr.getString("conteggi", "{}")!!) }.getOrDefault(JSONObject())
            val t = tutti.optJSONObject(tipo) ?: JSONObject()
            val chiave = nome.trim().take(60)
            t.put(chiave, t.optInt(chiave) + 1)
            tutti.put(tipo, t)
            pr.edit().putString("conteggi", tutti.toString()).apply()
        }
    }

    /** Un'apertura vale una sola volta ogni 30 minuti (tornare da un'altra schermata non conta). */
    fun registraApertura(ctx: Context) {
        val pr = p(ctx); val ora = System.currentTimeMillis()
        if (ora - pr.getLong("ultimaApertura", 0L) < 30 * 60_000L) return
        pr.edit().putLong("ultimaApertura", ora).apply()
        registra(ctx, "apertura", "app")
    }

    private fun unisci(dentro: JSONObject, da: JSONObject) {
        for (tipo in da.keys()) {
            val a = dentro.optJSONObject(tipo) ?: JSONObject()
            val b = da.getJSONObject(tipo)
            for (k in b.keys()) a.put(k, a.optInt(k) + b.optInt(k))
            dentro.put(tipo, a)
        }
    }

    /** Invia i conteggi al massimo una volta al giorno; se l'invio non riesce, restano per la volta dopo. */
    fun invia(ctx: Context) {
        if (!disponibile || !accessoConsentito(ctx)) return
        val app = ctx.applicationContext
        val pr = p(app)
        if (System.currentTimeMillis() - pr.getLong("ultimoInvio", 0L) < UN_GIORNO) return
        val pacchetto: JSONObject
        synchronized(lucchetto) {
            pacchetto = runCatching { JSONObject(pr.getString("conteggi", "{}")!!) }.getOrDefault(JSONObject())
            if (pacchetto.length() == 0) return
            pr.edit().putString("conteggi", "{}").apply()
        }
        val id = pr.getString("id", null) ?: UUID.randomUUID().toString().also { pr.edit().putString("id", it).apply() }
        val cid = cidUtente(app)
        var esito = runCatching { VerificaCid.Esito.valueOf(pr.getString("verifica", "")!!) }.getOrDefault(VerificaCid.Esito.NESSUN_ELENCO)
        if (esito != VerificaCid.Esito.VERIFICATO) {
            esito = verificaCid(app, cid)
            pr.edit().putString("verifica", esito.name).apply()
        }
        val corpo = JSONObject().apply {
            put("id", id)
            put("utente", VerificaCid.impronta(cid))
            put("verifica", esito.name)
            put("profilo", Archivio.caricaTutto(app).impostazioni.let { if (it.profilo == null && it.cambiProfilo.isEmpty()) "NON_SCELTO" else it.profiloAttivo.name })
            put("versione", Aggiornamenti.versioneAttuale(app).first)
            put("android", Build.VERSION.SDK_INT)
            put("modello", "${Build.MANUFACTURER} ${Build.MODEL}".take(40))
            put("conteggi", pacchetto)
        }.toString()
        Thread {
            val riuscito = runCatching {
                val c = URL(indirizzo).openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 30000
                c.requestMethod = "POST"; c.doOutput = true; c.instanceFollowRedirects = false
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
                val codice = c.responseCode
                c.disconnect()
                codice in 200..399
            }.getOrDefault(false)
            synchronized(lucchetto) {
                if (riuscito) pr.edit().putLong("ultimoInvio", System.currentTimeMillis()).apply()
                else {
                    val ora = runCatching { JSONObject(pr.getString("conteggi", "{}")!!) }.getOrDefault(JSONObject())
                    unisci(ora, pacchetto)
                    pr.edit().putString("conteggi", ora.toString()).apply()
                }
            }
        }.start()
    }
}
