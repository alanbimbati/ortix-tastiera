package tribixbite.cleverkeys.autocorrect

/** The standalone pronoun is ambiguous in bilingual input. Contractions remain unambiguous. */
object IWordCapital {

    /** The English I-words, lowercase. */
    val WORDS: Set<String> = setOf("i", "i'm", "i'll", "i'd", "i've")

    /**
     * [word] with its first letter capitalised when it is an English I-word, the setting is on
     * ([enabled]) and English is active ([languages]); otherwise [word] unchanged.
     */
    fun apply(word: String, enabled: Boolean, languages: Set<String>, primary: String? = languages.singleOrNull()): String {
        if (!enabled || word.lowercase() !in WORDS) return word
        if (word == "i" && primary != "en") return word
        if (!CorrectionLanguages.englishActive(languages)) return word
        return word.replaceFirstChar { it.uppercaseChar() }
    }
}
