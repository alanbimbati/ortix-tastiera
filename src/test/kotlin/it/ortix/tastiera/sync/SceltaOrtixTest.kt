package it.ortix.tastiera.sync

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceltaOrtixTest {
    private val base = Stato.nuovo("Uno")
    private val ortix = "primary:Ortix/Tastiera"

    private fun prendere(s: Stato, documento: String? = null, assegnata: String? = ortix) =
        SceltaOrtix.prendere(s, documento, assegnata)

    @Test fun senzaCartellaSiPrendeQuellaAssegnata() = assertTrue(prendere(base))

    @Test fun senzaAssegnazioneNonSiFaNiente() = assertFalse(prendere(base, assegnata = null))

    @Test fun dopoScollegaNonSiRicollegaDaSola() = assertFalse(prendere(base.copy(ortixNo = true)))

    @Test fun laCartellaSceltaAManoResta() =
        assertFalse(prendere(base.copy(cartella = "c"), documento = "primary:Documenti/Tastiera"))

    @Test fun laStessaCartellaSceltaAManoPassaAOrtix() = assertTrue(prendere(base.copy(cartella = "c"), documento = ortix))

    @Test fun quellaDiOrtixSiSegueSeCambiaPosto() =
        assertTrue(prendere(base.copy(cartella = "c", ortix = true), assegnata = "primary:Altrove"))

    @Test fun loStatoDella016SiLeggeConLoStessoCodice() {
        val vecchio = JsonParser.parseString(base.copy(cartella = "c", ultima = 5L).scrivi()).asJsonObject
        listOf("ortix", "ortixNo", "percorsoOrtix").forEach { vecchio.remove(it) }
        val letto = Stato.leggi(vecchio.toString(), "altro")
        assertEquals(base.io, letto.io)
        assertEquals("c", letto.cartella)
        assertEquals(5L, letto.ultima)
        assertFalse(letto.ortix || letto.ortixNo)
        assertNull(letto.percorsoOrtix)
    }

    @Test fun iCampiNuoviRestano() {
        val s = base.copy(cartella = "c", ortix = true, ortixNo = true, percorsoOrtix = "/x/Ortix/Tastiera")
        assertEquals(s, Stato.leggi(s.scrivi(), "altro"))
    }

    // Aggiornamento: dati già nel telefono, poi la cartella di Ortix vuota; infine il secondo telefono.

    @Test fun iDatiDelTelefonoEntranoNellaCartellaDiOrtixESulSecondo() {
        val orologio = Orologio()
        val cartella = CartellaFinta()
        val a = Telefono("Uno", cartella, orologio)
        a.metti(Tipo.DIZIONARIO, "parole/it/ortica", 200)
        a.metti(Tipo.IMPOSTAZIONI, "autocapitalisation", false)
        a.sync.collegaOrtix("ortix", "/x/Ortix/Tastiera")
        a.giro()
        a.giro()
        assertTrue(a.ha(Tipo.DIZIONARIO, "parole/it/ortica") != null)
        val b = Telefono("Due", cartella, orologio)
        b.sync.collegaOrtix("ortix", "/y/Ortix/Tastiera")
        b.giro()
        assertEquals(a.ha(Tipo.DIZIONARIO, "parole/it/ortica"), b.ha(Tipo.DIZIONARIO, "parole/it/ortica"))
        assertEquals(a.ha(Tipo.IMPOSTAZIONI, "autocapitalisation"), b.ha(Tipo.IMPOSTAZIONI, "autocapitalisation"))
        assertTrue(a.sync.conflitti().isEmpty() && b.sync.conflitti().isEmpty())
    }

    @Test fun scollegaPerSceltaSiRicordaETornaConUnTocco() {
        val t = Telefono("Uno", CartellaFinta(), Orologio())
        t.sync.collegaOrtix("ortix", null)
        t.sync.scollegaPerScelta()
        t.riavvia()
        assertNull(t.sync.stato.cartella)
        assertTrue(t.sync.stato.ortixNo)
        t.sync.riaccetta()
        assertTrue(prendere(t.sync.stato))
    }
}
