package tribixbite.cleverkeys.ui.settings.sections

import android.content.Intent
import tribixbite.cleverkeys.Config
import tribixbite.cleverkeys.LanguagePrefs
import tribixbite.cleverkeys.ThemeSettingsActivity
import tribixbite.cleverkeys.ui.settings.SettingsDropdown
import tribixbite.cleverkeys.ui.settings.SettingsSwitch
import tribixbite.cleverkeys.ui.settings.io.getLanguageDisplayName
import tribixbite.cleverkeys.ui.settings.io.rescanContractionCollisions
import tribixbite.cleverkeys.ui.settings.saveSetting
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import it.ortix.tastiera.DiagnosiCorrezione
import kotlinx.coroutines.delay
import tribixbite.cleverkeys.LanguageDisplayNames
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.ortix.tastiera.sync.SyncActivity
import tribixbite.cleverkeys.R
import tribixbite.cleverkeys.SettingsActivity

@Composable
internal fun SettingsActivity.CartellaCondivisaCard() = Card(
    modifier = Modifier.fillMaxWidth()
        .clickable { startActivity(Intent(this, SyncActivity::class.java)) },
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Share, contentDescription = null)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(stringResource(R.string.sync_titolo), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(stringResource(R.string.sync_voce_desc), fontSize = 12.sp)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
    }
}

/** Il tasto che mostra le sezioni di regolazione fine. */
@Composable
internal fun SettingsActivity.FunzioniAvanzate() = Column(Modifier.fillMaxWidth()) {
    OutlinedButton(onClick = { tutteLeFunzioni = !tutteLeFunzioni }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(if (tutteLeFunzioni) R.string.avanzate_nascondi else R.string.avanzate_mostra))
    }
}

@Composable
internal fun SettingsActivity.Essenziali() {
    val languages = (listOf(primaryLanguage, "en") + availableSecondaryLanguages).distinct()
    SettingsDropdown(
        title = stringResource(R.string.ortix_language),
        description = stringResource(R.string.multilang_primary_desc),
        options = languages.map { getLanguageDisplayName(it) },
        selectedIndex = languages.indexOf(primaryLanguage),
        onSelectionChange = { index ->
            val previous = primaryLanguage
            primaryLanguage = languages[index]
            saveSetting(LanguagePrefs.PRIMARY, primaryLanguage)
            // Qui la seconda lingua non si vede: scegliendola come prima, le due si scambiano.
            if (secondaryLanguage == primaryLanguage) {
                secondaryLanguage = previous
                saveSetting(LanguagePrefs.SECONDARY, previous)
            }
            rescanContractionCollisions()
        }
    )
    val blocked = shortSwipesOnly && shortGesturesEnabled
    SettingsSwitch(
        title = stringResource(R.string.ortix_swipe),
        description = stringResource(if (blocked) R.string.swipe_enable_desc_short_swipes_only else R.string.swipe_enable_desc),
        checked = swipeTypingEnabled, enabled = !blocked,
        onCheckedChange = {
            swipeTypingEnabled = it
            saveSetting("swipe_typing_enabled", it)
        }
    )
    SettingsSwitch(
        title = stringResource(R.string.ortix_correction),
        description = stringResource(R.string.autocorrect_enable_desc),
        checked = autoCorrectEnabled,
        onCheckedChange = {
            autoCorrectEnabled = it
            saveSetting("autocorrect_enabled", it)
            // La correzione lavora solo con i suggerimenti accesi.
            if (it) {
                wordPredictionEnabled = true
                saveSetting("word_prediction_enabled", true)
            }
        }
    )
    DiagnosiCorrezioneCard()
    SettingsSwitch(
        title = stringResource(R.string.ortix_symbol_hints),
        description = stringResource(R.string.ortix_symbol_hints_desc),
        checked = symbolHints,
        onCheckedChange = {
            symbolHints = it
            saveSetting("symbol_hints", it)
        }
    )
    OutlinedButton(
        onClick = { startActivity(Intent(this, ThemeSettingsActivity::class.java)) },
        modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(R.string.ortix_appearance)) }
    SettingsSwitch(
        title = stringResource(R.string.ortix_vibration),
        description = stringResource(R.string.settings_vibration_desc),
        checked = vibrationEnabled,
        onCheckedChange = {
            vibrationEnabled = it
            saveSetting("vibration_enabled", it)
            Config.globalConfig().haptic_enabled = it
        }
    )
}

/** «Correzione: attiva / ferma perché …», con un campo in cui provare. */
@Composable
internal fun SettingsActivity.DiagnosiCorrezioneCard() = Card(Modifier.fillMaxWidth()) {
    // La tastiera aggiorna la diagnosi mentre si scrive: la si rilegge ogni mezzo secondo.
    var giro by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            giro++
        }
    }
    var prova by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        key(giro) {
            val t = DiagnosiCorrezione.tastiera
            val seconda = if (t != null) t.seconda else secondaryLanguage.takeIf { it != LanguageDisplayNames.NONE }
            val blocchi = DiagnosiCorrezione.blocchi(
                autoCorrectEnabled, wordPredictionEnabled, primaryLanguage, secondaryLanguage, t
            )
            val motivi = blocchi.map {
                stringResource(
                    when (it) {
                        DiagnosiCorrezione.Blocco.INTERRUTTORE -> R.string.diagnosi_interruttore
                        DiagnosiCorrezione.Blocco.SUGGERIMENTI -> R.string.diagnosi_suggerimenti
                        DiagnosiCorrezione.Blocco.LINGUA -> R.string.diagnosi_lingua_non_italiana
                        DiagnosiCorrezione.Blocco.DIZIONARIO -> R.string.diagnosi_dizionario_mancante
                    }
                )
            }
            Text(
                if (motivi.isEmpty()) stringResource(R.string.diagnosi_attiva)
                else stringResource(R.string.diagnosi_ferma, motivi.joinToString("; ")),
                fontWeight = FontWeight.Bold,
                color = if (motivi.isEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
            )
            Text(
                when {
                    t == null -> stringResource(R.string.diagnosi_non_aperta)
                    t.caricamento -> stringResource(R.string.diagnosi_dizionario_caricamento)
                    t.parole == 0 -> stringResource(R.string.diagnosi_dizionario_no)
                    else -> stringResource(R.string.diagnosi_dizionario_si, t.parole)
                },
                fontSize = 12.sp,
            )
            Text(
                stringResource(
                    R.string.diagnosi_lingue,
                    getLanguageDisplayName(t?.lingua ?: primaryLanguage),
                    seconda?.let { getLanguageDisplayName(it) } ?: "-",
                ),
                fontSize = 12.sp,
            )
            val esito = stringResource(
                when (DiagnosiCorrezione.ultimo) {
                    DiagnosiCorrezione.Esito.NESSUNO -> R.string.diagnosi_esito_nessuno
                    DiagnosiCorrezione.Esito.CORRETTA -> R.string.diagnosi_esito_corretta
                    DiagnosiCorrezione.Esito.LASCIATA -> R.string.diagnosi_esito_lasciata
                    DiagnosiCorrezione.Esito.SENZA_PAROLA -> R.string.diagnosi_esito_senza_parola
                    DiagnosiCorrezione.Esito.RIPRESA -> R.string.diagnosi_esito_ripresa
                    DiagnosiCorrezione.Esito.TERMINALE -> R.string.diagnosi_esito_terminale
                    DiagnosiCorrezione.Esito.PASSWORD -> R.string.diagnosi_esito_password
                    DiagnosiCorrezione.Esito.SUGGERIMENTI_SPENTI -> R.string.diagnosi_suggerimenti
                    DiagnosiCorrezione.Esito.NON_PRONTA -> R.string.diagnosi_esito_non_pronta
                }
            )
            Text(stringResource(R.string.diagnosi_ultimo, esito), fontSize = 12.sp)
            Text(
                stringResource(
                    R.string.diagnosi_conteggi,
                    DiagnosiCorrezione.spazi, DiagnosiCorrezione.corrette, DiagnosiCorrezione.senzaParola
                ),
                fontSize = 12.sp,
            )
            if (blocchi.isNotEmpty()) {
                OutlinedButton(onClick = { riparaCorrezione() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.diagnosi_ripara))
                }
            }
        }
        OutlinedTextField(
            value = prova,
            onValueChange = { prova = it },
            label = { Text(stringResource(R.string.diagnosi_prova)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun SettingsActivity.riparaCorrezione() {
    autoCorrectEnabled = true
    saveSetting("autocorrect_enabled", true)
    wordPredictionEnabled = true
    saveSetting("word_prediction_enabled", true)
    if (primaryLanguage != DiagnosiCorrezione.ITALIANO && secondaryLanguage != DiagnosiCorrezione.ITALIANO) {
        val prima = primaryLanguage
        primaryLanguage = DiagnosiCorrezione.ITALIANO
        saveSetting(LanguagePrefs.PRIMARY, primaryLanguage)
        secondaryLanguage = prima
        saveSetting(LanguagePrefs.SECONDARY, prima)
        rescanContractionCollisions()
    }
}
