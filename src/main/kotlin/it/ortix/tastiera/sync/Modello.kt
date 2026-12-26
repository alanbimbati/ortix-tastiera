package it.ortix.tastiera.sync

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import java.math.BigDecimal

/**
 * Il modello dei file sincronizzati (docs/progetto.md, «File sincronizzati»).
 *
 * Kotlin puro: niente Android, così unione e conflitti si provano sulla JVM.
 */

/** Quante modifiche ha fatto ciascun dispositivo: dice chi sapeva di chi, senza guardare gli orologi. */
typealias Versioni = Map<String, Long>

/** [a] conosce già tutto ciò che sa [b]. */
fun copre(a: Versioni, b: Versioni): Boolean = b.all { (id, n) -> (a[id] ?: 0L) >= n }

fun unisciVersioni(a: Versioni, b: Versioni): Versioni =
    (a.keys + b.keys).associateWith { maxOf(a[it] ?: 0L, b[it] ?: 0L) }

/** Un valore con la sua storia. [valore] nullo: la voce è stata tolta. */
data class Variante(
    val valore: JsonElement?,
    val versioni: Versioni,
    val dispositivo: String,
    val modificato: Long,
) {
    val cancellata: Boolean get() = valore == null
    val impronta: String = Valori.impronta(valore)
}

/** Una voce: una sola [Variante] quando è pacifica, più d'una quando c'è un conflitto da decidere. */
data class Voce(val varianti: List<Variante>) {
    init { require(varianti.isNotEmpty()) }
    val inConflitto: Boolean get() = varianti.size > 1
    val unica: Variante? get() = varianti.singleOrNull()

    fun conteggio(id: String): Long = varianti.maxOf { it.versioni[id] ?: 0L }
    fun tutteLeVersioni(): Versioni = varianti.map { it.versioni }.reduce(::unisciVersioni)
}

/** Un file sincronizzato, letto. */
data class Documento(
    val tipo: Tipo,
    val voci: Map<String, Voce> = emptyMap(),
    /** Campi in cima al file che questa versione non conosce: tornano nel file come sono. */
    val altro: Map<String, JsonElement> = emptyMap(),
    /** Voci scritte in una forma non valida: non si usano e non si buttano. */
    val nonValide: Map<String, JsonElement> = emptyMap(),
)

/** I file condivisi fra i dispositivi. [chiave] è il campo «tipo» del file. */
enum class Tipo(val chiave: String) {
    IMPOSTAZIONI("impostazioni"),
    LAYOUT("layout"),
    TEMA("tema"),
    DIZIONARIO("dizionario"),
    SCORCIATOIE("scorciatoie"),

    /** Solo se l'utente lo accende (PoliticaChiavi e Sincronizzatore non lo leggono altrimenti). */
    PAROLE_APPRESE("parole-apprese");

    val file: String get() = "$chiave.json"

    companion object {
        fun daChiave(c: String): Tipo? = entries.firstOrNull { it.chiave == c }
    }
}

/** Confronto fra valori JSON: l'ordine dei campi e la forma dei numeri (5 e 5.0) non contano. */
object Valori {
    fun impronta(v: JsonElement?): String = if (v == null) "∅" else canonico(v).toString()

    fun uguali(a: JsonElement?, b: JsonElement?): Boolean = impronta(a) == impronta(b)

    fun canonico(v: JsonElement): JsonElement = when {
        v is JsonObject -> JsonObject().also { o -> v.keySet().sorted().forEach { o.add(it, canonico(v.get(it))) } }
        v is JsonArray -> JsonArray().also { a -> v.forEach { a.add(canonico(it)) } }
        v is JsonNull -> v
        v is JsonPrimitive && v.isNumber -> numero(v)
        else -> v
    }

    private fun numero(v: JsonPrimitive): JsonPrimitive = try {
        val n = BigDecimal(v.asString)
        // Un esponente enorme («1e999999999») non deve diventare una stringa di un miliardo di cifre.
        if (n.signum() == 0) JsonPrimitive(BigDecimal.ZERO)
        else if (n.precision() > 40 || kotlin.math.abs(n.scale()) > 40) v
        else JsonPrimitive(BigDecimal(n.stripTrailingZeros().toPlainString()))
    } catch (e: NumberFormatException) {
        v
    }
}
