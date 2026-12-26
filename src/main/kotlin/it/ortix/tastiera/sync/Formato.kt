package it.ortix.tastiera.sync

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Che cosa si è trovato leggendo un file. */
sealed class Lettura {
    data class Letta(val documento: Documento) : Lettura()

    /** Vuoto, tagliato a metà, non JSON, o di un altro tipo: non si usa e non si riscrive. */
    data class Rotta(val motivo: String) : Lettura()

    /** Scritto da una versione più nuova dell'app: non si tocca. */
    data class TroppoNuova(val formato: Int) : Lettura()
}

/** Da file a [Documento] e ritorno. Stesso contenuto, stesso testo: un file già giusto non si riscrive. */
object Formato {
    const val VERSIONE = 1
    const val APP = "Ortix Tastiera"
    const val DIMENSIONE_MASSIMA = 8 * 1024 * 1024
    private const val LUNGHEZZA_CHIAVE = 400

    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
    private val campiNoti = setOf("app", "tipo", "formato", "voci")

    fun leggi(testo: String, tipo: Tipo): Lettura {
        val radice = try {
            leggiOggetto(testo)
        } catch (e: Exception) {
            return Lettura.Rotta(e.message ?: e.javaClass.simpleName)
        } catch (e: StackOverflowError) {
            return Lettura.Rotta("troppi livelli")
        }
        val formato = intero(radice.get("formato")) ?: return Lettura.Rotta("manca «formato»")
        if (formato > VERSIONE) return Lettura.TroppoNuova(formato)
        if (formato < 1) return Lettura.Rotta("«formato» non valido")
        if (stringa(radice.get("tipo")) != tipo.chiave) return Lettura.Rotta("«tipo» diverso da ${tipo.chiave}")
        val voci = radice.get("voci") as? JsonObject ?: return Lettura.Rotta("manca «voci»")

        val buone = sortedMapOf<String, Voce>()
        val cattive = sortedMapOf<String, JsonElement>()
        for ((chiave, corpo) in voci.entrySet()) {
            val voce = if (chiave.length in 1..LUNGHEZZA_CHIAVE) leggiVoce(corpo) else null
            if (voce != null) buone[chiave] = voce else cattive[chiave] = corpo
        }
        val altro = radice.entrySet().filter { it.key !in campiNoti }.associate { it.key to it.value }
        return Lettura.Letta(Documento(tipo, buone, altro, cattive))
    }

    fun scrivi(d: Documento): String {
        val o = JsonObject()
        o.addProperty("app", APP)
        o.addProperty("tipo", d.tipo.chiave)
        o.addProperty("formato", VERSIONE)
        d.altro.toSortedMap().forEach { (k, v) -> if (k !in campiNoti) o.add(k, Valori.canonico(v)) }
        val voci = JsonObject()
        for (chiave in (d.voci.keys + d.nonValide.keys).toSortedSet()) {
            voci.add(chiave, d.voci[chiave]?.let(::scriviVoce) ?: d.nonValide.getValue(chiave))
        }
        o.add("voci", voci)
        return gson.toJson(o) + "\n"
    }

    fun scriviVoce(v: Voce): JsonObject {
        val o = scriviVariante(v.varianti.first())
        if (v.inConflitto) {
            o.add("alternative", com.google.gson.JsonArray().also { a ->
                v.varianti.drop(1).forEach { a.add(scriviVariante(it)) }
            })
        }
        return o
    }

    private fun scriviVariante(v: Variante) = JsonObject().apply {
        if (v.valore == null) addProperty("cancellato", true) else add("valore", Valori.canonico(v.valore))
        addProperty("dispositivo", v.dispositivo)
        addProperty("modificato", data(v.modificato))
        add("versioni", JsonObject().also { o -> v.versioni.toSortedMap().forEach { (id, n) -> o.addProperty(id, n) } })
    }

    fun leggiVoce(e: JsonElement): Voce? {
        val o = e as? JsonObject ?: return null
        val prima = leggiVariante(o) ?: return null
        val altre = when (val a = o.get("alternative")) {
            null -> emptyList()
            is com.google.gson.JsonArray -> a.map { leggiVariante(it as? JsonObject ?: return null) ?: return null }
            else -> return null
        }
        return Unione.normale(listOf(prima) + altre)
    }

    private fun leggiVariante(o: JsonObject): Variante? {
        val cancellato = (o.get("cancellato") as? com.google.gson.JsonPrimitive)?.let { it.isBoolean && it.asBoolean } ?: false
        val valore = o.get("valore")?.takeUnless { it.isJsonNull }
        // Né un valore né una cancellazione dichiarata: non si indovina.
        if (cancellato == (valore != null)) return null
        val versioni = (o.get("versioni") as? JsonObject)?.entrySet()?.associate { (id, n) ->
            val quante = lungo(n) ?: return null
            if (id.isBlank() || id.length > 64 || quante < 1) return null
            id to quante
        } ?: return null
        if (versioni.isEmpty()) return null
        return Variante(
            valore = valore,
            versioni = versioni,
            dispositivo = stringa(o.get("dispositivo"))?.take(80) ?: "?",
            modificato = stringa(o.get("modificato"))?.let(::istante) ?: 0L,
        )
    }

    /** Gson è indulgente (accetta il vuoto e il testo tagliato in certi punti): qui no. */
    fun leggiOggetto(testo: String): JsonObject {
        val pulito = testo.removePrefix("\uFEFF")
        require(pulito.isNotBlank()) { "file vuoto" }
        val r = JsonReader(StringReader(pulito))
        r.isLenient = false
        val e = Gson().getAdapter(JsonElement::class.java).read(r)
        require(r.peek() == JsonToken.END_DOCUMENT) { "testo dopo la fine" }
        return e as? JsonObject ?: throw IllegalArgumentException("non è un oggetto JSON")
    }

    private fun primitivo(e: JsonElement?) = e as? com.google.gson.JsonPrimitive
    private fun stringa(e: JsonElement?): String? = primitivo(e)?.takeIf { it.isString }?.asString
    private fun intero(e: JsonElement?): Int? = primitivo(e)?.takeIf { it.isNumber }?.asString?.toIntOrNull()
    private fun lungo(e: JsonElement?): Long? = primitivo(e)?.takeIf { it.isNumber }?.asString?.toLongOrNull()

    // SimpleDateFormat e non java.time: l'app parte da Android 7.
    private fun formatoData() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT).apply {
        timeZone = TimeZone.getTimeZone("UTC")
        isLenient = false
    }

    fun data(ms: Long): String = formatoData().format(Date(ms))
    fun istante(s: String): Long? = try { formatoData().parse(s)?.time } catch (e: java.text.ParseException) { null }
}
