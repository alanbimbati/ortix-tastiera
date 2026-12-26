package it.ortix.tastiera.sync

import com.google.gson.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatoTest {
    private val doc = Documento(
        Tipo.IMPOSTAZIONI,
        mapOf(
            "autocapitalisation" to Voce(listOf(Variante(JsonPrimitive(false), mapOf("aa" to 2L), "Uno", 1_798_000_000_000L))),
            "tolta" to Voce(listOf(Variante(null, mapOf("bb" to 1L), "Due", 1_798_000_001_000L))),
        ),
    )

    @Test fun andataERitorno() {
        val letto = Formato.leggi(Formato.scrivi(doc), Tipo.IMPOSTAZIONI) as Lettura.Letta
        assertEquals(doc, letto.documento)
        assertEquals(Formato.scrivi(doc), Formato.scrivi(letto.documento))
    }

    @Test fun ogniTaglioEUnFileRotto() {
        val testo = Formato.scrivi(doc).trimEnd()
        for (n in 0 until testo.length) {
            assertTrue("tagliato a $n", Formato.leggi(testo.take(n), Tipo.IMPOSTAZIONI) is Lettura.Rotta)
        }
    }

    @Test fun nonSiFidaDiCioCheNonEUnNostroFile() {
        for (t in listOf("", "   ", "null", "[]", "{}", "ciao", "\u0000\u0000\u0000", "{\"formato\":1}",
            Formato.scrivi(doc) + "{}", Formato.scrivi(doc).replace("\"impostazioni\"", "\"tema\""),
            "[".repeat(200_000))) {
            assertTrue(t.take(20), Formato.leggi(t, Tipo.IMPOSTAZIONI) is Lettura.Rotta)
        }
    }

    @Test fun unFormatoPiuNuovoNonSiTocca() {
        val t = Formato.scrivi(doc).replace("\"formato\": 1", "\"formato\": 2")
        assertEquals(Lettura.TroppoNuova(2), Formato.leggi(t, Tipo.IMPOSTAZIONI))
    }

    @Test fun unaVoceSbagliataNonButtaLeAltreERestaNelFile() {
        val t = Formato.scrivi(doc).replaceFirst("\"voci\": {", "\"voci\": {\"storta\": {\"valore\": 3}, \"sciolta\": 7,")
        val d = (Formato.leggi(t, Tipo.IMPOSTAZIONI) as Lettura.Letta).documento
        assertEquals(doc.voci, d.voci)
        assertEquals(setOf("storta", "sciolta"), d.nonValide.keys)
        assertTrue(Formato.scrivi(d).contains("\"storta\""))
    }

    @Test fun iCampiSconosciutiTornanoNelFile() {
        val t = Formato.scrivi(doc).replaceFirst("{", "{\"nota\": \"di Alan\",")
        val d = (Formato.leggi(t, Tipo.IMPOSTAZIONI) as Lettura.Letta).documento
        assertTrue(Formato.scrivi(d).contains("di Alan"))
    }

    @Test fun iNumeriSiConfrontanoPerValore() {
        assertTrue(Valori.uguali(JsonPrimitive(5), JsonPrimitive(5.0f)))
        assertTrue(Valori.uguali(JsonPrimitive(1.18f), JsonPrimitive(java.math.BigDecimal("1.180"))))
        assertTrue(!Valori.uguali(JsonPrimitive(5), JsonPrimitive("5")))
        // Non deve scrivere un miliardo di zeri.
        Valori.impronta(Formato.leggiOggetto("{\"a\":1e999999999}").get("a"))
    }

    @Test fun riconosceLeCopieDiSyncthing() {
        assertEquals("impostazioni.json", CopieSyncthing.originale("impostazioni.sync-conflict-20261226-101500-ABCDEF7.json"))
        assertEquals(null, CopieSyncthing.originale("impostazioni.json"))
        assertEquals(null, CopieSyncthing.originale("impostazioni.sync-conflict-ieri.json"))
    }
}
