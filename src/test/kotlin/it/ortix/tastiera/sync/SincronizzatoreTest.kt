package it.ortix.tastiera.sync

import com.google.gson.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Random

class SincronizzatoreTest {
    private val orologio = Orologio()
    private val cartella = CartellaFinta()
    private val a = Telefono("Uno", cartella, orologio)
    private val b = Telefono("Due", cartella, orologio)
    private val ciao = "parole/it/ciao"

    private fun insieme(volte: Int = 2) = repeat(volte) { a.giro(); b.giro() }

    // ── Unioni da sole ──

    @Test fun modificheDiverseSiUnisconoDaSole() {
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false)
        b.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 400)
        a.metti(Tipo.DIZIONARIO, "parole/it/ortica", 200)
        b.metti(Tipo.DIZIONARIO, "parole/it/basilico", 200)
        insieme()
        for (t in listOf(a, b)) {
            assertEquals(JsonPrimitive(false), t.ha(Tipo.IMPOSTAZIONI, "autocapitalisation"))
            assertTrue(Valori.uguali(json(400), t.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
            assertNotNull(t.ha(Tipo.DIZIONARIO, "parole/it/ortica"))
            assertNotNull(t.ha(Tipo.DIZIONARIO, "parole/it/basilico"))
            assertTrue(t.sync.conflitti().isEmpty())
        }
    }

    @Test fun laStessaParolaConPesiDiversiTieneIlPiuAlto() {
        a.metti(Tipo.DIZIONARIO, ciao, 100); b.metti(Tipo.DIZIONARIO, ciao, 220)
        insieme()
        assertTrue(Valori.uguali(json(220), a.ha(Tipo.DIZIONARIO, ciao)))
        assertTrue(a.sync.conflitti().isEmpty() && b.sync.conflitti().isEmpty())
    }

    @Test fun alPrimoCollegamentoIlValoreDiFabbricaNonFaConflitto() {
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false)
        a.giro(); b.giro()
        assertEquals(JsonPrimitive(false), b.ha(Tipo.IMPOSTAZIONI, "autocapitalisation"))
        assertTrue(b.sync.conflitti().isEmpty())
    }

    @Test fun unaModificaCheConosceLAltraVinceAncheConLOrologioIndietro() {
        a.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 400)
        a.giro(); b.giro()
        orologio.ora -= 40L * 24 * 3600 * 1000
        b.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 300)
        b.giro(); a.giro()
        assertTrue(Valori.uguali(json(300), a.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
        assertTrue(a.sync.conflitti().isEmpty())
    }

    @Test fun tornareAlValoreDiFabbricaArrivaAgliAltri() {
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false); insieme()
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", null); insieme()
        assertEquals(JsonPrimitive(true), b.ha(Tipo.IMPOSTAZIONI, "autocapitalisation"))
    }

    @Test fun unaVoceCheIlTelefonoNonRiesceASalvareNonDiventaUnaCancellazione() {
        a.metti(Tipo.DIZIONARIO, ciao, 100)
        b.dati.pieno = { it == ciao }
        insieme(3)
        assertNull(b.ha(Tipo.DIZIONARIO, ciao))
        assertNotNull(a.ha(Tipo.DIZIONARIO, ciao))
        b.dati.pieno = { false }
        insieme()
        assertNotNull(b.ha(Tipo.DIZIONARIO, ciao))
    }

    @Test fun senzaModificheNessunoRiscriveIFile() {
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false); b.metti(Tipo.DIZIONARIO, ciao, 100)
        a.metti(Tipo.IMPOSTAZIONI, "pref_primary_language", "en"); b.metti(Tipo.IMPOSTAZIONI, "pref_primary_language", "fr")
        insieme(3)
        val prima = cartella.scritture
        insieme(5)
        assertEquals(prima, cartella.scritture)
    }

    // ── Conflitti ──

    private fun litigio() {
        insieme()
        a.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 300)
        a.sync.esegui(CartellaFinta()) // annota la modifica di Uno al suo orario, senza che Due la veda
        orologio.ora += 3_600_000
        b.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 800)
        b.giro(); a.giro(); b.giro()
    }

    @Test fun dueValoriDiversiSiChiedonoENessunoCambiaPrimaDellaRisposta() {
        litigio()
        assertTrue(Valori.uguali(json(300), a.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
        assertTrue(Valori.uguali(json(800), b.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
        val ca = a.sync.conflitti().single(); val cb = b.sync.conflitti().single()
        assertEquals(ca.varianti, cb.varianti)
        assertEquals(setOf("Uno", "Due"), ca.varianti.map { it.dispositivo }.toSet())
        assertEquals(Motivo.PIU_RECENTE, ca.suggerimento.motivo)
        assertTrue(Valori.uguali(json(800), ca.suggerimento.valore))
        assertTrue(cartella.file.getValue("impostazioni.json").contains("alternative"))
    }

    @Test fun unaDecisioneValeOvunqueENonSiRichiede() {
        litigio()
        val c = a.sync.conflitti().single()
        assertEquals(1, a.sync.decidi(listOf(c to c.suggerimento.valore)))
        assertTrue(Valori.uguali(json(800), a.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
        insieme()
        assertTrue(a.sync.conflitti().isEmpty() && b.sync.conflitti().isEmpty())
        assertFalse(cartella.file.getValue("impostazioni.json").contains("alternative"))
    }

    @Test fun tenereIlProprioValoreLoPortaAnchAgliAltri() {
        litigio()
        val c = a.sync.conflitti().single()
        a.sync.decidi(listOf(c to c.qui)); insieme()
        assertTrue(Valori.uguali(json(300), b.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
        // Il valore scartato si può ripescare.
        val riga = a.sync.copie().first { it.motivo == Copia.Motivo.DECISIONE }.righe.single()
        assertTrue(Valori.uguali(json(800), riga.scartato))
        a.sync.ripesca(riga); insieme()
        assertTrue(Valori.uguali(json(800), b.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
    }

    @Test fun decisioniDiverseSuDueTelefoniTornanoAChiedere() {
        litigio()
        val altrove = Telefono("Uno", cartella.copia(), orologio) // solo per leggere la cartella di prima
        assertNotNull(altrove)
        val ca = a.sync.conflitti().single(); val cb = b.sync.conflitti().single()
        a.sync.decidi(listOf(ca to json(300))); b.sync.decidi(listOf(cb to json(800)))
        insieme()
        assertEquals(1, a.sync.conflitti().size)
        assertEquals(a.sync.conflitti().single().varianti, b.sync.conflitti().single().varianti)
    }

    @Test fun tolteDaUnaParteECambiateDallAltraSiChiedeESiProponeDiTenere() {
        val temaA = "temi/mio"
        a.metti(Tipo.TEMA, temaA, "v1"); insieme()
        a.metti(Tipo.TEMA, temaA, null); b.metti(Tipo.TEMA, temaA, "v2")
        insieme()
        val c = a.sync.conflitti().single()
        assertEquals(Motivo.TENUTA, c.suggerimento.motivo)
        assertEquals(JsonPrimitive("v2"), c.suggerimento.valore)
    }

    @Test fun perGliElenchiSiProponeLUnione() {
        a.metti(Tipo.LAYOUT, "layouts", elenco("latn_qwerty_it", "latn_dvorak"))
        b.metti(Tipo.LAYOUT, "layouts", elenco("latn_qwerty_it", "grek_qwerty"))
        insieme()
        val s = a.sync.conflitti().single().suggerimento
        assertEquals(Motivo.ELENCHI_UNITI, s.motivo)
        assertEquals(elenco("latn_qwerty_it", "latn_dvorak", "grek_qwerty"), s.valore)
    }

    @Test fun conOrologiAssurdiSiProponeIlValoreInUso() {
        val v = listOf(
            Variante(json(1), mapOf("a" to 1L), "Uno", 1_798_000_000_000L + 400L * 86_400_000),
            Variante(json(2), mapOf("b" to 1L), "Due", 1_798_000_000_000L),
        )
        val s = Suggerimenti.per(v, json(2), json(9), 1_798_000_000_000L)
        assertEquals(Motivo.OROLOGI_INCERTI, s.motivo)
        assertEquals(json(2), s.valore)
        assertEquals(Motivo.NON_DI_FABBRICA, Suggerimenti.per(v, json(2), json(2), 1_798_000_000_000L).motivo)
    }

    // ── Cancellazioni ──

    @Test fun unaParolaToltaNonRicompare() {
        a.metti(Tipo.DIZIONARIO, ciao, 100); insieme()
        assertNotNull(b.ha(Tipo.DIZIONARIO, ciao))
        b.metti(Tipo.DIZIONARIO, ciao, null)
        insieme(4)
        assertNull(a.ha(Tipo.DIZIONARIO, ciao)); assertNull(b.ha(Tipo.DIZIONARIO, ciao))
    }

    @Test fun unTelefonoFermoDaMesiNonRiportaLaParolaTolta() {
        a.metti(Tipo.DIZIONARIO, ciao, 100); insieme()
        val vecchia = cartella.file.getValue("dizionario.json")
        a.metti(Tipo.DIZIONARIO, ciao, null); a.giro()
        // Syncthing consegna in ritardo il file vecchio come copia in conflitto.
        cartella.file["dizionario.sync-conflict-20261226-101500-ABCDEF7.json"] = vecchia
        a.giro(); b.giro()
        assertNull(a.ha(Tipo.DIZIONARIO, ciao)); assertNull(b.ha(Tipo.DIZIONARIO, ciao))
    }

    @Test fun riaggiungereUnaParolaToltaFunziona() {
        a.metti(Tipo.DIZIONARIO, ciao, 100); insieme()
        a.metti(Tipo.DIZIONARIO, ciao, null); insieme()
        b.metti(Tipo.DIZIONARIO, ciao, 150); insieme()
        assertTrue(Valori.uguali(json(150), a.ha(Tipo.DIZIONARIO, ciao)))
    }

    @Test fun unFileMancanteNonEUnaCancellazione() {
        a.metti(Tipo.DIZIONARIO, ciao, 100); insieme()
        cartella.file.clear()
        a.giro()
        assertNotNull(a.ha(Tipo.DIZIONARIO, ciao))
        assertTrue(cartella.file.getValue("dizionario.json").contains(ciao))
    }

    // ── Copie di Syncthing ──

    @Test fun laCopiaSyncConflictSiUnisceESiTogie() {
        val separata = CartellaFinta()
        val c = Telefono("Tre", separata, orologio)
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false); a.giro()
        c.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 450); c.giro()
        val nome = "impostazioni.sync-conflict-20261226-101500-ABCDEF7.json"
        cartella.file[nome] = separata.file.getValue("impostazioni.json")
        a.giro()
        assertTrue(Valori.uguali(json(450), a.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
        assertEquals(JsonPrimitive(false), a.ha(Tipo.IMPOSTAZIONI, "autocapitalisation"))
        assertFalse(nome in cartella.file)
        assertTrue("la copia resta nel telefono", a.sync.copie().any { nome in it.file })
    }

    @Test fun seLaScritturaFallisceLaCopiaResta() {
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false); a.giro()
        val separata = CartellaFinta()
        Telefono("Tre", separata, orologio).apply { metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 450); giro() }
        val nome = "impostazioni.sync-conflict-20261226-101500-ABCDEF7.json"
        cartella.file[nome] = separata.file.getValue("impostazioni.json")
        cartella.fallisciScrittura = true
        try { a.giro(); fail() } catch (e: CartellaNonDisponibile) { /* atteso */ }
        assertTrue(nome in cartella.file)
        cartella.fallisciScrittura = false
        a.giro()
        assertFalse(nome in cartella.file)
        assertTrue(cartella.file.getValue("impostazioni.json").contains("longpress_timeout"))
    }

    @Test fun unaCopiaRottaRestaDoveESiSegnala() {
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false); a.giro()
        val nome = "impostazioni.sync-conflict-20261226-101500-ABCDEF7.json"
        cartella.file[nome] = "{\"formato\":1,"
        a.giro()
        assertTrue(nome in cartella.file)
        assertEquals(Problema.Genere.COPIA_ROTTA, a.sync.stato.problemi.single().genere)
    }

    // ── File rotti, interruzioni ──

    @Test fun unFileRottoNonAzzeraNullaENonSiRiscriveDaSolo() {
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false); a.metti(Tipo.DIZIONARIO, ciao, 100); insieme()
        for (rotto in listOf("", "{", "\u0000".repeat(50), cartella.file.getValue("impostazioni.json").dropLast(30))) {
            cartella.file["impostazioni.json"] = rotto
            b.metti(Tipo.DIZIONARIO, "parole/it/nuova${rotto.length}", 100)
            insieme()
            assertEquals(JsonPrimitive(false), a.ha(Tipo.IMPOSTAZIONI, "autocapitalisation"))
            assertEquals(rotto, cartella.file["impostazioni.json"])
            assertEquals(Problema.Genere.ROTTO, a.sync.stato.problemi.single().genere)
            assertNotNull("gli altri file vanno avanti", a.ha(Tipo.DIZIONARIO, "parole/it/nuova${rotto.length}"))
        }
        val ultimo = cartella.file.getValue("impostazioni.json")
        assertTrue(a.sync.ricostruisci(cartella, Tipo.IMPOSTAZIONI))
        assertTrue(a.sync.copie().any { it.file["impostazioni.json"] == ultimo })
        insieme()
        assertTrue(a.sync.stato.problemi.isEmpty())
        assertEquals(JsonPrimitive(false), b.ha(Tipo.IMPOSTAZIONI, "autocapitalisation"))
    }

    @Test fun unFilePiuNuovoNonSiSovrascrive() {
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false); a.giro()
        val nuovo = cartella.file.getValue("impostazioni.json").replace("\"formato\": 1", "\"formato\": 9")
        cartella.file["impostazioni.json"] = nuovo
        a.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 300); a.giro()
        assertEquals(nuovo, cartella.file["impostazioni.json"])
        assertFalse(a.sync.ricostruisci(cartella, Tipo.IMPOSTAZIONI))
    }

    @Test fun cartellaTolta_nienteCambiaEAlRitornoSiRiprende() {
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false); insieme()
        cartella.assente = true
        a.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 300)
        try { a.giro(); fail() } catch (e: CartellaNonDisponibile) { /* atteso */ }
        assertEquals(JsonPrimitive(false), a.ha(Tipo.IMPOSTAZIONI, "autocapitalisation"))
        cartella.assente = false
        insieme()
        assertTrue(Valori.uguali(json(300), b.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
    }

    @Test fun conLaTastieraApertaNonSiLeggeNeSiApplica() {
        b.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false); b.giro()
        cartella.letture = 0
        assertTrue(a.sync.esegui(cartella) { false }.interrotta)
        assertEquals(0, cartella.letture)
        assertNull(a.ha(Tipo.IMPOSTAZIONI, "autocapitalisation"))
        // Aperta a metà del primo file: l'unione è annotata, l'applicazione aspetta.
        var chiamate = 0
        a.sync.esegui(cartella) { ++chiamate <= 1 }
        assertNull(a.ha(Tipo.IMPOSTAZIONI, "autocapitalisation"))
        a.giro()
        assertEquals(JsonPrimitive(false), a.ha(Tipo.IMPOSTAZIONI, "autocapitalisation"))
        assertTrue(a.sync.conflitti().isEmpty())
    }

    @Test fun loStatoSopravviveAlRiavvioEUnoStatoRottoRicomincia() {
        a.metti(Tipo.DIZIONARIO, ciao, 100); insieme()
        val id = a.sync.stato.io.id
        a.riavvia()
        assertEquals(id, a.sync.stato.io.id)
        val s = cartella.scritture
        a.giro(); assertEquals(s, cartella.scritture)
        a.archivio.stato = a.archivio.stato!!.dropLast(40)
        a.riavvia()
        assertFalse(id == a.sync.stato.io.id)
        insieme()
        assertNotNull(a.ha(Tipo.DIZIONARIO, ciao))
        assertTrue(a.sync.conflitti().isEmpty())
    }

    // ── Copie e annullamento ──

    @Test fun annullareRimetteIValoriDiPrimaEArrivaAgliAltri() {
        a.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 400); insieme()
        b.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 900); b.metti(Tipo.DIZIONARIO, ciao, 100); insieme()
        val copie = a.sync.copie().filter { it.righe.isNotEmpty() }
        copie.forEach { a.sync.annulla(it) }
        assertTrue(Valori.uguali(json(400), a.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
        assertNull(a.ha(Tipo.DIZIONARIO, ciao))
        insieme()
        assertTrue(Valori.uguali(json(400), b.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
        assertNull(b.ha(Tipo.DIZIONARIO, ciao))
        assertTrue(a.sync.conflitti().isEmpty())
    }

    @Test fun annullareNonToccaCioCheEStatoCambiatoDopo() {
        b.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 900); b.giro(); a.giro()
        a.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 500)
        assertEquals(0, a.sync.annulla(a.sync.copie().single()))
        assertTrue(Valori.uguali(json(500), a.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
    }

    @Test fun siTengonoVentiCopie() {
        repeat(30) { i -> b.metti(Tipo.DIZIONARIO, "parole/it/parola$i", 100); b.giro(); a.giro() }
        assertEquals(Sincronizzatore.COPIE_TENUTE, a.sync.copie().size)
        assertTrue(a.sync.copie().first().righe.single().chiave.endsWith("parola29"))
    }

    // ── Modifiche a mano e valori sospetti ──

    @Test fun unValoreCorrettoAManoVale() {
        a.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 400); insieme()
        cartella.file["impostazioni.json"] = cartella.file.getValue("impostazioni.json").replace("\"valore\": 400", "\"valore\": 450")
        insieme()
        for (t in listOf(a, b)) {
            assertTrue(Valori.uguali(json(450), t.ha(Tipo.IMPOSTAZIONI, "longpress_timeout")))
            assertTrue(t.sync.conflitti().isEmpty())
        }
    }

    @Test fun unaScorciatoiaCheApreUnAppAspettaIlSi() {
        a.dati.chiedi = { it == "c/NE" }
        b.metti(Tipo.SCORCIATOIE, "c/NE", "intent"); b.metti(Tipo.SCORCIATOIE, "m/NE", "intent"); b.dati.chiedi = { true }
        b.giro(); a.giro()
        assertNull(a.ha(Tipo.SCORCIATOIE, "c/NE")); assertNotNull(a.ha(Tipo.SCORCIATOIE, "m/NE"))
        val d = a.sync.daConfermare().single()
        a.sync.conferma(d, true)
        assertNotNull(a.ha(Tipo.SCORCIATOIE, "c/NE"))
        assertTrue(a.sync.daConfermare().isEmpty())
    }

    @Test fun rifiutareUnaScorciatoiaLaToglieOvunque() {
        a.dati.chiedi = { true }
        b.metti(Tipo.SCORCIATOIE, "c/NE", "intent"); b.giro(); a.giro()
        a.sync.conferma(a.sync.daConfermare().single(), false)
        insieme()
        assertTrue(a.sync.daConfermare().isEmpty())
        assertNull(b.ha(Tipo.SCORCIATOIE, "c/NE"))
    }

    @Test fun unValoreNonUsabileRestaNelFileMaNonSiApplica() {
        a.dati.ignora = { it == "longpress_timeout" }
        b.metti(Tipo.IMPOSTAZIONI, "longpress_timeout", 400); insieme()
        assertNull(a.ha(Tipo.IMPOSTAZIONI, "longpress_timeout"))
        assertTrue(cartella.file.getValue("impostazioni.json").contains("longpress_timeout"))
        assertEquals(Problema.Genere.VALORI_NON_USABILI, a.sync.stato.problemi.single().genere)
    }

    // ── Riservatezza ──

    @Test fun cioCheEPrivatoNonEntraNellaCartella() {
        val segreti = PoliticaChiavi.MAI + setOf(
            "clipboard_history", "last_clip", "typed_text", "user_vocabulary", "bigram_model", "swipe_ml_traces",
            "backup_passphrase_ciphertext", "voice_input_enabled", "chiave_mai_vista",
        )
        segreti.forEach { k -> Tipo.entries.filter { it != Tipo.PAROLE_APPRESE }.forEach { a.metti(it, k, "SEGRETO") }; a.dati.misure[k] = json("SEGRETO") }
        a.metti(Tipo.PAROLE_APPRESE, "segretissima", 40)
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false)
        insieme()
        val tutto = cartella.file.entries.joinToString("\n")
        assertFalse(tutto.contains("SEGRETO")); assertFalse(tutto.contains("segretissima"))
        assertFalse("parole-apprese.json" in cartella.file)
        segreti.forEach { assertFalse(it, tutto.contains("\"$it\"")) }
    }

    @Test fun unFileNonPuoAccendereUnConsenso() {
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false); a.giro()
        cartella.file["impostazioni.json"] = cartella.file.getValue("impostazioni.json").replace("autocapitalisation", "on_device_learning_enabled")
        b.giro()
        assertNull(b.ha(Tipo.IMPOSTAZIONI, "on_device_learning_enabled"))
    }

    @Test fun leParoleAppreseSoloSeSiAccende() {
        a.metti(Tipo.PAROLE_APPRESE, "ortica", 5)
        a.sync.paroleApprese(true); insieme()
        assertTrue(cartella.file.getValue("parole-apprese.json").contains("ortica"))
        assertNull("Due non l'ha acceso", b.ha(Tipo.PAROLE_APPRESE, "ortica"))
        b.metti(Tipo.PAROLE_APPRESE, "ortica", 9)
        b.sync.paroleApprese(true); insieme()
        assertTrue(Valori.uguali(json(9), a.ha(Tipo.PAROLE_APPRESE, "ortica")))
        assertTrue(a.sync.conflitti().isEmpty())
        // Un uso in più non fa riscrivere il file.
        a.metti(Tipo.PAROLE_APPRESE, "ortica", 10)
        val s = cartella.scritture; insieme(); assertEquals(s, cartella.scritture)
    }

    // ── Misure ──

    @Test fun leMisureRestanoDiOgnunoESiCopianoSoloSuRichiesta() {
        a.dati.misure["keyboard_height"] = json(35); b.dati.misure["keyboard_height"] = json(20)
        insieme()
        assertTrue(Valori.uguali(json(20), b.dati.misure["keyboard_height"]))
        val altro = b.sync.stato.altri.single()
        assertEquals("Uno", altro.nome)
        assertTrue(b.sync.copiaMisure(cartella, altro.id))
        assertTrue(Valori.uguali(json(35), b.dati.misure["keyboard_height"]))
        val comuni = cartella.file.filterKeys { !it.startsWith("dispositivi/") }
        assertFalse(comuni.values.any { it.contains("keyboard_height") })
    }

    // ── Convergenza ──

    /** Tre telefoni, cartelle separate, consegne a caso (con copie in conflitto): alla fine sono uguali. */
    @Test fun modificheACasoFinisconoUgualiOvunque() {
        for (seme in 0L until 60L) {
            val r = Random(seme)
            val o = Orologio()
            val t = List(3) { Telefono("T$it", CartellaFinta(), o) }
            val ultimo = arrayOfNulls<String>(3) // il testo che Syncthing ha consegnato l'ultima volta
            val chiavi = listOf("temi/a", "temi/b", "theme")
            fun consegna(da: Int, verso: Int) {
                val f = "tema.json"
                val nuovo = t[da].cartella.file[f] ?: return
                val suo = t[verso].cartella.file[f]
                if (suo == nuovo) return
                if (suo != null && suo != ultimo[verso]) t[verso].cartella.file["tema.sync-conflict-20261226-101500-ABCDEF$da.json"] = suo
                t[verso].cartella.file[f] = nuovo; ultimo[verso] = nuovo
            }
            repeat(40) {
                val i = r.nextInt(3)
                when (r.nextInt(4)) {
                    0 -> { val k = chiavi[r.nextInt(3)]; t[i].metti(Tipo.TEMA, k, if (r.nextInt(4) == 0) null else "v${r.nextInt(5)}") }
                    1 -> t[i].giro()
                    2 -> consegna(i, (i + 1 + r.nextInt(2)) % 3)
                    3 -> t[i].sync.conflitti().firstOrNull()?.let { c -> t[i].sync.decidi(listOf(c to c.suggerimento.valore)) }
                }
            }
            repeat(4) { for (i in 0..2) { t[i].giro(); consegna(i, (i + 1) % 3); consegna(i, (i + 2) % 3) } }
            t[0].sync.conflitti().let { cs -> t[0].sync.decidi(cs.map { it to it.suggerimento.valore }) }
            repeat(4) { for (i in 0..2) { t[i].giro(); consegna(i, (i + 1) % 3); consegna(i, (i + 2) % 3) } }
            for (x in t) assertTrue("seme $seme", x.sync.conflitti().isEmpty())
            for (k in chiavi) {
                val valori = t.map { Valori.impronta(it.ha(Tipo.TEMA, k) ?: it.dati.fabbrica[k]) }.toSet()
                assertEquals("seme $seme, $k", 1, valori.size)
            }
            assertEquals("seme $seme", 1, t.map { it.cartella.file["tema.json"] }.toSet().size)
        }
    }
}
