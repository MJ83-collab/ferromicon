package it.ferromicon

import android.content.Context
import android.net.Uri

/** Capisce dal contenuto (non dal nome) di che PDF si tratta. */
object RiconosciPdf {
    enum class Tipo(val etichetta: String) {
        CALENDARIO("Calendario degli agenti"),
        TURNI("Turni del personale"),
        ROTATIVO("Calendario rotativo dei riposi"),
        CEDOLINO("Cedolino"),
        CU("Certificazione Unica"),
        DIARIO("Diario di lavoro"),
        PARENTALE("Domanda INPS di congedo parentale")
    }

    fun tipo(ctx: Context, uri: Uri): Tipo? {
        // Il diario si riconosce da tutte le pagine: è un documento mensile lungo.
        if (runCatching { DiarioBordo.èDiario(PdfTesto.pagine(ctx, uri)) }.getOrDefault(false)) return Tipo.DIARIO
        val pagine = PdfTesto.prime(ctx, uri, 4)
        val testo = pagine.joinToString(" ") { p -> p.joinToString(" ") { it.str } }.uppercase()
        if (CongedoInps.riconosci(pagine.joinToString("\n") { p -> p.joinToString(" ") { it.str } })) return Tipo.PARENTALE
        if ("CERTIFICAZIONE UNICA" in testo) return Tipo.CU
        if ("VAL.FIGURAT" in testo || "EMOLUMENTI" in testo || "STIPENDIO DI" in testo) return Tipo.CEDOLINO
        if (runCatching { CalendarioAgenti.leggi(pagine).isNotEmpty() }.getOrDefault(false)) return Tipo.CALENDARIO
        if (runCatching { RotativoRiposi.leggi(pagine) != null }.getOrDefault(false)) return Tipo.ROTATIVO
        if (runCatching { pagine.any { TurniPdf.leggiPagina(it).isNotEmpty() } }.getOrDefault(false)) return Tipo.TURNI
        return null
    }
}
