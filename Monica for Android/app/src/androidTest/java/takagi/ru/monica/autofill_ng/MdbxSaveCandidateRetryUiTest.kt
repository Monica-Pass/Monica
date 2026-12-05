package takagi.ru.monica.autofill_ng

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.SettingsManager
import uniffi.mdbx_ffi.openVault

/** Real save Activity, real native vaults; wrong synthetic credentials simulate transient reads. */
class MdbxSaveCandidateRetryUiTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    @get:Rule val compose = createEmptyComposeRule()
    private val settings by lazy { SettingsManager(context) }
    private var originalSettings: AppSettings? = null
    private var scenario: ActivityScenario<AutofillSaveTransparentActivity>? = null
    private val registrations = mutableListOf<LocalMdbxDatabase>()
    private val strings by lazy { AppLocaleStringResolver(context) }
    private val updatedPassword = "Synthetic-candidate-retry-new!"

    @Before fun prepareUi(): Unit = runBlocking {
        originalSettings = settings.settingsFlow.first()
        settings.updateBiometricEnabled(false)
        settings.updateAutofillKeepUnlocked(false)
        settings.updateAutoLockMinutes(5)
        SessionManager.updateAutoLockTimeout(5)
    }

    @After fun finishUi(): Unit = runBlocking {
        scenario?.close()
        registrations.forEach { database.localMdbxDatabaseDao().updateDatabase(it) }
        originalSettings?.let {
            settings.updateBiometricEnabled(it.biometricEnabled)
            settings.updateAutofillKeepUnlocked(it.autofillKeepUnlocked)
            settings.updateAutoLockMinutes(it.autoLockMinutes)
            SessionManager.updateAutoLockTimeout(it.autoLockMinutes)
        }
    }

    private suspend fun unavailable(f: Fixture): LocalMdbxDatabase {
        val registration = requireNotNull(database.localMdbxDatabaseDao().getDatabaseById(f.databaseId))
        registrations += registration
        database.localMdbxDatabaseDao().updateDatabase(registration.copy(
            encryptedPassword = security.encryptData("Synthetic-temporarily-wrong-password!")))
        Mdbx2NativeReadSessions.invalidate(f.databaseId)
        return registration
    }

    private fun launch(username: String = "native-user") {
        val intent = Intent(context, AutofillSaveTransparentActivity::class.java).apply {
            putExtra(AutofillSaveTransparentActivity.EXTRA_USERNAME, username)
            putExtra(AutofillSaveTransparentActivity.EXTRA_PASSWORD, updatedPassword)
            putExtra(AutofillSaveTransparentActivity.EXTRA_WEBSITE, "https://native.example")
        }
        scenario = ActivityScenario.launchActivityForResult(intent)
        compose.waitUntil(15_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1 }
        compose.onNode(hasSetTextAction()).performTextReplacement("Batch328-synthetic-master!")
        scenario!!.onActivity { WindowCompat.getInsetsController(it.window, it.window.decorView).hide(WindowInsetsCompat.Type.ime()) }
        compose.onNodeWithText(strings.get(R.string.confirm)).performClick()
    }

    private fun waitTag(tag: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun assertUnchanged(f: Fixture, expectedPassword: String = "native-secret") {
        val vault = openVault(f.file.path, vaultPassword, "candidate-retry-check")
        try {
            assertEquals(1, vault.listObjectSummaries(f.folderId, null, 20u, null).items.size)
            assertTrue(vault.getObject(f.folderId, f.objectId)!!.payloadJson.contains(expectedPassword))
        } finally { vault.close() }
    }

    private fun saveSelected(f: Fixture) {
        compose.onNodeWithText("Native source record").performClick()
        waitTag("password_editor_heading")
        // The heading appears before the selected native record finishes loading.
        // Only the enabled save action means the editor is ready to submit.
        val readyAtHeading = compose.onAllNodesWithTag("password_editor_save").filter(isEnabled()).fetchSemanticsNodes().isNotEmpty()
        InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
            putString("stream", "SAVE_RETRY332 enabledAtHeading=$readyAtHeading\n")
        })
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("password_editor_save").filter(isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("password_editor_save").assertIsEnabled().performClick()
        compose.waitUntil(15_000) { scenario!!.state == Lifecycle.State.DESTROYED }
        assertEquals(AutofillSaveTransparentActivity.RESULT_SAVED, scenario!!.result.resultCode)
        assertUnchanged(f, updatedPassword)
        assertFalse("Request authorization must not globally unlock the app", SessionManager.isUnlocked.value)
    }

    @Test fun failedScanWaitsForRetryThenUpdatesOriginalUuidWithoutDuplicate() = runBlocking {
        val f = fixture()
        val registration = unavailable(f)
        launch()
        waitTag("autofill_save_scan_incomplete")
        compose.onNodeWithText(registration.name).assertExists()
        compose.onNodeWithTag("password_editor_heading").assertDoesNotExist()
        assertTrue(database.passwordEntryDao().getAllByMdbxDatabaseIdSync(f.databaseId).isEmpty())
        assertUnchanged(f)
        database.localMdbxDatabaseDao().updateDatabase(registration)
        Mdbx2NativeReadSessions.invalidate(f.databaseId)
        compose.onNodeWithTag("autofill_save_scan_retry").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Native source record").fetchSemanticsNodes().size == 1 }
        compose.onNodeWithTag("autofill_save_scan_incomplete").assertDoesNotExist()
        saveSelected(f)
    }

    @Test fun partialFailureKeepsReadableCandidateSelectable() = runBlocking {
        val readable = fixture()
        val unreadable = fixture()
        unavailable(unreadable)
        launch()
        waitTag("autofill_save_scan_incomplete")
        // Partial progress can show the warning before the final list is laid out.
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("autofill_save_scan_retry").fetchSemanticsNodes().singleOrNull()
                ?.config?.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) == false
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Native source record"))
        compose.onNodeWithText("Native source record").assertIsDisplayed()
        saveSelected(readable)
        assertUnchanged(unreadable)
    }

    @Test fun incompleteScanRequiresExplicitNewAndCancelPreservesData() = runBlocking {
        val f = fixture(); unavailable(f); launch()
        waitTag("autofill_save_scan_incomplete")
        compose.onNodeWithTag("password_editor_heading").assertDoesNotExist()
        compose.onNodeWithText(strings.get(R.string.autofill_save_as_new)).performClick()
        waitTag("password_editor_heading")
        scenario!!.close()
        assertUnchanged(f)
        assertTrue(database.passwordEntryDao().getAllByMdbxDatabaseIdSync(f.databaseId).isEmpty())
    }

    @Test fun trueNoMatchOpensNewEditorWithoutReadWarning() = runBlocking {
        val f = fixture(); launch("different-synthetic-account")
        waitTag("password_editor_heading")
        compose.onNodeWithTag("autofill_save_scan_incomplete").assertDoesNotExist()
        scenario!!.close(); assertUnchanged(f)
    }

    @Test fun lockedReviewCannotRetryOrOpenAnEditor() = runBlocking {
        val f = fixture(); unavailable(f); launch()
        waitTag("autofill_save_scan_incomplete")
        SessionManager.markLocked()
        compose.waitUntil(15_000) { scenario!!.state == Lifecycle.State.DESTROYED }
        assertEquals(Activity.RESULT_CANCELED, scenario!!.result.resultCode)
        assertUnchanged(f)
    }

    @Test fun backgroundReviewClosesWithoutWriting() = runBlocking {
        val f = fixture(); unavailable(f); launch()
        waitTag("autofill_save_scan_incomplete")
        var taskId = -1
        scenario!!.onActivity { taskId = it.taskId }
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.executeShellCommand("input keyevent KEYCODE_HOME").close()
        compose.waitUntil(15_000) { scenario!!.state == Lifecycle.State.DESTROYED }
        // Home also backgrounds ActivityScenario's result caller. Resume that existing
        // task after the save page closes so Android can deliver its cancellation.
        automation.adoptShellPermissionIdentity("android.permission.REORDER_TASKS",
            "android.permission.START_ACTIVITIES_FROM_BACKGROUND")
        try { context.getSystemService(ActivityManager::class.java).moveTaskToFront(taskId, 0) }
        finally { automation.dropShellPermissionIdentity() }
        assertEquals(Activity.RESULT_CANCELED, scenario!!.result.resultCode)
        assertUnchanged(f)
    }
}
