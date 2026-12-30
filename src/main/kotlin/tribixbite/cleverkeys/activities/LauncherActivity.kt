package tribixbite.cleverkeys

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import it.ortix.tastiera.sync.OrtixSync
import it.ortix.tastiera.sync.SyncActivity
import tribixbite.cleverkeys.theme.KeyboardTheme

/**
 * First-run screen: turn the keyboard on, pick it, and (optional) choose the shared folder.
 */
class LauncherActivity : ComponentActivity() {

    companion object {
        private const val TAG = "LauncherActivity"
    }

    /** The folder may be chosen on the screen opened from here: read again on every return. */
    private var folderChosen by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge setup for Compose with Material3 theme
        window?.let { w ->
            // Tell the system we'll handle insets ourselves
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w, false)

            // Set transparent system bars (background handled by Compose Box)
            w.statusBarColor = android.graphics.Color.TRANSPARENT
            w.navigationBarColor = android.graphics.Color.TRANSPARENT

            // Disable contrast enforcement on API 29+
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                w.isStatusBarContrastEnforced = false
                w.isNavigationBarContrastEnforced = false
            }

            // ARC-111: follow the system day/night setting. Dark background keeps light
            // (white) bar icons; the light variant needs dark icons to stay visible.
            val isNightMode = (resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            androidx.core.view.WindowCompat.getInsetsController(w, w.decorView)?.apply {
                isAppearanceLightStatusBars = !isNightMode
                isAppearanceLightNavigationBars = !isNightMode
            }

            // CRITICAL: Clear backgrounds on all window views to prevent white bar
            // The decorView and android.R.id.content can have default white backgrounds
            // that show through during keyboard animation (adjustResize)
            w.decorView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            w.findViewById<android.view.View>(android.R.id.content)?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }

        try {
            setContent {
                // ARC-111: follow the system theme (was `darkTheme = true` for the matrix
                // look). Dark mode keeps the original deep-space palette byte-identical;
                // light mode uses the light-adapted LauncherColors variant below.
                KeyboardTheme {
                    // La cartella di Ortix si collega da sola, poco dopo l'apertura.
                    val vista by OrtixSync.vista.collectAsState()
                    LauncherScreen(
                        onEnableKeyboard = { launchKeyboardSettings() },
                        onSelectKeyboard = { launchInputMethodPicker() },
                        onOpenSync = { launchSync() },
                        onOpenSettings = { launchAppSettings() },
                        isFolderChosen = vista?.let { it.stato.cartella != null } ?: folderChosen
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error creating LauncherActivity", e)
        }
    }

    override fun onResume() {
        super.onResume()
        folderChosen = OrtixSync.haCartella(this)
        OrtixSync.aperturaApp(this)
        // I-7: remind (once per boot) when CleverKeys is enabled but another keyboard is the
        // default. Before it is enabled the setup cards already say what to do.
        if (isCleverKeysEnabled(this)) IMEStatusHelper.checkAndPromptFromApp(this)
    }

    private fun launchKeyboardSettings() {
        try {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        } catch (e: Exception) {
            Log.e(TAG, "Error launching keyboard settings", e)
        }
    }

    private fun launchInputMethodPicker() {
        // UT-6: showInputMethodPicker() displays a dialog OWNED BY system_server.
        // On some OEM ROMs, issuing that binder call from a window that does not
        // currently hold input focus (or before the IME is enabled) can crash
        // InputMethodManagerService — which restarts system_server and soft-resets
        // the device. An app-side try/catch cannot intercept that, so the only
        // safe strategy is to never issue the call in the risky states:
        //  - IME not enabled yet → the picker couldn't offer CleverKeys anyway;
        //    route to the IME settings Activity (ordinary intent, safe).
        //  - Window not focused → defer via decorView.post and re-check; if still
        //    unfocused, fall back to IME settings instead of forcing the dialog.
        try {
            if (!isCleverKeysEnabledCompat()) {
                launchKeyboardSettings()
                return
            }
            window.decorView.post {
                if (hasWindowFocus()) {
                    try {
                        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                        imm.showInputMethodPicker()
                    } catch (e: Exception) {
                        Log.e(TAG, "Error showing input method picker", e)
                        launchKeyboardSettings()
                    }
                } else {
                    Log.w(TAG, "Window unfocused at picker time; opening IME settings instead")
                    launchKeyboardSettings()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing input method picker", e)
        }
    }

    /** Whether CleverKeys is an enabled IME; `internal` for LauncherSelectKeyboardSafetyTest. */
    internal fun isCleverKeysEnabledCompat(): Boolean = try {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        imm.enabledInputMethodList.any { it.packageName == packageName }
    } catch (e: Exception) {
        Log.e(TAG, "Error checking enabled IMEs", e)
        false
    }

    private fun launchAppSettings() {
        try {
            startActivity(Intent(this, SettingsActivity::class.java))
        } catch (e: Exception) {
            Log.e(TAG, "Error launching app settings", e)
        }
    }

    private fun launchSync() {
        try {
            startActivity(Intent(this, SyncActivity::class.java))
        } catch (e: Exception) {
            Log.e(TAG, "Error launching sync screen", e)
        }
    }
}

/**
 * ARC-111: launcher palette resolved from the system day/night setting.
 */
@Immutable
data class LauncherColors(
    val background: Color,
    /** Circular chip behind the GitHub / Settings top-bar icons. */
    val topIconChipBackground: Color,
    val topIconTint: Color,
    /** "CleverKeys" display title. */
    val title: Color,
    /** Tagline under the title; the footer uses this at 50% alpha. */
    val subtitle: Color,
    val cardContainer: Color,
    /** Base text/icon color inside setup cards (non-completed state). */
    val cardText: Color,
    /** Title/description color for a completed setup card. */
    val completedText: Color,
    val fieldBorderUnfocused: Color,
    val fieldLabelUnfocused: Color,
    val fieldText: Color,
)

/** Dark palette. */
val DarkLauncherColors = LauncherColors(
    background = Color(0xFF111113),
    topIconChipBackground = Color.White.copy(alpha = 0.1f),
    topIconTint = Color.White.copy(alpha = 0.8f),
    title = Color(0xFFECEFEA),
    subtitle = Color(0xFFC3C9BD),
    cardContainer = Color(0xFF18181B),
    cardText = Color(0xFFECEFEA),
    completedText = Color(0xFF8FD86E),
    fieldBorderUnfocused = Color(0xFF8C9388),
    fieldLabelUnfocused = Color(0xFFC3C9BD),
    fieldText = Color(0xFFECEFEA),
)

/** Light palette. */
val LightLauncherColors = LauncherColors(
    background = Color(0xFFF8FBF5),
    topIconChipBackground = Color(0xFF18181B).copy(alpha = 0.06f),
    topIconTint = Color(0xFF18181B).copy(alpha = 0.8f),
    title = Color(0xFF18181B),
    subtitle = Color(0xFF43493F),
    cardContainer = Color.White,
    cardText = Color(0xFF18181B),
    completedText = Color(0xFF2E7D23),
    fieldBorderUnfocused = Color(0xFF72796E),
    fieldLabelUnfocused = Color(0xFF43493F),
    fieldText = Color(0xFF18181B),
)

/** Resolve the launcher palette from the system day/night setting. */
@Composable
fun launcherColors(): LauncherColors =
    if (androidx.compose.foundation.isSystemInDarkTheme()) DarkLauncherColors else LightLauncherColors

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LauncherScreen(
    onEnableKeyboard: () -> Unit,
    onSelectKeyboard: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenSettings: () -> Unit,
    isFolderChosen: Boolean,
) {
    val context = LocalContext.current
    val colors = launcherColors() // ARC-111: system day/night palette
    // Saveable: the changes the activity does not handle in place (night mode, locale) still
    // recreate it, and the test text should survive those too.
    var testText by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }

    // Track keyboard visibility using WindowInsets IME bottom inset
    val density = LocalDensity.current
    val imeBottom = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(density)
    val isKeyboardVisible = imeBottom > 0

    // The test field is the last thing on the page: with the keyboard up, go where it is.
    val scroll = rememberScrollState()
    LaunchedEffect(isKeyboardVisible, scroll.maxValue) {
        if (isKeyboardVisible) scroll.scrollTo(scroll.maxValue)
    }

    // Check if CleverKeys is enabled and selected
    var isKeyboardEnabled by remember { mutableStateOf(isCleverKeysEnabled(context)) }
    var isKeyboardSelected by remember { mutableStateOf(isCleverKeysSelected(context)) }

    // React to IME settings changes via ContentObserver instead of 500ms polling.
    // Fires immediately when user enables/selects keyboard in Android Settings.
    DisposableEffect(Unit) {
        val observer = object : android.database.ContentObserver(
            android.os.Handler(android.os.Looper.getMainLooper())
        ) {
            override fun onChange(selfChange: Boolean) {
                isKeyboardEnabled = isCleverKeysEnabled(context)
                isKeyboardSelected = isCleverKeysSelected(context)
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_INPUT_METHODS), false, observer
        )
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD), false, observer
        )
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background) // Extends under system bars (dark: deep space, light: pale lavender)
    ) {
        // Content, scrollable to handle keyboard overlap on small screens
        // NOTE: NO statusBarsPadding here - only the Row has it. This Column uses padding(top) instead.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .padding(top = 80.dp) // Account for status bar + top bar (statusbar ~24dp + 16dp padding + 40dp icon)
                .imePadding() // Adjust for keyboard - isolates IME padding to this Column only
                .verticalScroll(scroll), // Allow scrolling when keyboard visible
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            if (!isKeyboardVisible) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = stringResource(R.string.launcher_logo_desc),
                    modifier = Modifier.size(144.dp)
                )
            }

            // Text - Hide when keyboard visible
            if (!isKeyboardVisible) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.sp
                        ),
                        color = colors.title
                    )
                    Text(
                        text = stringResource(R.string.launcher_tagline),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.subtitle,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Setup Cards with completion indicators
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SetupCard(
                    number = "1",
                    title = stringResource(R.string.launcher_step_enable),
                    description = stringResource(R.string.launcher_step_enable_desc),
                    icon = Icons.Default.Settings,
                    isCompleted = isKeyboardEnabled,
                    onClick = onEnableKeyboard
                )

                SetupCard(
                    number = "2",
                    title = stringResource(R.string.launcher_step_select),
                    description = stringResource(R.string.launcher_step_select_desc),
                    icon = Icons.Default.CheckCircle,
                    isCompleted = isKeyboardSelected,
                    onClick = onSelectKeyboard
                )

                SetupCard(
                    number = "3",
                    title = stringResource(R.string.launcher_step_sync),
                    description = stringResource(R.string.launcher_step_sync_desc),
                    icon = Icons.Default.Share,
                    isCompleted = isFolderChosen,
                    onClick = onOpenSync
                )
            }

            // Test Field - use sentences capitalization for proper autocaps behavior
            OutlinedTextField(
                value = testText,
                onValueChange = { testText = it },
                label = { Text(stringResource(R.string.launcher_test_field_label)) },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = colors.fieldBorderUnfocused,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                    unfocusedLabelColor = colors.fieldLabelUnfocused,
                    cursorColor = MaterialTheme.colorScheme.primary,
                    focusedTextColor = colors.fieldText,
                    unfocusedTextColor = colors.fieldText
                ),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.weight(1f))

            // Footer text - with nav bar padding when keyboard not visible
            if (!isKeyboardVisible) {
                Text(
                    text = stringResource(R.string.launcher_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.subtitle.copy(alpha = 0.5f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp)
                )
            }
        }

        // Top bar: Settings (right)
        // Fixed position at top - not affected by keyboard or scroll.
        // Composed AFTER the content Column so it draws on top and receives touches first: the
        // Column starts at a fixed 80.dp with no status-bar inset, so on a phone with a normal
        // status bar its top edge lies inside the 48dp touch box of the button, and when the
        // Column came later it took the tap (the gear centre did nothing on a Saga, 2026-12-04).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart) // Explicit fixed position at top
                .statusBarsPadding()
                .padding(16.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Settings gear icon - top right
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(40.dp)
                    .background(colors.topIconChipBackground, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.key_descr_config),
                    tint = colors.topIconTint,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

    }
}

// Helper function to check if CleverKeys is enabled
private fun isCleverKeysEnabled(context: Context): Boolean {
    return try {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        val enabledInputMethods = imm.enabledInputMethodList
        enabledInputMethods.any { it.packageName == context.packageName }
    } catch (e: Exception) {
        false
    }
}

// Helper function to check if CleverKeys is the selected keyboard. GH #211: the exact check in
// IMEStatusHelper, which does not trust the DEFAULT_INPUT_METHOD read alone (HyperOS 3 masks it
// with the platform keyboard) and no longer counts the debug build as the release one.
private fun isCleverKeysSelected(context: Context): Boolean =
    IMEStatusHelper.isOurImeSelected(context)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SetupCard(
    number: String,
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isCompleted: Boolean = false,
    onClick: () -> Unit
) {
    // Card surface and text follow the system day/night palette; the accents stay the same.
    val colors = launcherColors()
    val brandGreen = Color(0xFF2E7D23)

    val borderColor = if (isCompleted) {
        Brush.horizontalGradient(
            colors = listOf(
                brandGreen.copy(alpha = 0.8f),
                Color(0xFF8FD86E).copy(alpha = 0.8f)
            )
        )
    } else {
        Brush.horizontalGradient(
            colors = listOf(
                brandGreen.copy(alpha = 0.5f),
                Color(0xFF8FD86E).copy(alpha = 0.5f)
            )
        )
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = colors.cardContainer
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Number Badge or Checkmark
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(
                        brandGreen,
                        RoundedCornerShape(8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = stringResource(R.string.launcher_step_completed_desc),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = number,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isCompleted) colors.completedText else colors.cardText
                )
                Text(
                    // The ✓ is decoration, kept out of the translatable text; the status word is common_done.
                    text = if (isCompleted) "✓ " + stringResource(R.string.common_done) else description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isCompleted) colors.completedText.copy(alpha = 0.8f) else colors.cardText.copy(alpha = 0.7f)
                )
            }

            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isCompleted) brandGreen else colors.cardText.copy(alpha = 0.8f)
            )
        }
    }
}
