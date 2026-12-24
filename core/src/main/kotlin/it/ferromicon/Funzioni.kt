package it.ferromicon

/**
 * Quali strumenti mostrare in base al profilo del giorno (capotreno, macchinista, ufficio).
 * Un inidoneo temporaneo o definitivo ha profilo UFFICIO: vede solo le funzioni d'ufficio.
 * Gli id sono quelli del menu (Strumento.id).
 */
object Funzioni {
    /** Solo ufficio: timbrature, turni in terza, cartellino SAP. */
    val SOLO_UFFICIO = setOf(49, 51, 41)
    /** Solo capotreno: premio biglietti. */
    val SOLO_CAPOTRENO = setOf(50)
    /** Solo treno (macchinista e capotreno): abilitazioni, ricerca treno, orario, rubrica, residenza, turno, servizi preferiti e importazione turni. */
    val SOLO_TRENO = setOf(43, 44, 13, 12, 15, 19, 6, 7, 8)

    /** Sezioni del menu, nell'ordine in cui si vedono. Ogni strumento sta in una sola sezione. */
    val SEZIONI: List<Pair<String, List<Int>>> = listOf(
        "Agenda e turni" to listOf(4, 19, 21, 56, 20, 51, 6, 8, 22),
        "Ore e assenze" to listOf(49, 23, 41, 54, 57, 47, 14, 15),
        "Paga e cedolini" to listOf(18, 5, 16, 53, 50, 52),
        "Documenti e welfare" to listOf(58, 43, 46),
        "Treni e rubrica" to listOf(44, 13, 12, 45, 40),
        "Importa ed esporta" to listOf(55, 31, 30, 7, 9, 17, 42),
        "Backup e app" to listOf(2, 3, 10, 11, 24, 48)
    )

    /** Preferiti alla prima apertura, finché l'utente non sceglie i suoi. */
    val PREFERITI_INIZIALI = listOf(18, 23, 56, 58)

    fun visibile(id: Int, profilo: Profilo): Boolean = when {
        id in SOLO_UFFICIO -> profilo == Profilo.UFFICIO
        id in SOLO_CAPOTRENO -> profilo == Profilo.CAPOTRENO
        id in SOLO_TRENO -> profilo != Profilo.UFFICIO
        else -> true
    }
}
