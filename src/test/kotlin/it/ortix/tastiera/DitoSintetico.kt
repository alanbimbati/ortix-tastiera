package it.ortix.tastiera

import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin

/**
 * Secondo generatore di gesti, scritto apposta per la VERIFICA e indipendente da
 * `GeoTraceSynthesizer`: curva Catmull-Rom per i punti mirati (non spezzata smussata), durata di
 * ogni tratto secondo Fitts, rallentamento sui tasti, tremolio correlato. Le doppie si fanno come
 * capita: 60 % passata unica, 20 % sosta, 20 % giretto. Resta un modello, non un dito vero.
 *
 * Coordinate: quelle del modello; [kw] e [kh] sono larghezza e altezza di un tasto nello stesso sistema.
 */
class DitoSintetico(
    private val centro: (Char) -> Pair<Double, Double>,
    private val kw: Double,
    private val kh: Double,
) {
    class Traccia(val x: DoubleArray, val y: DoubleArray, val t: DoubleArray, val doppia: String)

    /** [lettere] senza accenti, solo a-z. [fretta] 1.0 normale, 1.6 di corsa. */
    fun traccia(lettere: String, fretta: Double, seme: Long): Traccia {
        val rnd = Random(seme)
        val modoDoppia = rnd.nextDouble().let { if (it < 0.6) "passata" else if (it < 0.8) "sosta" else "giro" }
        val chiavi = ArrayList<Char>()
        val doppi = HashSet<Int>()
        for (c in lettere) {
            if (chiavi.isNotEmpty() && chiavi.last() == c) doppi.add(chiavi.lastIndex) else chiavi.add(c)
        }
        // Il dito di una persona ha un vizio costante per gesto più un errore per tasto.
        val viziox = rnd.nextGaussian() * 0.07 * kw
        val vizioy = rnd.nextGaussian() * 0.07 * kh
        val punti = ArrayList<Pair<Double, Double>>()
        val soste = HashMap<Int, Double>()
        for ((i, c) in chiavi.withIndex()) {
            val (cx, cy) = centro(c)
            val ax = cx + viziox + rnd.nextGaussian() * 0.14 * kw * fretta
            val ay = cy + vizioy + rnd.nextGaussian() * 0.11 * kh * fretta
            punti.add(ax to ay)
            if (i in doppi && modoDoppia == "sosta") soste[punti.lastIndex] = 130.0 + 140.0 * rnd.nextDouble()
            if (i in doppi && modoDoppia == "giro") {
                val r = (0.22 + 0.1 * rnd.nextDouble())
                for (k in 1..6) {
                    val a = 2 * PI * k / 6
                    punti.add((ax + r * kw * sin(a)) to (ay + r * kh * (1 - cos(a)) * 0.7))
                }
            }
        }
        if (punti.size == 1) punti.add(punti[0].first + 0.1 * kw to punti[0].second)
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>(); val ts = ArrayList<Double>()
        var t = 0.0
        var tremx = 0.0; var tremy = 0.0
        fun metti(x: Double, y: Double) {
            tremx = 0.7 * tremx + rnd.nextGaussian() * 0.025 * kw * fretta
            tremy = 0.7 * tremy + rnd.nextGaussian() * 0.025 * kh * fretta
            xs.add(x + tremx); ys.add(y + tremy); ts.add(t)
        }
        metti(punti[0].first, punti[0].second)
        for (s in 0 until punti.size - 1) {
            val p0 = punti[max(0, s - 1)]; val p1 = punti[s]; val p2 = punti[s + 1]
            val p3 = punti[minOf(punti.size - 1, s + 2)]
            val distanza = hypot((p2.first - p1.first) / kw, (p2.second - p1.second) / kh)
            val durata = (45.0 + 85.0 * ln(1 + distanza) / ln(2.0)) / fretta
            val passi = max(2, (durata / 11.0).toInt())
            for (i in 1..passi) {
                val lineare = i.toDouble() / passi
                val dolce = lineare * lineare * lineare * (10 + lineare * (6 * lineare - 15))
                val u = 0.55 * lineare + 0.45 * dolce
                t += durata / passi * (0.8 + 0.4 * rnd.nextDouble())
                metti(catmull(p0.first, p1.first, p2.first, p3.first, u), catmull(p0.second, p1.second, p2.second, p3.second, u))
            }
            soste[s + 1]?.let { sosta ->
                val fine = t + sosta
                while (t < fine) { t += 11.0; metti(p2.first, p2.second) }
            }
        }
        return Traccia(xs.toDoubleArray(), ys.toDoubleArray(), ts.toDoubleArray(), if (doppi.isEmpty()) "-" else modoDoppia)
    }

    private fun catmull(a: Double, b: Double, c: Double, d: Double, u: Double): Double {
        // Tensione ridotta: il dito taglia gli angoli invece di fare occhielli.
        val m1 = (c - a) * 0.35
        val m2 = (d - b) * 0.35
        val u2 = u * u; val u3 = u2 * u
        return (2 * u3 - 3 * u2 + 1) * b + (u3 - 2 * u2 + u) * m1 + (-2 * u3 + 3 * u2) * c + (u3 - u2) * m2
    }
}
