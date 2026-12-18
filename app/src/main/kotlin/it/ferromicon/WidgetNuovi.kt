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
            val h = f.permessiRimanentiMinuti
            v.setTextViewText(R.id.w_nota, (if (h != 0) "Permessi in ore: restano ${if (h < 0) "-" else ""}${Riepilogo.ore(kotlin.math.abs(h).toLong())}. " else "") +
                "Controlla i saldi ufficiali con l'azienda.")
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

/** Widget "Badge" per l'ufficio: tocca entrata o uscita per memorizzare l'ora; mostra quando si può uscire e il cassetto ore. */
class WidgetBadge : AppWidgetProvider() {

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            AZIONE_ENTRATA, AZIONE_USCITA -> {
                runCatching {
                    if (Archivio.caricaTutto(ctx).impostazioni.profiloAttivo == Profilo.UFFICIO)
                        Archivio.timbra(ctx, intent.action == AZIONE_ENTRATA)
                }
                Widget.aggiornaTutti(ctx)
            }
            else -> super.onReceive(ctx, intent)
        }
    }

    override fun onUpdate(ctx: Context, gestore: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(ctx.packageName, R.layout.widget_badge)
        val dati = runCatching { Archivio.caricaTutto(ctx) }.getOrNull()
        v.setTextViewText(R.id.w_etichetta, "Badge · ufficio")
        if (dati == null || dati.impostazioni.profiloAttivo != Profilo.UFFICIO) {
            v.setTextViewText(R.id.w_titolo, "Solo ufficio")
            v.setTextViewText(R.id.w_dettaglio, "Questo widget è per il profilo ufficio.")
            v.setTextViewText(R.id.w_nota, "")
        } else if (dati.assenze.any { it.data == LocalDate.now() && it.tipo == TipoAssenza.PERMESSO }) {
            // Giorno di permesso retribuito: niente timbratura, niente pulsanti Badge.
            v.setTextViewText(R.id.w_titolo, "AG retribuita")
            v.setTextViewText(R.id.w_dettaglio, "Non devi timbrare")
            v.setTextViewText(R.id.w_nota, "Art. 42 p. 1 CCNL Attività Ferroviarie: vedi contratto.")
            v.setViewVisibility(R.id.w_entrata, View.GONE)
            v.setViewVisibility(R.id.w_uscita, View.GONE)
        } else {
            val s = Cassetto.stato(LocalDate.now(), java.time.LocalTime.now(), dati.timbrature, dati.impostazioni.ufficio)
            v.setTextViewText(R.id.w_titolo, s.titolo)
            v.setTextViewText(R.id.w_dettaglio, s.dettaglio)
            val sf = runCatching { Ferie.saldo(dati, LocalDate.now().year) }.getOrNull()
            val resto = sf?.takeIf { it.monteMinuti > 0 }?.let {
                " Permessi: restano ${if (it.permessiRimanentiMinuti < 0) "-" else ""}${Riepilogo.ore(kotlin.math.abs(it.permessiRimanentiMinuti).toLong())}."
            } ?: ""
            v.setTextViewText(R.id.w_nota, s.nota + resto)
        }
        v.setOnClickPendingIntent(R.id.w_entrata, azione(ctx, AZIONE_ENTRATA, 1))
        v.setOnClickPendingIntent(R.id.w_uscita, azione(ctx, AZIONE_USCITA, 2))
        apriApp(ctx, v)
        ids.forEach { gestore.updateAppWidget(it, v) }
    }

    private fun azione(ctx: Context, a: String, codice: Int) = PendingIntent.getBroadcast(
        ctx, codice, Intent(ctx, WidgetBadge::class.java).apply { action = a },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        const val AZIONE_ENTRATA = "it.ferromicon.BADGE_ENTRATA"
        const val AZIONE_USCITA = "it.ferromicon.BADGE_USCITA"
    }
}

/** Widget "Premio biglietti" (capotreno): biglietti emessi e premio del mese e dell'anno. */
class WidgetPremio : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, gestore: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(ctx.packageName, R.layout.widget_mese)
        v.setViewVisibility(R.id.w_barra, View.GONE)
        val oggi = LocalDate.now()
        val dati = runCatching { Archivio.caricaTutto(ctx) }.getOrNull()
        v.setTextViewText(R.id.w_etichetta, "Premio biglietti")
        if (dati == null || dati.impostazioni.profiloAttivo != Profilo.CAPOTRENO) {
            v.setTextViewText(R.id.w_titolo, "\u2014")
            v.setTextViewText(R.id.w_dettaglio, "Per il profilo capotreno.")
            v.setTextViewText(R.id.w_nota, "")
        } else {
            val m = Versamenti.totaliMese(dati.versamenti, java.time.YearMonth.from(oggi))
            val a = Versamenti.totaliAnno(dati.versamenti, oggi.year)
            v.setTextViewText(R.id.w_titolo, Competenze.euro(m.premio))
            v.setTextViewText(R.id.w_dettaglio,
                "Mese: ${m.numero} versamenti, emesso ${Competenze.euro(m.emesso)}\n" +
                    "Anno ${oggi.year}: emesso ${Competenze.euro(a.emesso)}, premio ${Competenze.euro(a.premio)}")
            v.setTextViewText(R.id.w_nota, "Importi inseriti da te: verifica sul cedolino.")
        }
        apriApp(ctx, v)
        ids.forEach { gestore.updateAppWidget(it, v) }
    }
}
