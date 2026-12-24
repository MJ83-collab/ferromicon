package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Assenze: conteggi dell'anno, regole d'uso e limiti per ogni tipo, con le fonti ufficiali.
 * Per il congedo parentale: import della domanda INPS (PDF) in agenda e incrocio con i cedolini.
 */
class AssenzeActivity : Activity() {

    companion object {
        const val EXTRA_FILE = "file"
        private const val RICHIESTA_PDF = 7301
        private val GMA = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    }

    private lateinit var col: LinearLayout
    private var anno = LocalDate.now().year

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = if (intent.getBooleanExtra("soloParentali", false)) "Congedo parentale" else "Assenze: conteggi e regole"
        anno = savedInstanceState?.getInt("anno") ?: anno
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(24)) }
        setContentView(ScrollView(this).apply { addView(col) })
        Archivio.parentaliAutomatici(this, DiarioArchivio.elenco(this))
        disegna()
        if (savedInstanceState == null) intent.getStringExtra(EXTRA_FILE)?.let { leggiDomanda(Uri.parse(it)) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("anno", anno)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun testo(s: String, size: Float = 14f, grassetto: Boolean = false, colore: Int = Stile.testo) = TextView(this).apply {
        text = s; textSize = size; setTextColor(colore); setPadding(0, dp(3), 0, dp(3))
        if (grassetto) setTypeface(typeface, Typeface.BOLD)
    }
    private fun pulsante(s: String, azione: () -> Unit) = Button(this).apply { text = s; isAllCaps = false; setOnClickListener { azione() } }

    private fun disegna() {
        col.removeAllViews()
        val dati = Archivio.caricaTutto(this)

        col.addView(testo(RegoleAssenze.AVVISO, 12f, colore = Stile.secondario))
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(pulsante("◀") { anno--; disegna() })
            addView(testo("Anno $anno", 18f, true).apply { gravity = android.view.Gravity.CENTER },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(pulsante("▶") { anno++; disegna() })
        })

        val soloParentali = intent.getBooleanExtra("soloParentali", false)
        RegoleAssenze.SCHEDE.filter { !soloParentali || TipoAssenza.PARENTALE in it.tipi }.forEach { s ->
            col.addView(testo(s.titolo, 17f, true).apply { setPadding(0, dp(18), 0, dp(4)) })
            RegoleAssenze.righe(s, dati.assenze, anno, dati.impostazioni).forEach { r ->
                col.addView(testo(r, 14f, colore = if (r.startsWith("⚠️")) Stile.primario else Stile.testo))
            }
            if (TipoAssenza.PARENTALE in s.tipi) parentali(dati)
            col.addView(pulsante("Regole d'uso e limiti") { mostraRegole(s) })
        }
    }

    /** Parte del congedo parentale: import della domanda, periodi in agenda, confronto con i cedolini. */
    private fun parentali(dati: Dati) {
        figli(dati)
        col.addView(pulsante("Importa parentali da file (PDF o TXT)") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "text/plain"))
            }, RICHIESTA_PDF)
        })
        col.addView(pulsante("Incolla il testo dei parentali") { incolla() })
        val periodi = RegoleAssenze.periodi(dati.assenze, TipoAssenza.PARENTALE).filter { it.first.year == anno || it.second.year == anno }
        if (periodi.isNotEmpty()) {
            col.addView(testo("Periodi in agenda nel $anno:", 13f, true))
            periodi.forEach { (da, a) ->
                val nota = dati.assenze.firstOrNull { it.tipo == TipoAssenza.PARENTALE && it.data == da }?.note.orEmpty()
                col.addView(testo("• " + (if (da == a) da.format(GMA) else "${da.format(GMA)} – ${a.format(GMA)}") +
                    (if (nota.isNotBlank()) "  ($nota)" else ""), 13f))
            }
        }
        col.addView(pulsante("Confronta con i cedolini") { confrontaCedolini(dati) })
    }

    /** Figli, limiti e residui: il congedo si conta figlio per figlio, su tutti gli anni. */
    private fun figli(dati: Dati) {
        val imp = dati.impostazioni
        val parentali = ConteggioParentali.calcola(dati, DiarioArchivio.elenco(this))
        col.addView(testo("I tuoi figli", 15f, true).apply { setPadding(0, dp(10), 0, dp(3)) })
        col.addView(pulsante("Sei: " + (imp.ruoloGenitore?.etichetta ?: "scegli")) {
            val ruoli = RuoloGenitore.values()
            AlertDialog.Builder(this).setTitle("Rispetto ai figli sei")
                .setItems(ruoli.map { it.etichetta }.toTypedArray()) { _, k ->
                    Archivio.salvaImpostazioni(this, Archivio.caricaTutto(this).impostazioni.copy(ruoloGenitore = ruoli[k])); disegna()
                }.show()
        })
        imp.figli.sortedBy { it.nascita }.forEach { f ->
            val ruolo = imp.ruoloGenitore
            col.addView(testo(if (ruolo == null) "${CongedoFigli.nome(f)}: scegli sopra se sei padre, madre o genitore solo."
                else CongedoFigli.riga(f, CongedoFigli.stato(f, imp.figli, parentali.assenze, ruolo, LocalDate.now()))))
            col.addView(pulsante("Modifica ${CongedoFigli.nome(f)}") { modificaFiglio(f) })
        }
        if (parentali.riposi.isNotEmpty()) col.addView(testo("Contati anche ${parentali.riposi.size} riposi dentro i periodi.", 13f))
        parentali.avvisi.forEach { col.addView(testo("⚠️ $it", 13f)) }
        col.addView(pulsante("Aggiungi figlio") { modificaFiglio(null) })
        val liberi = CongedoFigli.daAssegnare(imp.figli, dati.assenze)
        if (liberi.isNotEmpty()) {
            col.addView(testo("Giorni da assegnare: tocca un periodo.", 13f, true))
            RegoleAssenze.periodi(liberi, TipoAssenza.PARENTALE).forEach { (da, a) ->
                col.addView(pulsante("${da.format(GMA)} – ${a.format(GMA)}") {
                    val elenco = imp.figli.sortedBy { it.nascita }
                    AlertDialog.Builder(this).setTitle("Per quale figlio?")
                        .setItems(elenco.map { CongedoFigli.nome(it) }.toTypedArray()) { _, k ->
                            Archivio.assegnaParentali(this, da, a, elenco[k].id); disegna()
                        }.show()
                })
            }
        }
    }

    private fun modificaFiglio(f: Figlio?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8)) }
        fun campo(etichetta: String, valore: String, numero: Boolean) = EditText(this).apply {
            box.addView(testo(etichetta, 13f))
            if (numero) inputType = InputType.TYPE_CLASS_NUMBER
            setText(valore); box.addView(this)
        }
        val nome = campo("Nome (facoltativo)", f?.nome.orEmpty(), false)
        var nascita = f?.nascita
        box.addView(testo("Data di nascita", 13f))
        lateinit var data: Button
        data = pulsante(nascita?.format(GMA) ?: "Scegli la data") {
            val d = nascita ?: LocalDate.now()
            DatePickerDialog(this, { _, y, m, g ->
                nascita = LocalDate.of(y, m + 1, g); data.text = nascita!!.format(GMA)
            }, d.year, d.monthValue - 1, d.dayOfMonth).show()
        }
        box.addView(data)
        val prima = campo("Tuoi giorni già usati e NON in agenda", (f?.usatiPrima ?: 0).toString(), true)
        val altro = campo("Giorni usati dall'altro genitore", (f?.usatiAltroGenitore ?: 0).toString(), true)
        var ultimo = f?.ultimoGiorno
        box.addView(testo("Ultimo giorno di parentale preso (facoltativo)", 13f))
        lateinit var dataUltimo: Button
        dataUltimo = pulsante(ultimo?.format(GMA) ?: "Non indicato") {
            val d = ultimo ?: LocalDate.now()
            DatePickerDialog(this, { _, y, m, g ->
                ultimo = LocalDate.of(y, m + 1, g); dataUltimo.text = ultimo!!.format(GMA)
            }, d.year, d.monthValue - 1, d.dayOfMonth).show()
        }
        box.addView(dataUltimo)

        val finestra = AlertDialog.Builder(this).setTitle(if (f == null) "Nuovo figlio" else "Modifica figlio")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Salva") { _, _ ->
                val n = nascita
                if (n == null) Toast.makeText(this, "Manca la data di nascita: non ho salvato.", Toast.LENGTH_LONG).show()
                else {
                    val nuovo = Figlio(f?.id ?: System.currentTimeMillis(), nome.text.toString().trim(), n,
                        prima.text.toString().toIntOrNull() ?: 0, altro.text.toString().toIntOrNull() ?: 0, ultimo)
                    val imp = Archivio.caricaTutto(this).impostazioni
                    Archivio.salvaImpostazioni(this, imp.copy(figli = imp.figli.filter { it.id != nuovo.id } + nuovo))
                    disegna()
                }
            }
            .setNegativeButton("Annulla", null)
        if (f != null) finestra.setNeutralButton("Elimina") { _, _ ->
            AlertDialog.Builder(this).setTitle("Elimino ${CongedoFigli.nome(f)}?").setMessage("I giorni in agenda restano.")
                .setPositiveButton("Elimina") { _, _ ->
                    val imp = Archivio.caricaTutto(this).impostazioni
                    Archivio.salvaImpostazioni(this, imp.copy(figli = imp.figli.filter { it.id != f.id })); disegna()
                }.setNegativeButton("Annulla", null).show()
        }
        finestra.show()
    }

    private fun mostraRegole(s: RegoleAssenze.Scheda) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8)) }
        box.addView(testo("Legge", 15f, true))
        s.legge.forEach { box.addView(testo("• $it")) }
        box.addView(testo("Contratto", 15f, true).apply { setPadding(0, dp(10), 0, dp(3)) })
        s.contratto.forEach { box.addView(testo("• $it")) }
        if (s.fonti.isNotEmpty()) {
            box.addView(testo("Fonti ufficiali (controllate il ${RegoleAssenze.CONTROLLATE})", 15f, true).apply { setPadding(0, dp(10), 0, dp(3)) })
            s.fonti.forEach { f ->
                box.addView(pulsante(f.nome) {
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(f.url))) } catch (_: Exception) {
                        Toast.makeText(this, "Nessun browser per aprire il link.", Toast.LENGTH_SHORT).show()
                    }
                })
            }
        }
        box.addView(testo("Le regole del contratto vengono dalla Guida dell'app: verifica sul testo del CCNL e degli accordi aziendali.", 12f, colore = Stile.secondario))
        AlertDialog.Builder(this).setTitle(s.titolo).setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Chiudi", null).show()
    }

    @Deprecated("API di sistema semplice, senza librerie aggiuntive")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == RICHIESTA_PDF && resultCode == RESULT_OK && uri != null) leggiDomanda(uri)
    }

    private fun incolla() {
        val campo = EditText(this).apply { minLines = 6; maxLines = 12; hint = "Incolla qui l'elenco o la domanda INPS" }
        AlertDialog.Builder(this).setTitle("Incolla il testo").setView(campo)
            .setPositiveButton("Leggi") { _, _ -> registra(campo.text.toString()) }
            .setNegativeButton("Annulla", null).show()
    }

    /** Legge il PDF o il TXT in un thread a parte. */
    private fun leggiDomanda(uri: Uri) {
        val attesa = AlertDialog.Builder(this).setTitle("Leggo il file").setMessage("Un attimo…").setCancelable(false).show()
        Thread {
            val testo = try {
                val byte = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                if (String(byte.copyOf(minOf(byte.size, 5)), Charsets.ISO_8859_1) == "%PDF-") {
                    if (!PdfPronto.fatto) { PDFBoxResourceLoader.init(applicationContext); PdfPronto.fatto = true }
                    PDDocument.load(byte.inputStream(), MemoryUsageSetting.setupTempFileOnly()).use { PDFTextStripper().getText(it) }
                } else String(byte, Charsets.UTF_8)
            } catch (e: Throwable) { "" }
            runOnUiThread {
                runCatching { attesa.dismiss() }
                if (!isFinishing && !isDestroyed) registra(testo)
            }
        }.start()
    }

    /** Mette subito in agenda i periodi trovati; le correzioni si fanno a mano. */
    private fun registra(testo: String) {
        val periodi = ImportaParentali.leggi(testo.replace("\r", ""))
        if (periodi.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Nessun parentale trovato")
                .setMessage("Va bene la domanda INPS o l'elenco delle richieste, come testo o PDF con testo (non una foto).")
                .setPositiveButton("OK", null).show()
            return
        }
        Archivio.copiaDiSicurezza(this)
        val esito = ImportaParentali.applica(Archivio.caricaTutto(this), periodi, System.currentTimeMillis(), LocalDateTime.now())
        Archivio.salvaTutto(this, esito.dati)
        anno = periodi.maxOf { it.a }.year
        disegna()
        AlertDialog.Builder(this).setTitle("${esito.giorniNuovi} giorni parentali aggiunti")
            .setMessage(esito.righe.joinToString("\n") + "\n\nControlla l'agenda: se un giorno è sbagliato correggilo a mano.")
            .setPositiveButton("OK", null).show()
    }

    private fun confrontaCedolini(dati: Dati) {
        val esito = ConteggioParentali.calcola(dati, DiarioArchivio.elenco(this))
        val mesi = ParentaliCedolini.confronta(esito.assenze, dati.cedolini)
        val msg = if (mesi.isEmpty()) {
            if (dati.cedolini.isEmpty()) "Non ci sono cedolini caricati. Caricali da Strumenti › Cedolini e CU."
            else "Nessun giorno parentale in agenda e nessuna voce di congedo parentale trovata nei cedolini."
        } else buildString {
            mesi.forEach { m ->
                val r = esito.riposi.count { java.time.YearMonth.from(it) == m.mese }
                append("${Registro.nome(m.mese.monthValue)} ${m.mese.year}: ${m.giorniAgenda} giorni parentali" +
                    (if (r > 0) " (di cui $r riposi nel periodo)" else ""))
                if (m.voci.isEmpty()) appendLine(" · nessuna voce nei cedolini di questo mese e del successivo")
                else {
                    appendLine()
                    m.voci.forEach { r ->
                        val q = r.voce.param ?: r.voce.valFig
                        appendLine("   cedolino ${Registro.breve(r.cedolino.monthValue)} ${r.cedolino.year}: «${r.voce.descrizione}»" +
                            (q?.let { " quantità ${"%.2f".format(it)}" } ?: ""))
                    }
                }
            }
            appendLine()
            append("Le voci si cercano per parole chiave (parentale, congedo, astensione facoltativa). La quantità può essere in giorni o in ore, secondo il cedolino: controlla tu.")
        }
        AlertDialog.Builder(this).setTitle("Parentali e cedolini").setMessage(msg).setPositiveButton("Chiudi", null).show()
    }
}
