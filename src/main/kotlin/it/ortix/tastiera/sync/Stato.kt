package it.ortix.tastiera.sync

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import java.util.UUID

/** Ciò che questo dispositivo ricorda di un file: l'ultima unione, e l'ultimo valore visto qui. */
data class StatoDocumento(
    val documento: Documento,
    val visto: Map<String, JsonElement> = emptyMap(),
)

data class Problema(val file: String, val genere: Genere, val dettaglio: String = "") {
    enum class Genere { ROTTO, TROPPO_NUOVO, COPIA_ROTTA, VOCI_NON_VALIDE, VALORI_NON_USABILI }
}

data class Stato(
    val io: Dispositivo,
    val cartella: String? = null,
    /** La cartella è quella che Ortix ha assegnato alla tastiera. */
    val ortix: Boolean = false,
    /** L'utente ha scollegato: la cartella di Ortix non si ricollega da sola. */
    val ortixNo: Boolean = false,
    /** Il percorso detto da Ortix, per mostrarlo. */
    val percorsoOrtix: String? = null,
    val paroleApprese: Boolean = false,
    val ultima: Long = 0L,
    val documenti: Map<Tipo, StatoDocumento> = emptyMap(),
    val problemi: List<Problema> = emptyList(),
    /** Gli altri dispositivi che hanno scritto nella cartella, com'erano all'ultima lettura. */
    val altri: List<AltroDispositivo> = emptyList(),
) {
    fun documento(t: Tipo) = documenti[t] ?: StatoDocumento(Documento(t))

    fun scrivi(): String = JsonObject().apply {
        addProperty("formato", 1)
        addProperty("id", io.id)
        addProperty("nome", io.nome)
        cartella?.let { addProperty("cartella", it) }
        addProperty("ortix", ortix)
        addProperty("ortixNo", ortixNo)
        percorsoOrtix?.let { addProperty("percorsoOrtix", it) }
        addProperty("paroleApprese", paroleApprese)
        addProperty("ultima", ultima)
        add("documenti", JsonObject().also { d ->
            documenti.forEach { (t, s) ->
                d.add(t.chiave, JsonObject().apply {
                    add("file", Formato.leggiOggetto(Formato.scrivi(s.documento)))
                    add("visto", JsonObject().also { v -> s.visto.forEach { (k, e) -> v.add(k, e) } })
                })
            }
        })
        add("problemi", com.google.gson.JsonArray().also { a ->
            problemi.forEach { p ->
                a.add(JsonObject().apply {
                    addProperty("file", p.file); addProperty("genere", p.genere.name); addProperty("dettaglio", p.dettaglio)
                })
            }
        })
        add("altri", com.google.gson.JsonArray().also { a ->
            altri.forEach { x ->
                a.add(JsonObject().apply { addProperty("id", x.id); addProperty("nome", x.nome); addProperty("aggiornato", x.aggiornato) })
            }
        })
    }.toString()

    companion object {
        fun nuovo(nome: String) = Stato(Dispositivo(UUID.randomUUID().toString().replace("-", "").take(8), nome))

        /**
         * Uno stato illeggibile vale come un primo collegamento, con un codice nuovo: riusare il vecchio
         * farebbe ripartire i conteggi e scambiare modifiche nuove per vecchie.
         */
        fun leggi(testo: String?, nome: String): Stato {
            if (testo == null) return nuovo(nome)
            return try {
                val o = Formato.leggiOggetto(testo)
                require(o.get("formato").asInt == 1)
                Stato(
                    io = Dispositivo(o.get("id").asString.also { require(it.isNotBlank()) }, o.get("nome").asString),
                    cartella = (o.get("cartella") as? JsonPrimitive)?.asString,
                    // Assenti negli stati scritti fino alla 0.1.6.
                    ortix = (o.get("ortix") as? JsonPrimitive)?.asBoolean == true,
                    ortixNo = (o.get("ortixNo") as? JsonPrimitive)?.asBoolean == true,
                    percorsoOrtix = (o.get("percorsoOrtix") as? JsonPrimitive)?.asString,
                    paroleApprese = o.get("paroleApprese").asBoolean,
                    ultima = o.get("ultima").asLong,
                    documenti = o.getAsJsonObject("documenti").entrySet().mapNotNull { (k, v) ->
                        val t = Tipo.daChiave(k) ?: return@mapNotNull null
                        val letto = Formato.leggi(v.asJsonObject.get("file").toString(), t) as Lettura.Letta
                        t to StatoDocumento(letto.documento, v.asJsonObject.getAsJsonObject("visto").entrySet().associate { it.key to it.value })
                    }.toMap(),
                    problemi = o.getAsJsonArray("problemi").map {
                        val p = it.asJsonObject
                        Problema(p.get("file").asString, Problema.Genere.valueOf(p.get("genere").asString), p.get("dettaglio").asString)
                    },
                    altri = o.getAsJsonArray("altri").map {
                        val p = it.asJsonObject
                        AltroDispositivo(p.get("id").asString, p.get("nome").asString, p.get("aggiornato").asLong)
                    },
                )
            } catch (e: Exception) {
                nuovo(nome)
            }
        }
    }
}

data class AltroDispositivo(val id: String, val nome: String, val aggiornato: Long)

/** Una riga di una copia di sicurezza: che cosa valeva prima e che cosa è diventato. */
data class RigaCopia(val tipo: Tipo, val chiave: String, val prima: JsonElement?, val dopo: JsonElement?, val scartato: JsonElement? = null)

data class Copia(
    val nome: String,
    val quando: Long,
    val motivo: Motivo,
    val righe: List<RigaCopia>,
    /** I file della cartella com'erano, per intero. */
    val file: Map<String, String>,
    val annullata: Boolean = false,
) {
    enum class Motivo { UNIONE, DECISIONE, FILE_ROTTO }

    fun scrivi(): String = JsonObject().apply {
        addProperty("quando", quando)
        addProperty("motivo", motivo.name)
        addProperty("annullata", annullata)
        add("righe", com.google.gson.JsonArray().also { a ->
            righe.forEach { r ->
                a.add(JsonObject().apply {
                    addProperty("tipo", r.tipo.chiave); addProperty("chiave", r.chiave)
                    r.prima?.let { add("prima", it) }; r.dopo?.let { add("dopo", it) }; r.scartato?.let { add("scartato", it) }
                })
            }
        })
        add("file", JsonObject().also { o -> file.forEach { (n, t) -> o.addProperty(n, t) } })
    }.toString()

    companion object {
        fun leggi(nome: String, testo: String): Copia? = try {
            val o = Formato.leggiOggetto(testo)
            Copia(
                nome, o.get("quando").asLong, Motivo.valueOf(o.get("motivo").asString),
                o.getAsJsonArray("righe").mapNotNull {
                    val r = it.asJsonObject
                    RigaCopia(Tipo.daChiave(r.get("tipo").asString) ?: return@mapNotNull null, r.get("chiave").asString,
                        r.get("prima"), r.get("dopo"), r.get("scartato"))
                },
                o.getAsJsonObject("file").entrySet().associate { it.key to it.value.asString },
                o.get("annullata").asBoolean,
            )
        } catch (e: Exception) {
            null
        }
    }
}
