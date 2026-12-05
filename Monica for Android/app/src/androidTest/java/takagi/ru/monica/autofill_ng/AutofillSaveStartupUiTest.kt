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
