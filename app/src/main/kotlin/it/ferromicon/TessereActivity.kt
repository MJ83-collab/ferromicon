package it.ferromicon

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.Dialog
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Le mie tessere: CLC, free pass, patente, fronte e retro. Si apre solo con impronta o PIN del telefono,
 * si richiude quando si esce e non si può fotografare lo schermo.
 */
class TessereActivity : Activity() {

    private lateinit var col: LinearLayout
    private var sbloccato = false
    private var chiesto = false
    /** Vero mentre è aperta la fotocamera o la scelta di un file: al ritorno non si richiede lo sblocco. */
    private var fuori = false
    private var idFoto = 0L
    private var retroFoto = false
    private var daSalvare: ByteArray? = null
    private var aperta: Dialog? = null
    private val scatto get() = File(filesDir, "tessera-scatto.jpg")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        title = "Le mie tessere"
        idFoto = savedInstanceState?.getLong("idFoto") ?: 0L
        retroFoto = savedInstanceState?.getBoolean("retroFoto") ?: false
        if (savedInstanceState == null) scatto.delete()
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(24)) }
        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("idFoto", idFoto)
        outState.putBoolean("retroFoto", retroFoto)
    }

    override fun onResume() {
        super.onResume()
        fuori = false
        if (sbloccato) disegna() else if (!chiesto) chiediSblocco()
    }

    override fun onStop() {
        super.onStop()
        if (fuori || chiesto) return
        sbloccato = false
        aperta?.dismiss()
        aperta = null
        col.removeAllViews()
    }

    private fun chiediSblocco() {
        if (Blocco.richiedi(this, SBLOCCO, "Le mie tessere")) { chiesto = true; return }
        col.removeAllViews()
        col.addView(testo("Per usare le tessere serve un blocco schermo", 17f, true))
        col.addView(testo("Imposta un PIN, una sequenza o l'impronta nelle Impostazioni del telefono (Sicurezza), poi torna qui."))
    }

    // ---------- schermata ----------

    private fun disegna() {
        col.removeAllViews()
        val tessere = try { Tessere.elenco(this) } catch (e: Exception) {
            col.addView(testo("Non riesco ad aprire le tessere", 17f, true))
            col.addView(testo("La chiave del telefono non le riconosce più. Può succedere dopo un ripristino del telefono. " +
                "Puoi cancellarle e rifarle, o riprenderle da un file protetto."))
            col.addView(pulsante("Cancella e ricomincia") {
                conferma("Cancello tutte le tessere?", "Le foto salvate nell'app non si recuperano.", "Cancella") { Tessere.azzera(this); disegna() }
            })
            return
        }
        col.addView(testo("Copia comoda: non sostituisce l'originale. Porta la tessera vera finché l'azienda e, per la patente, " +
            "ANSFISA non accettano la versione digitale.", 13f, colore = Stile.secondario).apply {
            background = Stile.arrotondato(Stile.primarioChiaro, 12); setPadding(dp(14), dp(10), dp(14), dp(10))
        })
        if (tessere.isEmpty()) col.addView(testo("Non ci sono ancora tessere.", 15f).apply { setPadding(0, dp(16), 0, dp(8)) })
        tessere.forEach { col.addView(scheda(it), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }) }
        col.addView(pulsante("Aggiungi tessera") { modulo(null) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        backup(tessere.isNotEmpty())
    }

    private fun scheda(t: Tessera) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = Stile.scheda()
        setPadding(dp(14), dp(12), dp(14), dp(12))
        addView(testo(t.tipo, 17f, true))
        if (t.titolare.isNotBlank()) addView(testo(t.titolare, 15f))
        t.scadenza?.let { s ->
            val giorni = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), s)
            val (riga, colore) = when {
                giorni < 0 -> "Scaduta il ${s.format(GMA)}" to Stile.errore
                giorni <= 60 -> "Scade il ${s.format(GMA)} (tra $giorni giorni)" to Stile.attenzione
                else -> "Scade il ${s.format(GMA)}" to Stile.secondario
            }
            addView(testo(riga, 14f, colore = colore))
        }
        if (t.nota.isNotBlank()) addView(testo(t.nota, 13f, colore = Stile.secondario))
        val lati = LinearLayout(this@TessereActivity)
        listOf(false, true).forEach { retro ->
            lati.addView(lato(t, retro), LinearLayout.LayoutParams(0, dp(110), 1f).apply {
                setMargins(if (retro) dp(4) else 0, dp(10), if (retro) 0 else dp(4), dp(10))
            })
        }
        addView(lati)
        addView(pulsante("Modifica") { modifica(t) })
    }

    /** Miniatura di un lato, oppure l'invito ad aggiungere la foto. */
    private fun lato(t: Tessera, retro: Boolean): android.view.View {
        val nome = if (retro) "retro" else "fronte"
        val foto = if (Tessere.haFoto(this, t.id, retro)) runCatching { Tessere.foto(this, t.id, retro, 4) }.getOrNull() else null
        if (foto != null) return ImageView(this).apply {
            setImageBitmap(foto)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = Stile.arrotondato(Stile.neutroChiaro, 8)
            contentDescription = "${t.tipo}, $nome: tocca per ingrandire"
            setOnClickListener { ingrandisci(t, retro) }
        }
        return testo("+ Foto del $nome", 14f, colore = Stile.primario).apply {
            gravity = Gravity.CENTER
            background = Stile.arrotondato(Stile.neutroChiaro, 8)
            setOnClickListener { scegliFoto(t, retro) }
        }
    }

    /** Tessera a schermo intero: un tocco la gira tra fronte e retro. */
    private fun ingrandisci(t: Tessera, daRetro: Boolean) {
        var retro = daRetro
        var gradi = 0f
        val d = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        d.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val immagine = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        val gira = Button(this)
        fun mostra() {
            val b: Bitmap? = runCatching { Tessere.foto(this, t.id, retro) }.getOrNull()
            immagine.setImageBitmap(b?.let { Tessere.trasforma(it, gradi, 1f) })
            immagine.contentDescription = "${t.tipo}, ${if (retro) "retro" else "fronte"}"
            gira.text = if (retro) "Vedi il fronte" else "Vedi il retro"
        }
        fun cambia() {
            if (Tessere.haFoto(this, t.id, !retro)) { retro = !retro; mostra() }
            else Toast.makeText(this, "Manca la foto dell'altro lato.", Toast.LENGTH_SHORT).show()
        }
        immagine.setOnClickListener { cambia() }
        gira.setOnClickListener { cambia() }
        val barra = LinearLayout(this).apply {
            setPadding(dp(8), dp(8), dp(8), dp(8))
            listOf(gira, Button(this@TessereActivity).apply { text = "Ruota"; setOnClickListener { gradi = (gradi + 90f) % 360f; mostra() } },
                Button(this@TessereActivity).apply { text = "Chiudi"; setOnClickListener { d.dismiss() } }).forEach {
                addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
            }
        }
        d.setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(immagine, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(barra)
            @Suppress("DEPRECATION")
            setOnApplyWindowInsetsListener { v, i -> v.setPadding(0, i.systemWindowInsetTop, 0, i.systemWindowInsetBottom); i }
        }, ViewGroup.LayoutParams(-1, -1))
        mostra()
        aperta = d
        d.show()
    }

    // ---------- modifica ----------

    private fun modifica(t: Tessera) {
        val voci = listOf<Pair<String, () -> Unit>>(
            "Dati della tessera" to { modulo(t) },
            "Foto del fronte" to { scegliFoto(t, false) },
            "Foto del retro" to { scegliFoto(t, true) },
            "Elimina la tessera" to {
                conferma("Elimino ${t.tipo}?", "Si cancellano anche le foto. Non vanno nel cestino.", "Elimina") {
                    Tessere.elimina(this, t.id); Avvisi.riprogramma(this); disegna()
                }
            }
        )
        mostraFinestra(AlertDialog.Builder(this).setTitle(t.tipo)
            .setItems(voci.map { it.first }.toTypedArray()) { _, i -> voci[i].second() }
            .setNegativeButton("Annulla", null))
    }

    private fun modulo(t: Tessera?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8)) }
        box.addView(testo("Tipo", 13f))
        val tipo = Spinner(this).apply {
            adapter = ArrayAdapter(this@TessereActivity, android.R.layout.simple_spinner_dropdown_item, Tessere.TIPI)
            setSelection(Tessere.TIPI.indexOf(t?.tipo).coerceAtLeast(0))
        }
        box.addView(tipo)
        box.addView(testo("Titolare", 13f))
        val titolare = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            hint = "Tu o un familiare"; setText(t?.titolare.orEmpty())
        }
        box.addView(titolare)
        var scadenza = t?.scadenza
        box.addView(testo("Scadenza (facoltativa)", 13f))
        lateinit var data: Button
        data = pulsante(scadenza?.format(GMA) ?: "Scegli la data") {
            val d = scadenza ?: LocalDate.now()
            DatePickerDialog(this, { _, y, m, g -> scadenza = LocalDate.of(y, m + 1, g); data.text = scadenza!!.format(GMA) },
                d.year, d.monthValue - 1, d.dayOfMonth).apply {
                setButton(DatePickerDialog.BUTTON_NEUTRAL, "Senza scadenza") { _, _ -> scadenza = null; data.text = "Scegli la data" }
            }.show()
        }
        box.addView(data)
        box.addView(testo("Nota (facoltativa)", 13f))
        val nota = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS; setText(t?.nota.orEmpty())
        }
        box.addView(nota)
        mostraFinestra(AlertDialog.Builder(this).setTitle(if (t == null) "Nuova tessera" else "Modifica tessera")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Salva") { _, _ ->
                val nuova = Tessera(t?.id ?: System.currentTimeMillis(), Tessere.TIPI[tipo.selectedItemPosition],
                    titolare.text.toString().trim(), scadenza, nota.text.toString().trim())
                runCatching { Tessere.salva(this, nuova) }
                    .onFailure { Toast.makeText(this, "Non riesco a salvare la tessera.", Toast.LENGTH_LONG).show() }
                Avvisi.riprogramma(this)
                disegna()
            }
            .setNegativeButton("Annulla", null))
    }

    private fun scegliFoto(t: Tessera, retro: Boolean) {
        val voci = mutableListOf<Pair<String, () -> Unit>>(
            "Scatta una foto" to { fotografa(t.id, retro) },
            "Scegli un'immagine" to {
                idFoto = t.id; retroFoto = retro
                avvia(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "image/*" }, IMMAGINE)
            }
        )
        if (Tessere.haFoto(this, t.id, retro)) {
            voci += "Ruota la foto" to {
                runCatching { Tessere.ruotaFoto(this, t.id, retro) }
                    .onFailure { Toast.makeText(this, "Non riesco a ruotare la foto.", Toast.LENGTH_LONG).show() }
                disegna()
            }
            voci += "Togli la foto" to { Tessere.togliFoto(this, t.id, retro); disegna() }
        }
        mostraFinestra(AlertDialog.Builder(this).setTitle(if (retro) "Foto del retro" else "Foto del fronte")
            .setItems(voci.map { it.first }.toTypedArray()) { _, i -> voci[i].second() }
            .setNegativeButton("Annulla", null))
    }

    private fun fotografa(id: Long, retro: Boolean) {
        idFoto = id; retroFoto = retro
        scatto.delete()
        val uri = FileProvider.getUriForFile(this, "$packageName.aggiornamenti", scatto)
        avvia(Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, FOTO)
    }

    @Suppress("DEPRECATION")
    private fun avvia(i: Intent, codice: Int) {
        fuori = true
        try { startActivityForResult(i, codice) } catch (e: Exception) {
            fuori = false
            Toast.makeText(this, "Nessuna app disponibile per questa operazione.", Toast.LENGTH_LONG).show()
        }
    }

    // ---------- backup ----------

    private fun backup(ciSono: Boolean) {
        val inFile = Extra.backupTessere(this)
        col.addView(testo("Backup delle tessere", 17f, true).apply { setPadding(0, dp(24), 0, dp(4)) })
        col.addView(testo(if (inFile) "Scelta: anche in un file protetto da password." else "Scelta: solo su questo telefono."))
        col.addView(pulsante("Cambia scelta e spiegazione") { spiegaBackup() })
        if (inFile && ciSono) col.addView(pulsante("Salva il file protetto") { chiediNuovaPassword() })
        col.addView(pulsante("Riprendi da un file protetto") {
            avvia(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }, APRI_FILE)
        })
    }

    private fun spiegaBackup() = mostraFinestra(AlertDialog.Builder(this).setTitle("Dove tenere le tessere?")
        .setMessage("SOLO SUL TELEFONO\n" +
            "+ È la scelta più riservata: le foto non escono mai dall'app.\n" +
            "− Se cambi, perdi o ripristini il telefono, o disinstalli l'app, dovrai rifarle.\n\n" +
            "ANCHE IN UN FILE PROTETTO\n" +
            "+ Le riprendi su un altro telefono.\n" +
            "− Il file va dove lo salvi tu, anche su Drive. Senza la password non si apre.\n" +
            "− La password non viene salvata: se la dimentichi, il file è inutilizzabile.\n\n" +
            "In tutti e due i casi il normale «Backup su file» e la copia di sicurezza automatica non contengono le tessere.")
        .setPositiveButton("File protetto") { _, _ -> Extra.impostaBackupTessere(this, true); disegna() }
        .setNegativeButton("Solo telefono") { _, _ -> Extra.impostaBackupTessere(this, false); disegna() }
        .setNeutralButton("Chiudi", null))

    private fun campoPassword(suggerimento: String) = EditText(this).apply {
        hint = suggerimento
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    }

    private fun chiediNuovaPassword() {
        val una = campoPassword("Password (almeno ${TessereBackup.PASSWORD_MINIMA} caratteri)")
        val due = campoPassword("Ripeti la password")
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8))
            addView(testo("Scegli una password solo per questo file e conservala: l'app non la salva.")); addView(una); addView(due)
        }
        mostraFinestra(AlertDialog.Builder(this).setTitle("Password del file").setView(box)
            .setPositiveButton("Avanti") { _, _ ->
                val p = una.text.toString()
                when {
                    p.length < TessereBackup.PASSWORD_MINIMA -> avviso("Password troppo corta", "Servono almeno ${TessereBackup.PASSWORD_MINIMA} caratteri.")
                    p != due.text.toString() -> avviso("Le password sono diverse", "Riprova.")
                    else -> lavora("Preparo il file", { Tessere.esporta(this, p.toCharArray()) }) { dati ->
                        daSalvare = dati
                        avvia(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE); type = "application/octet-stream"
                            putExtra(Intent.EXTRA_TITLE, "ferromicon-tessere-${LocalDate.now()}.fmtessere")
                        }, SALVA_FILE)
                    }
                }
            }.setNegativeButton("Annulla", null))
    }

    private fun riprendi(dati: ByteArray) {
        val campo = campoPassword("Password del file")
        val box = LinearLayout(this).apply { setPadding(dp(20), dp(8), dp(20), dp(8)); addView(campo, LinearLayout.LayoutParams(-1, -2)) }
        mostraFinestra(AlertDialog.Builder(this).setTitle("Riprendi le tessere").setView(box)
            .setPositiveButton("Riprendi") { _, _ ->
                val p = campo.text.toString().toCharArray()
                lavora("Leggo il file", { Tessere.importa(this, dati, p) }) { n ->
                    Avvisi.riprogramma(this)
                    disegna()
                    Toast.makeText(this, if (n == 1) "1 tessera ripresa" else "$n tessere riprese", Toast.LENGTH_LONG).show()
                }
            }.setNegativeButton("Annulla", null))
    }

    // ---------- risposte ----------

    @Deprecated("API di sistema semplice, senza librerie aggiuntive")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val ok = resultCode == RESULT_OK
        when (requestCode) {
            SBLOCCO -> { chiesto = false; if (ok) sbloccato = true else finish() }
            FOTO -> if (ok) registraFoto { scatto.readBytes() } else scatto.delete()
            IMMAGINE -> data?.data?.takeIf { ok }?.let { uri ->
                registraFoto { contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
            }
            SALVA_FILE -> {
                val dati = daSalvare
                daSalvare = null
                val uri = data?.data
                if (ok && uri != null) {
                    val riuscito = dati != null && runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(dati) } }.isSuccess
                    Toast.makeText(this, if (riuscito) "File protetto salvato" else "Non salvato: riprova.", Toast.LENGTH_LONG).show()
                }
            }
            APRI_FILE -> data?.data?.takeIf { ok }?.let { uri ->
                val dati = runCatching { contentResolver.openInputStream(uri)!!.use { it.readBytes() } }.getOrNull()
                if (dati == null) Toast.makeText(this, "File non leggibile.", Toast.LENGTH_LONG).show()
                else col.post { if (sbloccato) riprendi(dati) }
            }
        }
    }

    private fun registraFoto(leggi: () -> ByteArray) {
        val id = idFoto
        val retro = retroFoto
        if (id == 0L) return
        lavora("Salvo la foto", { try { Tessere.salvaFoto(this, id, retro, leggi()) } finally { scatto.delete() } }) { if (sbloccato) disegna() }
    }

    /** Esegue [fai] in un thread a parte con una finestra d'attesa, poi [dopo] sulla schermata. */
    private fun <T> lavora(titolo: String, fai: () -> T, dopo: (T) -> Unit) {
        val attesa = AlertDialog.Builder(this).setTitle(titolo).setMessage("Un attimo…").setCancelable(false).show()
        Thread {
            val esito = try { Result.success(fai()) } catch (e: Throwable) { Result.failure(e) }
            runOnUiThread {
                runCatching { attesa.dismiss() }
                if (isFinishing || isDestroyed) return@runOnUiThread
                esito.onSuccess(dopo).onFailure { e ->
                    avviso("Operazione non riuscita", if (e is TessereBackup.NonValido) e.message.orEmpty() else "Riprova. Se è una foto, provane un'altra.")
                }
            }
        }.start()
    }

    // ---------- utilità ----------

    /** Finestre con dati personali: anche qui niente schermate, e si chiudono quando si esce. */
    private fun mostraFinestra(b: AlertDialog.Builder) {
        val d = b.create()
        d.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        aperta = d
        d.show()
    }

    private fun conferma(titolo: String, messaggio: String, si: String, azione: () -> Unit) = mostraFinestra(
        AlertDialog.Builder(this).setTitle(titolo).setMessage(messaggio)
            .setPositiveButton(si) { _, _ -> azione() }.setNegativeButton("Annulla", null))

    private fun avviso(titolo: String, messaggio: String) = mostraFinestra(
        AlertDialog.Builder(this).setTitle(titolo).setMessage(messaggio).setPositiveButton("OK", null))

    private fun testo(s: String, size: Float = 14f, grassetto: Boolean = false, colore: Int = Stile.testo) = TextView(this).apply {
        text = s; textSize = size; setTextColor(colore); setPadding(0, dp(3), 0, dp(3))
        if (grassetto) setTypeface(typeface, Typeface.BOLD)
    }

    private fun pulsante(s: String, azione: () -> Unit) = Button(this).apply { text = s; isAllCaps = false; setOnClickListener { azione() } }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private val GMA = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        private const val SBLOCCO = 1
        private const val FOTO = 2
        private const val IMMAGINE = 3
        private const val SALVA_FILE = 4
        private const val APRI_FILE = 5
    }
}
