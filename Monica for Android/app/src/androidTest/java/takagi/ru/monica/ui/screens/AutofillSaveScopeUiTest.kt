package takagi.ru.monica.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import org.junit.Assert.*
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.Before
import takagi.ru.monica.autofill_ng.AutofillSaveScope
import takagi.ru.monica.ui.theme.MonicaTheme

class AutofillSaveScopeUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun waitForPortraitHost() {
        compose.runOnUiThread {
            compose.activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        compose.waitUntil(5_000) {
            compose.activity.hasWindowFocus() && !compose.activity.isChangingConfigurations &&
                compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
        }
    }
    private var saved: AutofillSaveScope? = null
    private var dismissed = false
    private val choices = listOf(AutofillSettingsChoice("local", "Monica"),
        AutofillSettingsChoice("bitwarden:1", "Bitwarden · Personal", "personal@example.invalid"),
        AutofillSettingsChoice("bitwarden:2", "Bitwarden · Work", "work@example.invalid"),
        AutofillSettingsChoice("keepass:1", "KeePass · Local"), AutofillSettingsChoice("mdbx:1", "MDBX · Local"))

    private fun choice(tag: String): SemanticsNodeInteraction {
        // Items beyond the constrained viewport are intentionally not composed by LazyColumn.
        compose.onNodeWithTag("autofill-save-scope-list").performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun show(value: AutofillSaveScope = AutofillSaveScope(), large: Boolean = false) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, if (large) 1.5f else 1f)) {
                MonicaTheme(darkTheme = large) {
                    AutofillSaveScopeSheet(value, choices, onSave = { saved = it }, onDismiss = { dismissed = true })
                }
            }
        }
    }

    @Test fun realSettingsRowLoadsPersistsAndReopens() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = takagi.ru.monica.autofill_ng.AutofillPreferences(context)
        val previous = kotlinx.coroutines.runBlocking { preferences.saveCheckScope.first() }
        try {
            kotlinx.coroutines.runBlocking { preferences.setSaveCheckScope(AutofillSaveScope()) }
            compose.setContent {
                MonicaTheme(darkTheme = true) {
                    AutofillSettingsV2Screen(onNavigateBack = {}, onNavigateToBlockedFields = {}, onNavigateToSaveBlockedTargets = {})
                }
            }
            compose.waitUntil(5_000) { compose.onAllNodesWithTag("autofill-save-scope-setting").fetchSemanticsNodes().singleOrNull()
                ?.config?.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) == false }
            compose.onNodeWithTag("autofill-save-scope-setting").performScrollTo().performClick()
            compose.onNodeWithTag("autofill-save-scope-custom").performClick()
            choice("autofill-save-scope-local").performClick()
            val bitmap = checkNotNull(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            java.io.File(context.filesDir, "save-scope-settings.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            compose.onNodeWithTag("autofill-save-scope-save").performClick()
            val expected = AutofillSaveScope(false, setOf("local"))
            compose.waitUntil(5_000) { kotlinx.coroutines.runBlocking { preferences.saveCheckScope.first() } == expected }
            compose.onNodeWithTag("autofill-save-scope-setting").performScrollTo().performClick()
            choice("autofill-save-scope-local").assertIsOn()
            choice("autofill-save-scope-follow").performClick()
            compose.onNodeWithTag("autofill-save-scope-save").performClick()
            compose.waitUntil(5_000) { kotlinx.coroutines.runBlocking { preferences.saveCheckScope.first() }.followDefault }
        } finally { kotlinx.coroutines.runBlocking { preferences.setSaveCheckScope(previous) } }
    }

    @Test fun cancelDoesNotCommitDraft() {
        show()
        compose.onNodeWithTag("autofill-save-scope-custom").performClick()
        choice("autofill-save-scope-bitwarden:1").performClick()
        compose.onNodeWithTag("autofill-save-scope-cancel").performClick()
        assertTrue(dismissed)
        assertNull(saved)
    }

    @Test fun customMultiSelectKeepsAccountsDistinctAndRejectsEmpty() {
        show()
        compose.onNodeWithTag("autofill-save-scope-custom").performClick()
        compose.onNodeWithTag("autofill-save-scope-save").assertIsNotEnabled()
        choice("autofill-save-scope-bitwarden:2").performClick()
        choice("autofill-save-scope-mdbx:1").performClick()
        compose.onNodeWithTag("autofill-save-scope-save").performClick()
        assertEquals(AutofillSaveScope(false, setOf("bitwarden:2", "mdbx:1")), saved)
    }

    @Test fun missingSelectionStaysVisibleAndCanReturnToFollowInLargeDarkSheet() {
        show(AutofillSaveScope(false, setOf("mdbx:99")), large = true)
        choice("autofill-save-scope-mdbx:99").assertIsOn()
        choice("autofill-save-scope-follow").performClick()
        compose.onNodeWithTag("autofill-save-scope-save").performClick()
        assertEquals(AutofillSaveScope(true, setOf("mdbx:99")), saved)
    }
}
