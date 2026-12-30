package takagi.ru.monica.autofill_ng

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.SettingsManager

/** The real authenticated page must not start full main-list reads just to open an editor. */
class AutofillSaveStartupUiTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun newSaveKeepsDraftsAndWritesOnlyTheSelectedToken() = runBlocking {
        val settings = SettingsManager(context)
        settings.updateBiometricEnabled(false)
        settings.updateAutofillKeepUnlocked(false)
        val title = "Synthetic token ${java.util.UUID.randomUUID()}"
        val website = "https://new-token.example"
        val intent = Intent(context, AutofillSaveTransparentActivity::class.java).apply {
            putExtra(AutofillSaveTransparentActivity.EXTRA_USERNAME, "synthetic-account")
            putExtra(AutofillSaveTransparentActivity.EXTRA_PASSWORD, "synthetic-captured")
            putExtra(AutofillSaveTransparentActivity.EXTRA_WEBSITE, website)
            putExtra(AutofillSaveTransparentActivity.EXTRA_PACKAGE_NAME, context.packageName)
        }
        val dao = database.passwordEntryDao()
        val strings = AppLocaleStringResolver(context)
        try {
            ActivityScenario.launchActivityForResult<AutofillSaveTransparentActivity>(intent).use { scenario ->
                fun hideKeyboard() = scenario.onActivity {
                    WindowCompat.getInsetsController(it.window, it.window.decorView).hide(WindowInsetsCompat.Type.ime())
                }
                fun choose(type: String) {
                    hideKeyboard()
                    compose.onNodeWithContentDescription(strings.get(R.string.entry_type_chip_content_description)).performClick()
                    compose.onNodeWithTag("password_template_$type").performScrollTo().performClick()
                }
                compose.waitUntil(15_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1 }
                compose.onNode(hasSetTextAction()).performTextReplacement("Batch328-synthetic-master!")
                hideKeyboard()
                compose.onNodeWithText(strings.get(R.string.confirm)).performClick()
                compose.waitUntil(15_000) { compose.onAllNodesWithTag("password_editor_save").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag("password_editor_title").performTextReplacement(title)
                compose.onNodeWithTag("password_editor_value_0").performScrollTo().assertTextContains("synthetic-captured")
                    .performTextReplacement("edited-password")
                choose("API_KEY")
                compose.onNodeWithTag("template_field_key").performScrollTo().assertTextContains("edited-password")
                    .performTextReplacement("edited-key")
                choose("API_TOKEN")
                compose.onNodeWithTag("template_field_api_base").assertTextContains(website)
                compose.onNodeWithTag("template_field_token").performScrollTo().assertTextContains("edited-password")
                    .performTextReplacement("  edited-token  ")
                choose("WIFI")
                compose.onNodeWithTag("template_field_password").assertTextContains("edited-password")
                compose.onNodeWithTag("password_editor_title").performTextReplacement("Fixture network")
                choose("BARCODE")
                val barcode = compose.onNodeWithTag("barcode_editor_payload").fetchSemanticsNode()
                assertTrue(barcode.config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text.isEmpty())
                choose("PASSWORD")
                compose.onNodeWithTag("password_editor_title").assertTextContains(title)
                compose.onNodeWithTag("password_editor_value_0").assertTextContains("edited-password")
                choose("API_KEY")
                compose.onNodeWithTag("template_field_key").assertTextContains("edited-key")
                choose("API_TOKEN")
                compose.onNodeWithTag("template_field_token").assertTextContains("  edited-token  ")
                compose.onNodeWithTag("password_editor_save").assertIsEnabled().performClick()
                compose.waitUntil(15_000) { scenario.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
                assertEquals(AutofillSaveTransparentActivity.RESULT_SAVED, scenario.result.resultCode)
            }
            val saved = dao.getAllPasswordEntriesSync().single { it.title == title }
            assertEquals("API_TOKEN", saved.loginType)
            assertEquals("  edited-token  ", security.decryptData(saved.password))
            assertEquals("synthetic-account", security.decryptData(saved.username))
            assertEquals(website, saved.website)
            assertEquals(context.packageName, saved.appPackageName)
            assertNull(saved.mdbxDatabaseId)
            assertFalse(SessionManager.isUnlocked.value)
        } finally {
            dao.getAllPasswordEntriesSync().filter { it.title == title }.forEach { dao.deletePasswordEntryById(it.id) }
        }
    }

    @Test fun coldRequestReachesEditorWithUnrelatedOversizedNotes() = runBlocking {
        database.openHelper.writableDatabase.execSQL("DELETE FROM password_entries WHERE title = ?", arrayOf("Synthetic large-note source"))
        val settings = SettingsManager(context)
        settings.updateBiometricEnabled(false)
        settings.updateAutofillKeepUnlocked(false)
        val id = database.passwordEntryDao().insertPasswordEntry(PasswordEntry(
            title = "Synthetic large-note source", username = "unrelated", password = "synthetic",
            notes = "x".repeat(3 * 1024 * 1024), website = "https://unrelated.example"))
        val intent = Intent(context, AutofillSaveTransparentActivity::class.java).apply {
            putExtra(AutofillSaveTransparentActivity.EXTRA_USERNAME, "new-synthetic-user")
            putExtra(AutofillSaveTransparentActivity.EXTRA_PASSWORD, "Synthetic-new-save!")
            putExtra(AutofillSaveTransparentActivity.EXTRA_WEBSITE, "https://new-save.example")
        }
        try {
            ActivityScenario.launch<AutofillSaveTransparentActivity>(intent).use { scenario ->
                compose.waitUntil(15_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1 }
                compose.onNode(hasSetTextAction()).performTextReplacement("Batch328-synthetic-master!")
                scenario.onActivity { WindowCompat.getInsetsController(it.window, it.window.decorView).hide(WindowInsetsCompat.Type.ime()) }
                val start = SystemClock.elapsedRealtime()
                compose.onNodeWithText(AppLocaleStringResolver(context).get(R.string.confirm)).performClick()
                compose.waitUntil(15_000) { compose.onAllNodesWithTag("password_editor_heading").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag("password_editor_save").assertExists()
                assertFalse(SessionManager.isUnlocked.value)
                InstrumentationRegistry.getInstrumentation().sendStatus(2, Bundle().apply {
                    putString("stream", "SAVE_PAGE332 authToEditorMs=${SystemClock.elapsedRealtime() - start}\n")
                })
                compose.waitForIdle()
            }
        } finally { database.openHelper.writableDatabase.execSQL("DELETE FROM password_entries WHERE id = ?", arrayOf(id)) }
    }
}
