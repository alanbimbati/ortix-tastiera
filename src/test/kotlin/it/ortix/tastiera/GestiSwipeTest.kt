package it.ortix.tastiera

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import org.junit.AfterClass
import org.junit.Assume
import org.junit.BeforeClass
import org.junit.Test
import tribixbite.cleverkeys.a11y.KeyboardGeometry
import tribixbite.cleverkeys.swipe.CtcMappedLayoutBuilder
import tribixbite.cleverkeys.swipe.KeyLetter
import tribixbite.cleverkeys.swipe.LayoutXmlRows
import tribixbite.cleverkeys.swipe.OnnxCtcEmissionModel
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
import tribixbite.cleverkeys.swipe.geometric.GeoLayoutFixtures
import tribixbite.cleverkeys.swipe.geometric.GeoTraceSynthesizer
import tribixbite.cleverkeys.swipe.geometric.GeoTraceSynthesizer.DoubleLetterMode
import tribixbite.cleverkeys.swipe.geometric.GeoTraceSynthesizer.Tier
import tribixbite.cleverkeys.swipe.geometric.LayoutProjection

/**
 * Misura della prima scelta sull'insieme dichiarato di [GestiItaliani]. Scrive una riga per gesto
 * in `build/ortix/gesti-sviluppo.tsv` e `gesti-verifica.tsv`; il confronto fra due versioni si fa
 * con `scripts/ortix-confronta-gesti.py`. Della verifica a video escono solo i totali.
 *
 * Il percorso è quello dell'app con italiano principale e inglese secondario per la prima scelta:
 * nella lista unita la prima parola è quella della lista italiana.
 */
class GestiSwipeTest {

    private companion object {
        val AZ = CharArray(26) { 'a' + it }
        const val LAYOUT = "latn_qwerty_it"
        const val MODEL = "src/main/assets/models/ctc_swipe_encoder.onnx"
        const val W = 1000f
        const val H = 500f
        var env: OrtEnvironment? = null
        var session: OrtSession? = null

        @BeforeClass
        @JvmStatic
        fun apri() {
            if (!tribixbite.cleverkeys.swipe.CtcReplayEngine.ortAvailable()) return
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

    private class Gesto(
        val gruppo: String, val parola: String, val variante: String,
        val x: DoubleArray, val y: DoubleArray, val t: DoubleArray,
    )

    @Test
    fun prima_scelta_sull_insieme_dichiarato() {
        Assume.assumeTrue("librerie native ONNX assenti", session != null)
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
        val geo = GeoLayoutFixtures.load(
            File("src/main/layouts/$LAYOUT.xml"), includeLocCorners = true, appendBottomRow = false, aspect = W / H,
        )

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
        val kw = modello('w').first - qx
        val kh = modello('a').second - qy
        val dito = DitoSintetico(::modello, kw, kh)
        val sintesi = GeoTraceSynthesizer()

        fun lettere(w: String) = requireNotNull(CtcAzProjection.project(w)) { "non tracciabile: $w" }
        fun haDoppia(w: String) = lettere(w).zipWithNext().any { (a, b) -> a == b }

        fun sviluppo(): List<Gesto> = GestiItaliani.SVILUPPO.flatMap { (g, parole) ->
            parole.distinct().flatMap { w ->
                listOf(Tier.TYPICAL, Tier.SLOPPY).flatMap { tier ->
                    (0 until 3).map { s ->
                        val modo = if (haDoppia(w)) DoubleLetterMode.entries[(s + 2) % 3] else DoubleLetterMode.NONE
                        val tr = sintesi.synthesize(w, geo, W, H, tier, modo, w.hashCode() * 31L + s)
                            ?: error("non tracciabile: $w")
                        Gesto(
                            g, w, "$tier/$modo/$s",
                            DoubleArray(tr.size) { qx + (tr[it].x / W - gq.cx) * ax },
                            DoubleArray(tr.size) { qy + (tr[it].y / H - gq.cy) * ay },
                            DoubleArray(tr.size) { (tr[it].tMillis - tr[0].tMillis).toDouble() },
                        )
                    }
                }
            }
        }

        fun verifica(): List<Gesto> = GestiItaliani.verifica().flatMap { (g, parole) ->
            parole.flatMap { w ->
                listOf(1.0, 1.0, 1.0, 1.6, 1.6).mapIndexed { s, fretta ->
                    val tr = dito.traccia(lettere(w), fretta, w.hashCode() * 131L + s)
                    Gesto(g, w, "fretta$fretta/${tr.doppia}/$s", tr.x, tr.y, tr.t)
                }
            }
        }

        File("build/ortix").mkdirs()
        for ((nome, gesti) in listOf("sviluppo" to sviluppo(), "verifica" to verifica())) {
            val righe = StringBuilder()
            val conti = sortedMapOf<String, IntArray>()
            for (g in gesti) {
                val r = decoder.decodeDetailed(g.x, g.y, g.t)
                val vis = CtcSurfaceForms.expand(r.candidates, lessico.display, lessico.alternates, params.lambda, 8, params::frequencyScore)
                val extra = soccorso.find(r.greedy, r.candidates.mapTo(HashSet()) { it.word })
                    .map { lessico.display[it] ?: it }
                val lista = CtcFuzzyRescue.mergeIntoBeam(
                    vis.map { it.word }, CtcSlateAssembly.softmaxPermille(vis.map { it.finalScore }), extra, 8,
                ).first
                val posto = lista.indexOf(g.parola)
                righe.append(g.gruppo).append('\t').append(g.parola).append('\t').append(g.variante)
                    .append('\t').append(posto).append('\t').append(lista.take(3).joinToString(" ")).append('\n')
                for (chiave in listOf(g.gruppo, "TOTALE")) {
                    val c = conti.getOrPut(chiave) { IntArray(3) }
                    c[0]++
                    if (posto == 0) c[1]++
                    if (posto in 0..2) c[2]++
                }
            }
            File("build/ortix/gesti-$nome.tsv").writeText(righe.toString())
            for ((g, c) in conti) {
                println(
                    "GESTI %s %-8s gesti=%d prima=%d (%.1f%%) prime3=%d (%.1f%%)".format(
                        java.util.Locale.ROOT, nome, g, c[0], c[1], 100.0 * c[1] / c[0], c[2], 100.0 * c[2] / c[0],
                    ),
                )
            }
        }
    }
}
