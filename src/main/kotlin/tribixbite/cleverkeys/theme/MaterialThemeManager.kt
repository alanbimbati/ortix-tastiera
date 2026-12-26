package tribixbite.cleverkeys.theme

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Central manager for Material 3 theming in CleverKeys.
 *
 * Responsibilities:
 * - Manage theme configuration (dark mode, dynamic color, custom settings)
 * - Provide ColorScheme (Material 3) and KeyboardColorScheme (keyboard-specific)
 * - Support dynamic color (Material You) on Android 12+
 * - Reactive theme updates via StateFlow
 * - Persistence of theme settings
 *
 * Usage:
 * ```kotlin
 * val themeManager = MaterialThemeManager(context)
 * val colorScheme = themeManager.getColorScheme(darkTheme)
 * val keyboardColors = themeManager.getKeyboardColorScheme(darkTheme)
 * ```
 */
class MaterialThemeManager(private val context: Context) {

    // Use Device Encrypted storage for Direct Boot compatibility
    // Theme preferences are non-sensitive and needed at lock screen
    private val prefs: SharedPreferences = if (Build.VERSION.SDK_INT >= 24) {
        context.createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    } else {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    // Custom theme manager integration
    private val customThemeManager = CustomThemeManager(context)

    // Reactive theme configuration
    private val _themeConfig = MutableStateFlow(loadThemeConfig())
    val themeConfig: StateFlow<ThemeConfig> = _themeConfig.asStateFlow()

    // Selected theme ID
    private val _selectedThemeId = MutableStateFlow(loadSelectedThemeId())
    val selectedThemeId: StateFlow<String> = _selectedThemeId.asStateFlow()

    companion object {
        private const val PREFS_NAME = "keyboard_theme"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_KEY_BORDER_RADIUS = "key_border_radius"
        private const val KEY_ENABLE_ANIMATIONS = "enable_animations"
        private const val KEY_THEME_VARIANT = "theme_variant"
        private const val KEY_SELECTED_THEME_ID = "selected_theme_id"

        // Default values
        private const val DEFAULT_KEY_BORDER_RADIUS = 12f
        private const val DEFAULT_ENABLE_ANIMATIONS = true
        private const val DEFAULT_THEME_ID = "default"
    }

    /**
     * Get Material 3 ColorScheme based on theme configuration.
     *
     * Supports:
     * - Dynamic color (Material You) on Android 12+ when enabled
     * - Custom light/dark color schemes with CleverKeys branding
     * - Fallback to standard Material 3 colors
     *
     * @param darkTheme Whether to use dark theme
     * @return Material 3 ColorScheme
     */
    fun getColorScheme(darkTheme: Boolean): ColorScheme {
        val config = _themeConfig.value

        return when {
            // Dynamic color (Material You) - Android 12+
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && config.useDynamicColor -> {
                if (darkTheme) {
                    dynamicDarkColorScheme(context)
                } else {
                    dynamicLightColorScheme(context)
                }
            }

            // Custom CleverKeys branded colors
            darkTheme -> createCleverKeysDarkColorScheme()
            else -> createCleverKeysLightColorScheme()
        }
    }

    /**
     * Get keyboard-specific color scheme based on selected theme.
     *
     * If a custom or predefined theme is selected, returns that theme's colors.
     * Otherwise, generates colors from Material 3 ColorScheme.
     *
     * @param darkTheme Whether to use dark theme (ignored for predefined themes)
     * @return KeyboardColorScheme with all keyboard-specific colors
     */
    fun getKeyboardColorScheme(darkTheme: Boolean): KeyboardColorScheme {
        val selectedId = _selectedThemeId.value

        // Check if a predefined or custom theme is selected
        if (selectedId != DEFAULT_THEME_ID) {
            customThemeManager.getThemeByIdAny(selectedId)?.let { theme ->
                return theme.colorScheme
            }
        }

        // Fall back to Material-based colors
        val materialColors = getColorScheme(darkTheme)

        return keyboardColorSchemeFromMaterial(
            primary = materialColors.primary,
            secondary = materialColors.secondary,
            isDark = darkTheme
        )
    }

    /**
     * Select a theme by ID (predefined or custom).
     *
     * @param themeId ID of theme to select
     * @return true if theme exists and was selected, false otherwise
     */
    fun selectTheme(themeId: String): Boolean {
        // Verify theme exists
        if (themeId != DEFAULT_THEME_ID && customThemeManager.getThemeByIdAny(themeId) == null) {
            return false
        }

        _selectedThemeId.value = themeId
        saveSelectedThemeId(themeId)
        return true
    }

    /**
     * Get currently selected theme info.
     *
     * @return ThemeInfo if a specific theme is selected, null for default
     */
    fun getSelectedTheme(): ThemeInfo? {
        val selectedId = _selectedThemeId.value
        return if (selectedId == DEFAULT_THEME_ID) {
            null
        } else {
            customThemeManager.getThemeByIdAny(selectedId)
        }
    }

    /**
     * Get all available themes (predefined + custom).
     *
     * @return Map of category to themes
     */
    fun getAllThemes(): Map<ThemeCategory, List<ThemeInfo>> {
        return customThemeManager.getAllThemes()
    }

    /**
     * Get custom theme manager for direct access to custom theme operations.
     *
     * @return CustomThemeManager instance
     */
    fun getCustomThemeManager(): CustomThemeManager {
        return customThemeManager
    }

    /**
     * Update theme configuration and persist changes.
     *
     * Triggers reactive update via StateFlow so all UI components
     * can observe and respond to theme changes.
     *
     * @param config New theme configuration
     */
    fun updateTheme(config: ThemeConfig) {
        _themeConfig.value = config
        saveThemeConfig(config)
    }

    /**
     * Toggle dark mode on/off.
     */
    fun toggleDarkMode() {
        updateTheme(_themeConfig.value.copy(darkMode = !_themeConfig.value.darkMode))
    }

    /**
     * Toggle dynamic color (Material You) on/off.
     *
     * Only effective on Android 12+.
     */
    fun toggleDynamicColor() {
        updateTheme(_themeConfig.value.copy(useDynamicColor = !_themeConfig.value.useDynamicColor))
    }

    /**
     * Update key border radius (allows runtime customization).
     *
     * @param radius Corner radius in dp (typically 4-24dp)
     */
    fun setKeyBorderRadius(radius: Float) {
        updateTheme(_themeConfig.value.copy(keyBorderRadius = radius))
    }

    /**
     * Toggle animations on/off (accessibility/performance).
     */
    fun toggleAnimations() {
        updateTheme(_themeConfig.value.copy(enableAnimations = !_themeConfig.value.enableAnimations))
    }

    /**
     * Load theme configuration from SharedPreferences.
     */
    @Suppress("DEPRECATION")
    private fun loadThemeConfig(): ThemeConfig {
        return ThemeConfig(
            darkMode = prefs.getBoolean(KEY_DARK_MODE, false),
            useDynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, false),
            keyBorderRadius = prefs.getFloat(KEY_KEY_BORDER_RADIUS, DEFAULT_KEY_BORDER_RADIUS),
            enableAnimations = prefs.getBoolean(KEY_ENABLE_ANIMATIONS, DEFAULT_ENABLE_ANIMATIONS),
            themeVariant = ThemeVariant.fromStored(prefs.getString(KEY_THEME_VARIANT, null))
        )
    }

    /**
     * Save theme configuration to SharedPreferences.
     */
    private fun saveThemeConfig(config: ThemeConfig) {
        prefs.edit().apply {
            putBoolean(KEY_DARK_MODE, config.darkMode)
            putBoolean(KEY_DYNAMIC_COLOR, config.useDynamicColor)
            putFloat(KEY_KEY_BORDER_RADIUS, config.keyBorderRadius)
            putBoolean(KEY_ENABLE_ANIMATIONS, config.enableAnimations)
            putString(KEY_THEME_VARIANT, config.themeVariant.name)
            apply()
        }
    }

    /**
     * Load selected theme ID from SharedPreferences.
     */
    private fun loadSelectedThemeId(): String {
        return prefs.getString(KEY_SELECTED_THEME_ID, DEFAULT_THEME_ID) ?: DEFAULT_THEME_ID
    }

    /**
     * Save selected theme ID to SharedPreferences.
     */
    private fun saveSelectedThemeId(themeId: String) {
        prefs.edit()
            .putString(KEY_SELECTED_THEME_ID, themeId)
            .apply()
    }

    // Ortix: the colours every Ortix app shares (stile-ortix/colori.json). Roles the file does not
    // name (tertiary, containers, inverse) reuse its values or lie between two of them.

    private fun createCleverKeysLightColorScheme(): ColorScheme {
        return lightColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFF2E7D23),
            onPrimary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            primaryContainer = androidx.compose.ui.graphics.Color(0xFFC9EDB2),
            onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF0F2E0A),
            inversePrimary = androidx.compose.ui.graphics.Color(0xFF8FD86E),
            secondary = androidx.compose.ui.graphics.Color(0xFF4B6344),
            onSecondary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            secondaryContainer = androidx.compose.ui.graphics.Color(0xFFDDEBD5),
            onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF132010),
            tertiary = androidx.compose.ui.graphics.Color(0xFF4B6344),
            onTertiary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            tertiaryContainer = androidx.compose.ui.graphics.Color(0xFFDDEBD5),
            onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFF132010),
            background = androidx.compose.ui.graphics.Color(0xFFF8FBF5),
            onBackground = androidx.compose.ui.graphics.Color(0xFF18181B),
            surface = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            onSurface = androidx.compose.ui.graphics.Color(0xFF18181B),
            surfaceVariant = androidx.compose.ui.graphics.Color(0xFFE6ECE1),
            onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF43493F),
            surfaceTint = androidx.compose.ui.graphics.Color(0xFF2E7D23),
            inverseSurface = androidx.compose.ui.graphics.Color(0xFF2A2C2B),
            inverseOnSurface = androidx.compose.ui.graphics.Color(0xFFECEFEA),
            error = androidx.compose.ui.graphics.Color(0xFFBA1A1A),
            onError = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            errorContainer = androidx.compose.ui.graphics.Color(0xFFFFDAD6),
            onErrorContainer = androidx.compose.ui.graphics.Color(0xFF410002),
            outline = androidx.compose.ui.graphics.Color(0xFF72796E),
            outlineVariant = androidx.compose.ui.graphics.Color(0xFFC3C9BD),
            surfaceBright = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            surfaceDim = androidx.compose.ui.graphics.Color(0xFFE6ECE1),
            surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFFF8FBF5),
            surfaceContainer = androidx.compose.ui.graphics.Color(0xFFF0F4EC),
            surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFFEBF0E6),
            surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFFE6ECE1),
        )
    }

    private fun createCleverKeysDarkColorScheme(): ColorScheme {
        return darkColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFF8FD86E),
            onPrimary = androidx.compose.ui.graphics.Color(0xFF0B2A06),
            primaryContainer = androidx.compose.ui.graphics.Color(0xFF1C5216),
            onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFC9EDB2),
            inversePrimary = androidx.compose.ui.graphics.Color(0xFF2E7D23),
            secondary = androidx.compose.ui.graphics.Color(0xFFB4CCA8),
            onSecondary = androidx.compose.ui.graphics.Color(0xFF20351A),
            secondaryContainer = androidx.compose.ui.graphics.Color(0xFF364B2F),
            onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFDDEBD5),
            tertiary = androidx.compose.ui.graphics.Color(0xFFB4CCA8),
            onTertiary = androidx.compose.ui.graphics.Color(0xFF20351A),
            tertiaryContainer = androidx.compose.ui.graphics.Color(0xFF364B2F),
            onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFFDDEBD5),
            background = androidx.compose.ui.graphics.Color(0xFF111113),
            onBackground = androidx.compose.ui.graphics.Color(0xFFECEFEA),
            surface = androidx.compose.ui.graphics.Color(0xFF18181B),
            onSurface = androidx.compose.ui.graphics.Color(0xFFECEFEA),
            surfaceVariant = androidx.compose.ui.graphics.Color(0xFF2A2C2B),
            onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFC3C9BD),
            surfaceTint = androidx.compose.ui.graphics.Color(0xFF8FD86E),
            inverseSurface = androidx.compose.ui.graphics.Color(0xFFECEFEA),
            inverseOnSurface = androidx.compose.ui.graphics.Color(0xFF18181B),
            error = androidx.compose.ui.graphics.Color(0xFFFFB4AB),
            onError = androidx.compose.ui.graphics.Color(0xFF690005),
            errorContainer = androidx.compose.ui.graphics.Color(0xFF93000A),
            onErrorContainer = androidx.compose.ui.graphics.Color(0xFFFFDAD6),
            outline = androidx.compose.ui.graphics.Color(0xFF8C9388),
            outlineVariant = androidx.compose.ui.graphics.Color(0xFF43493F),
            surfaceBright = androidx.compose.ui.graphics.Color(0xFF2A2C2B),
            surfaceDim = androidx.compose.ui.graphics.Color(0xFF111113),
            surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFF111113),
            surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF18181B),
            surfaceContainer = androidx.compose.ui.graphics.Color(0xFF1E1F20),
            surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF242625),
            surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF2A2C2B),
        )
    }
}

/**
 * Theme configuration data class.
 *
 * Holds all user-customizable theme settings.
 */
@Suppress("DEPRECATION")
data class ThemeConfig(
    val darkMode: Boolean = false,
    val useDynamicColor: Boolean = false,
    val keyBorderRadius: Float = 12f,
    val enableAnimations: Boolean = true,
    val themeVariant: ThemeVariant = ThemeVariant.DEFAULT
)

/**
 * Theme variant options - DEPRECATED.
 * Use ThemeCategory and PredefinedThemes instead.
 */
@Deprecated("Use ThemeCategory and theme selection from PredefinedThemes")
enum class ThemeVariant {
    DEFAULT,        // CleverKeys branded colors
    HIGH_CONTRAST,  // Enhanced contrast for accessibility
    COLORFUL,       // More vibrant colors
    MINIMAL;        // Monochrome minimal theme

    companion object {
        /**
         * The variant named [stored], or [DEFAULT] for null or a name this build does not know (a
         * newer build's variant, a hand-edited file). `valueOf` threw there, from the manager's
         * constructor, so every Settings screen composing the theme crashed (follow-up review
         * 2026-11-15).
         */
        fun fromStored(stored: String?): ThemeVariant = entries.firstOrNull { it.name == stored } ?: DEFAULT
    }
}

/**
 * Current selected theme ID storage.
 */
data class ThemeSelection(
    val themeId: String = "default",  // ID of selected theme (predefined or custom)
    val isDarkMode: Boolean = false    // Whether dark mode is enabled (for light/dark variants)
)
