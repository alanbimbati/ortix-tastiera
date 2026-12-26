package it.ortix.tastiera

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tribixbite.cleverkeys.LearningGate
import java.io.File

class RiservatezzaTest {
    @After fun pulisci() { Riservatezza.imposta(false); Riservatezza.campoChiuso() }

    private fun impara(): List<String> {
        val scritti = mutableListOf<String>()
        LearningGate.learnCommittedWord(
            recentWords = listOf("ciao", "mondo"), committedWord = "mondo",
            onDeviceLearningEnabled = true, contextAwareEnabled = true, personalizedLearningEnabled = true,
            recordSequence = { scritti += it.joinToString(" ") }, recordWordUsage = { scritti += it },
            fieldAllowsPersonalizedLearning = LearningGate.fieldAllowsPersonalizedLearning(0),
        )
        return scritti
    }

    @Test fun `in incognito non si impara nulla, anche in un campo normale`() {
        assertTrue(impara().isNotEmpty())
        Riservatezza.imposta(true)
        assertTrue(impara().isEmpty())
    }

    @Test fun `gli appunti si salvano solo nei campi normali`() {
        assertTrue(Riservatezza.appuntiSalvabili)
        Riservatezza.campoAperto(password = true, imparabile = true); assertFalse(Riservatezza.appuntiSalvabili)
        Riservatezza.campoAperto(password = false, imparabile = false); assertFalse(Riservatezza.appuntiSalvabili)
        Riservatezza.campoAperto(password = false, imparabile = true); assertTrue(Riservatezza.appuntiSalvabili)
        Riservatezza.imposta(true); assertFalse(Riservatezza.appuntiSalvabili)
    }

    /** Il controllo sta prima di ogni lettura del contenuto. */
    @Test fun `la cronologia appunti chiede il permesso prima di leggere il testo`() {
        val s = File("src/main/kotlin/tribixbite/cleverkeys/clipboard/ClipboardHistoryService.kt").readText()
        val corpo = s.substring(s.indexOf("private fun captureClip("))
        val controllo = corpo.indexOf("Riservatezza.appuntiSalvabili")
        assertTrue(controllo > 0 && controllo < Regex("primaryClip\\b").find(corpo)!!.range.first)
    }
}
