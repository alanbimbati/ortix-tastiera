package it.ortix.tastiera

/**
 * Le parole italiane giuste che il dizionario non ha: coniugazioni, verbi con il pronome attaccato, abbreviazioni da chat e
 * nomi. Il correttore le deve lasciare come sono. Criteri in docs/correzione-016.md.
 */
object FormeItaliane {

    private val ABBREVIAZIONI = setOf("xké", "xke", "xò", "grz", "cmq", "qlc", "qlcs", "bho", "tvb", "nn", "qnd", "msg")

    // Desinenze regolari lunghe abbastanza da non coincidere con un refuso qualsiasi, divise per coniugazione.
    private val PRIMA = listOf(
        "are", "iamo", "ate", "ano", "avo", "avi", "ava", "avamo", "avate", "avano", "ai", "asti", "ammo", "aste", "arono",
        "assi", "asse", "assimo", "assero", "ato", "ata", "ati", "ando", "iate",
        "erò", "erai", "erà", "eremo", "erete", "eranno", "erei", "eresti", "erebbe", "eremmo", "ereste", "erebbero",
    )
    private val SECONDA = listOf(
        "iamo", "ete", "ono", "evo", "evi", "eva", "evamo", "evate", "evano", "ei", "esti", "emmo", "este", "erono",
        "essi", "esse", "essimo", "essero", "uto", "uta", "uti", "ute", "endo", "iate",
        "erò", "erai", "erà", "eremo", "erete", "eranno", "erei", "eresti", "erebbe", "eremmo", "ereste", "erebbero",
    )
    private val TERZA = listOf(
        "iamo", "ite", "ono", "ivo", "ivi", "iva", "ivamo", "ivate", "ivano", "ii", "isti", "immo", "iste", "irono",
        "issi", "isse", "issimo", "issero", "ito", "ita", "iti", "endo", "iate", "isco", "isci", "isce", "iscono",
        "irò", "irai", "irà", "iremo", "irete", "iranno", "irei", "iresti", "irebbe", "iremmo", "ireste", "irebbero",
    )

    /** Radici irregolari che si coniugano come la seconda: dicevo, facessimo, bevete, ponevano, traducendo. */
    private val IRREGOLARI = setOf("dic", "fac", "bev", "pon", "traduc", "produc", "conduc", "ridic", "rifac")
    /** Futuro e condizionale contratti: saprò, potremmo, dovrei, avrete, andremo, vedrà, vivrei, cadranno. */
    private val CONTRATTE = setOf("sap", "pot", "dov", "av", "and", "ved", "viv", "cad")
    private val FUTURO = listOf("rò", "rai", "rà", "remo", "rete", "ranno", "rei", "resti", "rebbe", "remmo", "reste", "rebbero")
    private val SCIOLTE = setOf("dessi", "desse", "dessimo", "dessero", "stessi", "stesse", "stessimo", "stessero")

    private val PRONOMI = listOf("mi", "ti", "si", "ci", "vi", "lo", "la", "li", "le", "ne", "gli")
    private val COPPIE = listOf("me", "te", "se", "ce", "ve").flatMap { a -> listOf("lo", "la", "li", "le", "ne").map { a + it } } +
        listOf("glielo", "gliela", "glieli", "gliele", "gliene")
    private val INFINITI_BREVI = setOf("dar", "far", "dir")
    private val BREVI = setOf("da", "fa", "di", "sta", "va")

    /** Vero se il correttore non deve toccare [parola]. [nota] dice se una parola è nel dizionario. */
    fun daTenere(parola: String, nota: (String) -> Boolean): Boolean {
        val w = parola.lowercase()
        return w in ABBREVIAZIONI || coniugata(w, nota) || conPronome(w, nota)
    }

    /** Con la maiuscola e non all'inizio di una frase: è un nome. [prima] è il testo che precede la parola. */
    fun nomeAMetaFrase(parola: String, prima: CharSequence): Boolean {
        if (parola.firstOrNull()?.isUpperCase() != true) return false
        val t = prima.toString().trimEnd(' ')
        return t.isNotEmpty() && t.last() !in ".!?…\n"
    }

    /** Una forma regolare di un verbo il cui infinito è nel dizionario. */
    private fun coniugata(w: String, nota: (String) -> Boolean): Boolean {
        fun prova(desinenze: List<String>, infinito: String) = desinenze.any { d ->
            if (w.length < d.length + 2 || !w.endsWith(d)) return@any false
            val radice = w.dropLast(d.length)
            nota(radice + infinito) ||
                // cercheremo → cercare, paghiamo → pagare
                (radice.endsWith("ch") || radice.endsWith("gh")) && nota(radice.dropLast(1) + infinito) ||
                // mangeremo → mangiare, studiamo → studiare
                infinito == "are" && (d[0] == 'e' || d[0] == 'i') && nota(radice + "iare")
        }
        return w in SCIOLTE || prova(PRIMA, "are") || prova(SECONDA, "ere") || prova(TERZA, "ire") ||
            SECONDA.any { w.endsWith(it) && w.dropLast(it.length) in IRREGOLARI } ||
            FUTURO.any { w.endsWith(it) && w.dropLast(it.length) in CONTRATTE }
    }

    private fun conPronome(w: String, nota: (String) -> Boolean): Boolean =
        (COPPIE + PRONOMI).any { p ->
            if (w.length < p.length + 2 || !w.endsWith(p)) return@any false
            baseVerbale(w.dropLast(p.length), p, nota)
        }

    private fun baseVerbale(base: String, pronome: String, nota: (String) -> Boolean): Boolean {
        // dammelo, fammi, dimmi, stacci, vattene: l'imperativo breve raddoppia la consonante del pronome.
        if (base.last() == pronome.first() && base.dropLast(1) in BREVI && pronome != "gli") return true
        // chiamar-mi, veder-ci, dir-telo
        if (base in INFINITI_BREVI) return true
        if (base.length >= 4 && base.takeLast(2) in setOf("ar", "er", "ir") && nota(base + "e")) return true
        // porta-glielo, scrivi-mi, prendi-ne
        if (base.length >= 4 && base.last() in "aei") {
            val radice = base.dropLast(1)
            if (nota(radice + "are") || nota(radice + "ere") || nota(radice + "ire")) return true
        }
        // facendo-lo, sentiamo-ci, preoccupate-vi
        return base.length >= 5 && coniugata(base, nota)
    }
}
