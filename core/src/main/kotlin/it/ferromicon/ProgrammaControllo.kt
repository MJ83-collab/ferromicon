package it.ferromicon

/** Quando far partire il prossimo controllo degli aggiornamenti in background (millisecondi). */
object ProgrammaControllo {
    const val INTERVALLO_MS = 12 * 3600_000L
    const val RIPROVA_MS = 3600_000L
    private const val ATTESA_MINIMA_MS = 60_000L

    /** Ogni 12 ore dall'ultimo controllo riuscito; dopo un errore (es. senza rete) si riprova tra un'ora. */
    fun quando(ultimoControllo: Long, adesso: Long, dopoErrore: Boolean): Long =
        if (dopoErrore) adesso + RIPROVA_MS else maxOf(adesso + ATTESA_MINIMA_MS, ultimoControllo + INTERVALLO_MS)
}
