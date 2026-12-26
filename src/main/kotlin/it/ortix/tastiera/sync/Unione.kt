package it.ortix.tastiera.sync

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive

/**
 * Unisce le storie di una voce. Vale in qualunque ordine e quante volte si vuole: due dispositivi che
 * vedono le stesse modifiche arrivano allo stesso file, senza riscriverselo a vicenda.
 */
object Unione {

    /** Toglie le varianti superate da un'altra e fonde quelle con lo stesso valore. Ordine stabile. */
    fun normale(varianti: List<Variante>): Voce {
        val vive = varianti.filter { v ->
            varianti.none { altra -> copre(altra.versioni, v.versioni) && altra.versioni != v.versioni }
        }
        val fuse = vive.groupBy { it.impronta }.values.map { uguali -> uguali.reduce(::fondi) }
        // Fondere allunga la storia, e può far superare un'altra variante.
        if (fuse.size < varianti.size) return normale(fuse)
        return Voce(fuse.sortedWith(ORDINE))
    }

    private val ORDINE = compareByDescending<Variante> { it.modificato }.thenBy { it.impronta }.thenBy { it.dispositivo }

    private fun fondi(a: Variante, b: Variante): Variante {
        val nuova = listOf(a, b).sortedWith(ORDINE).first()
        return nuova.copy(versioni = unisciVersioni(a.versioni, b.versioni))
    }

    fun voce(tipo: Tipo, chiave: String, a: Voce, b: Voce): Voce {
        val v = normale(a.varianti + b.varianti)
        return if (v.inConflitto) daSola(tipo, chiave, v) ?: v else v
    }

    /** I casi in cui due valori diversi non si contraddicono: la stessa parola con un peso diverso. */
    private fun daSola(tipo: Tipo, chiave: String, v: Voce): Voce? {
        val numeri = v.varianti.filter { it.valore.isNumero() }
        val scelta = when {
            tipo == Tipo.PAROLE_APPRESE && numeri.isNotEmpty() -> numeri
            tipo == Tipo.DIZIONARIO && chiave.startsWith(Dizionario.PAROLE) && numeri.size == v.varianti.size -> numeri
            else -> return null
        }.maxWith(compareBy<Variante> { it.valore!!.asBigDecimal }.thenBy { it.modificato }.thenByDescending { it.dispositivo })
        return Voce(listOf(scelta.copy(versioni = v.tutteLeVersioni())))
    }

    private fun JsonElement?.isNumero() = this is JsonPrimitive && isNumber

    fun documenti(a: Documento, b: Documento): Documento {
        require(a.tipo == b.tipo)
        val voci = sortedMapOf<String, Voce>()
        voci.putAll(a.voci)
        for ((k, v) in b.voci) voci[k] = voci[k]?.let { voce(a.tipo, k, it, v) } ?: v
        return Documento(
            a.tipo, voci, a.altro + b.altro,
            (a.nonValide + b.nonValide).filterKeys { it !in voci },
        )
    }

    /** L'utente ha cambiato [chiave] qui: da [prima] a [valore]. Le altre varianti di un conflitto restano. */
    fun modificaLocale(voce: Voce?, prima: JsonElement?, valore: JsonElement?, io: Dispositivo, adesso: Long): Voce {
        val base = voce?.unica ?: voce?.varianti?.firstOrNull { Valori.uguali(it.valore, prima) }
        // Mai vista qui (primo collegamento): la modifica non sa nulla dell'altra, quindi non la supera.
        val conosciuta = base?.takeIf { Valori.uguali(it.valore, prima) }
        val nuova = Variante(
            valore,
            (conosciuta?.versioni ?: emptyMap()) + (io.id to (voce?.conteggio(io.id) ?: 0L) + 1),
            io.nome, adesso,
        )
        return normale((voce?.varianti ?: emptyList()).filter { it !== conosciuta } + nuova)
    }

    /** La decisione dell'utente: supera tutte le varianti, su ogni dispositivo. */
    fun decidi(voce: Voce, valore: JsonElement?, io: Dispositivo, adesso: Long): Voce =
        Voce(listOf(Variante(valore, voce.tutteLeVersioni() + (io.id to voce.conteggio(io.id) + 1), io.nome, adesso)))

    /**
     * Un valore corretto a mano nel file: stessa storia di quella che conosciamo, valore diverso.
     * Diventa una modifica nuova. Se la vedono in due, le due modifiche sono uguali e si fondono.
     */
    fun modificheAMano(noto: Documento, letto: Documento, io: Dispositivo, adesso: Long): Documento {
        val voci = letto.voci.mapValues { (k, v) ->
            val nota = noto.voci[k] ?: return@mapValues v
            normale(v.varianti.map { x ->
                val gemella = nota.varianti.firstOrNull { it.versioni == x.versioni }
                if (gemella == null || gemella.impronta == x.impronta) x
                else x.copy(
                    versioni = x.versioni + (io.id to maxOf(nota.conteggio(io.id), v.conteggio(io.id)) + 1),
                    dispositivo = A_MANO, modificato = adesso,
                )
            })
        }
        return letto.copy(voci = voci)
    }

    const val A_MANO = "modifica a mano"

    /** Due elenchi in uno: prima quello di qui, poi ciò che manca. */
    fun elenchi(a: JsonElement, b: JsonElement): JsonElement? {
        if (a !is JsonArray || b !is JsonArray) return null
        val visti = HashSet<String>()
        return JsonArray().also { u -> (a + b).forEach { if (visti.add(Valori.impronta(it))) u.add(it) } }
    }
}

data class Dispositivo(val id: String, val nome: String)
