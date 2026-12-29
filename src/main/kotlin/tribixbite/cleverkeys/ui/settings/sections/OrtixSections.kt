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
        }
    )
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
