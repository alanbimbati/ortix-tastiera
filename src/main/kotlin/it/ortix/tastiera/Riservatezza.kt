package it.ortix.tastiera

import android.content.SharedPreferences

/**
 * Che cosa è privato adesso, per tutta l'app. L'interruttore [incognito] vale ovunque; [campoPrivato] dice
 * che la tastiera è aperta su un campo password, su uno che chiede di non imparare, o in incognito.
 *
 * Lo leggono [tribixbite.cleverkeys.LearningGate] (apprendimento e dati appresi) e la cronologia appunti.
 */
object Riservatezza {
    const val CHIAVE = "ortix_incognito"

    @Volatile var incognito: Boolean = false
        private set

    @Volatile var campoPrivato: Boolean = false
        private set

    fun leggi(pref: SharedPreferences) = imposta(runCatching { pref.getBoolean(CHIAVE, false) }.getOrDefault(false))

    internal fun imposta(si: Boolean) { incognito = si }

    /** @param imparabile il campo permette di imparare (il suo segnale e [incognito] già contati) */
    fun campoAperto(password: Boolean, imparabile: Boolean) { campoPrivato = password || !imparabile }

    fun campoChiuso() { campoPrivato = false }

    /** Gli appunti copiati ora vanno in cronologia? */
    val appuntiSalvabili: Boolean get() = !campoPrivato && !incognito
}
