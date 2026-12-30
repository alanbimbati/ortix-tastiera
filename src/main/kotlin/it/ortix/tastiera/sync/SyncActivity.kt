package it.ortix.tastiera.sync

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tribixbite.cleverkeys.LanguageDisplayNames
import tribixbite.cleverkeys.LanguagePrefs
import tribixbite.cleverkeys.R
import tribixbite.cleverkeys.ThemeSettingsActivity
import tribixbite.cleverkeys.theme.KeyboardTheme
import it.ortix.centro.CentroOrtix
import java.text.DateFormat
import java.util.Date

/** Cartella, Syncthing, conflitti, dispositivi, copie di sicurezza: tutto in una pagina. */
class SyncActivity : ComponentActivity() {
    private var osservatore: Any? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KeyboardTheme {
                val vista by OrtixSync.vista.collectAsState()
                Pagina(vista)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        OrtixSync.aperturaApp(this)
        // Cartella accettata, file arrivati, condivisione cambiata: si rilegge.
        osservatore = CentroOrtix(this).osserva { OrtixSync.aperturaApp(this) }
    }

    override fun onPause() {
        CentroOrtix(this).smetti(osservatore)
        osservatore = null
        super.onPause()
    }
}

@Composable
private fun Pagina(v: Vista?) {
    val c = LocalContext.current
    val scegli = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u: Uri? ->
        if (u != null) OrtixSync.scegli(c, u)
    }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.sync_titolo), style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        if (v == null) {
            Nota(stringResource(R.string.sync_in_corso))
            return@Column
        }
        val collegata = v.stato.cartella != null
        Ortix(v)
        Collegamento(v, collegata) { scegli.launch(null) }
        if (v.stato.problemi.isNotEmpty() && collegata) Problemi(v.stato.problemi)
        if (v.conflitti.isNotEmpty()) Conflitti(v.conflitti)
        if (v.daConfermare.isNotEmpty()) Conferme(v.daConfermare)
        if (collegata) {
            if (!v.stato.ortix) Syncthing(v)
            Dispositivi(v)
            Apprese(v)
        }
        if (collegata || v.copie.isNotEmpty()) Copie(v.copie)
    }
}

// ── Pezzi comuni ───────────────────────────────────────────────────────────

@Composable
private fun Riquadro(titolo: String?, evidenza: Boolean = false, contenuto: @Composable ColumnScope.() -> Unit) = Card(
    Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
    // Un bordo invece di un altro sfondo: così i tasti si leggono con ogni tavolozza di sistema.
    border = if (evidenza) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ),
) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (titolo != null) {
            Text(titolo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
        }
        contenuto()
    }
}

@Composable
private fun Nota(testo: String) = Text(testo, style = MaterialTheme.typography.bodyMedium)

private fun data(ms: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

// ── Riquadri ───────────────────────────────────────────────────────────────

/** Stato, condivisione e inviti ad usare Ortix, con i testi del contratto 2. */
@Composable
private fun Ortix(v: Vista) {
    val attivita = LocalContext.current as Activity
    var fallita by remember { mutableStateOf(false) }
    val chiesto: (Boolean) -> Unit = { fallita = !it }
    val o = v.ortix
    val collegata = v.stato.ortix && v.stato.cartella != null
    Riquadro(null) {
        when {
            !o.installato -> Nota(stringResource(R.string.ortix_manca))
            o.contratto == 0 -> Nota(stringResource(R.string.ortix_muto))
            collegata -> {
                val titolo = stringResource(titoloOrtix(o.codice))
                Text(titolo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (o.spiegazione.isNotEmpty() && o.spiegazione != titolo) Nota(o.spiegazione)
                if (o.conflitti.isNotEmpty()) {
                    Text(pluralStringResource(R.plurals.ortix_conflitti, o.conflitti.size, o.conflitti.size), color = MaterialTheme.colorScheme.error)
                    o.conflitti.take(RIGHE).forEach { (copia, originale) -> Nota("$copia – $originale") }
                }
                o.dispositivi.forEach { d ->
                    val come = when {
                        d.aggiornato -> R.string.ortix_allineato
                        d.collegato -> R.string.ortix_non_allineato
                        else -> R.string.ortix_non_collegato
                    }
                    Nota("${d.nome}: ${stringResource(come)}")
                }
                Button(onClick = { OrtixSync.condividi(attivita, chiesto) }) { Text(stringResource(R.string.ortix_condividi)) }
                // Senza una condivisione non c'è niente da smettere.
                if (o.codice != CentroOrtix.Codici.NON_COLLEGATA && o.codice != CentroOrtix.Codici.NON_ASSEGNATA) {
                    TextButton(onClick = { OrtixSync.smettiDiCondividere(attivita, chiesto) }) { Text(stringResource(R.string.ortix_smetti)) }
                }
                Nota(stringResource(R.string.ortix_non_copia))
            }
            else -> {
                val assegnata = o.assegnata
                Nota(
                    if (assegnata != null) stringResource(R.string.ortix_assegnata, assegnata)
                    else stringResource(R.string.ortix_proposta),
                )
                Button(onClick = { OrtixSync.usaOrtix(attivita, chiesto) }) { Text(stringResource(R.string.ortix_usa)) }
            }
        }
        if (fallita) Text(stringResource(R.string.ortix_fallita), color = MaterialTheme.colorScheme.error)
        if (o.installato && (o.contratto == 0 || collegata || fallita)) {
            OutlinedButton(onClick = {
                attivita.packageManager.getLaunchIntentForPackage(CentroOrtix.PACCHETTO)?.let(attivita::startActivity)
            }) { Text(stringResource(R.string.ortix_apri)) }
        }
    }
}

private fun titoloOrtix(codice: String): Int = when (codice) {
    CentroOrtix.Codici.NON_ASSEGNATA -> R.string.ortix_non_assegnata
    CentroOrtix.Codici.NON_COLLEGATA -> R.string.ortix_non_collegata
    CentroOrtix.Codici.COLLEGATA -> R.string.ortix_collegata
    CentroOrtix.Codici.IN_CORSO -> R.string.ortix_in_corso
    CentroOrtix.Codici.AGGIORNATA -> R.string.ortix_aggiornata
    CentroOrtix.Codici.SPENTO -> R.string.ortix_spento
    CentroOrtix.Codici.ATTESA -> R.string.ortix_attesa
    CentroOrtix.Codici.ERRORE -> R.string.ortix_errore
    CentroOrtix.Codici.IGNORATA -> R.string.ortix_ignorata
    else -> R.string.ortix_sconosciuto
}

@Composable
private fun Collegamento(v: Vista, collegata: Boolean, scegli: () -> Unit) {
    val c = LocalContext.current
    var chiedi by remember { mutableStateOf(false) }
    Riquadro(null) {
        if (!collegata) {
            Nota(stringResource(R.string.sync_intro))
            Nota(stringResource(R.string.sync_mai))
            TextButton(onClick = scegli) { Text(stringResource(R.string.sync_scegli)) }
            return@Riquadro
        }
        Text(stringResource(R.string.sync_cartella, v.nomeCartella.orEmpty()), fontWeight = FontWeight.SemiBold)
        when (v.errore) {
            Vista.Errore.CARTELLA -> Text(stringResource(R.string.sync_errore_cartella), color = MaterialTheme.colorScheme.error)
            Vista.Errore.INTERNO -> Text(stringResource(R.string.sync_errore_interno), color = MaterialTheme.colorScheme.error)
            null -> Unit
        }
        Nota(
            when {
                v.inCorso -> stringResource(R.string.sync_in_corso)
                v.stato.ultima == 0L -> stringResource(R.string.sync_mai_fatta)
                else -> stringResource(R.string.sync_ultima, data(v.stato.ultima))
            },
        )
        Nota(stringResource(R.string.sync_quando))
        if (v.errore == Vista.Errore.CARTELLA) Button(onClick = scegli) { Text(stringResource(R.string.sync_scegli)) }
        else Button(onClick = { OrtixSync.adesso(c) }, enabled = !v.inCorso) { Text(stringResource(R.string.sync_adesso)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = scegli) { Text(stringResource(R.string.sync_cambia)) }
            TextButton(onClick = { chiedi = true }) { Text(stringResource(R.string.sync_scollega)) }
        }
        Nota(stringResource(R.string.sync_mai))
    }
    if (chiedi) AlertDialog(
        onDismissRequest = { chiedi = false },
        title = { Text(stringResource(R.string.sync_scollega)) },
        text = { Text(stringResource(R.string.sync_scollega_testo)) },
        confirmButton = { TextButton(onClick = { chiedi = false; OrtixSync.scollega(c) }) { Text(stringResource(R.string.sync_scollega)) } },
        dismissButton = { TextButton(onClick = { chiedi = false }) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun Syncthing(v: Vista) = Riquadro(stringResource(R.string.sync_syncthing)) {
    when (v.segnale) {
        Segnale.QUI -> Nota(stringResource(R.string.sync_segnale_qui))
        Segnale.SOPRA -> Nota(stringResource(R.string.sync_segnale_sopra))
        Segnale.NON_TROVATO -> {
            Nota(stringResource(R.string.sync_segnale_no))
            Text(stringResource(R.string.sync_passi_titolo), fontWeight = FontWeight.SemiBold)
            listOf(R.string.sync_passo_1, R.string.sync_passo_2, R.string.sync_passo_3, R.string.sync_passo_4)
                .forEachIndexed { i, p -> Nota("${i + 1}. ${stringResource(p)}") }
        }
        null -> Unit
    }
    Nota(stringResource(R.string.sync_non_so))
}

@Composable
private fun Problemi(problemi: List<Problema>) = Riquadro(stringResource(R.string.sync_problemi), evidenza = true) {
    val c = LocalContext.current
    problemi.forEach { p ->
        Nota(
            when (p.genere) {
                Problema.Genere.ROTTO -> stringResource(R.string.sync_problema_rotto, p.file)
                Problema.Genere.COPIA_ROTTA -> stringResource(R.string.sync_problema_copia_rotta, p.file)
                Problema.Genere.TROPPO_NUOVO -> stringResource(R.string.sync_problema_nuovo, p.file)
                Problema.Genere.VOCI_NON_VALIDE -> stringResource(R.string.sync_problema_voci, p.file, p.dettaglio)
                Problema.Genere.VALORI_NON_USABILI -> stringResource(R.string.sync_problema_valori, p.file, p.dettaglio)
            },
        )
        val tipo = Tipo.entries.firstOrNull { it.file == p.file }
        if (p.genere == Problema.Genere.ROTTO && tipo != null) {
            OutlinedButton(onClick = { OrtixSync.ricostruisci(c, tipo) }) { Text(stringResource(R.string.sync_ricostruisci)) }
        }
    }
}

@Composable
private fun Conflitti(conflitti: List<Conflitto>) = Riquadro(stringResource(R.string.sync_conflitti), evidenza = true) {
    val c = LocalContext.current
    Nota(stringResource(R.string.sync_conflitti_desc))
    if (conflitti.size > 1) {
        OutlinedButton(onClick = { OrtixSync.decidi(c, conflitti.map { it to it.suggerimento.valore }) }) {
            Text(stringResource(R.string.sync_accetta_tutti, conflitti.size))
        }
    }
    // Il tema per primo: da lui dipendono i colori.
    conflitti.sortedByDescending { it.chiave == Parole.TEMA }.forEach { x ->
        HorizontalDivider()
        UnConflitto(x)
    }
}

@Composable
private fun UnConflitto(x: Conflitto) {
    val c = LocalContext.current
    val valori = x.varianti.map { it.valore }
    val suggerito = x.suggerimento.valore
    // L'unione di due elenchi non è nessuno dei due: è una scelta in più.
    val unione = valori.none { Valori.uguali(it, suggerito) }
    var scelta by remember(x) { mutableStateOf(Valori.impronta(suggerito)) }

    Text(Parole.titolo(c, x.tipo, x.chiave), fontWeight = FontWeight.SemiBold)
    x.varianti.forEach { v ->
        val uso = if (Valori.uguali(v.valore, x.qui)) " · " + stringResource(R.string.sync_in_uso) else ""
        Opzione(
            Parole.valore(c, x.tipo, x.chiave, v.valore),
            stringResource(R.string.sync_da_dove, Parole.dispositivo(c, v.dispositivo), data(v.modificato)) + uso,
            scelta == v.impronta, Parole.colore(x.chiave, v.valore),
        ) { scelta = v.impronta }
    }
    if (unione) Opzione(Parole.valore(c, x.tipo, x.chiave, suggerito), stringResource(R.string.sync_unione_elenchi),
        scelta == Valori.impronta(suggerito)) { scelta = Valori.impronta(suggerito) }

    val motivo = stringResource(
        when (x.suggerimento.motivo) {
            Motivo.TENUTA -> R.string.sync_motivo_tenuta
            Motivo.NON_DI_FABBRICA -> R.string.sync_motivo_non_di_fabbrica
            Motivo.ELENCHI_UNITI -> R.string.sync_motivo_elenchi_uniti
            Motivo.PIU_RECENTE -> R.string.sync_motivo_piu_recente
            Motivo.OROLOGI_INCERTI -> R.string.sync_motivo_orologi_incerti
        },
    )
    Nota(stringResource(R.string.sync_suggerito, Parole.valore(c, x.tipo, x.chiave, suggerito)) + ": " + motivo)
    Button(onClick = {
        val v = if (scelta == Valori.impronta(suggerito)) suggerito else valori.first { Valori.impronta(it) == scelta }
        OrtixSync.decidi(c, listOf(x to v))
    }) { Text(stringResource(R.string.sync_usa_scelta)) }
}

@Composable
private fun Opzione(testo: String, sotto: String, scelta: Boolean, colore: Int? = null, premi: () -> Unit) = Row(
    Modifier.fillMaxWidth().selectable(scelta, role = Role.RadioButton, onClick = premi).padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    RadioButton(selected = scelta, onClick = null, modifier = Modifier.padding(end = 12.dp))
    if (colore != null) Box(Modifier.padding(end = 12.dp).size(28.dp).background(Color(colore), RoundedCornerShape(6.dp)))
    Column {
        Text(testo)
        Text(sotto, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Conferme(voci: List<DaConfermare>) = Riquadro(stringResource(R.string.sync_conferma), evidenza = true) {
    val c = LocalContext.current
    Nota(stringResource(R.string.sync_conferma_desc))
    voci.forEach { d ->
        Text(Parole.titolo(c, d.tipo, d.chiave), fontWeight = FontWeight.SemiBold)
        Nota(Parole.valore(c, d.tipo, d.chiave, d.variante.valore))
        Text(stringResource(R.string.sync_da_dove, Parole.dispositivo(c, d.variante.dispositivo), data(d.variante.modificato)),
            style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { OrtixSync.conferma(c, d, false) }) { Text(stringResource(R.string.sync_rifiuta)) }
            Button(onClick = { OrtixSync.conferma(c, d, true) }) { Text(stringResource(R.string.sync_attiva)) }
        }
    }
}

@Composable
private fun Dispositivi(v: Vista) = Riquadro(stringResource(R.string.sync_dispositivi)) {
    val c = LocalContext.current
    var nome by rememberSaveable(v.stato.io.nome) { mutableStateOf(v.stato.io.nome) }
    Nota(stringResource(R.string.sync_misure_desc))
    OutlinedTextField(nome, { nome = it.take(60) }, label = { Text(stringResource(R.string.sync_nome)) }, singleLine = true,
        modifier = Modifier.fillMaxWidth())
    if (nome.isNotBlank() && nome.trim() != v.stato.io.nome) {
        OutlinedButton(onClick = { OrtixSync.rinomina(c, nome) }) { Text(stringResource(R.string.common_save)) }
    }
    if (v.stato.altri.isEmpty()) Nota(stringResource(R.string.sync_nessun_altro))
    v.stato.altri.forEach { a ->
        HorizontalDivider()
        Text(a.nome, fontWeight = FontWeight.SemiBold)
        Nota(stringResource(R.string.sync_altro, data(a.aggiornato)))
        OutlinedButton(onClick = { OrtixSync.copiaMisure(c, a.id) }) { Text(stringResource(R.string.sync_copia_misure)) }
    }
}

@Composable
private fun Apprese(v: Vista) = Riquadro(null) {
    val c = LocalContext.current
    val si = v.stato.paroleApprese
    Row(
        Modifier.fillMaxWidth().toggleable(si, role = Role.Switch) { OrtixSync.paroleApprese(c, it) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.sync_apprese), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Switch(checked = si, onCheckedChange = null)
    }
    Nota(stringResource(R.string.sync_apprese_desc))
    if (si) Nota(stringResource(R.string.sync_apprese_dopo))
}

@Composable
private fun Copie(copie: List<Copia>) = Riquadro(stringResource(R.string.sync_copie)) {
    Nota(stringResource(R.string.sync_copie_desc))
    if (copie.isEmpty()) Nota(stringResource(R.string.sync_copie_vuote))
    copie.forEach { x ->
        HorizontalDivider()
        UnaCopia(x)
    }
}

@Composable
private fun UnaCopia(x: Copia) {
    val c = LocalContext.current
    val genere = stringResource(
        when (x.motivo) {
            Copia.Motivo.UNIONE -> R.string.sync_copia_unione
            Copia.Motivo.DECISIONE -> R.string.sync_copia_decisione
            Copia.Motivo.FILE_ROTTO -> R.string.sync_copia_rotto
        },
    )
    Text("$genere, ${data(x.quando)}", fontWeight = FontWeight.SemiBold)
    x.righe.take(RIGHE).forEach { r ->
        val titolo = Parole.titolo(c, r.tipo, r.chiave)
        val dopo = Parole.valore(c, r.tipo, r.chiave, r.dopo)
        val inElenco = r.tipo != Tipo.IMPOSTAZIONI && r.tipo != Tipo.LAYOUT && (r.tipo != Tipo.TEMA || r.chiave.startsWith(PoliticaChiavi.TEMI))
        Nota(
            when {
                r.prima != null -> stringResource(R.string.sync_prima_dopo, titolo, Parole.valore(c, r.tipo, r.chiave, r.prima), dopo)
                inElenco -> stringResource(R.string.sync_aggiunta, titolo, dopo)
                else -> stringResource(R.string.sync_prima_dopo, titolo, stringResource(R.string.sync_di_fabbrica), dopo)
            },
        )
        if (r.scartato != null && !x.annullata) {
            TextButton(onClick = { OrtixSync.ripesca(c, r) }) {
                Text(stringResource(R.string.sync_usa_scartato, Parole.valore(c, r.tipo, r.chiave, r.scartato)))
            }
        }
    }
    if (x.righe.size > RIGHE) Nota(stringResource(R.string.sync_altre_righe, x.righe.size - RIGHE))
    if (x.annullata) Nota(stringResource(R.string.sync_annullata))
    else if (x.righe.isNotEmpty()) OutlinedButton(onClick = { OrtixSync.annulla(c, x) }) { Text(stringResource(R.string.sync_annulla)) }
}

private const val RIGHE = 6

/** Chiavi e valori detti in parole. */
internal object Parole {
    const val TEMA = "theme"
    private val LINGUE = setOf(LanguagePrefs.PRIMARY, LanguagePrefs.PRIMARY_ALT, LanguagePrefs.SECONDARY, LanguagePrefs.SECONDARY_ALT)

    /** Il colore da mostrare accanto al valore, se la voce è un colore. */
    fun colore(chiave: String, v: com.google.gson.JsonElement?): Int? =
        if (chiave.endsWith("_color") && v != null && v.isJsonPrimitive && v.asJsonPrimitive.isNumber) v.asLong.toInt() else null

    fun dispositivo(c: Context, nome: String) = if (nome == Unione.A_MANO) c.getString(R.string.sync_a_mano) else nome

    fun titolo(c: Context, tipo: Tipo, chiave: String): String = when (tipo) {
        Tipo.DIZIONARIO -> Dizionario.leggi(chiave)?.let { r ->
            c.getString(
                when (r.gruppo) {
                    Dizionario.PAROLE -> R.string.sync_parola
                    Dizionario.ESCLUSE -> R.string.sync_esclusa
                    else -> R.string.sync_priorita
                },
                r.parola, r.lingua,
            )
        } ?: chiave
        Tipo.SCORCIATOIE -> c.getString(R.string.sync_scorciatoia, chiave.substringBeforeLast('/'), chiave.substringAfterLast('/'))
        Tipo.PAROLE_APPRESE -> c.getString(R.string.sync_appresa, chiave)
        else -> when {
            chiave == TEMA -> c.getString(R.string.sync_tema)
            chiave.startsWith(PoliticaChiavi.TEMI) -> c.getString(R.string.sync_tema_personale)
            chiave.startsWith("extra_key_") -> c.getString(R.string.sync_tasto_extra, chiave.removePrefix("extra_key_"))
            else -> Etichette.TITOLI[chiave]?.let { c.getString(it) } ?: chiave
        }
    }

    fun valore(c: Context, tipo: Tipo, chiave: String, v: com.google.gson.JsonElement?): String = when {
        v == null -> c.getString(R.string.sync_tolta)
        v.isJsonPrimitive && v.asJsonPrimitive.isBoolean -> c.getString(if (v.asBoolean) R.string.sync_si else R.string.sync_no)
        colore(chiave, v) != null -> "#%06X".format(colore(chiave, v)!! and 0xFFFFFF)
        v.isJsonPrimitive && chiave == TEMA -> runCatching { ThemeSettingsActivity.themesInOrder(c).firstOrNull { it.first == v.asString }?.second }.getOrNull() ?: v.asString
        v.isJsonPrimitive && chiave in LINGUE && v.asString == LanguageDisplayNames.NONE -> c.getString(R.string.sync_no)
        v.isJsonPrimitive && chiave in LINGUE ->
            LanguageDisplayNames.displayName(v.asString, c.resources.configuration.locales[0])
        v.isJsonPrimitive -> v.asString.ifEmpty { "–" }.take(120)
        v.isJsonArray -> v.asJsonArray.joinToString(", ") { voce(c, it) }.ifEmpty { "–" }.take(200)
        v.isJsonObject && tipo == Tipo.TEMA -> testo(v, "name")
        v.isJsonObject && tipo == Tipo.SCORCIATOIE -> (testo(v, "displayText") + " → " + testo(v, "actionValue")).take(200)
        else -> v.toString().take(120)
    }

    private fun testo(v: com.google.gson.JsonElement, campo: String): String =
        v.asJsonObject.get(campo)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

    /** Un layout per nome, com'è scritto nella schermata dei layout. */
    private fun voce(c: Context, v: com.google.gson.JsonElement): String {
        val nome = when {
            v.isJsonPrimitive -> v.asString
            v.isJsonObject && testo(v, "kind") == "custom" -> return c.getString(R.string.sync_layout_personale)
            v.isJsonObject && testo(v, "name").isNotEmpty() -> testo(v, "name")
            else -> return c.getString(R.string.sync_layout_sistema)
        }
        val i = c.resources.getStringArray(R.array.pref_layout_values).indexOf(nome)
        return if (i >= 0) c.resources.getStringArray(R.array.pref_layout_entries)[i] else nome
    }
}
