package it.ortix.tastiera

import ai.onnxruntime.OrtEnvironment
import java.io.File
import org.junit.Assume
import org.junit.Test
import tribixbite.cleverkeys.StaticContextLm
import tribixbite.cleverkeys.a11y.KeyboardGeometry
import tribixbite.cleverkeys.swipe.CtcMappedLayoutBuilder
import tribixbite.cleverkeys.swipe.CtcReplayEngine
import tribixbite.cleverkeys.swipe.KeyLetter
import tribixbite.cleverkeys.swipe.LayoutXmlRows
import tribixbite.cleverkeys.swipe.OnnxCtcEmissionModel
import tribixbite.cleverkeys.swipe.SwipeSentenceContext
import tribixbite.cleverkeys.swipe.ctc.CtcAzProjection
import tribixbite.cleverkeys.swipe.ctc.CtcCkdtLexicon
import tribixbite.cleverkeys.swipe.ctc.CtcFuzzyRescue
import tribixbite.cleverkeys.swipe.ctc.CtcLexiconMerge
import tribixbite.cleverkeys.swipe.ctc.CtcLexiconTrie
import tribixbite.cleverkeys.swipe.ctc.CtcScoringParams
import tribixbite.cleverkeys.swipe.ctc.CtcSlateAssembly
import tribixbite.cleverkeys.swipe.ctc.CtcSurfaceForms
import tribixbite.cleverkeys.swipe.ctc.CtcSwipeDecoder
import tribixbite.cleverkeys.swipe.geometric.CkdtDictionaryReader

/**
 * La parola scritta a scorrimento DOPO un'altra. Le coppie sono fisse in
 * `src/test/resources/ortix/frasi-italiane.tsv`: `testi` estratte in modo meccanico da testi
 * italiani del repository (non usati per addestrare il modello del contesto), `minime` dichiarate
 * a mano sulle coppie che si confondono. Gesti di [DitoSintetico], lista italiana.
 *
 * Misura la prima scelta senza e con il contesto della parola precedente.
 */
class GestiFrasiTest {

    private companion object {
        /** Parole pesate del corpus di `lm/it.cklm` (`lm/it.json`: Leipzig 1,0 + Tatoeba 0,1). */
        const val PAROLE_DI_ADDESTRAMENTO = 3_985_895.0 + 0.1 * 4_590_493.0
    }

    @Test
    fun prima_scelta_dentro_la_frase() {
        Assume.assumeTrue("librerie native ONNX assenti", CtcReplayEngine.ortAvailable())
        val env = OrtEnvironment.getEnvironment()
        env.createSession(File("src/main/assets/models/ctc_swipe_encoder.onnx").readBytes()).use { session ->
            val voci = File("src/main/assets/dictionaries/it_enhanced.bin").inputStream()
                .use { CkdtDictionaryReader.readEntries(it) }
            val uniti = CtcLexiconMerge.merge(CtcCkdtLexicon.frequencyPairs(voci), emptyList(), emptySet())
            val lessico = CtcAzProjection.projectLexicon(uniti)
            val az = CharArray(26) { 'a' + it }
            val trie = CtcLexiconTrie.loadFromFrequencyMap(az, lessico.freqs)
            val soccorso = CtcFuzzyRescue.fromFrequencies(lessico.freqs, az.toSet())
            val params = CtcScoringParams.presetFor("it", topK = 8)
            val rects = KeyboardGeometry.computeKeyRects(
                LayoutXmlRows.parse(File("src/main/layouts/latn_qwerty_it.xml")),
                KeyboardGeometry.Params(keyWidth = 100f, rowHeight = 160f, marginTop = 0f, marginLeft = 0f),
            )
            val board = CtcMappedLayoutBuilder.build(rects, az, CtcAzProjection::project)!!
            val decoder = CtcSwipeDecoder(OnnxCtcEmissionModel(env, session), board.layout, trie, params)
            fun modello(c: Char): Pair<Double, Double> {
                val b = rects.first { KeyLetter.centreLetterOf(it.kv) == c }.bounds
                return ((b.left + b.right) / 2f - board.originX) * board.invW.toDouble() to
                    ((b.top + b.bottom) / 2f - board.originY) * board.invH.toDouble()
            }
            val dito = DitoSintetico(::modello, modello('w').first - modello('q').first, modello('a').second - modello('q').second)
            val lm = StaticContextLm.parse(File("src/main/assets/lm/it.cklm").readBytes())

            val righe = StringBuilder()
            val conti = sortedMapOf<String, IntArray>()
            File("src/test/resources/ortix/frasi-italiane.tsv").readLines().forEach { riga ->
                val (gruppo, prima, parola) = riga.split('\t')
                for ((s, fretta) in listOf(1.0, 1.0, 1.6).withIndex()) {
                    val tr = dito.traccia(CtcAzProjection.project(parola)!!, fretta, riga.hashCode() * 131L + s)
                    val r = decoder.decodeDetailed(tr.x, tr.y, tr.t)
                    val vis = CtcSurfaceForms.expand(r.candidates, lessico.display, lessico.alternates, params.lambda, 8, params::frequencyScore)
                    val extra = soccorso.find(r.greedy, r.candidates.mapTo(HashSet()) { it.word })
                        .map { lessico.display[it] ?: it }
                    val (lista, punti) = CtcFuzzyRescue.mergeIntoBeam(
                        vis.map { it.word }, CtcSlateAssembly.softmaxPermille(vis.map { it.finalScore }), extra, 8,
                    )
                    // Stesse costanti misurate a monte su inglese e tedesco: nessuna taratura italiana.
                    val ordine = if (!lm.hasContext(prima)) {
                        null
                    } else {
                        SwipeSentenceContext.order(lista, punti) {
                            lm.evidenceRatio(prima, it, PAROLE_DI_ADDESTRAMENTO, SwipeSentenceContext.PRIOR).toFloat()
                        }
                    }
                    val dopo = ordine?.map { lista[it] } ?: lista
                    val senza = lista.indexOf(parola)
                    val posto = dopo.indexOf(parola)
                    righe.append(gruppo).append('\t').append("$prima $parola").append('\t').append("$s")
                        .append('\t').append(senza).append('\t').append(posto).append('\t').append(dopo.take(3).joinToString(" ")).append('\n')
                    val c = conti.getOrPut(gruppo) { IntArray(5) }
                    c[0]++
                    if (senza == 0) c[1]++
                    if (posto == 0) c[2]++
                    if (posto == 0 && senza != 0) c[3]++
                    if (posto != 0 && senza == 0) c[4]++
                }
            }
            File("build/ortix").mkdirs()
            File("build/ortix/gesti-frasi.tsv").writeText(righe.toString())
            for ((g, c) in conti) {
                println(
                    "FRASI %-6s gesti=%d senza=%d (%.1f%%) con=%d (%.1f%%) corretti=%d peggiorati=%d".format(
                        java.util.Locale.ROOT, g, c[0], c[1], 100.0 * c[1] / c[0], c[2], 100.0 * c[2] / c[0], c[3], c[4],
                    ),
                )
            }
        }
    }
}
