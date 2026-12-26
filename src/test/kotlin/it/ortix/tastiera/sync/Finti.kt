package it.ortix.tastiera.sync

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive

/** Una cartella in memoria. Condividere lo stesso oggetto fra due telefoni finti è una sincronizzazione istantanea. */
class CartellaFinta(val file: MutableMap<String, String> = sortedMapOf()) : Cartella {
    var assente = false
    var letture = 0
    var scritture = 0
    var fallisciScrittura = false

    private fun controlla() { if (assente) throw CartellaNonDisponibile("tolta") }
    override fun elenca(sotto: String?): List<String> {
        controlla()
        return if (sotto == null) file.keys.filter { '/' !in it }
        else file.keys.filter { it.startsWith("$sotto/") }.map { it.removePrefix("$sotto/") }
    }
    override fun leggi(percorso: String): String? { controlla(); letture++; return file[percorso] }
    override fun scrivi(percorso: String, testo: String) {
        controlla()
        if (fallisciScrittura) throw CartellaNonDisponibile("disco pieno")
        scritture++; file[percorso] = testo
    }
    override fun cancella(percorso: String) { controlla(); file.remove(percorso) }
    fun copia() = CartellaFinta(file.toSortedMap())
}

class ArchivioFinto : Archivio {
    var stato: String? = null
    val salvate = sortedMapOf<String, String>()
    override fun leggiStato() = stato
    override fun scriviStato(testo: String) { stato = testo }
    override fun copie() = salvate.keys.toList()
    override fun leggiCopia(nome: String) = salvate[nome]
    override fun scriviCopia(nome: String, testo: String) { salvate[nome] = testo }
    override fun togliCopia(nome: String) { salvate.remove(nome) }
}

class MagazzinoFinto : Magazzino {
    val dati = Tipo.entries.associateWith { sortedMapOf<String, JsonElement>() }
    val misure = sortedMapOf<String, JsonElement>()
    val fabbrica = mutableMapOf<String, JsonElement>(
        "autocapitalisation" to JsonPrimitive(true),
        "longpress_timeout" to JsonPrimitive(600),
        "pref_primary_language" to JsonPrimitive("it"),
        "theme" to JsonPrimitive("look_gboard"),
        "layouts" to elenco("latn_qwerty_it"),
    )
    var chiedi: (String) -> Boolean = { false }
    var ignora: (String) -> Boolean = { false }

    override fun leggi(tipo: Tipo) = dati.getValue(tipo).toMap()
    override fun fabbrica(tipo: Tipo, chiave: String) = fabbrica[chiave]
    override fun controlla(tipo: Tipo, chiave: String, valore: JsonElement) = when {
        ignora(chiave) -> Verdetto.IGNORA
        chiedi(chiave) -> Verdetto.CHIEDI
        else -> Verdetto.APPLICA
    }
    var pieno: (String) -> Boolean = { false }
    override fun applica(tipo: Tipo, modifiche: Map<String, JsonElement?>): Set<String> {
        val scritte = modifiche.filterKeys { !pieno(it) }
        scritte.forEach { (k, v) -> if (v == null) dati.getValue(tipo).remove(k) else dati.getValue(tipo)[k] = v }
        return scritte.keys
    }
    override fun misure() = misure.toMap()
    override fun applicaMisure(misure: Map<String, JsonElement>) { this.misure.putAll(misure) }
}

class Telefono(nome: String, val cartella: CartellaFinta, private val orologio: Orologio) {
    val archivio = ArchivioFinto()
    val dati = MagazzinoFinto()
    var sync = Sincronizzatore(archivio, dati, nome) { orologio.ora }
    private val nome = nome

    fun riavvia() { sync = Sincronizzatore(archivio, dati, nome) { orologio.ora } }
    fun giro(): Esito { orologio.ora += 10 * 60_000; return sync.esegui(cartella) }
    fun metti(tipo: Tipo, chiave: String, valore: Any?) {
        if (valore == null) dati.dati.getValue(tipo).remove(chiave) else dati.dati.getValue(tipo)[chiave] = json(valore)
    }
    fun ha(tipo: Tipo, chiave: String): JsonElement? = dati.dati.getValue(tipo)[chiave]
}

class Orologio(var ora: Long = 1_798_000_000_000L)

fun json(v: Any): JsonElement = when (v) {
    is JsonElement -> v
    is Boolean -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    else -> JsonPrimitive(v.toString())
}

fun elenco(vararg v: String) = JsonArray().also { a -> v.forEach(a::add) }
