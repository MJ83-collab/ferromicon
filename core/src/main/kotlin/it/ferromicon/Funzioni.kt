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

    fun visibile(id: Int, profilo: Profilo): Boolean = when {
        id in SOLO_UFFICIO -> profilo == Profilo.UFFICIO
        id in SOLO_CAPOTRENO -> profilo == Profilo.CAPOTRENO
        id in SOLO_TRENO -> profilo != Profilo.UFFICIO
        else -> true
    }
}
