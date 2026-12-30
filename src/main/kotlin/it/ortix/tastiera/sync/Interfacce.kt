package it.ortix.tastiera.sync

import com.google.gson.JsonElement

/** La cartella non si può usare: tolta, permesso revocato, memoria smontata. */
class CartellaNonDisponibile(motivo: String, causa: Throwable? = null) : Exception(motivo, causa)

/** La cartella scelta. Ogni metodo può lanciare [CartellaNonDisponibile]. */
interface Cartella {
    /** I nomi dei file in [sotto] (nullo: la cartella stessa). Una sottocartella che non c'è è vuota. */
    fun elenca(sotto: String? = null): List<String>

    /** Nullo se il file non c'è. Un file oltre [Formato.DIMENSIONE_MASSIMA] arriva troncato: risulterà rotto. */
    fun leggi(percorso: String): String?

    /** Mai a metà: file provvisorio, rilettura, poi il cambio di nome. */
    fun scrivi(percorso: String, testo: String)

    fun cancella(percorso: String)
}

/** Ciò che si può sapere guardando la cartella. Nessun valore dice se un dispositivo è aggiornato: qui non si può sapere. */
enum class Segnale { QUI, SOPRA, NON_TROVATO }

/**
 * Chi trova la cartella e sa qualcosa di Syncthing. Oggi risponde Android ([OrigineAndroid]); il resto
 * del codice non sa da dove arrivi la risposta, così un domani può darla un'altra app Ortix.
 */
interface Origine {
    /** La cartella che si può usare adesso; nullo se non è scelta o il permesso non vale più. Nessun file letto. */
    /** C'è ancora il permesso su [scelta]? */
    fun permessa(scelta: String): Boolean
    /** C'è una cartella con un permesso valido? */
    fun qualcuna(): Boolean
    fun nome(scelta: String): String
    fun cartella(scelta: String): Cartella
    fun segnale(scelta: String): Segnale
}

enum class Verdetto { APPLICA, CHIEDI, IGNORA }

/** I dati veri della tastiera. */
interface Magazzino {
    /** I valori presenti qui; per le impostazioni, solo quelli che l'utente ha scritto. */
    fun leggi(tipo: Tipo): Map<String, JsonElement>

    /** Il valore di fabbrica; nullo se la voce può non esserci (parole, temi, scorciatoie). */
    fun fabbrica(tipo: Tipo, chiave: String): JsonElement?

    /** Si può usare questo valore? CHIEDI se farebbe partire un'altra app. */
    fun controlla(tipo: Tipo, chiave: String, valore: JsonElement): Verdetto

    /**
     * Scrive tutto insieme. Valore nullo: togli la voce (torna di fabbrica). Rende le chiavi scritte
     * davvero: una lasciata fuori (memoria piena) non deve sembrare, al giro dopo, tolta dall'utente.
     */
    fun applica(tipo: Tipo, modifiche: Map<String, JsonElement?>): Set<String>

    /** Le misure di questo telefono. */
    fun misure(): Map<String, JsonElement>
    fun applicaMisure(misure: Map<String, JsonElement>)
}

/** La memoria privata della sincronizzazione. Scritture intere o niente. */
interface Archivio {
    fun leggiStato(): String?
    fun scriviStato(testo: String)
    fun copie(): List<String>
    fun leggiCopia(nome: String): String?
    fun scriviCopia(nome: String, testo: String)
    fun togliCopia(nome: String)
}
