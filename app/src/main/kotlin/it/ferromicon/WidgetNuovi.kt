package it.ferromicon

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ORA = DateTimeFormatter.ofPattern("HH:mm")
private val GIORNO = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)

/** Widget "Prossimo treno": conto alla rovescia alla partenza del prossimo treno del turno. */
class WidgetTreno : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, gestore: AppWidgetManager, ids: IntArray) {
        val (v, partenza) = costruisci(ctx)
        ids.forEach { gestore.updateAppWidget(it, v) }
        programmaSveglia(ctx, partenza)
    }

    override fun onDisabled(ctx: Context) {
        (ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.cancel(intento(ctx))
    }

    private fun costruisci(ctx: Context): Pair<RemoteViews, LocalDateTime?> {
        val v = RemoteViews(ctx.packageName, R.layout.widget_treno)
        val adesso = LocalDateTime.now()
        val p = runCatching { WidgetDati.prossimo(Archivio.caricaTutto(ctx).servizi, adesso) }.getOrNull()
        if (p == null) {
            v.setTextViewText(R.id.w_etichetta, "Prossimo treno")
            v.setViewVisibility(R.id.w_conto, View.GONE)
            v.setViewVisibility(R.id.w_titolo, View.VISIBLE)
            v.setTextViewText(R.id.w_titolo, "Nessun treno")
            v.setTextViewText(R.id.w_dettaglio, "Non ci sono treni in programma.")
            v.setTextViewText(R.id.w_nota, "Controlla sempre il turno ufficiale.")
            apriApp(ctx, v)
            return v to null
        }
        val minuti = Duration.between(adesso, p.partenza).toMinutes()
        val quando = when (p.partenza.toLocalDate()) {
            adesso.toLocalDate() -> "oggi"
            adesso.toLocalDate().plusDays(1) -> "domani"
            else -> GIORNO.format(p.partenza)
        }
        val cosa = if (p.inizioServizio) "Inizio servizio" else if (p.vettura) "In vettura" else "Prossimo treno"
        v.setTextViewText(R.id.w_etichetta, "$cosa · $quando ${ORA.format(p.partenza)}")
        if (minuti in 0..719) {
            // Il conto alla rovescia scorre da solo, senza aggiornare il widget ogni minuto.
            v.setViewVisibility(R.id.w_conto, View.VISIBLE)
            v.setViewVisibility(R.id.w_titolo, View.GONE)
            v.setChronometerCountDown(R.id.w_conto, true)
            val fra = Duration.between(adesso, p.partenza).toMillis()
            v.setChronometer(R.id.w_conto, SystemClock.elapsedRealtime() + fra, null, true)
        } else {
            v.setViewVisibility(R.id.w_conto, View.GONE)
            v.setViewVisibility(R.id.w_titolo, View.VISIBLE)
            v.setTextViewText(R.id.w_titolo, "Tra ${minuti / 60} h")
        }
        val tratta = listOf(p.da, p.a).filter { it.isNotBlank() }.joinToString(" → ")
        v.setTextViewText(R.id.w_dettaglio,
            (if (p.numero.isNotBlank()) "Treno ${p.numero}" else "") +
                (if (p.numero.isNotBlank() && tratta.isNotEmpty()) " · " else "") + tratta)
        v.setTextViewText(R.id.w_nota, "Verifica sempre il turno e gli orari ufficiali.")
        apriApp(ctx, v)
        return v to p.partenza
    }

    private fun intento(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 4711,
        Intent(ctx, WidgetTreno::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS,
                AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, WidgetTreno::class.java)))
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Aggiorna il widget poco dopo la partenza, così passa al treno successivo. */
    private fun programmaSveglia(ctx: Context, partenza: LocalDateTime?) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        if (partenza == null) { am.cancel(intento(ctx)); return }
        val quando = partenza.plusMinutes(1).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        runCatching { am.set(AlarmManager.RTC, quando, intento(ctx)) }
    }
}

/** Widget "Ore lavorate": settimana, mese e anno. */
class WidgetOre : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, gestore: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(ctx.packageName, R.layout.widget_mese)
        v.setViewVisibility(R.id.w_barra, View.GONE)
        val oggi = LocalDate.now()
        val c = runCatching { Riepilogo.contatori(Archivio.caricaTutto(ctx), oggi, java.time.YearMonth.from(oggi)) }.getOrNull()
        v.setTextViewText(R.id.w_etichetta, "Ore lavorate")
        if (c == null) {
            v.setTextViewText(R.id.w_titolo, "—")
            v.setTextViewText(R.id.w_dettaglio, "Apri l'app per caricare i dati.")
            v.setTextViewText(R.id.w_nota, "")
        } else {
            v.setTextViewText(R.id.w_titolo, "Settimana ${Riepilogo.ore(c.settimana)}")
            v.setTextViewText(R.id.w_dettaglio, "Mese ${Riepilogo.ore(c.mese)} · Anno ${Riepilogo.ore(c.anno)}")
            v.setTextViewText(R.id.w_nota, "Servizi e assenze. Verifica sul cedolino ufficiale.")
        }
        apriApp(ctx, v)
        ids.forEach { gestore.updateAppWidget(it, v) }
    }
}

/** Widget "Ferie e permessi": usati, programmati e ancora da usare nell'anno. */
class WidgetFerie : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, gestore: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(ctx.packageName, R.layout.widget_mese)
        v.setViewVisibility(R.id.w_barra, View.GONE)
        val oggi = LocalDate.now()
        val f = runCatching { WidgetDati.ferie(Archivio.caricaTutto(ctx), oggi) }.getOrNull()
        v.setTextViewText(R.id.w_etichetta, "Ferie e permessi ${oggi.year}")
        if (f == null) {
            v.setTextViewText(R.id.w_titolo, "—")
            v.setTextViewText(R.id.w_dettaglio, "Apri l'app per caricare i dati.")
            v.setTextViewText(R.id.w_nota, "")
        } else {
            v.setTextViewText(R.id.w_titolo, "Ferie da usare ${f.ferieDaProgrammare}")
            v.setTextViewText(R.id.w_dettaglio,
                "Ferie: usate ${f.ferieUsate} · programmate ${f.ferieProgrammate}\n" +
                    "Permessi: usati ${f.permessiUsati} · programmati ${f.permessiProgrammati} · da usare ${f.permessiDaUsare}")
            v.setTextViewText(R.id.w_nota, "Controlla i saldi ufficiali con l'azienda.")
        }
        apriApp(ctx, v)
        ids.forEach { gestore.updateAppWidget(it, v) }
    }
}

/** Widget "Prossimi 7 giorni": turno, ferie o riposo di ogni giorno. */
class WidgetSettimana : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, gestore: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(ctx.packageName, R.layout.widget_settimana)
        val righe = runCatching { WidgetDati.settimana(Archivio.caricaTutto(ctx), LocalDate.now()) }.getOrNull()
        v.setTextViewText(R.id.w_etichetta, "Prossimi 7 giorni")
        v.setTextViewText(R.id.w_dettaglio, righe?.joinToString("\n") ?: "Apri l'app per caricare i dati.")
        apriApp(ctx, v)
        ids.forEach { gestore.updateAppWidget(it, v) }
    }
}
