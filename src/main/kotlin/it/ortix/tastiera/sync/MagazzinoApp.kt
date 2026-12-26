package it.ortix.tastiera.sync

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.runBlocking
import tribixbite.cleverkeys.DirectBootAwarePreferences
import tribixbite.cleverkeys.LanguagePreferenceKeys
import tribixbite.cleverkeys.SwipePriority
import tribixbite.cleverkeys.backup.CustomThemeBackup
import tribixbite.cleverkeys.backup.ImportedIntents
import tribixbite.cleverkeys.backup.ChangeType
import tribixbite.cleverkeys.backup.PrefValue
import tribixbite.cleverkeys.backup.RealCustomThemeStore
import tribixbite.cleverkeys.backup.ScreenMetrics
import tribixbite.cleverkeys.backup.SettingsChange
import tribixbite.cleverkeys.backup.SettingsImportPlanBuilder
import tribixbite.cleverkeys.backup.ShortSwipeImportMode
import tribixbite.cleverkeys.backup.lookupDefault
import tribixbite.cleverkeys.customization.ShortSwipeCustomizationManager
import tribixbite.cleverkeys.customization.StoredShortSwipes
import tribixbite.cleverkeys.customization.SwipeDirection
import tribixbite.cleverkeys.personalization.UserVocabulary
import tribixbite.cleverkeys.personalization.UserWordUsage
import tribixbite.cleverkeys.prefs.ExtraKeysPreference
import tribixbite.cleverkeys.prefs.LayoutsPreference
import tribixbite.cleverkeys.theme.CustomThemePrefPolicy
import tribixbite.cleverkeys.theme.ThemeProvider
import java.io.IOException
import java.math.BigDecimal

/**
 * I dati della tastiera, letti e scritti dagli stessi posti che usa la tastiera. I valori che arrivano
 * passano dalla validazione dei backup ([SettingsImportPlanBuilder]): un file della cartella non può
 * mettere nelle preferenze ciò che un backup non potrebbe.
 *
 * Solo fuori dal filo principale e a telefono sbloccato (le parole apprese stanno nella memoria cifrata).
 */
internal class MagazzinoApp(private val contesto: Context) : Magazzino {

    private val pref: SharedPreferences get() = DirectBootAwarePreferences.get_shared_preferences(contesto)
    private val temi by lazy { RealCustomThemeStore(ThemeProvider.getInstance(contesto).customThemeManager) }
    private val scorciatoie by lazy {
        ShortSwipeCustomizationManager.getInstance(contesto).also { runBlocking { it.loadMappings() } }
    }
    private val vocabolario get() = UserVocabulary.getInstance(contesto)

    // ── Lettura ────────────────────────────────────────────────────────────

    override fun leggi(tipo: Tipo): Map<String, JsonElement> = when (tipo) {
        Tipo.IMPOSTAZIONI -> preferenze(PoliticaChiavi.Destinazione.IMPOSTAZIONI)
        Tipo.LAYOUT -> preferenze(PoliticaChiavi.Destinazione.LAYOUT)
        Tipo.TEMA -> preferenze(PoliticaChiavi.Destinazione.TEMA) +
            temiSalvati().associateBy { PoliticaChiavi.TEMI + it.get("id").asString }
        Tipo.DIZIONARIO -> dizionario()
        Tipo.SCORCIATOIE -> scorciatoieSalvate()
        Tipo.PAROLE_APPRESE -> vocabolario.getAllWords().associate { it.word to JsonPrimitive(it.usageCount) }
    }

    override fun misure() = preferenze(PoliticaChiavi.Destinazione.DISPOSITIVO)

    private fun preferenze(d: PoliticaChiavi.Destinazione): Map<String, JsonElement> =
        pref.all.filterKeys { PoliticaChiavi.destinazione(it) == d }
            .mapNotNull { (k, v) -> json(k, v)?.let { k to it } }.toMap()

    private fun json(chiave: String, v: Any?): JsonElement? = when (v) {
        is Boolean -> JsonPrimitive(v)
        is Int -> JsonPrimitive(v)
        is Long -> JsonPrimitive(v)
        is Float -> if (v.isNaN() || v.isInfinite()) null else JsonPrimitive(BigDecimal(v.toString()))
        is String -> when (chiave) {
            in PoliticaChiavi.ELENCHI -> runCatching { JsonParser.parseString(v).asJsonArray }.getOrNull()
            in SALVATE_COME_INTERI -> v.trim().toIntOrNull()?.let(::JsonPrimitive)
            else -> JsonPrimitive(v)
        }
        else -> null
    }

    private fun json(chiave: String, v: PrefValue): JsonElement? = when (v) {
        is PrefValue.Bool -> json(chiave, v.v)
        is PrefValue.IntV -> json(chiave, v.v)
        is PrefValue.FloatV -> json(chiave, v.v)
        is PrefValue.Str -> json(chiave, v.v)
        is PrefValue.JsonBlob -> json(chiave, v.raw)
        PrefValue.Unset -> null
    }

    private fun temiSalvati(): List<JsonObject> = CustomThemeBackup.parseStored(temi.exportThemesJson())
        ?: throw IOException("temi personali illeggibili")

    private fun dizionario(): Map<String, JsonElement> {
        val r = HashMap<String, JsonElement>()
        for ((chiave, v) in pref.all) {
            val g = GRUPPI.firstOrNull { chiave.startsWith(it.second) } ?: continue
            val lingua = chiave.removePrefix(g.second)
            when (v) {
                is String -> parole(chiave, v).entrySet().forEach { (p, n) -> r[Dizionario.chiave(g.first, lingua, p)] = n }
                is Set<*> -> v.filterIsInstance<String>().forEach { r[Dizionario.chiave(g.first, lingua, it)] = JsonPrimitive(true) }
            }
        }
        return r
    }

    /** Un elenco che non si legge ferma il giro: trattarlo da vuoto cancellerebbe le parole ovunque. */
    private fun parole(chiave: String, testo: String): JsonObject = if (testo.isBlank()) JsonObject() else
        runCatching { JsonParser.parseString(testo).asJsonObject }.getOrElse { throw IOException("$chiave illeggibile", it) }

    private fun scorciatoieSalvate(): Map<String, JsonElement> {
        val r = HashMap<String, JsonElement>()
        val per = JsonParser.parseString(scorciatoie.exportToJson()).asJsonObject.getAsJsonObject("mappings") ?: return r
        for ((tasto, direzioni) in per.entrySet()) for ((d, m) in direzioni.asJsonObject.entrySet()) r["$tasto/$d"] = m
        return r
    }

    // ── Valori di fabbrica e controlli ─────────────────────────────────────

    override fun fabbrica(tipo: Tipo, chiave: String): JsonElement? = when (tipo) {
        Tipo.DIZIONARIO, Tipo.SCORCIATOIE, Tipo.PAROLE_APPRESE -> null
        else -> when {
            chiave.startsWith(PoliticaChiavi.TEMI) -> null
            chiave == LayoutsPreference.KEY -> LAYOUT_DI_FABBRICA
            chiave in PoliticaChiavi.ELENCHI -> JsonArray()
            chiave.startsWith("extra_key_") -> JsonPrimitive(ExtraKeysPreference.defaultChecked(chiave.removePrefix("extra_key_")))
            else -> lookupDefault(chiave)?.let { json(chiave, it) }
        }
    }

    override fun controlla(tipo: Tipo, chiave: String, valore: JsonElement): Verdetto = when (tipo) {
        Tipo.IMPOSTAZIONI, Tipo.LAYOUT -> preferenza(chiave, valore)
        Tipo.TEMA -> if (chiave.startsWith(PoliticaChiavi.TEMI)) tema(chiave, valore) else preferenza(chiave, valore)
        Tipo.DIZIONARIO -> siNo(
            when (Dizionario.leggi(chiave)?.gruppo) {
                Dizionario.PAROLE -> intero(valore) in 1..PESO_MASSIMO
                Dizionario.ESCLUSE -> valore == JsonPrimitive(true)
                Dizionario.PRIORITA -> SwipePriority.parseMap(JsonObject().apply { add("x", valore) }.toString()).isNotEmpty()
                else -> false
            },
        )
        Tipo.SCORCIATOIE -> scorciatoia(chiave, valore)
        Tipo.PAROLE_APPRESE -> siNo(
            intero(valore) in 1..PESO_MASSIMO && chiave == UserWordUsage.normalizeWord(chiave) &&
                (vocabolario.hasWord(chiave) || vocabolario.size() < vocabolario.currentCap()),
        )
    }

    private fun siNo(si: Boolean) = if (si) Verdetto.APPLICA else Verdetto.IGNORA
    private fun intero(v: JsonElement): Int = runCatching { v.asBigDecimal.intValueExact() }.getOrDefault(-1)

    /** Il valore nel tipo con cui la tastiera lo salva; nullo se non lo accetterebbe. */
    private fun convalida(chiave: String, valore: JsonElement): PrefValue? {
        val file = JsonObject().apply { add("preferences", JsonObject().apply { add(chiave, valore) }) }
        return runCatching {
            SettingsImportPlanBuilder.fromJson(file.toString(), emptyMap(), SCHERMO).changes.firstOrNull { it.key == chiave }?.proposed
        }.getOrNull()
    }

    private fun preferenza(chiave: String, valore: JsonElement): Verdetto {
        if (chiave in PoliticaChiavi.ELENCHI && !valore.isJsonArray) return Verdetto.IGNORA
        val v = convalida(chiave, valore) ?: return Verdetto.IGNORA
        if (chiave !in PoliticaChiavi.ELENCHI) return Verdetto.APPLICA
        val cambio = SettingsChange(key = chiave, current = PrefValue.Unset, proposed = v, type = ChangeType.ADDED)
        return apreApp(listOf(cambio), null)
    }

    /** Un tasto che fa partire un'altra app, se qui non c'è già, aspetta un sì. */
    private fun apreApp(cambi: List<SettingsChange>, scorciatoia: String?): Verdetto {
        val nuovi = ImportedIntents.find(cambi, scorciatoia, pref.all, scorciatoie.exportToJson())
            .written(emptySet(), ShortSwipeImportMode.MERGE)
        return if (nuovi.isEmpty()) Verdetto.APPLICA else Verdetto.CHIEDI
    }

    private fun temaValido(chiave: String, valore: JsonElement): JsonObject? {
        val sezione = JsonObject().apply {
            addProperty("version", CustomThemeBackup.FORMAT_VERSION)
            add("themes", JsonArray().apply { add(valore) })
        }
        return CustomThemeBackup.parse(sezione)?.themes?.singleOrNull()
            ?.takeIf { it.get("id").asString == chiave.removePrefix(PoliticaChiavi.TEMI) }
    }

    private fun tema(chiave: String, valore: JsonElement): Verdetto {
        val t = temaValido(chiave, valore) ?: return Verdetto.IGNORA
        val ids = temiSalvati().map { it.get("id").asString }
        return siNo(t.get("id").asString in ids || ids.size < CustomThemeBackup.MAX_THEMES)
    }

    private fun mappature(voci: Map<String, JsonElement>) = JsonObject().apply {
        addProperty("version", 2)
        add("mappings", JsonObject().also { m ->
            voci.forEach { (k, v) ->
                val tasto = k.substringBeforeLast('/')
                (m.getAsJsonObject(tasto) ?: JsonObject().also { m.add(tasto, it) }).add(k.substringAfterLast('/'), v)
            }
        })
    }.toString()

    private fun scorciatoia(chiave: String, valore: JsonElement): Verdetto {
        val testo = mappature(mapOf(chiave to valore))
        // «A/N» e «a/N» sono lo stesso tasto: si accetta solo la forma che la tastiera salva.
        if (StoredShortSwipes.parse(testo).mappings.singleOrNull()?.keyCode != chiave.substringBeforeLast('/')) return Verdetto.IGNORA
        return apreApp(emptyList(), testo)
    }

    // ── Scrittura ──────────────────────────────────────────────────────────

    override fun applica(tipo: Tipo, modifiche: Map<String, JsonElement?>): Set<String> {
        when (tipo) {
            Tipo.IMPOSTAZIONI, Tipo.LAYOUT -> scriviPreferenze(modifiche)
            Tipo.TEMA -> return applicaTema(modifiche)
            Tipo.DIZIONARIO -> applicaDizionario(modifiche)
            Tipo.SCORCIATOIE -> applicaScorciatoie(modifiche)
            Tipo.PAROLE_APPRESE -> return applicaParole(modifiche)
        }
        return modifiche.keys
    }

    override fun applicaMisure(misure: Map<String, JsonElement>) = scriviPreferenze(misure)

    private fun scriviPreferenze(modifiche: Map<String, JsonElement?>) = scrivi { e ->
        for ((k, v) in modifiche) {
            if (v == null) { e.remove(k); continue }
            when (val p = convalida(k, v)) {
                is PrefValue.Bool -> e.putBoolean(k, p.v)
                is PrefValue.IntV -> e.putInt(k, p.v)
                is PrefValue.FloatV -> e.putFloat(k, p.v)
                is PrefValue.Str -> if (k in SALVATE_COME_INTERI) e.putInt(k, p.v.trim().toInt()) else e.putString(k, p.v)
                is PrefValue.JsonBlob -> e.putString(k, p.raw)
                PrefValue.Unset, null -> Unit
            }
        }
    }

    private fun scrivi(f: (SharedPreferences.Editor) -> Unit) {
        val e = pref.edit()
        f(e)
        if (!e.commit()) throw IOException("preferenze non scritte")
    }

    /** Prima i temi, poi le preferenze: `theme` non deve mai indicare un tema che non c'è ancora. */
    private fun applicaTema(modifiche: Map<String, JsonElement?>): Set<String> {
        val (personali, altre) = modifiche.entries.partition { it.key.startsWith(PoliticaChiavi.TEMI) }
        val scritte = altre.mapTo(HashSet()) { it.key }
        val preferenze = altre.associate { it.key to it.value }.toMutableMap()
        if (personali.isNotEmpty()) {
            val tutti = temiSalvati().associateByTo(LinkedHashMap()) { it.get("id").asString }
            for ((k, v) in personali) {
                val id = k.removePrefix(PoliticaChiavi.TEMI)
                if (v == null) tutti.remove(id)
                else {
                    if (id !in tutti && tutti.size >= CustomThemeBackup.MAX_THEMES) continue
                    tutti[id] = temaValido(k, v) ?: continue
                }
                scritte += k
            }
            val attivo = preferenze["theme"]?.asString ?: pref.getString("theme", null)
            if (attivo != null && attivo.startsWith("custom_") && attivo.removePrefix("custom_") !in tutti) {
                // Il tema in uso sta per sparire: prima se ne sceglie un altro (come fa la schermata dei temi).
                scrivi { it.putString(CustomThemePrefPolicy.THEME_PREF_KEY, ThemeProvider.FALLBACK_THEME_ID) }
                preferenze.remove("theme")
            }
            temi.replaceAll(CustomThemeBackup.toArrayJson(tutti.values.toList()))
        }
        if (preferenze.isNotEmpty()) scriviPreferenze(preferenze)
        return scritte
    }

    private fun applicaDizionario(modifiche: Map<String, JsonElement?>) = scrivi { e ->
        modifiche.entries.mapNotNull { (k, v) -> Dizionario.leggi(k)?.let { it to v } }
            .groupBy { (r, _) -> r.gruppo to r.lingua }
            .forEach { (g, voci) ->
                val (gruppo, lingua) = g
                val chiave = GRUPPI.first { it.first == gruppo }.second + lingua
                if (gruppo == Dizionario.ESCLUSE) {
                    val s = pref.getStringSet(chiave, emptySet()).orEmpty().toMutableSet()
                    voci.forEach { (r, v) -> if (v == null) s.remove(r.parola) else s.add(r.parola) }
                    e.putStringSet(chiave, s)
                } else {
                    val o = parole(chiave, pref.getString(chiave, null).orEmpty())
                    voci.forEach { (r, v) -> if (v == null) o.remove(r.parola) else o.addProperty(r.parola, intero(v)) }
                    e.putString(chiave, o.toString())
                }
            }
    }

    private fun applicaScorciatoie(modifiche: Map<String, JsonElement?>) = runBlocking {
        for (k in modifiche.filterValues { it == null }.keys) {
            val d = SwipeDirection.entries.find { it.name == k.substringAfterLast('/') } ?: continue
            scorciatoie.removeMapping(k.substringBeforeLast('/'), d)
        }
        val nuove = modifiche.mapNotNull { (k, v) -> v?.let { k to it } }.toMap()
        if (nuove.isNotEmpty() && scorciatoie.importFromJson(mappature(nuove), merge = true) != nuove.size) {
            throw IOException("scorciatoie non scritte")
        }
    }

    private fun applicaParole(modifiche: Map<String, JsonElement?>): Set<String> {
        val v = vocabolario
        val tolte = modifiche.filterValues { it == null }.keys
        tolte.forEach { v.removeWord(it) }
        val nuove = modifiche.mapNotNull { (k, n) -> n?.let { k to intero(it) } }.toMap()
        if (nuove.isEmpty()) return tolte
        val ora = System.currentTimeMillis()
        val qui = v.getAllWords().associateBy { it.word }
        val righe = qui.values.map { r -> nuove[r.word]?.let { r.copy(usageCount = it) } ?: r } +
            (nuove - qui.keys).map { (p, n) -> UserWordUsage(p, n, ora) }
        v.importFromJson(com.google.gson.Gson().toJson(righe))
        return tolte + nuove.keys.filter { v.hasWord(it) }
    }

    private companion object {
        val SCHERMO = ScreenMetrics(1080, 2400, 1f)
        const val PESO_MASSIMO = 1_000_000

        /** Come `SettingsImportApplier`: la schermata le scrive come interi, i file vecchi come testo. */
        val SALVATE_COME_INTERI = setOf("clipboard_history_limit", "clipboard_max_item_size_kb", "clipboard_size_limit_mb")

        val GRUPPI = listOf(
            Dizionario.PAROLE to LanguagePreferenceKeys.customWordsKey(""),
            Dizionario.ESCLUSE to LanguagePreferenceKeys.disabledWordsKey(""),
            Dizionario.PRIORITA to LanguagePreferenceKeys.swipePriorityKey(""),
        )

        val LAYOUT_DI_FABBRICA = JsonArray().apply {
            LayoutsPreference.DEFAULT.forEach { add((it as LayoutsPreference.NamedLayout).name) }
        }
    }
}
