package it.ortix.tastiera

/**
 * Le correzioni italiane che il correttore a parola singola non può fare: spazio mancante, più tasti vicini sbagliati in una
 * parola lunga, «è», «c'è», «un po'». Funzioni pure: il chiamante decide se il campo ammette correzioni.
 * Criteri in docs/correzione-014.md.
 */
object CorrezioniItaliane {

    /** Sostituisce [prima] (una o due parole, già nel campo) con [dopo]. */
    data class Riscrittura(val prima: String, val dopo: String)

    /**
     * @param precedente la parola prima di [scritta], separata da un solo spazio; vuota se non c'è.
     * @param corretta ciò che il correttore normale scriverebbe al posto di [scritta] (uguale se non la cambia).
     * @param frequenza parole del dizionario italiano con la loro frequenza (più alta = più comune).
     * @param conosciuta vero per le parole di un qualsiasi dizionario attivo o dell'utente.
     */
    fun alloSpazio(
        precedente: String,
        scritta: String,
        corretta: String,
        frequenza: Map<String, Int>,
        conosciuta: (String) -> Boolean,
    ): Riscrittura? {
        val w = scritta.lowercase()
        val p = precedente.lowercase()
        // Sigle e nomi tutti maiuscoli restano come sono.
        if (scritta.length > 1 && scritta.all { it.isUpperCase() }) return null

        coppia(p, w)?.let { return Riscrittura("$precedente $scritta", maiuscole("$precedente $scritta", it)) }
        FISSE[w]?.let { return Riscrittura(scritta, maiuscole(scritta, it)) }

        if (w.length < 4 || !w.all { it.isLetter() } || conosciuta(w)) return null
        // Un accento o un apostrofo rimesso dal correttore è già la risposta giusta.
        if (corretta.lowercase() != w && corretta.any { it == '\'' || it !in 'a'..'z' && it !in 'A'..'Z' }) return null

        val invariata = corretta.equals(scritta, ignoreCase = true)
        // Due lettere scambiate o una doppia mancante: il correttore normale ha già la parola giusta («orami» → «ormai»).
        if (!invariata && refusoSemplice(w, corretta.lowercase())) return null
        dividi(w, frequenza, if (invariata) COMUNE else MOLTO_COMUNE)
            ?.let { return Riscrittura(scritta, maiuscole(scritta, it)) }
        if (invariata) {
            viciniMultipli(w, frequenza)?.let { return Riscrittura(scritta, maiuscole(scritta, it)) }
        }
        return null
    }

    private val FISSE = mapOf(
        "cosi" to "così", "pero" to "però", "cioe" to "cioè", "cè" to "c'è", "nè" to "né", "perchè" to "perché",
        "poiche" to "poiché", "affinche" to "affinché", "nonce" to "non c'è",
        // Il dizionario li contiene (o il correttore li manca): sono errori comuni di chi scrive veloce.
        "sopratutto" to "soprattutto", "daccordo" to "d'accordo", "avolte" to "a volte", "vabene" to "va bene",
        "lultimo" to "l'ultimo", "qualcunaltro" to "qualcun altro", "bongiorno" to "buongiorno", "nno" to "non",
        "bunagiornata" to "buona giornata", "buonagiornata" to "buona giornata", "pò" to "po'", "sè" to "sé",
        "qualè" to "qual è", "quì" to "qui", "quà" to "qua", "stà" to "sta", "fà" to "fa",
    )

    /** Parole che il pronome «ce» (ce l'ho, ce ne, ce la) non può precedere: lì si voleva «c'è». */
    private val DOPO_CE = setOf(
        "un", "una", "uno", "il", "qualcosa", "qualcuno", "qualche", "nessuno", "niente", "nulla", "bisogno", "stato", "stata",
        "posto", "tempo", "spazio", "problema", "anche", "ancora", "sempre", "solo", "pure", "già", "più", "poco", "molto",
        "troppo", "tanto", "tutto", "altro", "da", "di", "in", "qui", "qua", "oggi", "domani", "mica", "poi",
    )
    private val PRIMA_DI_E = setOf("non", "dov", "com", "cos")
    private val SOGGETTI = setOf(
        "che", "lui", "lei", "questo", "questa", "quello", "quella", "tutto", "cosa", "come", "dove", "chi", "non",
    )
    private val DOPO_E = setOf(
        "qui", "qua", "lì", "là", "vero", "così", "stato", "stata", "molto", "troppo", "possibile", "impossibile",
        "importante", "meglio", "giusto", "chiaro", "finito", "finita", "pronto", "pronta", "bello", "bella", "buono", "buona",
        "tardi", "presto", "sicuro", "normale", "arrivato", "arrivata", "andato", "andata", "tornato", "tornata", "successo",
    )
    private val DIMOSTRATIVI = setOf("questo", "questa", "quello", "quella")
    private val ARTICOLI = setOf("un", "una", "uno", "il", "la")

    /** Le correzioni che si vedono solo su due parole di fila. */
    private fun coppia(p: String, w: String): String? = when {
        p.isEmpty() -> null
        p == "un" && w == "po" -> "un po'"
        p == "ce" && w in DOPO_CE -> "c'è $w"
        p in PRIMA_DI_E && w == "e" -> "$p è"
        p == "e" && w in setOf("vero", "possibile", "impossibile", "meglio", "giusto") -> "è $w"
        else -> null
    }

    /**
     * La «e» in mezzo: «lui e qui» diventa «lui è qui» quando arriva la terza parola.
     * @return la riscrittura di «[primaDiE] e [scritta]», o null.
     */
    fun eVerbo(primaDiE: String, scritta: String): Riscrittura? {
        val s = primaDiE.lowercase()
        val w = scritta.lowercase()
        val si = s in SOGGETTI && w in DOPO_E || s in DIMOSTRATIVI && w in ARTICOLI
        return if (si) Riscrittura("$primaDiE e $scritta", "$primaDiE è $scritta") else null
    }

    // Frequenze del dizionario: 1.000.000 - rango * 3900, con il rango da 0 (la più comune) a 255.
    private fun rango(r: Int) = 1_000_000 - r * 3_900
    private val COMUNE = rango(150)
    private val MOLTO_COMUNE = rango(80)
    private val SPAZIO_SBAGLIATO = rango(130)

    private val CORTE = setOf(
        "di", "da", "in", "su", "il", "la", "le", "lo", "un", "ne", "se", "si", "sì", "va", "ma", "mi", "ti", "ci",
        "vi", "ho", "ha", "so", "fa", "no", "tu", "io", "me", "te", "al",
    )

    /** I tasti sopra la barra: un dito che la manca scrive uno di questi. */
    private const val SOPRA_LA_BARRA = "cvbnm"

    private fun dividi(w: String, frequenza: Map<String, Int>, soglia: Int): String? {
        fun peso(parte: String, minimo: Int): Int? {
            if (parte.length < 2 || parte.length == 2 && parte !in CORTE) return null
            return frequenza[parte]?.takeIf { it >= minimo }
        }
        var migliore: String? = null
        var punti = 0
        fun prova(a: String, b: String, minimo: Int, lunghezza: Int) {
            if (a.length < lunghezza || b.length < lunghezza) return
            val fa = peso(a, minimo) ?: return
            val fb = peso(b, minimo) ?: return
            if (minOf(fa, fb) > punti) { punti = minOf(fa, fb); migliore = "$a $b" }
        }
        for (i in 2..w.length - 2) prova(w.substring(0, i), w.substring(i), soglia, 2)
        if (migliore != null) return migliore
        // Una lettera al posto dello spazio: parole intere da entrambi i lati, per non spezzare un refuso qualsiasi.
        for (i in 3..w.length - 4) {
            if (w[i] in SOPRA_LA_BARRA) prova(w.substring(0, i), w.substring(i + 1), maxOf(soglia, SPAZIO_SBAGLIATO), 3)
        }
        return migliore
    }

    private val RIGHE = arrayOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val SCARTO = floatArrayOf(0f, 0.5f, 1.5f)
    private val POSTI: Map<Char, Pair<Float, Int>> = buildMap {
        RIGHE.forEachIndexed { r, riga -> riga.forEachIndexed { c, ch -> put(ch, (c + SCARTO[r]) to r) } }
    }
    private const val ACCENTATE = "àèéìòù"
    private const val PIANE = "aeeiou"

    private fun piana(c: Char) = ACCENTATE.indexOf(c).let { if (it < 0) c else PIANE[it] }

    private fun vicini(a: Char, b: Char): Boolean {
        val (xa, ya) = POSTI[a] ?: return false
        val (xb, yb) = POSTI[b] ?: return false
        return kotlin.math.abs(ya - yb) <= 1 && kotlin.math.abs(xa - xb) <= 1.01f
    }

    /** Parole lunghe con due o tre tasti vicini sbagliati, oltre il limite del correttore normale. */
    private fun viciniMultipli(w: String, frequenza: Map<String, Int>): String? {
        if (w.length < 8) return null
        val massimo = if (w.length >= 11) 3 else 2
        var scelta: String? = null
        var errori = massimo + 1
        var peso = 0
        for ((parola, f) in frequenza) {
            if (parola.length != w.length) continue
            var n = 0
            var i = 0
            while (i < w.length) {
                val c = piana(parola[i])
                if (c != w[i]) {
                    if (!vicini(c, w[i]) || ++n > massimo) break
                }
                i++
            }
            if (i < w.length) continue
            if (n < errori || n == errori && f > peso) { scelta = parola; errori = n; peso = f }
        }
        return scelta
    }

    /** [b] è [a] con due lettere vicine scambiate o con una lettera raddoppiata. */
    private fun refusoSemplice(a: String, b: String): Boolean {
        if (a.length == b.length) {
            val i = a.indices.firstOrNull { a[it] != b[it] } ?: return false
            return i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] && a.substring(i + 2) == b.substring(i + 2)
        }
        if (b.length != a.length + 1) return false
        val i = a.indices.firstOrNull { a[it] != b[it] } ?: a.length
        return i > 0 && b[i] == b[i - 1] && a.substring(i) == b.substring(i + 1)
    }

    private fun maiuscole(prima: String, dopo: String): String =
        if (prima.first().isUpperCase()) dopo.replaceFirstChar { it.uppercaseChar() } else dopo
}
