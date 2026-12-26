package it.ortix.tastiera.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SegnaleSyncthingTest {
    private val base = File("/memoria")
    private fun con(vararg segnali: String): (File) -> Boolean = { f -> f.path in segnali }

    @Test fun `trova il segnale nella cartella superiore e nella radice`() {
        assertTrue(SegnaleSyncthing.sopra(base, "Sync/Ortix/Tastiera", con("/memoria/Sync/.stfolder")))
        assertTrue(SegnaleSyncthing.sopra(base, "Tastiera", con("/memoria/.stfolder")))
    }

    @Test fun `non conta il segnale di una cartella vicina, ne quello della cartella stessa`() {
        assertFalse(SegnaleSyncthing.sopra(base, "Tastiera", con("/memoria/Foto/.stfolder")))
        assertFalse(SegnaleSyncthing.sopra(base, "Tastiera", con("/memoria/Tastiera/.stfolder")))
    }

    @Test fun `una lettura negata non e un errore e non si sale fuori dalla memoria`() {
        assertFalse(SegnaleSyncthing.sopra(base, "a/b") { throw SecurityException() })
        assertFalse(SegnaleSyncthing.sopra(base, "../a") { true })
    }
}
