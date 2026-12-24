package it.ferromicon

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Avvisi di Ferromicon: scadenze welfare, promemoria del cedolino, sera prima del servizio, nuova circolare. */
object Avvisi {
    const val ACTION = "it.ferromicon.AVVISO"
    private const val CANALE = "avvisi_ferromicon"
    private const val BASE_WELFARE = 52000
    private const val ID_CEDOLINO = 51001
    private const val ID_SERA = 51002
    private const val ID_VISITA = 51003
    private const val ID_VISITA_1 = 51004

    private fun ora(d: LocalDate, h: Int) = LocalDateTime.of(d, LocalTime.of(h, 0))
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun pi(ctx: Context, id: Int, titolo: String, testo: String, dest: String): PendingIntent =
        PendingIntent.getBroadcast(ctx, id,
            Intent(ctx, PromemoriaReceiver::class.java).setAction(ACTION)
                .putExtra("id", id).putExtra("titolo", titolo).putExtra("testo", testo).putExtra("dest", dest),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun programma(ctx: Context, id: Int, quando: Long, titolo: String, testo: String, dest: String) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        if (quando <= System.currentTimeMillis()) { am.cancel(pi(ctx, id, titolo, testo, dest)); return }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi(ctx, id, titolo, testo, dest))
    }

    private fun annulla(ctx: Context, id: Int) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pi(ctx, id, "", "", ""))
    }

    /** Rifà tutti gli allarmi degli avvisi: si chiama all'avvio, dopo il riavvio del telefono e dopo ogni modifica. */
    fun riprogramma(ctx: Context) {
        val fmt = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)
        val oggi = LocalDate.now()

        // scadenze welfare: 30 e 7 giorni prima, alle 9
        RichiesteWelfare.carica(ctx).forEach { r ->
            val base = BASE_WELFARE + (r.id % 1000).toInt() * 2
            if (r.fatta) { annulla(ctx, base); annulla(ctx, base + 1); return@forEach }
            val scad = RichiesteWelfare.scadenza(r)
            programma(ctx, base, ora(scad.minusDays(30), 9), "Welfare: scadenza tra 30 giorni",
                "${r.descrizione}: carica la richiesta sul portale entro ${fmt.format(scad)}.", "richieste")
            programma(ctx, base + 1, ora(scad.minusDays(7), 9), "Welfare: mancano 7 giorni",
                "${r.descrizione}: ultimo giorno ${fmt.format(scad)}.", "richieste")
        }

        // promemoria mensile del cedolino
        val giorno = Extra.giornoCedolino(ctx)
        if (giorno in 1..28) {
            var d = oggi.withDayOfMonth(giorno)
            if (!ora(d, 9).let { it > System.currentTimeMillis() }) d = d.plusMonths(1)
            programma(ctx, ID_CEDOLINO, ora(d, 9), "Cedolino del mese",
                "Controlla se è uscito il nuovo cedolino: tocca per scaricarlo.", "cedolini")
        } else annulla(ctx, ID_CEDOLINO)

        // sera prima del servizio
        val h = Extra.seraPrima(ctx)
        if (h in 0..23) {
            val dati = Archivio.caricaTutto(ctx)
            val prossimo = dati.servizi.sortedBy { it.turno.inizio }
                .firstOrNull { ora(it.turno.inizio.toLocalDate().minusDays(1), h) > System.currentTimeMillis() }
            if (prossimo != null) {
                val t = prossimo.turno
                val hm = DateTimeFormatter.ofPattern("HH:mm")
                programma(ctx, ID_SERA, ora(t.inizio.toLocalDate().minusDays(1), h), "Domani hai servizio",
                    "${fmt.format(t.inizio).replaceFirstChar { it.uppercase() }}: presentazione ${hm.format(t.inizio)}, fine ${hm.format(t.fine)}.",
                    "main")
            } else annulla(ctx, ID_SERA)
        } else annulla(ctx, ID_SERA)

        runCatching { abilitazioni(ctx) }
        runCatching { visitaMedica(ctx) }
        runCatching { tessere(ctx) }
    }

    private const val BASE_TESSERE = 54000

    /** Avvisi prima della scadenza delle tessere. Nella notifica non c'è il nome del titolare. */
    private fun tessere(ctx: Context) {
        val sp = ctx.getSharedPreferences("extra", Context.MODE_PRIVATE)
        for (i in 0 until sp.getInt("avvisi_tessere", 0) * 3) annulla(ctx, BASE_TESSERE + i)
        val f = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        val conScadenza = Tessere.elenco(ctx).filter { it.scadenza != null }
        sp.edit().putInt("avvisi_tessere", conScadenza.size).apply()
        conScadenza.forEachIndexed { n, t ->
            Abilitazioni.dateAvviso(t.scadenza!!).take(3).forEachIndexed { i, (quando, giorno) ->
                programma(ctx, BASE_TESSERE + n * 3 + i, ora(giorno, 9), "${t.tipo}: scade $quando",
                    "Scadenza: ${f.format(t.scadenza)}. Quando la rinnovi, aggiorna foto e data in Le mie tessere.", "tessere")
            }
        }
    }

    /** Avviso una settimana prima della visita al sanitario, e un secondo il giorno prima, alle 9. */
    private fun visitaMedica(ctx: Context) {
        val v = Archivio.caricaTutto(ctx).impostazioni.prossimaVisita
        if (v == null) { annulla(ctx, ID_VISITA); annulla(ctx, ID_VISITA_1); return }
        val fmt = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ITALIAN)
        programma(ctx, ID_VISITA, ora(VisitaMedica.giornoAvviso(v), 9), "Visita medica tra una settimana",
            "Visita al sanitario: ${fmt.format(v)}. Prepara i documenti.", "main")
        programma(ctx, ID_VISITA_1, ora(v.minusDays(1), 9), "Visita medica domani",
            "Visita al sanitario: ${fmt.format(v)}.", "main")
    }

    private const val BASE_ABILITAZIONI = 53000
    private const val ID_PATENTE = 52900

    /** Avvisi 2 mesi, 1 mese e 1 settimana prima della scadenza di patente B1 e tratte. */
    private fun abilitazioni(ctx: Context) {
        val dati = Archivio.caricaTutto(ctx)
        val imp = dati.impostazioni
        val f = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        val profilo = imp.profiloAttivo
        // patente B1: solo macchinista
        val patente = imp.scadenzaPatenteB1?.takeIf { profilo == Profilo.MACCHINISTA }
        if (patente == null) (0..2).forEach { annulla(ctx, ID_PATENTE + it) }
        else Abilitazioni.dateAvviso(patente).forEachIndexed { i, (quando, giorno) ->
            programma(ctx, ID_PATENTE + i, ora(giorno, 9), "Patente B1: scade $quando",
                "La patente B1 scade il ${f.format(patente)}. Quando la rinnovi, metti la nuova data in Abilitazioni.", "abilitazioni")
        }
        // tratte: capotreno e macchinista
        val sp = ctx.getSharedPreferences("extra", Context.MODE_PRIVATE)
        val prima = sp.getInt("avvisi_tratte", 0)
        for (i in 0 until prima * 3) annulla(ctx, BASE_ABILITAZIONI + i)
        if (profilo == Profilo.UFFICIO) { sp.edit().putInt("avvisi_tratte", 0).apply(); return }
        val adesso = LocalDateTime.now()
        val scelte = Abilitazioni.scelte(imp)
        val fonte = Percorsi.fonte(ctx)
        scelte.forEachIndexed { n, t ->
            val ultima = Abilitazioni.ultima(dati, t, adesso, fonte) ?: return@forEachIndexed
            val scad = Abilitazioni.scadenzaTratta(ultima)
            Abilitazioni.dateAvviso(scad).forEachIndexed { i, (quando, giorno) ->
                programma(ctx, BASE_ABILITAZIONI + n * 3 + i, ora(giorno, 9), "Tratta ${t.nome}: scade $quando",
                    "Abilitazione sulla tratta ${t.nome}: scade il ${f.format(scad)} se non la rifai. Ultima volta: ${f.format(ultima)}.",
                    "abilitazioni")
            }
        }
        sp.edit().putInt("avvisi_tratte", scelte.size).apply()
    }

    /** Mostra subito una notifica (usata anche dagli allarmi). */
    fun mostra(ctx: Context, id: Int, titolo: String, testo: String, dest: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CANALE, "Avvisi Ferromicon", NotificationManager.IMPORTANCE_DEFAULT))
        val classe = when (dest) {
            "cedolini" -> CedoliniActivity::class.java
            "richieste" -> WelfareRichiesteActivity::class.java
            "welfare" -> WelfareActivity::class.java
            "abilitazioni" -> AbilitazioniActivity::class.java
            "tessere" -> TessereActivity::class.java
            else -> MainActivity::class.java
        }
        val apri = PendingIntent.getActivity(ctx, id, Intent(ctx, classe), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(ctx, CANALE)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(titolo)
            .setContentText(testo)
            .setStyle(Notification.BigTextStyle().bigText(testo))
            .setContentIntent(apri)
            .setAutoCancel(true)
            .build()
        try { nm.notify(id, n) } catch (_: SecurityException) { }
    }

    fun daIntento(ctx: Context, i: Intent) {
        mostra(ctx, i.getIntExtra("id", 50000), i.getStringExtra("titolo") ?: "Ferromicon",
            i.getStringExtra("testo") ?: "", i.getStringExtra("dest") ?: "main")
        riprogramma(ctx)
    }
}
