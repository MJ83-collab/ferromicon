package it.ferromicon

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Eventi dell'agenda scritti nel calendario del telefono (e quindi in Google Calendar, se l'account è sincronizzato). */
object CalendarioTelefono {

    class Voce(val id: Long, val nome: String, val conto: String)

    fun permessi(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
            ctx.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Calendari su cui si può scrivere. */
    fun calendari(ctx: Context): List<Voce> {
        val lista = ArrayList<Voce>()
        val proiezione = arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME)
        ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proiezione,
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
            arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()), null)?.use { c ->
            while (c.moveToNext()) lista += Voce(c.getLong(0), c.getString(1) ?: "Calendario", c.getString(2) ?: "")
        }
        return lista
    }

    private fun uriApp(id: Long) = "ferromicon://evento/$id"

    /** Toglie gli eventi creati da Ferromicon. */
    fun rimuovi(ctx: Context): Int = ctx.contentResolver.delete(
        CalendarContract.Events.CONTENT_URI, "${CalendarContract.Events.CUSTOM_APP_PACKAGE} = ?", arrayOf(ctx.packageName))

    private const val PREFS = "calendario"
    private const val NOME_LOCALE = "Ferromicon"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun automatico(ctx: Context) = prefs(ctx).getBoolean("auto", false)

    fun calendarioScelto(ctx: Context) = prefs(ctx).getLong("calendarioId", -1L)

    fun impostaAutomatico(ctx: Context, acceso: Boolean, calendario: Long, opzioni: OpzioniCalendario) {
        prefs(ctx).edit().putBoolean("auto", acceso).putLong("calendarioId", calendario)
            .putBoolean("servizi", opzioni.servizi).putBoolean("riposi", opzioni.riposi)
            .putBoolean("ferie", opzioni.ferie).putBoolean("altre", opzioni.altre).apply()
    }

    /** Le scelte per l'aggiornamento automatico. Malattia e altre assenze restano fuori finché non le accendi. */
    fun opzioniAutomatiche(ctx: Context) = prefs(ctx).let {
        OpzioniCalendario(it.getBoolean("servizi", true), it.getBoolean("riposi", true),
            it.getBoolean("ferie", true), it.getBoolean("altre", false))
    }

    /** Se l'aggiornamento automatico è acceso, porta il calendario in pari con l'agenda. */
    fun aggiornaSeAttivo(ctx: Context) {
        val app = ctx.applicationContext
        if (!automatico(app) || !permessi(app)) return
        val calendario = calendarioScelto(app)
        if (calendari(app).none { it.id == calendario }) return
        sincronizza(app, calendario, Archivio.caricaTutto(app), opzioniAutomatiche(app))
    }

    /** Crea (una sola volta) il calendario «Ferromicon» che resta solo su questo telefono. */
    fun creaCalendarioLocale(ctx: Context): Long {
        calendari(ctx).firstOrNull { it.nome == NOME_LOCALE && it.conto == NOME_LOCALE }?.let { return it.id }
        val uri = CalendarContract.Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, NOME_LOCALE)
            .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
        val valori = ContentValues().apply {
            put(CalendarContract.Calendars.ACCOUNT_NAME, NOME_LOCALE)
            put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(CalendarContract.Calendars.NAME, NOME_LOCALE)
            put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, NOME_LOCALE)
            put(CalendarContract.Calendars.CALENDAR_COLOR, 0xFF00695C.toInt())
            put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER)
            put(CalendarContract.Calendars.OWNER_ACCOUNT, NOME_LOCALE)
            put(CalendarContract.Calendars.CALENDAR_TIME_ZONE, "Europe/Rome")
            put(CalendarContract.Calendars.SYNC_EVENTS, 1)
            put(CalendarContract.Calendars.VISIBLE, 1)
        }
        val nuovo = ctx.contentResolver.insert(uri, valori) ?: error("il telefono non permette di crearlo")
        return ContentUris.parseId(nuovo)
    }

    /** Gli eventi di Ferromicon già nel calendario. */
    private fun presenti(ctx: Context): List<Pair<Long, EventoCalendario>> {
        val lista = ArrayList<Pair<Long, EventoCalendario>>()
        ctx.contentResolver.query(CalendarContract.Events.CONTENT_URI,
            arrayOf(CalendarContract.Events._ID, CalendarContract.Events.CALENDAR_ID, CalendarContract.Events.TITLE, CalendarContract.Events.DESCRIPTION, CalendarContract.Events.DTSTART, CalendarContract.Events.DTEND, CalendarContract.Events.ALL_DAY, CalendarContract.Events.CUSTOM_APP_URI),
            "${CalendarContract.Events.CUSTOM_APP_PACKAGE} = ? AND ${CalendarContract.Events.DELETED} = 0", arrayOf(ctx.packageName), null)?.use { c ->
            while (c.moveToNext()) lista += c.getLong(0) to EventoCalendario(c.getLong(1), c.getString(2) ?: "",
                c.getString(3) ?: "", c.getLong(4), c.getLong(5), c.getInt(6) == 1, c.getString(7) ?: "")
        }
        return lista
    }

    private fun eventi(calendario: Long, completi: Dati, opzioni: OpzioniCalendario): List<EventoCalendario> {
        val dati = opzioni.applica(UfficioFuturo.completa(completi, LocalDate.now()))
        val roma = ZoneId.of("Europe/Rome")
        val ora = DateTimeFormatter.ofPattern("HH:mm")
        val servizi = dati.servizi.map { s ->
            EventoCalendario(calendario, (if (s.origineTurno.isNotEmpty()) s.origineTurno + " " else "Servizio ") +
                "${ora.format(s.turno.inizio)}–${ora.format(s.turno.fine)}", s.note,
                s.turno.inizio.atZone(roma).toInstant().toEpochMilli(),
                s.turno.fine.atZone(roma).toInstant().toEpochMilli(), false, uriApp(s.id))
        }
        val assenze = dati.assenze.map { a ->
            EventoCalendario(calendario, a.tipo.simbolo + " " + a.tipo.etichetta, a.note,
                a.data.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                a.data.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), true, uriApp(a.id))
        }
        return servizi + assenze
    }

    /** Porta il calendario in pari con l'agenda. Restituisce quanti eventi di Ferromicon ci sono alla fine. */
    @Synchronized
    fun sincronizza(ctx: Context, calendario: Long, completi: Dati, opzioni: OpzioniCalendario): Int {
        val voluti = eventi(calendario, completi, opzioni)
        val modifiche = AllineaCalendario.differenze(presenti(ctx), voluti)
        fun evento(id: Long) = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)
        modifiche.daCancellare.forEach { ctx.contentResolver.delete(evento(it), null, null) }
        modifiche.daRicollegare.forEach { (id, link) ->
            ctx.contentResolver.update(evento(id), ContentValues().apply {
                put(CalendarContract.Events.CUSTOM_APP_PACKAGE, ctx.packageName); put(CalendarContract.Events.CUSTOM_APP_URI, link)
            }, null, null)
        }
        var falliti = 0
        modifiche.daInserire.forEach { v ->
            val valori = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, v.calendario)
                put(CalendarContract.Events.TITLE, v.titolo)
                put(CalendarContract.Events.DESCRIPTION, v.descrizione)
                put(CalendarContract.Events.DTSTART, v.inizio)
                put(CalendarContract.Events.DTEND, v.fine)
                put(CalendarContract.Events.ALL_DAY, if (v.tuttoIlGiorno) 1 else 0)
                put(CalendarContract.Events.EVENT_TIMEZONE, if (v.tuttoIlGiorno) "UTC" else "Europe/Rome")
                put(CalendarContract.Events.CUSTOM_APP_PACKAGE, ctx.packageName)
                put(CalendarContract.Events.CUSTOM_APP_URI, v.collegamento)
            }
            if (ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, valori) == null) falliti++
        }
        return voluti.size - falliti
    }
}

/** Sincronizzazione dell'agenda col calendario del telefono. */
class CalendarioTelefonoActivity : Activity() {

    private lateinit var contenuto: LinearLayout
    private var voci: List<CalendarioTelefono.Voce> = emptyList()
    private var scelta: Spinner? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Calendario del telefono"
        contenuto = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        setContentView(ScrollView(this).apply { addView(contenuto) })
        mostra()
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post { Stile.rifinisci(window.decorView) }
    }

    private fun testo(t: String, size: Float = 14f) = TextView(this).apply {
        text = t; textSize = size; setTextColor(Stile.testo); setPadding(0, dp(6), 0, dp(6))
    }

    private fun mostra() {
        contenuto.removeAllViews()
        contenuto.addView(testo("Scrive servizi, riposi e ferie dell'agenda (a tua scelta) nel calendario che scegli. " +
            "Se è un calendario Google, compare anche in Google Calendar e sugli altri tuoi dispositivi. " +
            "Gli eventi creati da Ferromicon si riconoscono e si aggiornano a ogni sincronizzazione senza toccare gli altri."))
        if (!CalendarioTelefono.permessi(this)) {
            contenuto.addView(Button(this).apply {
                text = "Consenti l'accesso al calendario"
                setOnClickListener {
                    requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR), 51)
                }
            })
            Stile.rifinisci(contenuto)
            return
        }
        voci = CalendarioTelefono.calendari(this)
        if (voci.isEmpty()) {
            contenuto.addView(testo("Non trovo calendari su cui scrivere. Aggiungi un account Google al telefono o apri prima l'app Calendario."))
            return
        }
        contenuto.addView(testo("Calendario di destinazione", 16f))
        scelta = Spinner(this).apply {
            adapter = ArrayAdapter(this@CalendarioTelefonoActivity, android.R.layout.simple_spinner_dropdown_item,
                voci.map { if (it.conto.isNotEmpty() && it.conto != it.nome) "${it.nome} (${it.conto})" else it.nome })
        }
        contenuto.addView(scelta)
        val attuale = voci.indexOfFirst { it.id == CalendarioTelefono.calendarioScelto(this) }
            .takeIf { it >= 0 } ?: voci.indexOfFirst { it.nome.equals("Ferromicon", ignoreCase = true) }
        if (attuale >= 0) scelta?.setSelection(attuale)
        sezioneAutomatica()
        contenuto.addView(testo("Aggiornamento a mano", 16f))
        contenuto.addView(Button(this).apply {
            text = "Sincronizza ora"
            setOnClickListener { sincronizza() }
        })
        contenuto.addView(Button(this).apply {
            text = "Rimuovi gli eventi di Ferromicon"
            setOnClickListener {
                AlertDialog.Builder(this@CalendarioTelefonoActivity)
                    .setMessage("Tolgo dal calendario del telefono tutti gli eventi creati da Ferromicon? L'agenda dell'app non cambia.")
                    .setPositiveButton("Rimuovi") { _, _ ->
                        CalendarioTelefono.impostaAutomatico(this@CalendarioTelefonoActivity, false,
                            CalendarioTelefono.calendarioScelto(this@CalendarioTelefonoActivity),
                            CalendarioTelefono.opzioniAutomatiche(this@CalendarioTelefonoActivity))
                        val n = runCatching { CalendarioTelefono.rimuovi(this@CalendarioTelefonoActivity) }.getOrDefault(0)
                        Toast.makeText(this@CalendarioTelefonoActivity, "$n eventi rimossi", Toast.LENGTH_SHORT).show()
                        mostra()
                    }.setNegativeButton("Annulla", null).show()
            }
        })
        Stile.rifinisci(contenuto)
    }

    private fun sezioneAutomatica() {
        contenuto.addView(testo("Calendario «Ferromicon» sempre aggiornato", 16f))
        contenuto.addView(testo("Se lo accendi, ogni modifica dell'agenda arriva da sola nel calendario scelto sopra: " +
            "servizi passati, presenti e futuri. Se sei in ufficio: lunedì–venerdì al lavoro, sabato e domenica riposo; " +
            "con i turni in terza vale il ciclo. I giorni che non si conoscono restano vuoti."))
        val scelte = CalendarioTelefono.opzioniAutomatiche(this)
        fun casella(nome: String, accesa: Boolean) = CheckBox(this).apply {
            text = nome; isChecked = accesa; setTextColor(Stile.testo); contenuto.addView(this)
        }
        val servizi = casella("Servizi (turni)", scelte.servizi)
        val riposi = casella("Riposi", scelte.riposi)
        val ferie = casella("Ferie e permessi", scelte.ferie)
        val altre = casella("Malattia, disponibilità e altre assenze", scelte.altre)
        val acceso = casella("Tieni aggiornato il calendario", CalendarioTelefono.automatico(this))
        contenuto.addView(Button(this).apply {
            text = "Salva la scelta"
            setOnClickListener {
                val voce = voci.getOrNull(scelta?.selectedItemPosition ?: 0) ?: return@setOnClickListener
                val c = this@CalendarioTelefonoActivity
                CalendarioTelefono.impostaAutomatico(c, acceso.isChecked, voce.id,
                    OpzioniCalendario(servizi.isChecked, riposi.isChecked, ferie.isChecked, altre.isChecked))
                Thread {
                    val esito = runCatching { CalendarioTelefono.aggiornaSeAttivo(c.applicationContext) }
                    runOnUiThread {
                        Toast.makeText(c, when {
                            esito.isFailure -> "Aggiornamento non riuscito: ${esito.exceptionOrNull()?.message}"
                            acceso.isChecked -> "Calendario «${voce.nome}» aggiornato"
                            else -> "Aggiornamento automatico spento"
                        }, Toast.LENGTH_LONG).show()
                    }
                }.start()
            }
        })
        contenuto.addView(testo("Per vederlo anche in Google Calendar sul computer: apri calendar.google.com, " +
            "a sinistra tocca + accanto ad «Altri calendari», poi «Crea nuovo calendario», chiamalo Ferromicon. " +
            "Sul telefono attivane la sincronizzazione in Google Calendar, poi sceglilo qui sopra.", 13f))
        if (voci.none { it.nome.equals("Ferromicon", ignoreCase = true) }) contenuto.addView(Button(this).apply {
            text = "Crea un calendario Ferromicon solo sul telefono"
            setOnClickListener {
                runCatching { CalendarioTelefono.creaCalendarioLocale(this@CalendarioTelefonoActivity) }
                    .onSuccess { mostra() }
                    .onFailure { Toast.makeText(this@CalendarioTelefonoActivity, "Non creato: ${it.message}", Toast.LENGTH_LONG).show() }
            }
        })
    }

    private fun sincronizza() {
        val voce = voci.getOrNull(scelta?.selectedItemPosition ?: 0) ?: return
        ScegliContenuto.mostra(this, "Cosa sincronizzare", "Sincronizza") { opzioni ->
            val dati = Archivio.caricaTutto(this)
            val n = runCatching { CalendarioTelefono.sincronizza(this, voce.id, dati, opzioni) }
            n.onSuccess {
                // Se l'automatico è acceso resta sulle sue scelte, sul calendario appena usato.
                CalendarioTelefono.impostaAutomatico(this, CalendarioTelefono.automatico(this), voce.id,
                    CalendarioTelefono.opzioniAutomatiche(this))
            }
            Toast.makeText(this, n.fold({ "$it eventi scritti in ${voce.nome}" }, { "Sincronizzazione non riuscita: ${it.message}" }),
                Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 51) mostra()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
