package it.ortix.tastiera.sync

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive

/** Un valore arrivato da un altro dispositivo che farebbe partire un'app: aspetta un sì. */
data class DaConfermare(val tipo: Tipo, val chiave: String, val variante: Variante, val qui: JsonElement?)

data class Esito(
    val applicate: Int = 0,
    val scritti: List<String> = emptyList(),
    /** La tastiera si è aperta a metà: il resto al prossimo giro. */
    val interrotta: Boolean = false,
)

/**
 * Il giro di sincronizzazione (docs/progetto.md). Per ogni file: raccoglie le modifiche fatte qui, legge
 * il file e le sue copie `.sync-conflict`, unisce, mette da parte una copia, applica qui, riscrive il file.
 *
 * L'ordine conta: lo stato si salva prima di applicare e il file prima di togliere le copie di Syncthing.
 * Un'interruzione in qualunque punto lascia dati completi da almeno una parte.
 */
class Sincronizzatore(
    private val archivio: Archivio,
    private val magazzino: Magazzino,
    private val nomeDispositivo: String,
    private val adesso: () -> Long = System::currentTimeMillis,
) {
    private var memoria: Stato? = null

    @get:Synchronized
    val stato: Stato
        get() = memoria ?: archivio.leggiStato().let { testo ->
            Stato.leggi(testo, nomeDispositivo).also { nuovo ->
                memoria = nuovo
                // Il codice deve restare lo stesso anche se l'app si chiude ora.
                if (testo == null || !testo.contains(nuovo.io.id)) archivio.scriviStato(nuovo.scrivi())
            }
        }

    private fun salva(s: Stato) {
        if (s == memoria) return // niente di nuovo: niente scrittura
        archivio.scriviStato(s.scrivi())
        memoria = s
    }

    /** Una cartella scelta a mano, o nessuna. */
    @Synchronized fun collega(cartella: String?) = salva(
        stato.copy(cartella = cartella, ortix = false, percorsoOrtix = null, problemi = emptyList(), altri = emptyList()),
    )

    /** La cartella assegnata da Ortix. Se è già quella in uso non si azzera niente. */
    @Synchronized fun collegaOrtix(cartella: String, percorso: String?) {
        val base = if (cartella == stato.cartella) stato else stato.copy(problemi = emptyList(), altri = emptyList())
        salva(base.copy(cartella = cartella, ortix = true, ortixNo = false, percorsoOrtix = percorso))
    }

    @Synchronized fun riaccetta() = salva(stato.copy(ortixNo = false))

    @Synchronized fun scollegaPerScelta() {
        collega(null)
        salva(stato.copy(ortixNo = true))
    }
    @Synchronized fun rinomina(nome: String) = salva(stato.copy(io = stato.io.copy(nome = nome.trim().take(60).ifBlank { nomeDispositivo })))
    @Synchronized fun paroleApprese(si: Boolean) = salva(stato.copy(paroleApprese = si))

    private fun tipi() = Tipo.entries.filter { it != Tipo.PAROLE_APPRESE || stato.paroleApprese }

    // ── Il giro ────────────────────────────────────────────────────────────

    /**
     * @param puoContinuare falso quando la tastiera è aperta: si smette fra un file e l'altro e non si applica.
     * @throws CartellaNonDisponibile la cartella non c'è più; qui non è cambiato nulla.
     */
    @Synchronized
    fun esegui(cartella: Cartella, puoContinuare: () -> Boolean = { true }): Esito {
        val nomi = cartella.elenca()
        var esito = Esito()
        val problemi = mutableListOf<Problema>()
        for (tipo in tipi()) {
            if (!puoContinuare()) return esito.copy(interrotta = true)
            esito = giro(tipo, cartella, nomi, puoContinuare, esito, problemi)
        }
        if (!puoContinuare()) return esito.copy(interrotta = true)
        esito = esito.copy(scritti = esito.scritti + scriviMisure(cartella))
        if (LEGGIMI !in nomi) cartella.scrivi(LEGGIMI, Testi.LEGGIMI)
        salva(stato.copy(ultima = adesso(), problemi = problemi, altri = leggiAltri(cartella)))
        return esito
    }

    private fun giro(
        tipo: Tipo, cartella: Cartella, nomi: List<String>, puoContinuare: () -> Boolean,
        finora: Esito, problemi: MutableList<Problema>,
    ): Esito {
        val ora = adesso()
        raccogli(tipo, ora)
        val prima = stato.documento(tipo)

        val testi = linkedMapOf<String, String>()
        val testo = cartella.leggi(tipo.file)
        val letto = testo?.let { testi[tipo.file] = it; Formato.leggi(it, tipo) }
        when (letto) {
            is Lettura.Rotta -> {
                problemi += Problema(tipo.file, Problema.Genere.ROTTO, letto.motivo)
                return finora
            }
            is Lettura.TroppoNuova -> {
                problemi += Problema(tipo.file, Problema.Genere.TROPPO_NUOVO, letto.formato.toString())
                return finora
            }
            else -> Unit
        }
        var unito = prima.documento
        val daUnire = mutableListOf<Documento>()
        (letto as? Lettura.Letta)?.let { daUnire += it.documento }

        val copieUnite = mutableListOf<String>()
        for (nome in nomi.filter { CopieSyncthing.originale(it) == tipo.file }.sorted()) {
            val t = cartella.leggi(nome) ?: continue
            when (val l = Formato.leggi(t, tipo)) {
                is Lettura.Letta -> { testi[nome] = t; daUnire += l.documento; copieUnite += nome }
                is Lettura.Rotta -> problemi += Problema(nome, Problema.Genere.COPIA_ROTTA, l.motivo)
                is Lettura.TroppoNuova -> problemi += Problema(nome, Problema.Genere.TROPPO_NUOVO, l.formato.toString())
            }
        }
        for (d in daUnire) unito = Unione.documenti(unito, Unione.modificheAMano(prima.documento, d, stato.io, ora))
        if (unito.nonValide.isNotEmpty()) {
            problemi += Problema(tipo.file, Problema.Genere.VOCI_NON_VALIDE, unito.nonValide.keys.take(5).joinToString())
        }

        val arrivato = unito != prima.documento
        val piano = piano(tipo, unito, prima.visto)
        if (piano.inutilizzabili.isNotEmpty()) {
            problemi += Problema(tipo.file, Problema.Genere.VALORI_NON_USABILI, piano.inutilizzabili.take(5).joinToString())
        }
        val applicaOra = piano.modifiche.isNotEmpty() && puoContinuare()
        if (arrivato && (applicaOra || copieUnite.isNotEmpty()) || applicaOra) {
            val locale = magazzino.leggi(tipo)
            val righe = if (!applicaOra) emptyList()
            else piano.modifiche.map { (k, v) -> RigaCopia(tipo, k, locale[k], v) }
            mettiDaParte(Copia.Motivo.UNIONE, righe, testi)
        }
        aggiorna(tipo) { it.copy(documento = unito) }

        var applicate = 0
        if (applicaOra) applicate = applica(tipo, piano.modifiche)

        val scritti = mutableListOf<String>()
        val nuovo = Formato.scrivi(stato.documento(tipo).documento)
        val giaCosi = letto is Lettura.Letta && Formato.scrivi(letto.documento) == nuovo
        val vuoto = letto == null && unito.voci.isEmpty() && unito.nonValide.isEmpty()
        if (!giaCosi && !vuoto) {
            cartella.scrivi(tipo.file, nuovo)
            scritti += tipo.file
        }
        // Solo ora: ciò che c'era nelle copie è nel file, nello stato e nella copia di sicurezza.
        copieUnite.forEach(cartella::cancella)
        return finora.copy(applicate = finora.applicate + applicate, scritti = finora.scritti + scritti)
    }

    /** Le modifiche fatte qui dall'ultima volta entrano nello stato. */
    private fun raccogli(tipo: Tipo, ora: Long) {
        val s = stato.documento(tipo)
        val locale = magazzino.leggi(tipo).filterKeys { PoliticaChiavi.appartiene(it, tipo) }
        val voci = s.documento.voci.toSortedMap()
        val visto = s.visto.toMutableMap()
        for (chiave in locale.keys + s.visto.keys) {
            val fabbrica = magazzino.fabbrica(tipo, chiave)
            val prima = s.visto[chiave] ?: fabbrica
            val ora_ = locale[chiave] ?: fabbrica
            if (Valori.uguali(prima, ora_) || tipo == Tipo.PAROLE_APPRESE && !contaDavvero(prima, ora_)) continue
            // Già applicato, ma l'app si è chiusa prima di annotarlo: non è una modifica dell'utente.
            val gia = voci[chiave]?.unica?.let { Valori.uguali(it.valore ?: fabbrica, ora_) } ?: false
            if (!gia) voci[chiave] = Unione.modificaLocale(voci[chiave], prima, ora_, stato.io, ora)
            if (ora_ == null) visto.remove(chiave) else visto[chiave] = ora_
        }
        if (voci != s.documento.voci || visto != s.visto) {
            aggiorna(tipo) { StatoDocumento(s.documento.copy(voci = voci, nonValide = s.documento.nonValide - voci.keys), visto) }
        }
    }

    /** I conteggi delle parole apprese crescono a ogni uso: si annota solo un raddoppio, o una parola tolta. */
    private fun contaDavvero(prima: JsonElement?, ora: JsonElement?): Boolean {
        if (prima == null || ora == null) return true
        return runCatching { ora.asLong >= prima.asLong * 2 || ora.asLong < prima.asLong }.getOrDefault(true)
    }

    private class Piano(val modifiche: Map<String, JsonElement?>, val daConfermare: List<DaConfermare>, val inutilizzabili: List<String>)

    private fun piano(tipo: Tipo, d: Documento, visto: Map<String, JsonElement>): Piano {
        val modifiche = linkedMapOf<String, JsonElement?>()
        val confermare = mutableListOf<DaConfermare>()
        val inutili = mutableListOf<String>()
        for ((chiave, voce) in d.voci) {
            val v = voce.unica ?: continue // un conflitto aperto: ognuno tiene il suo
            val fabbrica = magazzino.fabbrica(tipo, chiave)
            val qui = visto[chiave] ?: fabbrica
            if (Valori.uguali(v.valore ?: fabbrica, qui)) continue
            if (!PoliticaChiavi.appartiene(chiave, tipo)) { inutili += chiave; continue }
            when (if (v.valore == null) Verdetto.APPLICA else magazzino.controlla(tipo, chiave, v.valore)) {
                Verdetto.APPLICA -> modifiche[chiave] = v.valore
                Verdetto.CHIEDI -> confermare += DaConfermare(tipo, chiave, v, visto[chiave])
                // Parole apprese oltre il limite di questo telefono: previsto, non è un problema da mostrare.
                Verdetto.IGNORA -> if (tipo != Tipo.PAROLE_APPRESE) inutili += chiave
            }
        }
        return Piano(modifiche, confermare, inutili)
    }

    /** Applica, saltando ciò che è cambiato qui nel frattempo: sarà una modifica del prossimo giro. */
    private fun applica(tipo: Tipo, modifiche: Map<String, JsonElement?>): Int {
        val visto = stato.documento(tipo).visto
        val locale = magazzino.leggi(tipo)
        val ferme = modifiche.filterKeys { k ->
            val fabbrica = magazzino.fabbrica(tipo, k)
            tipo == Tipo.PAROLE_APPRESE || Valori.uguali(locale[k] ?: fabbrica, visto[k] ?: fabbrica)
        }
        if (ferme.isEmpty()) return 0
        val scritte = magazzino.applica(tipo, ferme)
        aggiorna(tipo) { s ->
            val nuovo = s.visto.toMutableMap()
            ferme.filterKeys { it in scritte }.forEach { (k, v) -> if (v == null) nuovo.remove(k) else nuovo[k] = v }
            s.copy(visto = nuovo)
        }
        return scritte.size
    }

    private fun aggiorna(tipo: Tipo, f: (StatoDocumento) -> StatoDocumento) =
        salva(stato.copy(documenti = stato.documenti + (tipo to f(stato.documento(tipo)))))

    // ── Misure del dispositivo ─────────────────────────────────────────────

    private fun fileMisure(id: String) = "$DISPOSITIVI/$id.json"

    private fun scriviMisure(cartella: Cartella): List<String> {
        val io = stato.io
        val misure = JsonObject().also { o ->
            magazzino.misure().toSortedMap().forEach { (k, v) ->
                if (PoliticaChiavi.destinazione(k) == PoliticaChiavi.Destinazione.DISPOSITIVO) o.add(k, Valori.canonico(v))
            }
        }
        val percorso = fileMisure(io.id)
        val vecchio = cartella.leggi(percorso)?.let { t -> runCatching { Formato.leggiOggetto(t) }.getOrNull() }
        if (vecchio != null && Valori.uguali(vecchio.get("misure"), misure) &&
            (vecchio.get("nome") as? JsonPrimitive)?.asString == io.nome
        ) return emptyList()
        val o = JsonObject().apply {
            addProperty("app", Formato.APP); addProperty("tipo", "dispositivo"); addProperty("formato", Formato.VERSIONE)
            addProperty("id", io.id); addProperty("nome", io.nome); addProperty("aggiornato", Formato.data(adesso()))
            add("misure", misure)
        }
        cartella.scrivi(percorso, com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o) + "\n")
        return listOf(percorso)
    }

    private fun leggiAltri(cartella: Cartella): List<AltroDispositivo> = cartella.elenca(DISPOSITIVI)
        .filter { it.endsWith(".json") && CopieSyncthing.originale(it) == null }
        .mapNotNull { misureDi(cartella, it.removeSuffix(".json"))?.first }
        .filter { it.id != stato.io.id }
        .sortedByDescending { it.aggiornato }

    private fun misureDi(cartella: Cartella, id: String): Pair<AltroDispositivo, Map<String, JsonElement>>? = try {
        val o = Formato.leggiOggetto(cartella.leggi(fileMisure(id))!!)
        require(o.get("formato").asInt == Formato.VERSIONE && o.get("id").asString == id)
        AltroDispositivo(id, o.get("nome").asString.take(80), Formato.istante(o.get("aggiornato").asString) ?: 0L) to
            o.getAsJsonObject("misure").entrySet()
                .filter { PoliticaChiavi.destinazione(it.key) == PoliticaChiavi.Destinazione.DISPOSITIVO }
                .associate { it.key to it.value }
    } catch (e: CartellaNonDisponibile) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** Copia qui le misure di un altro dispositivo, su richiesta. */
    @Synchronized
    fun copiaMisure(cartella: Cartella, id: String): Boolean {
        val misure = misureDi(cartella, id)?.second ?: return false
        magazzino.applicaMisure(misure)
        return true
    }

    // ── Decisioni ──────────────────────────────────────────────────────────

    @Synchronized
    fun conflitti(): List<Conflitto> = tipi().flatMap { tipo ->
        val s = stato.documento(tipo)
        s.documento.voci.filterValues { it.inConflitto }.map { (k, v) ->
            val fabbrica = magazzino.fabbrica(tipo, k)
            val qui = s.visto[k] ?: fabbrica
            Conflitto(tipo, k, v.varianti, qui, Suggerimenti.per(v.varianti, qui, fabbrica, adesso()))
        }
    }

    @Synchronized
    fun daConfermare(): List<DaConfermare> = tipi().flatMap { t ->
        val s = stato.documento(t)
        piano(t, s.documento, s.visto).daConfermare
    }

    /**
     * Applica le scelte dell'utente. Una scelta su un conflitto cambiato nel frattempo si salta: non ha
     * più davanti ciò che ha visto. Rende quante ne ha accolte; la cartella si aggiorna al giro dopo.
     */
    @Synchronized
    fun decidi(scelte: List<Pair<Conflitto, JsonElement?>>): Int {
        val buone = scelte.filter { (c, _) -> stato.documento(c.tipo).documento.voci[c.chiave]?.varianti == c.varianti }
        if (buone.isEmpty()) return 0
        buone.groupBy { it.first.tipo }.forEach { (tipo, _) -> raccogli(tipo, adesso()) }
        val righe = mutableListOf<RigaCopia>()
        val decise = buone.filter { (c, v) ->
            // Un valore che qui non si può usare (o che aprirebbe un'app) non si accetta per sbaglio da un elenco.
            v == null || magazzino.controlla(c.tipo, c.chiave, v) != Verdetto.IGNORA
        }
        for ((c, v) in decise) {
            val scartato = c.varianti.firstOrNull { !Valori.uguali(it.valore, v) }?.valore
            righe += RigaCopia(c.tipo, c.chiave, stato.documento(c.tipo).visto[c.chiave], v, scartato)
        }
        if (righe.isEmpty()) return 0
        mettiDaParte(Copia.Motivo.DECISIONE, righe, emptyMap())
        for ((tipo, gruppo) in decise.groupBy { it.first.tipo }) {
            aggiorna(tipo) { s ->
                val voci = s.documento.voci.toSortedMap()
                gruppo.forEach { (c, v) -> voci[c.chiave] = Unione.decidi(voci.getValue(c.chiave), v, stato.io, adesso()) }
                s.copy(documento = s.documento.copy(voci = voci))
            }
            val visto = stato.documento(tipo).visto
            applica(tipo, gruppo.map { it.first.chiave to it.second }.toMap().filter { (k, v) ->
                val fabbrica = magazzino.fabbrica(tipo, k)
                !Valori.uguali(v ?: fabbrica, visto[k] ?: fabbrica)
            })
        }
        return decise.size
    }

    /** Il sì (o il no) a un valore che farebbe partire un'altra app. */
    @Synchronized
    fun conferma(d: DaConfermare, accetta: Boolean) {
        val voce = stato.documento(d.tipo).documento.voci[d.chiave]
        if (voce?.unica != d.variante) return
        if (accetta) {
            mettiDaParte(Copia.Motivo.DECISIONE, listOf(RigaCopia(d.tipo, d.chiave, d.qui, d.variante.valore)), emptyMap())
            applica(d.tipo, mapOf(d.chiave to d.variante.valore))
        } else {
            aggiorna(d.tipo) { s ->
                val mia = Unione.decidi(voce, d.qui ?: magazzino.fabbrica(d.tipo, d.chiave), stato.io, adesso())
                s.copy(documento = s.documento.copy(voci = s.documento.voci + (d.chiave to mia)))
            }
        }
    }

    // ── Copie e annullamento ───────────────────────────────────────────────

    private fun mettiDaParte(motivo: Copia.Motivo, righe: List<RigaCopia>, file: Map<String, String>) {
        val esistenti = archivio.copie()
        var n = adesso()
        while ("$n" in esistenti) n++
        archivio.scriviCopia("$n", Copia("$n", n, motivo, righe, file).scrivi())
        (esistenti + "$n").sortedBy { it.toLongOrNull() ?: 0L }.dropLast(COPIE_TENUTE).forEach(archivio::togliCopia)
    }

    @Synchronized
    fun copie(): List<Copia> = archivio.copie().mapNotNull { n -> archivio.leggiCopia(n)?.let { Copia.leggi(n, it) } }
        .sortedByDescending { it.quando }

    /**
     * Rimette i valori di prima. Sono una modifica nuova di questo dispositivo: al prossimo giro arriva anche
     * agli altri. Ciò che l'utente ha cambiato dopo l'unione resta. Rende quante voci sono tornate indietro.
     */
    @Synchronized
    fun annulla(copia: Copia): Int {
        var tornate = 0
        for ((tipo, righe) in copia.righe.groupBy { it.tipo }) {
            val locale = magazzino.leggi(tipo)
            val indietro = righe.filter { r ->
                val fabbrica = magazzino.fabbrica(tipo, r.chiave)
                Valori.uguali(locale[r.chiave] ?: fabbrica, r.dopo ?: fabbrica) && !Valori.uguali(r.prima ?: fabbrica, r.dopo ?: fabbrica)
            }
            if (indietro.isNotEmpty()) magazzino.applica(tipo, indietro.associate { it.chiave to it.prima })
            tornate += indietro.size
            raccogli(tipo, adesso())
        }
        archivio.scriviCopia(copia.nome, copia.copy(annullata = true).scrivi())
        return tornate
    }

    /** Usa il valore scartato in una decisione. */
    @Synchronized
    fun ripesca(r: RigaCopia) {
        val v = r.scartato
        if (v != null && magazzino.controlla(r.tipo, r.chiave, v) == Verdetto.IGNORA) return
        magazzino.applica(r.tipo, mapOf(r.chiave to v))
        raccogli(r.tipo, adesso())
    }

    /** Riscrive un file rotto con i dati di questo dispositivo, dopo averne messo da parte il testo. */
    @Synchronized
    fun ricostruisci(cartella: Cartella, tipo: Tipo): Boolean {
        val testo = cartella.leggi(tipo.file)
        if (testo != null) {
            if (Formato.leggi(testo, tipo) !is Lettura.Rotta) return false
            mettiDaParte(Copia.Motivo.FILE_ROTTO, emptyList(), mapOf(tipo.file to testo))
        }
        raccogli(tipo, adesso())
        cartella.scrivi(tipo.file, Formato.scrivi(stato.documento(tipo).documento))
        salva(stato.copy(problemi = stato.problemi.filterNot { it.file == tipo.file && it.genere == Problema.Genere.ROTTO }))
        return true
    }

    companion object {
        const val DISPOSITIVI = "dispositivi"
        const val LEGGIMI = "LEGGIMI.txt"
        const val COPIE_TENUTE = 20
    }
}

/** Le copie che Syncthing crea quando due dispositivi cambiano lo stesso file: `nome.sync-conflict-DATA-ORA-CODICE.json`. */
object CopieSyncthing {
    private val NOME = Regex("""^(.+)\.sync-conflict-\d{8}-\d{6}-[A-Z0-9]+(\.[^.]+)$""")

    /** Il nome del file di cui [nome] è una copia, o nullo. */
    fun originale(nome: String): String? = NOME.matchEntire(nome)?.let { it.groupValues[1] + it.groupValues[2] }
}

object Testi {
    val LEGGIMI = """
        |Ortix Tastiera: impostazioni condivise
        |
        |Questi file li scrive la tastiera. Puoi leggerli e, volendo, correggere a mano un "valore".
        |
        |impostazioni.json    comportamento, lingue, correzione
        |layout.json          layout e tasti extra
        |tema.json            tema, aspetto, temi personali
        |dizionario.json      parole aggiunte, escluse e priorità
        |scorciatoie.json     scorrimenti brevi personalizzati
        |parole-apprese.json  solo se l'hai acceso nell'app
        |dispositivi/         misure e vibrazione di ogni telefono: ognuno scrive solo il suo
        |
        |Qui non ci sono mai: testo che scrivi, appunti, tracce degli scorrimenti, password.
        |Attenzione: le scorciatoie di testo che crei tu contengono il testo che ci hai messo.
        |
        |Un file cancellato torna al prossimo giro. Per smettere, scollega la cartella nell'app.
        |
    """.trimMargin()
}
