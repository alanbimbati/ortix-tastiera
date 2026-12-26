package it.ortix.tastiera.sync

import com.google.gson.JsonElement

/** Perché si propone una correzione. Il testo per l'utente sta nelle risorse (sync_motivo_*). */
enum class Motivo { TENUTA, NON_DI_FABBRICA, ELENCHI_UNITI, PIU_RECENTE, OROLOGI_INCERTI }

data class Suggerimento(val valore: JsonElement?, val motivo: Motivo)

/** Un conflitto come lo mostra la schermata. */
data class Conflitto(
    val tipo: Tipo,
    val chiave: String,
    val varianti: List<Variante>,
    /** Il valore in uso su questo dispositivo. */
    val qui: JsonElement?,
    val suggerimento: Suggerimento,
)

object Suggerimenti {
    /** Prima di questa data l'app non esisteva: un orologio che la segna è sbagliato. */
    private const val INIZIO = 1_766_000_000_000L // 17/12/2025
    private const val AVANTI = 5 * 60_000L
    private const val QUASI_INSIEME = 2 * 60_000L

    fun per(varianti: List<Variante>, qui: JsonElement?, fabbrica: JsonElement?, adesso: Long): Suggerimento {
        val vive = varianti.filter { !it.cancellata }
        if (vive.size == 1 && varianti.size > 1) return Suggerimento(vive[0].valore, Motivo.TENUTA)

        val scelte = if (fabbrica == null) vive else vive.filter { !Valori.uguali(it.valore, fabbrica) }
        if (scelte.size == 1 && vive.size > 1) return Suggerimento(scelte[0].valore, Motivo.NON_DI_FABBRICA)
        val candidate = scelte.ifEmpty { vive }

        // Il valore di qui davanti: l'ordine dell'elenco unito resta quello a cui si è abituati.
        val ordinate = candidate.sortedByDescending { Valori.uguali(it.valore, qui) }
        val unito = ordinate.map { it.valore!! }.reduceOrNull { a, b -> Unione.elenchi(a, b) ?: a }
        if (ordinate.size > 1 && ordinate.all { it.valore!!.isJsonArray } && unito != null) {
            return Suggerimento(unito, Motivo.ELENCHI_UNITI)
        }

        val perData = candidate.sortedByDescending { it.modificato }
        val credibili = perData.all { it.modificato in INIZIO..(adesso + AVANTI) } &&
            perData[0].modificato - perData[1].modificato >= QUASI_INSIEME
        if (credibili) return Suggerimento(perData[0].valore, Motivo.PIU_RECENTE)
        val inUso = candidate.firstOrNull { Valori.uguali(it.valore, qui) } ?: perData[0]
        return Suggerimento(inUso.valore, Motivo.OROLOGI_INCERTI)
    }
}
