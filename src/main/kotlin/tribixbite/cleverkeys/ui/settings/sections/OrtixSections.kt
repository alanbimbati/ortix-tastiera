package tribixbite.cleverkeys.ui.settings.sections

import android.content.Intent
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
    if (!tutteLeFunzioni) {
        Text(
            stringResource(R.string.avanzate_desc), fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
        )
    }
}
