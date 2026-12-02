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

/** Avvisi di Ferromicon: scadenze ALMA, promemoria del cedolino, sera prima del servizio, nuova circolare. */
object Avvisi {
    const val ACTION = "it.ferromicon.AVVISO"
    private const val CANALE = "avvisi_ferromicon"
    private const val BASE_ALMA = 52000
    private const val ID_CEDOLINO = 51001
    private const val ID_SERA = 51002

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

        // scadenze ALMA: 30 e 7 giorni prima, alle 9
        RichiesteAlma.carica(ctx).forEach { r ->
            val base = BASE_ALMA + (r.id % 1000).toInt() * 2
            if (r.fatta) { annulla(ctx, base); annulla(ctx, base + 1); return@forEach }
            val scad = RichiesteAlma.scadenza(r)
            programma(ctx, base, ora(scad.minusDays(30), 9), "ALMA: scadenza tra 30 giorni",
                "${r.descrizione}: carica la richiesta su oneCARE entro ${fmt.format(scad)}.", "richieste")
            programma(ctx, base + 1, ora(scad.minusDays(7), 9), "ALMA: mancano 7 giorni",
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
    }

    /** Mostra subito una notifica (usata anche dagli allarmi). */
    fun mostra(ctx: Context, id: Int, titolo: String, testo: String, dest: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CANALE, "Avvisi Ferromicon", NotificationManager.IMPORTANCE_DEFAULT))
        val classe = when (dest) {
            "cedolini" -> CedoliniActivity::class.java
            "richieste" -> AlmaRichiesteActivity::class.java
            "alma" -> AlmaActivity::class.java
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
