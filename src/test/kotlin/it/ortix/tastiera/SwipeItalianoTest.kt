package it.ortix.tastiera

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.AfterClass
import org.junit.Assume
import org.junit.BeforeClass
import org.junit.Test
import tribixbite.cleverkeys.a11y.KeyboardGeometry
import tribixbite.cleverkeys.swipe.CtcMappedLayoutBuilder
import tribixbite.cleverkeys.swipe.CtcReplayEngine
import tribixbite.cleverkeys.swipe.KeyLetter
import tribixbite.cleverkeys.swipe.LayoutXmlRows
import tribixbite.cleverkeys.swipe.OnnxCtcEmissionModel
import tribixbite.cleverkeys.swipe.ctc.CtcAzProjection
import tribixbite.cleverkeys.swipe.ctc.CtcCkdtLexicon
import tribixbite.cleverkeys.swipe.ctc.CtcDecodedSlate
import tribixbite.cleverkeys.swipe.ctc.CtcFuzzyRescue
import tribixbite.cleverkeys.swipe.ctc.CtcLexiconMerge
import tribixbite.cleverkeys.swipe.ctc.CtcLexiconTrie
import tribixbite.cleverkeys.swipe.ctc.CtcScoringParams
import tribixbite.cleverkeys.swipe.ctc.CtcSlateAssembly
import tribixbite.cleverkeys.swipe.ctc.CtcSurfaceForms
import tribixbite.cleverkeys.swipe.ctc.CtcSwipeDecoder
import tribixbite.cleverkeys.swipe.ctc.CtcUserWords
import tribixbite.cleverkeys.swipe.geometric.CkdtDictionaryReader
import tribixbite.cleverkeys.swipe.geometric.GeoLayoutFixtures
import tribixbite.cleverkeys.swipe.geometric.GeoTraceSynthesizer
import tribixbite.cleverkeys.swipe.geometric.GeoTraceSynthesizer.DoubleLetterMode
import tribixbite.cleverkeys.swipe.geometric.GeoTraceSynthesizer.Tier
import tribixbite.cleverkeys.swipe.geometric.LayoutProjection

/**
 * Misura dello swipe italiano: motore, modello, dizionario e layout spediti, parole comuni.
 *
 * Le tracce sono SINTETICHE (rumore gaussiano, angoli tagliati, punta che scappa oltre l'ultimo
 * tasto), non dita vere: servono a confrontare e a non peggiorare, non a promettere una
 * precisione. Ogni parola è isolata, senza il contesto della frase. Una parola conta come giusta
 * solo se è scritta uguale, accento compreso.
 */
class SwipeItalianoTest {

    private companion object {
        val AZ = CharArray(26) { 'a' + it }
        const val LAYOUT = "latn_qwerty_it"
        const val MODEL = "src/main/assets/models/ctc_swipe_encoder.onnx"
        const val W = 1000f
        const val H = 500f
        const val SEMI = 3
        const val CON_INGLESE = "italiano e inglese"
        const val SOLO_ITALIANO = "solo italiano"
        const val TOTALE = "TOTALE"
        var env: OrtEnvironment? = null
        var session: OrtSession? = null

        @BeforeClass
        @JvmStatic
        fun apri() {
            if (!CtcReplayEngine.ortAvailable()) return
            env = OrtEnvironment.getEnvironment()
            val o = OrtSession.SessionOptions()
            o.setIntraOpNumThreads(2)
            session = env!!.createSession(File(MODEL).readBytes(), o)
        }

        @AfterClass
        @JvmStatic
        fun chiudi() {
            runCatching { session?.close() }
        }
    }

    private val gruppi: Map<String, List<String>> = linkedMapOf(
        "comuni" to """
            ciao grazie prego buongiorno buonasera casa lavoro tempo giorno anno mondo uomo
            donna bambino amico amica madre padre strada scuola libro acqua pane vino caffè
            macchina treno aereo mare montagna sole luna notte mattina sera oggi domani ieri
            sempre mai ancora adesso dopo prima quando dove come quanto quale chi cosa niente
            qualcosa qualcuno molto poco tanto troppo bene male meglio peggio grande piccolo
            nuovo vecchio bello brutto buono cattivo lungo corto alto basso facile difficile
            importante possibile sicuro libero pronto stanco felice triste bianco nero rosso
            verde giallo parlare mangiare bere dormire andare venire fare dire sapere volere
            potere dovere vedere sentire leggere scrivere comprare aprire chiudere aspettare
            trovare portare mettere prendere tornare uscire arrivare partire chiamare telefono
            messaggio computer problema soluzione domanda risposta riunione settimana mese
            gennaio dicembre lunedì venerdì sabato domenica famiglia mercato ristorante stazione
            ospedale medico numero indirizzo italiano questo quello quindi allora invece durante
            secondo insieme davvero forse almeno
        """,
        "accentate" to """
            perché città più così però università già può sarà poiché finché qualità attività
            società libertà verità possibilità metà età gioventù virtù lunedì martedì giovedì
            benché anziché affinché papà caffè farò andrò sarò verrà potrà
        """,
        "doppie" to """
            palla mamma nonno sette otto tutto tutti fatto detto letto latte notte gatto
            cappello capello spalla bella anno ragazzo ragazza pizza piazza palazzo prezzo pezzo
            mezzo tetto petto freddo leggero oggetto soggetto progetto abbastanza abbiamo
            dobbiamo vorrei correre terra guerra birra carro troppo gruppo
        """,
        "simili" to """
            pala palla nono nonno sete sette casa cassa capello cappello note notte caro carro
            pena penna copia coppia sera serra tuta tutta fato fatto rosa rossa cane canne
            camino cammino sono sonno dona donna eco ecco pane panne mare mele male mano meno
            mente monte parte porta porto posto pesto resto vero vera pollo polo
        """,
    ).mapValues { (_, v) -> v.trim().split(Regex("\\s+")) }

    private class Conto { var n = 0; var primo = 0; var tre = 0 }

    @Test
    fun prima_scelta_e_prime_tre() {
        Assume.assumeTrue("librerie native ONNX assenti", session != null)
        val parole = gruppi.values.flatten().distinct()
        assertWithMessage("parole distinte").that(parole.size).isAtLeast(200)

        val voci = File("src/main/assets/dictionaries/it_enhanced.bin").inputStream()
            .use { CkdtDictionaryReader.readEntries(it) }
        val uniti = CtcLexiconMerge.merge(CtcCkdtLexicon.frequencyPairs(voci), emptyList(), emptySet())
        val lessico = CtcAzProjection.projectLexicon(uniti)
        val trie = CtcLexiconTrie.loadFromFrequencyMap(AZ, lessico.freqs)
        val soccorso = CtcFuzzyRescue.fromFrequencies(lessico.freqs, AZ.toSet())
        val params = CtcScoringParams.presetFor("it", topK = 8)

        val rects = KeyboardGeometry.computeKeyRects(
            LayoutXmlRows.parse(File("src/main/layouts/$LAYOUT.xml")),
            KeyboardGeometry.Params(keyWidth = 100f, rowHeight = 160f, marginTop = 0f, marginLeft = 0f),
        )
        val board = CtcMappedLayoutBuilder.build(rects, AZ, CtcAzProjection::project)!!
        val decoder = CtcSwipeDecoder(OnnxCtcEmissionModel(env!!, session!!), board.layout, trie, params)
        // L'app parte con l'inglese come seconda lingua: la lista mostrata è l'unione delle due.
        val inglese = CtcReplayEngine.build("en").use { CtcLexiconMerge.merge(it.baseLexiconPairs(), emptyList(), emptySet()) }
        val paramsEn = CtcScoringParams.presetFor("en", topK = 8)
        val decoderEn = CtcSwipeDecoder(
            OnnxCtcEmissionModel(env!!, session!!), board.layout,
            CtcLexiconTrie.loadStrippingNonAlphabet(AZ, inglese), paramsEn,
        )
        val geo = GeoLayoutFixtures.load(
            File("src/main/layouts/$LAYOUT.xml"), includeLocCorners = true, appendBottomRow = false, aspect = W / H,
        )

        // Dal riquadro del generatore a quello del modello: le stesse tre lettere nei due riquadri.
        fun modello(c: Char): Pair<Double, Double> {
            val b = rects.first { KeyLetter.centreLetterOf(it.kv) == c }.bounds
            return ((b.left + b.right) / 2f - board.originX) * board.invW.toDouble() to
                ((b.top + b.bottom) / 2f - board.originY) * board.invH.toDouble()
        }
        fun generatore(c: Char) = geo.keys[LayoutProjection.project(c.toString(), geo)!![0]]
        val (qx, qy) = modello('q'); val px = modello('p').first; val zy = modello('z').second
        val gq = generatore('q'); val gp = generatore('p'); val gz = generatore('z')
        val ax = (px - qx) / (gp.cx - gq.cx)
        val ay = (zy - qy) / (gz.cy - gq.cy)

        val sintesi = GeoTraceSynthesizer()
        val righe = ArrayList<String>()
        val sbagliate = java.util.TreeMap<String, String>()
        val totale = HashMap<Tier, Conto>()
        for (tier in Tier.entries) {
            val conti = LinkedHashMap<String, Conto>()
            for (w in parole) for (s in 0 until SEMI) {
                // Chi scorre di solito non segna la doppia: due volte su tre passata unica.
                val modo = if (s == 2) DoubleLetterMode.DWELL else DoubleLetterMode.NONE
                val tr = sintesi.synthesize(w, geo, W, H, tier, modo, w.hashCode() * 31L + s)
                    ?: error("non tracciabile: $w")
                val x = DoubleArray(tr.size) { qx + (tr[it].x / W - gq.cx) * ax }
                val y = DoubleArray(tr.size) { qy + (tr[it].y / H - gq.cy) * ay }
                val t = DoubleArray(tr.size) { (tr[it].tMillis - tr[0].tMillis).toDouble() }
                val r = decoder.decodeDetailed(x, y, t)
                val vis = CtcSurfaceForms.expand(r.candidates, lessico.display, lessico.alternates, params.lambda, 8, params::frequencyScore)
                val extra = soccorso.find(r.greedy, r.candidates.mapTo(HashSet()) { it.word })
                    .map { lessico.display[it] ?: it }
                val (soloIt, puntiIt) = CtcFuzzyRescue.mergeIntoBeam(
                    vis.map { it.word }, CtcSlateAssembly.softmaxPermille(vis.map { it.finalScore }), extra, 8,
                )
                val en = decoderEn.decode(x, y, t).take(8)
                val due = CtcSlateAssembly.dual(
                    CtcDecodedSlate("it", vis, soloIt, puntiIt, params, CtcUserWords.NONE),
                    CtcDecodedSlate(
                        "en", en, en.map { it.word }, CtcSlateAssembly.softmaxPermille(en.map { it.finalScore }),
                        paramsEn, CtcUserWords.NONE,
                    ),
                    8,
                ).map { it.word }
                for ((lingue, lista) in listOf(CON_INGLESE to due, SOLO_ITALIANO to soloIt)) {
                    val posto = lista.indexOf(w)
                    for (g in gruppi.filterValues { w in it }.keys + TOTALE) {
                        val c = conti.getOrPut("$lingue | $g") { Conto() }
                        c.n++
                        if (posto == 0) c.primo++
                        if (posto in 0..2) c.tre++
                    }
                    if (lingue == CON_INGLESE && tier == Tier.TYPICAL && s == 0 && posto != 0) {
                        sbagliate[w] = lista.take(3).joinToString(" ")
                    }
                }
            }
            totale[tier] = conti.getValue("$CON_INGLESE | $TOTALE")
            for ((g, c) in conti.toSortedMap()) righe += "| %s | %s | %d | %.1f%% | %.1f%% |".format(
                java.util.Locale.ROOT, tier, g, c.n, 100.0 * c.primo / c.n, 100.0 * c.tre / c.n,
            )
        }
        val fuori = parole.filter { w -> voci.none { it.word.equals(w, ignoreCase = true) } }
        val testo = buildString {
            appendLine("Tracce sintetiche, ${parole.size} parole distinte, $SEMI tracce per parola e livello.")
            appendLine("Assenti dal dizionario: $fuori")
            appendLine("| rumore | lingue | gruppo | prove | prima scelta | prime tre |\n|---|---|---|---|---|---|")
            righe.forEach { appendLine(it) }
            appendLine("Prima scelta sbagliata (TYPICAL, prima traccia):")
            sbagliate.forEach { (w, l) -> appendLine("$w → $l") }
        }
        println(testo)
        File("build/ortix").mkdirs()
        File("build/ortix/swipe-italiano.md").writeText(testo)
        val c = totale.getValue(Tier.TYPICAL)
        assertWithMessage("prime tre, rumore tipico").that(c.tre.toDouble() / c.n).isAtLeast(0.80)
    }
}
