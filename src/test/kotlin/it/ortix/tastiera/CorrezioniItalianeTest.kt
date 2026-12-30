package it.ortix.tastiera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tribixbite.cleverkeys.BinaryDictionaryParser
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Sul dizionario italiano dell'APK, non su una lista inventata. */
class CorrezioniItalianeTest {
    private val frequenza: Map<String, Int> by lazy {
        val b = ByteBuffer.wrap(File("src/main/assets/dictionaries/it_enhanced.bin").readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        val n = b.getInt(12)
        b.position(b.getInt(16))
        buildMap {
            repeat(n) {
                val parola = ByteArray(b.short.toInt() and 0xFFFF).also { b.get(it) }
                put(String(parola, Charsets.UTF_8), BinaryDictionaryParser.frequencyForRank(b.get().toInt() and 0xFF))
            }
        }
    }

    private fun prova(precedente: String, scritta: String, corretta: String = scritta) =
        CorrezioniItaliane.alloSpazio(precedente, scritta, corretta, frequenza) { it in frequenza }?.dopo

    @Test
    fun spazioMancante() {
        assertEquals("troppo rumore", prova("", "tropponrumore"))
        assertEquals("troppo rumore", prova("", "tropporumore"))
        assertEquals("non lo", prova("", "nonlo", "nono"))
        assertEquals("come va", prova("", "comeva", "cometa"))
        assertEquals("Come va", prova("", "Comeva", "Cometa"))
    }

    @Test
    fun piuTastiViciniInUnaParolaLunga() {
        assertEquals("dispiacerebbe", prova("", "dispiacefevve"))
    }

    @Test
    fun accentiEApostrofi() {
        assertEquals("così", prova("", "cosi"))
        assertEquals("Però", prova("", "Pero"))
        assertEquals("un po'", prova("un", "po"))
        assertEquals("c'è un", prova("ce", "un"))
        assertEquals("C'è un", prova("Ce", "un"))
        assertEquals("non è", prova("non", "e"))
        assertEquals("non c'è", prova("", "nonce"))
    }

    @Test
    fun ceDiventaCeConLApostrofoQuandoIlContestoLoRichiede() {
        for ((scritta, voluta) in listOf(
            "un" to "c'è un", "il" to "c'è il", "nessuno" to "c'è nessuno", "posto" to "c'è posto", "tempo" to "c'è tempo",
            "bisogno" to "c'è bisogno", "ancora" to "c'è ancora", "qualcosa" to "c'è qualcosa", "più" to "c'è più",
        )) assertEquals(voluta, prova("ce", scritta))
    }

    @Test
    fun cePronomeResta() {
        // «ce l'ho», «ce ne», «ce la faccio», «ce lo dici», «ce li hai», «ce le porta»
        for (w in listOf("l", "ne", "la", "lo", "li", "le", "i", "gli", "metto", "fai", "ho")) assertNull(w, prova("ce", w))
    }

    @Test
    fun laDivisioneNonScavalcaUnaCorrezioneSemplice() {
        assertNull(prova("", "orami", "ormai"))
        assertNull(prova("", "alora", "allora"))
        assertNull(prova("", "persto", "presto"))
        assertNull(prova("", "fati", "fatti"))
        assertNull(prova("", "alal", "alla"))
    }

    @Test
    fun erroriComuni() {
        assertEquals("soprattutto", prova("", "sopratutto"))
        assertEquals("d'accordo", prova("", "daccordo"))
        assertEquals("Va bene", prova("", "Vabene"))
        assertEquals("po'", prova("", "pò"))
    }

    @Test
    fun eVerbo() {
        assertEquals("lui è qui", CorrezioniItaliane.eVerbo("lui", "qui")?.dopo)
        assertEquals("questa è una", CorrezioniItaliane.eVerbo("questa", "una")?.dopo)
        assertNull(CorrezioniItaliane.eVerbo("io", "te"))
        assertNull(CorrezioniItaliane.eVerbo("lui", "lei"))
        assertNull(CorrezioniItaliane.eVerbo("pane", "vino"))
    }

    @Test
    fun leParoleGiusteRestano() {
        for (w in listOf(
            "casa", "comunque", "perciò", "buongiorno", "nonostante", "davanti", "invece", "lavoro", "domani",
            "settimana", "computer", "telefono", "messaggio", "tastiera", "correzione", "domenica", "pomeriggio", "appuntamento",
        )) assertNull(w, prova("la", w))
        assertNull(prova("di", "po"))
        assertNull(prova("la", "faccio"))
        assertNull(prova("ce", "la"))
        assertNull(prova("", "Sara"))
        assertNull(prova("", "NONLO"))
    }

    @Test
    fun nessunaParolaDelDizionarioVieneSpezzata() {
        val toccate = frequenza.keys.filter {
            it !in setOf("cosi", "pero", "cioe", "cè", "nè", "sopratutto", "daccordo", "bongiorno", "nonce", "pò", "sè", "quì",
                "quà", "stà", "fà", "qualè", "perchè") && prova("", it) != null
        }
        assertEquals(emptyList<String>(), toccate.take(20))
    }
}
