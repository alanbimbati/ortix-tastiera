package it.ortix.tastiera

/**
 * Perché la correzione lavora o resta ferma, da mostrare nelle impostazioni. Solo conteggi e motivi:
 * qui non passa mai una parola scritta. La tastiera e le impostazioni stanno nello stesso processo.
 */
object DiagnosiCorrezione {
    /** Che cosa è successo all'ultimo spazio. */
    enum class Esito { NESSUNO, CORRETTA, LASCIATA, SENZA_PAROLA, RIPRESA, TERMINALE, PASSWORD, SUGGERIMENTI_SPENTI, NON_PRONTA }

    /** Ciò che ferma del tutto la correzione. */
    enum class Blocco { INTERRUTTORE, SUGGERIMENTI, LINGUA, DIZIONARIO }

    data class Tastiera(val lingua: String, val seconda: String?, val parole: Int, val caricamento: Boolean)

    @Volatile var tastiera: Tastiera? = null
        private set

    @Volatile var ultimo: Esito = Esito.NESSUNO
        private set

    @Volatile var spazi: Int = 0
        private set

    @Volatile var corrette: Int = 0
        private set

    @Volatile var senzaParola: Int = 0
        private set

    fun stato(nuovo: Tastiera) { tastiera = nuovo }

    /** Chiamata solo dal thread principale. */
    fun spazio(esito: Esito) {
        ultimo = esito
        spazi++
        if (esito == Esito.CORRETTA) corrette++
        if (esito == Esito.SENZA_PAROLA) senzaParola++
    }

    /**
     * I motivi per cui nessuna parola italiana può essere corretta, a partire dalle impostazioni e da
     * quello che la tastiera ha detto di sé ([t] è null se non è ancora stata aperta).
     */
    fun blocchi(correzione: Boolean, suggerimenti: Boolean, lingua: String, seconda: String?, t: Tastiera?): List<Blocco> {
        val prima = t?.lingua ?: lingua
        val altra = if (t != null) t.seconda else seconda
        return buildList {
            if (!correzione) add(Blocco.INTERRUTTORE)
            if (!suggerimenti) add(Blocco.SUGGERIMENTI)
            if (prima != ITALIANO && altra != ITALIANO) add(Blocco.LINGUA)
            if (t != null && t.parole == 0 && !t.caricamento) add(Blocco.DIZIONARIO)
        }
    }

    const val ITALIANO = "it"

    internal fun azzera() {
        tastiera = null
        ultimo = Esito.NESSUNO
        spazi = 0
        corrette = 0
        senzaParola = 0
    }
}
