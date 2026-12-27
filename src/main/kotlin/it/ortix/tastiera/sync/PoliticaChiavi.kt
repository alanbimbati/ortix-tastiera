package it.ortix.tastiera.sync

import tribixbite.cleverkeys.LanguagePrefs
import tribixbite.cleverkeys.MarginPrefKeys
import tribixbite.cleverkeys.backup.SettingsValidation
import tribixbite.cleverkeys.swipe.SwipeEngineRouter

/**
 * Che cosa può uscire dal telefono, e in quale file. L'elenco è chiuso: una chiave che non è qui non
 * viene mai scritta né applicata. `PoliticaChiaviTest` controlla che ogni impostazione dell'app sia
 * classificata, così una nuova non finisce nella cartella per distrazione.
 */
object PoliticaChiavi {

    /** Dove va una preferenza. */
    enum class Destinazione { IMPOSTAZIONI, LAYOUT, TEMA, DISPOSITIVO, MAI }

    private const val TASTO_EXTRA = "extra_key_"

    /** Elenchi salvati come testo JSON nelle preferenze: nei file restano elenchi, leggibili. */
    val ELENCHI = setOf("layouts", "custom_extra_keys")

    val LAYOUT = ELENCHI + setOf(
        "show_numpad", "numpad_layout", "number_row", "number_entry_layout", "scale_numpad_height",
    )

    val TEMA = setOf(
        "theme", "label_brightness", "keyboard_opacity", "key_opacity", "key_activated_opacity",
        "key_border_opacity", "border_config", "custom_border_radius", "custom_border_line_width",
        "look_show_hints", "look_key_preview", "look_space_language", "look_backdrop_motion",
        "look_motion_speed", "look_motion_intensity", "look_motion_twinkle", "look_motion_resume_ms",
        "look_motion_idle_s", "look_scene_true_black", "suggestion_bar_opacity",
        "swipe_trail_enabled", "swipe_trail_effect", "swipe_trail_color", "swipe_trail_width",
        "swipe_trail_glow_radius",
    )

    /** Misure, vibrazione e potenza: giuste per uno schermo, sbagliate per un altro. */
    val DISPOSITIVO = setOf(
        "keyboard_height", "keyboard_height_landscape",
        "keyboard_height_unfolded", "keyboard_height_landscape_unfolded",
        "character_size", "secondary_label_size_scale", "key_vertical_margin", "key_horizontal_margin",
        "vibrate_custom", "vibrate_duration", "vibration_enabled", "ortix_vibration_011", "haptic_key_press",
        "haptic_prediction_tap", "haptic_trackpoint_activate", "haptic_long_press", "haptic_swipe_complete",
        "clipboard_pane_height_percent", "finger_occlusion_offset", "onnx_xnnpack_threads",
        "look_motion_fps", "look_scene_overlay", "look_scene_crisp", "gif_enabled", "gif_thumbnail_columns",
    ) + MarginPrefKeys.BOTTOM_KEYS + MarginPrefKeys.SIDE_KEYS

    /** Consensi, diagnostica e scelte di riservatezza: valgono solo sul telefono dove si danno. */
    val MAI = setOf(
        "on_device_learning_enabled", "privacy_collect_swipe", "privacy_collect_performance",
        "privacy_collect_errors", "next_word_use_learned_incognito", "completions_use_learned_incognito",
        "swipe_on_password_fields", "clipboard_private_copy_toolbar_enabled",
        "clipboard_custom_rules_enabled", "clipboard_custom_rules_uri",
        "debug_enabled", "swipe_debug_detailed_logging", "swipe_show_debug_scores",
        "suggestion_provenance_markers", "ime_default_prompt_enabled",
        "ortix_incognito",
    )

    val IMPOSTAZIONI = setOf(
        "longpress_timeout", "longpress_interval", "keyrepeat_enabled", "keyrepeat_backspace_only",
        "lock_double_tap", "autocapitalisation", "switch_input_immediate", "enter_always_newline",
        "smart_punctuation", "space_before_opening_punctuation", "tap_duration_threshold",
        "swipe_dist", "slider_sensitivity", "double_space_to_period", "double_space_threshold",
        "swipe_min_distance_percent", "swipe_min_key_distance", "swipe_min_dwell_time",
        "swipe_noise_threshold", "swipe_high_velocity_threshold", "slider_speed_smoothing", "slider_speed_max",
        "short_gestures_enabled", "short_gesture_min_distance", "short_gesture_max_distance", "short_swipes_only",
        "subkey_popover_enabled", "subkey_popover_assign", "subkey_popover_neutral_width", "subkey_popover_neutral_height",
        "selection_delete_vertical_threshold", "selection_delete_vertical_speed", "selection_delete_mode",
        "selection_delete_step_dp", "swipe_smoothing_window",
        "continuous_swipe_enabled", "swipe_typing_enabled", "word_prediction_enabled", "show_exact_typed_word",
        "context_aware_predictions_enabled", "personalized_learning_enabled", "next_word_prediction_enabled",
        "next_word_use_learned", "completions_use_learned", "context_source", "personalization_weight",
        "personalization_max_words", "learning_aggression", "prediction_context_boost", "prediction_frequency_scale",
        "auto_space_after_suggestion", "auto_space_before_suggestion", "backspace_undo_swipe",
        "backspace_undo_autocorrect", "delete_word_url_pairs",
        "autocorrect_enabled", "autocorrect_min_word_length", "autocorrect_char_match_threshold",
        "autocorrect_confidence_min_frequency", "autocorrect_max_length_diff", "autocorrect_prefix_length",
        "swipe_final_autocorrect_enabled", "autocapitalize_i_words",
        LanguagePrefs.MULTILANG, LanguagePrefs.GERMAN_SWISS_SPELLING, LanguagePrefs.PRIMARY, LanguagePrefs.PRIMARY_ALT,
        LanguagePrefs.SECONDARY, LanguagePrefs.SECONDARY_ALT, "pref_auto_detect_language",
        "pref_language_detection_sensitivity", "pref_secondary_prediction_weight",
        "clipboard_history_enabled", "clipboard_history_limit", "clipboard_history_duration",
        "clipboard_max_item_size_kb", "clipboard_limit_type", "clipboard_size_limit_mb",
        "clipboard_exclude_password_managers", "clipboard_respect_sensitive_flag",
        "clipboard_sanitize_links_enabled", "clipboard_embed_enrich_enabled", "clipboard_sanitize_system_clipboard",
        "clipboard_text_only", "clipboard_pinned_enabled", "clipboard_todo_enabled", "clipboard_swipe_delete_enabled",
        "clipboard_media_enabled", "clipboard_max_media_size_mb", "clipboard_private_copy_toast_enabled",
        "custom_terminal_packages", SwipeEngineRouter.Mode.PREF_KEY, "geo_max_results", "geo_frequency_weight",
        "geo_endpoint_inset_kw", "ctc_beam_width", "swipe_context_rescoring",
    ) + tribixbite.cleverkeys.autocorrect.AutocorrectTuning.Keys.run {
        (FLOATS.map { it.key } + INTS.map { it.key } + BOOLS.map { it.key } + STRINGS.map { it.key }).toSet()
    }

    /** Nullo: chiave sconosciuta, non si scrive e non si applica. */
    fun destinazione(chiave: String): Destinazione? = when {
        chiave in MAI || SettingsValidation.isInternalPreference(chiave) || SettingsValidation.isDeprecatedPreference(chiave) -> Destinazione.MAI
        chiave in IMPOSTAZIONI -> Destinazione.IMPOSTAZIONI
        chiave in LAYOUT -> Destinazione.LAYOUT
        chiave.startsWith(TASTO_EXTRA) && chiave.length > TASTO_EXTRA.length -> Destinazione.LAYOUT
        chiave in TEMA -> Destinazione.TEMA
        chiave in DISPOSITIVO -> Destinazione.DISPOSITIVO
        else -> null
    }

    fun appartiene(chiave: String, tipo: Tipo): Boolean = when (tipo) {
        Tipo.IMPOSTAZIONI -> destinazione(chiave) == Destinazione.IMPOSTAZIONI
        Tipo.LAYOUT -> destinazione(chiave) == Destinazione.LAYOUT
        Tipo.TEMA -> destinazione(chiave) == Destinazione.TEMA || chiave.startsWith(TEMI) && chiave.length > TEMI.length
        Tipo.DIZIONARIO -> Dizionario.leggi(chiave) != null
        Tipo.SCORCIATOIE -> chiave.count { it == '/' } >= 1 && chiave.length <= 40
        Tipo.PAROLE_APPRESE -> chiave.isNotBlank() && chiave.length <= Dizionario.PAROLA_MASSIMA
    }

    /** In `tema.json`, i temi personali: `temi/<codice>`. */
    const val TEMI = "temi/"
}

/** Le chiavi di `dizionario.json`: `parole/it/ciao`, `escluse/it/xyz`, `priorita/it/ciao`. */
object Dizionario {
    const val PAROLE = "parole/"
    const val ESCLUSE = "escluse/"
    const val PRIORITA = "priorita/"
    const val PAROLA_MASSIMA = 100

    data class Riferimento(val gruppo: String, val lingua: String, val parola: String)

    private val LINGUA = Regex("[a-z]{2,3}([-_][a-z0-9]{2,8})?")

    fun chiave(gruppo: String, lingua: String, parola: String) = "$gruppo$lingua/$parola"

    fun leggi(chiave: String): Riferimento? {
        val gruppo = listOf(PAROLE, ESCLUSE, PRIORITA).firstOrNull { chiave.startsWith(it) } ?: return null
        val resto = chiave.removePrefix(gruppo)
        val lingua = resto.substringBefore('/', "")
        val parola = resto.substringAfter('/', "")
        if (!LINGUA.matches(lingua) || parola.isBlank() || parola.length > PAROLA_MASSIMA) return null
        return Riferimento(gruppo, lingua, parola)
    }
}
