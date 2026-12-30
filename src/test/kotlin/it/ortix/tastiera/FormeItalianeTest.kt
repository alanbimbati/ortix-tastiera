package it.ortix.tastiera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tribixbite.cleverkeys.BinaryDictionaryParser
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Sul dizionario italiano dell'APK. */
class FormeItalianeTest {
    private val parole: Set<String> by lazy {
        val b = ByteBuffer.wrap(File("src/main/assets/dictionaries/it_enhanced.bin").readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        val n = b.getInt(12)
        b.position(b.getInt(16))
        buildSet {
            repeat(n) {
                val parola = ByteArray(b.short.toInt() and 0xFFFF).also { b.get(it) }
                add(String(parola, Charsets.UTF_8))
                b.get()
            }
        }
    }

    private fun tiene(w: String) = FormeItaliane.daTenere(w) { it in parole }

    @Test
    fun leFormeGiusteRestano() {
        val cambiate = ("parlavate parlerai parleremmo parlassimo parlarono parlandone mangiarono mangeremo scriveremo scrivetemi " +
            "dormiremo dormirono chiamandoti dammelo fammelo sentiamoci mandamelo mandacelo prendine guardali guardale " +
            "aspettaci vedendoci richiamami richiamerò organizziamoci controllerò controllassi prenoterei aggiornami " +
            "inviamelo salutameli sapremmo dicessimo vattene portaglielo andarsene Dammelo dartelo grz cmq xké")
            .split(" ").filterNot { it in parole || tiene(it) }
        assertEquals(emptyList<String>(), cambiate)
    }

    @Test
    fun iRefusiSiCorreggonoAncora() {
        val tenuti = ("qeusto quetso cehe chre grzie grazei gazie ciaoo tuto magio belisimo ragazo adeso matina ancje amche " +
            "quandi quanod sempe semrpe allroa alora propio porprio buongionro domenca settimna lavroo messaggoi telefno " +
            "chaimami arivo aspeta facio sucesso possbile quelo qeullo bisgono pomerigio machina gionro perche citta cosi " +
            "lunedi scribere ancofa domsni ttute comparre cervelo").split(" ").filter { tiene(it) }
        assertEquals(emptyList<String>(), tenuti)
    }

    @Test
    fun laMaiuscolaAMetaFraseEUnNome() {
        assertTrue(FormeItaliane.nomeAMetaFrase("Ortix", "ho aperto "))
        assertTrue(FormeItaliane.nomeAMetaFrase("Jira", "ciao, "))
        assertFalse(FormeItaliane.nomeAMetaFrase("Ciao", ""))
        assertFalse(FormeItaliane.nomeAMetaFrase("Domani", "va bene. "))
        assertFalse(FormeItaliane.nomeAMetaFrase("Domani", "prima riga\n"))
        assertFalse(FormeItaliane.nomeAMetaFrase("domani", "ci vediamo "))
    }
}
