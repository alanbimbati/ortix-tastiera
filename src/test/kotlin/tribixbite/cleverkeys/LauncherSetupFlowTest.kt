package tribixbite.cleverkeys

import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test

/**
 * Pins the first-run screen: three numbered steps (turn on, select, shared folder) and a
 * rotation that does not recreate it. `@Composable` bodies cannot run on the JVM, so this
 * scans the source.
 *
 * Pure tier: file scanning only. Run with
 * `scripts/gradle-guard.sh runPureTests -PtestClass=LauncherSetupFlowTest`.
 */
class LauncherSetupFlowTest {

    private fun read(path: String): String {
        val file = File(path)
        check(file.isFile) { "${file.path} not found — run with the project root as CWD." }
        return file.readText()
    }

    private val launcher by lazy {
        read("src/main/kotlin/tribixbite/cleverkeys/activities/LauncherActivity.kt")
    }

    /** Ortix: no animation behind the setup, so nothing can slow typing in its test field. */
    @Test
    fun theLauncherRunsNoFrameLoop() {
        assertWithMessage("frame loops in the launcher").that(launcher).doesNotContain("withFrameMillis")
    }

    // =========================================================================
    // v1.2.9 — the third setup step
    // =========================================================================

    /**
     * The three `SetupCard(...)` call bodies, in composition order. Anchored on the
     * `number = "…"` first argument so the composable's own declaration (whose first
     * parameter is `number: String`) is not picked up as a fourth card.
     */
    private val setupCards: List<String> by lazy {
        Regex("""SetupCard\(\s*(\n\s+number = "[\s\S]*?)\n {16}\)""")
            .findAll(launcher).map { it.groupValues[1] }.toList()
    }

    @Test
    fun setupStepsAreNumberedInOrder() {
        assertWithMessage("the launcher must still guide the user through three setup steps")
            .that(setupCards).hasSize(3)
        setupCards.forEachIndexed { index, card ->
            assertWithMessage("setup card ${index + 1} must carry its own number")
                .that(card).contains("number = \"${index + 1}\"")
        }
        assertWithMessage("step 1 enables the keyboard in system settings")
            .that(setupCards[0]).contains("R.string.launcher_step_enable")
        assertWithMessage("step 2 selects it as the input method")
            .that(setupCards[1]).contains("R.string.launcher_step_select")
    }

    /** Ortix: the third step opens the shared folder screen, and ticks only while a folder is set. */
    @Test
    fun thirdSetupStepOpensTheSharedFolder() {
        val third = setupCards[2]
        assertWithMessage("title").that(third).contains("R.string.launcher_step_sync")
        assertWithMessage("description").that(third).contains("stringResource(R.string.launcher_step_sync_desc)")
        assertWithMessage("the tick follows the folder").that(launcher)
            .contains("folderChosen = OrtixSync.haCartella(this)")
        assertWithMessage("the step opens the sync screen").that(launcher).contains("SyncActivity::class.java")
        assertWithMessage("the screen is declared").that(read("AndroidManifest.xml"))
            .contains("android:name=\"it.ortix.tastiera.sync.SyncActivity\"")
    }

    // =========================================================================
    // Device pass 2026-11-18 — rotation keeps the test field and its keyboard
    // =========================================================================

    /**
     * Rotating the launcher recreated it, so the test field lost focus and text and the
     * keyboard went away. The launcher is one Compose screen that reads its size from
     * `LocalConfiguration`, so it declares the size/orientation changes it handles in place.
     * The instrumented half is `LauncherRotationTest`.
     */
    @Test
    fun launcherHandlesRotationWithoutBeingRecreated() {
        val manifest = read("AndroidManifest.xml")
        val element = Regex("""<activity android:name="tribixbite\.cleverkeys\.LauncherActivity"[^>]*>""")
            .find(manifest)?.value
        assertWithMessage("LauncherActivity must be declared").that(element).isNotNull()
        val changes = Regex("""android:configChanges="([^"]*)"""").find(element!!)?.groupValues?.get(1)
        assertWithMessage("LauncherActivity must declare the configuration changes it handles")
            .that(changes).isNotNull()
        val handled = changes!!.split('|').map { it.trim() }.toSet()
        for (change in listOf("orientation", "screenSize", "screenLayout", "smallestScreenSize")) {
            assertWithMessage("a rotation changes '$change'; without it the launcher is recreated")
                .that(handled).contains(change)
        }
    }
}
