package it.ortix.tastiera

import it.ortix.tastiera.DiagnosiCorrezione.Blocco
import it.ortix.tastiera.DiagnosiCorrezione.Esito
import it.ortix.tastiera.DiagnosiCorrezione.Tastiera
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class DiagnosiCorrezioneTest {
    @Before fun pulisci() = DiagnosiCorrezione.azzera()

    private fun blocchi(correzione: Boolean = true, suggerimenti: Boolean = true, lingua: String = "it",
                        seconda: String? = "en", t: Tastiera? = null) =
        DiagnosiCorrezione.blocchi(correzione, suggerimenti, lingua, seconda, t)

    @Test fun tuttoAPosto() {
        assertEquals(emptyList<Blocco>(), blocchi())
        assertEquals(emptyList<Blocco>(), blocchi(t = Tastiera("it", "en", 40000, false)))
    }

    @Test fun iSuggerimentiSpentiFermanoAncheConLInterruttoreAcceso() =
        assertEquals(listOf(Blocco.SUGGERIMENTI), blocchi(suggerimenti = false))

    @Test fun italianoFraLeLingue() {
        assertEquals(listOf(Blocco.LINGUA), blocchi(lingua = "en", seconda = "es"))
        assertEquals(emptyList<Blocco>(), blocchi(lingua = "en", seconda = "it"))
        // Quello che la tastiera usa davvero (per esempio la lingua legata al layout) vale più delle impostazioni.
        assertEquals(listOf(Blocco.LINGUA), blocchi(t = Tastiera("en", null, 50000, false)))
    }

    @Test fun dizionarioMancante() {
        assertEquals(listOf(Blocco.DIZIONARIO), blocchi(t = Tastiera("it", "en", 0, false)))
        assertEquals(emptyList<Blocco>(), blocchi(t = Tastiera("it", "en", 0, true)))
    }

    @Test fun contatori() {
        DiagnosiCorrezione.spazio(Esito.CORRETTA)
        DiagnosiCorrezione.spazio(Esito.SENZA_PAROLA)
        DiagnosiCorrezione.spazio(Esito.LASCIATA)
        assertEquals(3, DiagnosiCorrezione.spazi)
        assertEquals(1, DiagnosiCorrezione.corrette)
        assertEquals(1, DiagnosiCorrezione.senzaParola)
        assertEquals(Esito.LASCIATA, DiagnosiCorrezione.ultimo)
    }
}
