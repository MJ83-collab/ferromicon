package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * Cedolini e CU: si caricano i PDF dal telefono o dal PC, l'app li legge sul telefono (nulla esce dal telefono),
 * mostra il riepilogo per anno, il dettaglio di ogni mese e confronta le voci con la stima.
 */
class CedoliniActivity : Activity() {

    private lateinit var contenuto: LinearLayout
    private lateinit var stato: TextView
    private lateinit var barra: ProgressBar
    private lateinit var btnImporta: Button
    private var inCorso = false
    private var bloccato = false
    private var inAttesa: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Cedolini e CU"
        val radice = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        radice.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(0, if (android.os.Build.VERSION.SDK_INT >= 30) insets.getInsets(android.view.WindowInsets.Type.statusBars()).top else insets.systemWindowInsetTop, 0, if (android.os.Build.VERSION.SDK_INT >= 30)
                insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom else 0)
            insets
        }
        contenuto = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
        }
        radice.addView(ScrollView(this).apply { addView(contenuto) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(radice)
        // Dalla scelta del profilo iniziale: si apre subito la scelta del PDF
        if (savedInstanceState == null && Blocco.attivo(this)) {
            bloccato = Blocco.richiedi(this, RICHIESTA_BLOCCO)
        }
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_PRIMO, false)) {
            azioneIniziale { scegliFile() }
        }
        // Dallo scaricatore: si leggono subito i PDF appena salvati
        if (savedInstanceState == null) intent.getStringExtra(EXTRA_FILE)?.let { u ->
            intent.removeExtra(EXTRA_FILE)
            azioneIniziale { importa(listOf(Uri.parse(u))) }
        }
        val cartellaScaricata = intent.getStringExtra(EXTRA_CARTELLA)
        if (savedInstanceState == null && cartellaScaricata != null) {
            intent.removeExtra(EXTRA_CARTELLA)
            azioneIniziale { importaCartella(Uri.parse(cartellaScaricata)) }
        }
    }

    /** Se i cedolini sono bloccati, l'azione parte solo dopo lo sblocco. */
    private fun azioneIniziale(f: () -> Unit) {
        if (bloccato) { val prima = inAttesa; inAttesa = { prima?.invoke(); f() } }
        else window.decorView.post { f() }
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post { Stile.rifinisci(window.decorView) }
        if (!bloccato) mostra()
    }

    /** Prima di aprire il portale Trenord mostra le avvertenze; si prosegue solo con "Ho capito". */
    private fun conDisclaimer(prosegui: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle("Prima di continuare")
            .setMessage(
                "Il portale Trenord si apre dentro Ferromicon, ma Ferromicon non è un'app Trenord ufficiale.\n\n" +
                "• Accedi con il tuo account aziendale. Ferromicon non vede e non salva la tua password.\n" +
                "• I PDF scaricati restano sul telefono, nella cartella che scegli. Ferromicon non li invia a nessuno.\n" +
                "• La pagina del portale può cambiare: in quel caso lo scaricamento può smettere di funzionare.\n" +
                "• Usa l'app solo per i tuoi documenti.")
            .setPositiveButton("Ho capito, continua") { _, _ -> prosegui() }
            .setNegativeButton("Annulla", null)
            .show()
    }

    /** Apre nel browser del telefono la pagina Trenord da cui si scaricano i cedolini. */
    private fun apriSitoTrenord() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SITO_TRENORD)))
        } catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(this, "Nessun browser trovato sul telefono", Toast.LENGTH_LONG).show()
        }
    }

    // ---------- schermata ----------

    private fun mostra() {
        contenuto.removeAllViews()
        val dati = Archivio.caricaTutto(this)

        contenuto.addView(testo("Scarica da solo tutti i cedolini e le CU dal portale Trenord in una cartella a tua scelta. " +
            "Fai tu il login; poi l'app fa il resto.", 13f, Stile.secondario))
        contenuto.addView(Button(this).apply {
            text = "Scarica i tuoi cedolini e CU"
            setOnClickListener {
                conDisclaimer { startActivity(Intent(this@CedoliniActivity, ScaricaCedoliniActivity::class.java)) }
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        contenuto.addView(Button(this).apply {
            text = "Apri il sito nel browser"
            textSize = 12f
            setOnClickListener { conDisclaimer { apriSitoTrenord() } }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        contenuto.addView(testo("I PDF restano sul telefono: l'app li legge qui, senza inviarli da nessuna parte. " +
            "Con il primo pulsante leggi in un colpo solo tutti i cedolini e le CU di una cartella, " +
            "comprese le sottocartelle.", 13f, Stile.secondario))
        btnImporta = Button(this).apply {
            text = "Carica tutti i PDF da una cartella"
            setOnClickListener { caricaDaCartella() }
        }
        contenuto.addView(btnImporta, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        contenuto.addView(Button(this).apply {
            text = "Carica singoli file PDF"
            textSize = 12f
            setOnClickListener { scegliFile() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        barra = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { visibility = View.GONE }
        contenuto.addView(barra)
        stato = testo("", 13f, Stile.secondario).also { contenuto.addView(it) }

        if (dati.cedolini.isEmpty() && dati.certificazioniUniche.isEmpty()) {
            contenuto.addView(titolo("Ancora niente"))
            contenuto.addView(scheda().apply {
                addView(testo("Tocca \"Carica\" e scegli uno o più cedolini (o CU) in PDF dal telefono o dalla memoria. " +
                    "L'app ricava netto, imposte, voci e ore di straordinario di ogni mese, e controlla che le somme tornino.", 15f, Stile.testo))
            })
            return
        }

        contenuto.addView(Button(this).apply {
            text = "Usa questi dati per la stima del netto"
            setOnClickListener { proponiDatiFiscali(dati) }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        val ultimoConDati = dati.cedolini.filter { !it.anagrafica.vuota }
            .maxWithOrNull(compareBy<Cedolino>({ it.anno ?: 0 }, { it.mese ?: 0 }))
        if (ultimoConDati != null) {
            contenuto.addView(Button(this).apply {
                text = "Imposta profilo e dati personali dal cedolino"
                setOnClickListener { proponiProfilo(ultimoConDati.anagrafica) }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        }

        contenuto.addView(Button(this).apply {
            text = "Apri il Registro: grafici, voci, TFR, straordinario"
            setOnClickListener { startActivity(Intent(this@CedoliniActivity, RegistroActivity::class.java)) }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val ordinati = dati.cedolini.filter { it.anno != null && it.mese != null }
            .sortedWith(compareBy({ it.anno }, { it.mese }))
        if (ordinati.size >= 2) {
            contenuto.addView(titolo("Netto mese per mese"))
            contenuto.addView(GraficoNetto(this, ordinati.filter { it.ordinario }.takeLast(24)
                .map { "${ConfrontoCedolini.nomeMese(it).take(3)} ${it.anno}" to (it.netto ?: 0.0) }))
            contenuto.addView(Button(this).apply {
                text = "Confronta due mesi"
                setOnClickListener { sceltaConfronto(ordinati) }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
            contenuto.addView(Button(this).apply {
                text = "Controlla variazioni anomale"
                setOnClickListener {
                    val a = ConfrontoCedolini.anomalie(ordinati)
                    AlertDialog.Builder(this@CedoliniActivity)
                        .setTitle("Variazioni da controllare")
                        .setMessage(if (a.isEmpty()) "Non ho trovato niente di strano." else a.joinToString("\n\n"))
                        .setPositiveButton("OK", null).show()
                }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        }
        if (ordinati.isNotEmpty()) {
            contenuto.addView(Button(this).apply {
                text = "Esporta in Excel (CSV)"
                setOnClickListener {
                    startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "text/csv"
                        putExtra(Intent.EXTRA_TITLE, "cedolini_ferromicon.csv")
                    }, RICHIESTA_CSV)
                }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        }

        // riepilogo per anno, dal più recente
        val anni = (dati.cedolini.mapNotNull { it.anno } + dati.certificazioniUniche.mapNotNull { it.anno }).toSet().sortedDescending()
        anni.forEach { anno ->
            val delAnno = dati.cedolini.filter { it.anno == anno }
            contenuto.addView(titolo(anno.toString()))
            val card = scheda()
            contenuto.addView(card, LinearLayout.LayoutParams(-1, -2))

            if (delAnno.isNotEmpty()) {
                val ordinari = delAnno.filter { it.ordinario }
                val lordo = delAnno.sumOf { it.lordo }
                val netto = delAnno.sumOf { it.netto ?: 0.0 }
                val trattenute = delAnno.sumOf { it.trattenute }
                val straord = delAnno.flatMap { it.voci }.filter { Regex("STRAOR", RegexOption.IGNORE_CASE).containsMatchIn(it.descrizione) }
                card.addView(testo("${ordinari.size} cedolini mensili" +
                    (if (delAnno.size > ordinari.size) " + ${delAnno.size - ordinari.size} mensilità aggiuntive" else ""), 13f, Stile.secondario))
                card.addView(testo("Lordo ${euro(lordo)}  ·  Netto ${euro(netto)}", 16f, Stile.testo, true))
                card.addView(testo("Trattenute ${euro(trattenute)}", 14f, Stile.testo))
                if (straord.isNotEmpty()) card.addView(testo(
                    "Straordinario: ${ore(straord.sumOf { it.param ?: 0.0 })} ore · ${euro(straord.sumOf { it.competenza ?: 0.0 })} lordi",
                    14f, Stile.testo))
                card.addView(riga())
                delAnno.forEach { c -> card.addView(rigaMese(c, dati)) }
                card.addView(Button(this).apply {
                    text = "Condividi il riepilogo $anno"
                    textSize = 12f
                    setOnClickListener {
                        val t = buildString {
                            appendLine("Riepilogo $anno")
                            appendLine("Cedolini: ${delAnno.size}")
                            appendLine("Lordo: ${euro(lordo)}")
                            appendLine("Netto: ${euro(netto)}")
                            appendLine("Trattenute: ${euro(trattenute)}")
                            if (straord.isNotEmpty()) appendLine("Straordinario: ${ore(straord.sumOf { it.param ?: 0.0 })} ore, ${euro(straord.sumOf { it.competenza ?: 0.0 })} lordi")
                        }
                        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Riepilogo $anno")
                            putExtra(Intent.EXTRA_TEXT, t)
                        }, "Condividi il riepilogo"))
                    }
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
            }
            dati.certificazioniUniche.firstOrNull { it.anno == anno }?.let { cu ->
                if (delAnno.isNotEmpty()) card.addView(riga())
                card.addView(testo("CU ${cu.annoCu ?: ""}: reddito ${cu.reddito?.let { euro(it) } ?: "non letto"}" +
                    (cu.numeri["ritenuteIrpef"]?.let { " · IRPEF trattenuta ${euro(it)}" } ?: ""), 14f, Stile.testo))
                cu.numeri["totDetrazioni"]?.let { card.addView(testo("Detrazioni ${euro(it)}", 13f, Stile.secondario)) }
            }
        }

        contenuto.addView(Button(this).apply {
            text = "Cancella cedolini e CU dal telefono"
            setOnClickListener {
                AlertDialog.Builder(this@CedoliniActivity)
                    .setMessage("Cancellare tutti i cedolini e le CU importati? I servizi e le assenze non vengono toccati.")
                    .setPositiveButton("Cancella") { _, _ -> Archivio.eliminaCedolini(this@CedoliniActivity); mostra() }
                    .setNegativeButton("Annulla", null)
                    .show()
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
    }

    private fun sceltaConfronto(lista: List<Cedolino>) {
        val nomi = lista.map { "${ConfrontoCedolini.nomeMese(it)} ${it.anno}" + if (it.ordinario) "" else " (aggiuntiva)" }
        val a = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@CedoliniActivity, android.R.layout.simple_spinner_dropdown_item, nomi)
            setSelection((nomi.size - 2).coerceAtLeast(0))
        }
        val b = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@CedoliniActivity, android.R.layout.simple_spinner_dropdown_item, nomi)
            setSelection(nomi.size - 1)
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0)
            addView(testo("Primo mese", 13f, Stile.secondario)); addView(a)
            addView(testo("Secondo mese", 13f, Stile.secondario)); addView(b)
        }
        AlertDialog.Builder(this).setTitle("Confronta due mesi").setView(col)
            .setPositiveButton("Confronta") { _, _ ->
                AlertDialog.Builder(this).setTitle("Differenze")
                    .setMessage(ConfrontoCedolini.confronta(lista[a.selectedItemPosition], lista[b.selectedItemPosition]))
                    .setPositiveButton("Chiudi", null).show()
            }
            .setNegativeButton("Annulla", null).show()
    }

    private fun scriviCsv(uri: Uri) {
        try {
            val csv = CedoliniCsv.crea(Archivio.caricaTutto(this).cedolini)
            contentResolver.openOutputStream(uri)?.use { o ->
                o.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                o.write(csv.toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(this, "File salvato. Aprilo con Excel.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Non sono riuscito a salvare il file.", Toast.LENGTH_LONG).show()
        }
    }

    private fun rigaMese(c: Cedolino, dati: Dati): View {
        val mese = c.mese
        val nome = when {
            mese == null -> "Mese ?"
            mese in 1..12 -> Month.of(mese).getDisplayName(TextStyle.FULL_STANDALONE, Locale.ITALIAN)
                .replaceFirstChar { it.titlecase(Locale.ITALIAN) }
            mese == 13 -> "Tredicesima"
            else -> "Mensilità aggiuntiva ($mese)"
        }
        return TextView(this).apply {
            text = "${if (c.controlloOk) "✅" else "⚠️"} $nome   netto ${c.netto?.let { euro(it) } ?: "—"}"
            textSize = 16f
            setTextColor(Stile.testo)
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener { dettaglio(c, dati) }
        }
    }

    private fun dettaglio(c: Cedolino, dati: Dati) {
        val t = StringBuilder()
        t.appendLine("Netto ${c.netto?.let { euro(it) } ?: "non letto"}")
        t.appendLine("Lordo ${euro(c.lordo)} · Trattenute ${euro(c.trattenute)}")
        val imposte = listOf("inps" to "INPS", "irpef" to "IRPEF", "tassSep" to "Tass. separata", "fondi" to "Fondi")
            .mapNotNull { (k, n) -> c.n(k)?.let { "$n ${euro(it)}" } }
        if (imposte.isNotEmpty()) t.appendLine(imposte.joinToString(" · "))
        if (c.livello.isNotBlank()) t.appendLine("Livello ${c.livello}" + if (c.profilo.isNotBlank()) " · ${c.profilo}" else "")
        t.appendLine()
        if (c.controlloOk) t.appendLine("✅ Le somme delle voci tornano con i totali e con il netto.")
        else t.appendLine("⚠️ Le somme non tornano: voci ${euro(c.sommaCompetenze)} competenze e ${euro(c.sommaTrattenute)} " +
            "trattenute, totali stampati ${c.n("totCompetenze")?.let { euro(it) } ?: "?"} e ${c.n("totTrattenute")?.let { euro(it) } ?: "?"}. " +
            "Qualche voce potrebbe non essere stata letta.")
        t.appendLine()
        t.appendLine("Voci:")
        c.voci.forEach { v ->
            val valore = v.competenza?.let { "+" + euro(it) } ?: v.trattenuta?.let { "−" + euro(it) } ?: ""
            val parametro = v.param?.let { " (${ore(it)})" } ?: ""
            t.appendLine("${v.codice} ${v.descrizione}$parametro  $valore".trim())
        }
        // confronto con la stima dell'app (indicativo: le variabili spesso sono pagate nel mese dopo)
        val anno = c.anno
        val mese = c.mese
        if (anno != null && mese != null && mese in 1..12) {
            val ym = YearMonth.of(anno, mese)
            val stimaMese = Competenze.stimaMese(dati, ym).totale
            val stimaPrec = Competenze.stimaMese(dati, ym.minusMonths(1)).totale
            if (stimaMese > 0 || stimaPrec > 0) {
                val variabili = c.voci.filter {
                    Regex("STRAOR|INDENN|INCENT|DIARIA|NOTT|FEST|RISERV|SCORT|COND", RegexOption.IGNORE_CASE)
                        .containsMatchIn(it.descrizione)
                }.sumOf { it.competenza ?: 0.0 }
                t.appendLine()
                t.appendLine("Confronto indicativo con l'app:")
                t.appendLine("  voci variabili in busta ${euro(variabili)}")
                t.appendLine("  stima dell'app: mese precedente ${euro(stimaPrec)}, stesso mese ${euro(stimaMese)}")
            }
        }
        AlertDialog.Builder(this)
            .setTitle(c.periodoTesto.ifBlank { "Cedolino" })
            .setView(ScrollView(this).apply {
                addView(TextView(this@CedoliniActivity).apply {
                    text = t.toString(); textSize = 14f; setTextColor(Stile.testo)
                    setPadding(dp(20), dp(8), dp(20), dp(8))
                })
            })
            .setPositiveButton("Chiudi", null)
            .show()
    }

    /** Propone di impostare profilo, livello, CID, assunzione e ferie con i dati letti dal cedolino. */
    private fun proponiProfilo(a: AnagraficaCedolino) {
        val righe = a.descrizione()
        if (righe.isEmpty()) {
            Toast.makeText(this, "Nel cedolino non ho trovato dati personali", Toast.LENGTH_LONG).show()
            return
        }
        val attuale = Archivio.caricaTutto(this).impostazioni
        val cambia = a.profilo != null && attuale.profilo != null && a.profilo != attuale.profilo
        AlertDialog.Builder(this)
            .setTitle("Dati letti dal cedolino")
            .setMessage(righe.joinToString("\n") { "• $it" } +
                (if (cambia) "\n\nAttenzione: ora nelle Impostazioni hai ${attuale.profilo?.etichetta.orEmpty()}." else "") +
                "\n\nImposto regole, limiti e parametri di conseguenza? Puoi cambiarli quando vuoi dalle Impostazioni.")
            .setPositiveButton("Imposta") { _, _ ->
                val nuove = a.applica(Archivio.caricaTutto(this).impostazioni)
                Archivio.salvaImpostazioni(this, nuove)
                getPreferences(MODE_PRIVATE).edit().putInt("configurato", 1).apply()
                Toast.makeText(this, "Impostazioni aggiornate", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("No", null)
            .show()
    }

    private fun proponiDatiFiscali(dati: Dati) {
        val p = DatiFiscali.daCedolini(dati.cedolini, dati.certificazioniUniche)
        if (p == null || (p.reddito == null && p.inpsPct == null && p.addComunalePct == null)) {
            Toast.makeText(this, "Servono almeno un cedolino o una CU letti bene", Toast.LENGTH_LONG).show()
            return
        }
        val msg = buildString {
            p.reddito?.let { appendLine("Reddito imponibile ${p.anno}: ${euro(it)} (${p.fonteReddito})") }
            p.inpsPct?.let { appendLine("INPS a carico del lavoratore: ${"%.2f".format(it)}%") }
            p.addComunalePct?.let { appendLine("Addizionale comunale: ${"%.2f".format(it)}%") }
            append("\nUsare questi valori per la stima del netto? Puoi sempre cambiarli nelle Impostazioni.")
        }
        AlertDialog.Builder(this)
            .setTitle("Dati per la stima del netto")
            .setMessage(msg)
            .setPositiveButton("Usa") { _, _ ->
                val imp = dati.impostazioni
                Archivio.salvaImpostazioni(this, imp.copy(
                    redditoAnnuo = p.reddito ?: imp.redditoAnnuo,
                    inpsPct = p.inpsPct ?: imp.inpsPct,
                    addComunalePct = p.addComunalePct ?: imp.addComunalePct
                ))
                Toast.makeText(this, "Impostazioni aggiornate", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    // ---------- importazione ----------

    private fun scegliFile() {
        if (inCorso) return
        val intento = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/pdf"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        startActivityForResult(intento, RICHIESTA_PDF)
    }

    /** Legge tutti i PDF di una cartella (e sottocartelle): usa quella dello scaricamento o ne fa scegliere un'altra. */
    private fun caricaDaCartella() {
        if (inCorso) return
        val salvata = getSharedPreferences("scarico_cedolini", MODE_PRIVATE).getString("albero", null)
            ?.let { Uri.parse(it) }
            ?.takeIf { u -> contentResolver.persistedUriPermissions.any { it.uri == u && it.isReadPermission } }
        if (salvata == null) { scegliCartellaPdf(null); return }
        AlertDialog.Builder(this)
            .setTitle("Carica dalla cartella")
            .setMessage("Leggo tutti i PDF della cartella dello scaricamento e delle sue sottocartelle?")
            .setPositiveButton("Sì, carica") { _, _ -> importaCartella(salvata) }
            .setNeutralButton("Scegli un'altra cartella") { _, _ -> scegliCartellaPdf(salvata) }
            .setNegativeButton("Rileggi tutto") { _, _ ->
                // Dopo un aggiornamento con correzioni: rilegge anche i file già letti e sostituisce i dati dello stesso mese o anno.
                AlertDialog.Builder(this)
                    .setTitle("Rileggere tutto?")
                    .setMessage("Rileggo anche i PDF già letti: cedolini e CU dello stesso mese o anno vengono sostituiti con la lettura corretta. Prima faccio una copia di sicurezza.")
                    .setPositiveButton("Rileggi") { _, _ ->
                        Archivio.copiaDiSicurezza(this)
                        importaCartella(salvata, tutto = true)
                    }
                    .setNegativeButton("Annulla", null)
                    .show()
            }
            .show()
    }

    private fun scegliCartellaPdf(iniziale: Uri?) {
        val intento = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        if (iniziale != null) intento.putExtra(DocumentsContract.EXTRA_INITIAL_URI, iniziale)
        startActivityForResult(intento, RICHIESTA_CARTELLA_PDF)
    }

    private fun importaCartella(albero: Uri, tutto: Boolean = false) {
        if (inCorso) return
        inCorso = true
        barra.visibility = View.VISIBLE
        barra.isIndeterminate = true
        stato.text = "Cerco i PDF nella cartella e nelle sottocartelle…"
        Thread {
            val tutti = try { ElencoPdf.dalCartella(this, albero) } catch (e: Exception) { emptyList() }
            // Solo i nuovi: i file con il nome dello scaricatore già letti in passato si saltano.
            val dati = Archivio.caricaTutto(this)
            val mesiLetti = dati.cedolini.map { it.anno to it.mese }.toSet()
            val cuLette = dati.certificazioniUniche.mapNotNull { it.annoCu }.toSet()
            val uris = tutti.filter { u ->
                if (tutto) return@filter true
                val nome = nomeFile(u)
                val cedolino = Regex("Cedolino_(\\d{4})_(\\d{2})").find(nome)
                val cu = Regex("^CU_(\\d{4})").find(nome)
                when {
                    cedolino != null -> (cedolino.groupValues[1].toInt() to cedolino.groupValues[2].toInt()) !in mesiLetti
                    cu != null -> cu.groupValues[1].toInt() !in cuLette
                    else -> true
                }
            }
            val saltati = tutti.size - uris.size
            runOnUiThread {
                inCorso = false
                barra.isIndeterminate = false
                if (tutti.isEmpty()) {
                    barra.visibility = View.GONE
                    stato.text = "Nessun PDF trovato in questa cartella."
                } else if (uris.isEmpty()) {
                    barra.visibility = View.GONE
                    stato.text = "Niente di nuovo: tutti i $saltati file della cartella sono già stati letti."
                } else importa(uris, saltati)
            }
        }.start()
    }

    @Deprecated("API di sistema semplice, senza librerie aggiuntive")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == RICHIESTA_BLOCCO) {
            if (resultCode == RESULT_OK) {
                bloccato = false
                mostra()
                inAttesa?.let { f -> inAttesa = null; window.decorView.post { f() } }
            } else finish()
            return
        }
        if (requestCode == RICHIESTA_CSV && resultCode == RESULT_OK) {
            data?.data?.let { scriviCsv(it) }
            return
        }
        if (requestCode == RICHIESTA_CARTELLA_PDF && resultCode == RESULT_OK) {
            data?.data?.let { importaCartella(it) }
            return
        }
        if (requestCode != RICHIESTA_PDF || resultCode != RESULT_OK || data == null) return
        val uris = mutableListOf<Uri>()
        data.clipData?.let { c -> for (i in 0 until c.itemCount) uris += c.getItemAt(i).uri }
        data.data?.let { if (it !in uris) uris += it }
        if (uris.isNotEmpty()) importa(uris)
    }

    private class Esito(val cedolini: MutableList<Cedolino> = mutableListOf(),
                        val cu: MutableList<CertificazioneUnica> = mutableListOf(),
                        val errori: MutableList<String> = mutableListOf(),
                        val dubbi: MutableList<String> = mutableListOf(),
                        var ignorati: Int = 0,
                        var saltati: Int = 0,
                        var diagnosi: String? = null)

    private fun importa(uris: List<Uri>, saltati: Int = 0) {
        inCorso = true
        btnImporta.isEnabled = false
        barra.visibility = View.VISIBLE
        barra.max = uris.size
        barra.progress = 0
        stato.text = "Leggo i file…"
        Thread {
            val esito = Esito(saltati = saltati)
            var giaSalvatiC = 0
            var giaSalvatiU = 0
            uris.forEachIndexed { i, uri ->
                val nome = nomeFile(uri)
                try {
                    val pagine = PdfTesto.pagine(this, uri)
                    if (CuParser.èCu(pagine)) {
                        val cu = CuParser.parse(pagine, nome)
                        if (cu.valida) esito.cu += cu else {
                            esito.dubbi += "$nome (CU: reddito non trovato)"
                            if (esito.diagnosi == null) esito.diagnosi = PdfTesto.diagnostica(pagine, nome)
                        }
                    } else {
                        var c = CedolinoParser.parse(pagine, nome)
                        var lette = pagine
                        if (c.voci.isEmpty()) {
                            // Riga intera in un blocco solo: rileggo il PDF separando le colonne.
                            val divise = PdfTesto.pagine(this, uri, dividi = true)
                            val c2 = CedolinoParser.parse(divise, nome)
                            if (c2.voci.isNotEmpty()) { c = c2; lette = divise }
                        }
                        val sembraCedolino = lette.any { pg -> pg.any { p ->
                            p.str.contains("Stipendio di") || p.str.contains("VAL.FIGURAT") || p.str.contains("EMOLUMENTI") } }
                        if (c.voci.isEmpty() && !sembraCedolino) {
                            esito.ignorati++   // non è un cedolino né una CU: PDF estraneo nella cartella
                        } else if (c.anno == null || c.mese == null || c.voci.isEmpty()) {
                            esito.errori += "$nome (${motivo(lette, c)})"
                            if (esito.diagnosi == null) esito.diagnosi = PdfTesto.diagnostica(lette, nome)
                        } else {
                            esito.cedolini += c
                            if (!c.controlloOk) {
                                esito.dubbi += "$nome (le somme non tornano)"
                                if (esito.diagnosi == null) esito.diagnosi = PdfTesto.diagnostica(lette, nome)
                            }
                        }
                    }
                } catch (e: Exception) {
                    esito.errori += "$nome (${e.javaClass.simpleName}: ${e.message ?: "errore"})"
                }
                // salvataggio a pezzi: se l'app viene chiusa a metà, quello già letto resta
                if ((i + 1) % 10 == 0 && (esito.cedolini.size > giaSalvatiC || esito.cu.size > giaSalvatiU)) {
                    Archivio.aggiungiCedolini(this, esito.cedolini.drop(giaSalvatiC), esito.cu.drop(giaSalvatiU))
                    giaSalvatiC = esito.cedolini.size
                    giaSalvatiU = esito.cu.size
                }
                runOnUiThread { barra.progress = i + 1; stato.text = "Letti ${i + 1} file su ${uris.size}…" }
            }
            if (esito.cedolini.size > giaSalvatiC || esito.cu.size > giaSalvatiU)
                Archivio.aggiungiCedolini(this, esito.cedolini.drop(giaSalvatiC), esito.cu.drop(giaSalvatiU))
            runOnUiThread {
                inCorso = false
                mostra()
                riepilogoImportazione(uris.size, esito)
            }
        }.start()
    }

    /** Perché un cedolino non è stato letto: testo estratto dal PDF e campi mancanti. */
    private fun motivo(pagine: List<List<Pezzo>>, c: Cedolino): String {
        val parti = mutableListOf("testo estratto: ${pagine.sumOf { it.size }} elementi su ${pagine.size} pagine")
        if (c.anno == null) parti += "anno non trovato"
        if (c.mese == null) parti += "mese non trovato"
        if (c.voci.isEmpty()) parti += "nessuna voce"
        return parti.joinToString(" · ")
    }

    private fun riepilogoImportazione(totale: Int, e: Esito) {
        val m = buildString {
            appendLine("Su $totale file: ${e.cedolini.size} cedolini e ${e.cu.size} CU letti.")
            if (e.saltati > 0) appendLine("${e.saltati} file già letti in precedenza: saltati.")
            if (e.ignorati > 0) appendLine("${e.ignorati} PDF ignorati: non sono cedolini né CU.")
            if (e.dubbi.isNotEmpty()) appendLine("\nDa controllare:\n" + e.dubbi.joinToString("\n") { "• $it" })
            if (e.errori.isNotEmpty()) appendLine("\nNon letti:\n" + e.errori.joinToString("\n") { "• $it" })
        }
        // il risultato resta anche scritto sullo schermo, sotto la barra
        stato.text = m.trim()
        if (!vivo()) return
        val dialogo = AlertDialog.Builder(this)
            .setTitle("Importazione finita")
            .setMessage(m)
            .setPositiveButton("OK", null)
        val ultimo = e.cedolini.filter { !it.anagrafica.vuota }
            .maxWithOrNull(compareBy<Cedolino>({ it.anno ?: 0 }, { it.mese ?: 0 }))
        if (ultimo != null) dialogo.setOnDismissListener { proponiProfilo(ultimo.anagrafica) }
        e.diagnosi?.let { dettagli ->
            dialogo.setNeutralButton("Invia i dettagli") { _, _ ->
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Ferromicon - lettura PDF")
                    putExtra(Intent.EXTRA_TEXT,
                        "Attenzione: questo testo contiene i dati del documento. Invialo solo se vuoi.\n\n$dettagli")
                }, "Invia i dettagli"))
            }
        }
        dialogo.show()
    }

    private fun nomeFile(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0) ?: "documento.pdf"
            }
        } catch (e: Exception) {
            // si usa il nome di riserva
        }
        return uri.lastPathSegment ?: "documento.pdf"
    }

    // ---------- piccoli pezzi di grafica ----------

    private fun euro(v: Double) = String.format(Locale.ITALIAN, "%,.2f €", v)
    private fun ore(v: Double) = String.format(Locale.ITALIAN, "%.1f h", v).replace(",0 h", " h")

    private fun testo(t: String, dimensione: Float, colore: Int, grassetto: Boolean = false) = TextView(this).apply {
        text = t; textSize = dimensione; setTextColor(colore)
        setPadding(0, dp(2), 0, dp(2))
        if (grassetto) setTypeface(typeface, Typeface.BOLD)
    }

    private fun titolo(t: String) = TextView(this).apply {
        val sp = SpannableString("▶ $t")
        sp.setSpan(ForegroundColorSpan(Stile.primario), 0, 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        text = sp
        textSize = 17f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Stile.testo)
        setPadding(dp(4), dp(18), 0, dp(6))
    }

    private fun scheda() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = Stile.scheda()
        setPadding(dp(14), dp(10), dp(14), dp(10))
    }

    private fun riga() = View(this).apply {
        setBackgroundColor(Stile.linea)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
            topMargin = dp(6); bottomMargin = dp(2)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_FILE = "file_pdf"
        const val EXTRA_PRIMO = "primo_cedolino"
        const val EXTRA_CARTELLA = "cartella_scaricata"
        private const val RICHIESTA_PDF = 31
        private const val RICHIESTA_CARTELLA_PDF = 32
        private const val RICHIESTA_BLOCCO = 33
        private const val RICHIESTA_CSV = 34
        private const val SITO_TRENORD = "https://trenord.sharepoint.com/"
    }
}
