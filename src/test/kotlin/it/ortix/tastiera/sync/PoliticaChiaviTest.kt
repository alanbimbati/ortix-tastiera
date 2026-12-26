package it.ortix.tastiera.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tribixbite.cleverkeys.backup.NON_DEFAULTED_KEYS
import tribixbite.cleverkeys.backup.SETTINGS_DEFAULTS
import tribixbite.cleverkeys.backup.SettingsValidation

class PoliticaChiaviTest {
    private val gruppi = listOf(PoliticaChiavi.IMPOSTAZIONI, PoliticaChiavi.LAYOUT, PoliticaChiavi.TEMA, PoliticaChiavi.DISPOSITIVO, PoliticaChiavi.MAI)

    @Test fun ogniImpostazioneDellAppEClassificata() {
        val scoperte = (SETTINGS_DEFAULTS.keys + NON_DEFAULTED_KEYS).filter { PoliticaChiavi.destinazione(it) == null }
        assertEquals("da mettere in PoliticaChiavi", emptyList<String>(), scoperte)
    }

    @Test fun nessunaChiaveEInDueGruppiNeInventata() {
        val tutte = gruppi.flatten()
        assertEquals(tutte.size, tutte.toSet().size)
        val conosciute = SETTINGS_DEFAULTS.keys + NON_DEFAULTED_KEYS + PoliticaChiavi.ELENCHI + "ortix_incognito"
        assertEquals(emptySet<String>(), tutte.toSet() - conosciute)
    }

    @Test fun leChiaviInterneNonEsconoMai() {
        for (k in SettingsValidation.INTERNAL_KEYS + SettingsValidation.DEPRECATED_KEYS) {
            assertTrue(k, PoliticaChiavi.destinazione(k).let { it == null || it == PoliticaChiavi.Destinazione.MAI })
        }
    }

    @Test fun consensiEDiagnosticaRestanoSulTelefono() {
        for (k in SETTINGS_DEFAULTS.keys.filter { it.startsWith("privacy_") || it.contains("debug") || it.endsWith("_incognito") } + "on_device_learning_enabled") {
            assertEquals(k, PoliticaChiavi.Destinazione.MAI, PoliticaChiavi.destinazione(k))
        }
    }

    @Test fun leChiaviDelDizionario() {
        assertEquals(Dizionario.Riferimento("parole/", "it", "and/or"), Dizionario.leggi("parole/it/and/or"))
        assertEquals("perché", Dizionario.leggi("escluse/it/perché")?.parola)
        for (k in listOf("parole/", "parole/it", "parole/it/", "parole//x", "altro/it/x", "parole/../x", "parole/it/" + "a".repeat(101))) assertNull(k, Dizionario.leggi(k))
    }
}
