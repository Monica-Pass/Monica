package takagi.ru.monica.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.espresso.Espresso
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.credentialexchange.TransferFixture
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordHistoryEntry
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.components.*
import takagi.ru.monica.ui.password.*
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.PasswordViewModel

class ReviewedTransferDialogTest {
    @get:Rule val compose = createComposeRule()

    private enum class Choice { KEEP, OMIT, BACK, LOCK }

    /** Drive the real prompt and the same pre-write function called by the list. Inspect the file,
     * not the Room projection, before showing the prompt and after the decision. */
    private fun exercise(choice: Choice) = runBlocking {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(takagi.ru.monica.security.SecureStorageStartup.prepareForEntry(context) is
            takagi.ru.monica.security.SecureStartupResult.Ready)
        val f = TransferFixture()
        val repo = DatabaseManagerRepository(f.context)
        val model = PasswordViewModel(
            PasswordRepository(f.db.passwordEntryDao(), passwordHistoryDao = f.db.passwordHistoryDao()),
            f.security, customFieldRepository = CustomFieldRepository(f.db.customFieldDao()),
            strings = AppLocaleStringResolver(f.context), runStartupMaintenance = false,
        )
        try {
            val id = f.db.passwordEntryDao().insertPasswordEntry(PasswordEntry(
                title = f.prefix, website = "", username = "fixture", password = f.security.encryptData("test-current")))
            val row = requireNotNull(f.db.passwordEntryDao().getPasswordEntryById(id))
            f.db.passwordHistoryDao().insert(PasswordHistoryEntry(entryId = id, password = f.security.encryptData("test-previous")))
            val dest = f.keepass().databaseId
            assertTrue(repo.keepass.openNativeBrowser(dest).getOrThrow().entries.isEmpty())
            val targetFile = f.root.listFiles()!!.single { it.extension == "kdbx" }
            val before = targetFile.readBytes()
            val gate = MappingDegradationGate()
            val mounted = mutableStateOf(true)
            compose.setContent { MaterialTheme { if (mounted.value) MappingDegradationGateHost(gate) } }
            val job = async(Dispatchers.Main) { runCatching {
                reviewPasswordTransferBeforeWrite(f.context, model, gate.asSourceDeleteGate(),
                    UnifiedMoveCategoryTarget.KeePassDatabaseTarget(dest), emptyMap(), listOf(row),
                    UnifiedMoveAction.COPY, passwordOnly = true)
            } }
            try {
                compose.waitUntil(10_000) { gate.prompt != null || job.isCompleted }
                if (job.isCompleted) error("Transfer finished before review: ${job.await().exceptionOrNull()}")
                val toggle = compose.onNodeWithTag("move_confirm_preserve")
                toggle.assertIsOn()
                compose.onAllNodesWithText("test-previous", useUnmergedTree = true).assertCountEquals(0)
                assertArrayEquals(before, targetFile.readBytes())
                when (choice) {
                    Choice.KEEP -> compose.onNodeWithTag("move_confirm_proceed").performClick()
                    Choice.OMIT -> {
                        toggle.performScrollTo().performClick().assertIsOff()
                        compose.onNodeWithTag("move_confirm_proceed").performClick()
                    }
                    Choice.BACK -> Espresso.pressBack()
                    Choice.LOCK -> compose.runOnIdle { SessionManager.markLocked(); mounted.value = false }
                }
                val result = withTimeout(10_000) { job.await() }
                when (choice) {
                    Choice.KEEP -> {
                        assertTrue(result.getOrThrow())
                        val native = repo.keepass.openNativeBrowser(dest).getOrThrow().entries.single()
                        assertEquals("test-current", native.field("Password")!!.rawValue)
                        assertEquals("test-previous", native.history.single().nativeEntry.fields.password!!.content)
                    }
                    Choice.OMIT -> assertFalse(result.getOrThrow()) // Only the original writer may now run.
                    Choice.BACK, Choice.LOCK -> assertTrue(result.exceptionOrNull() is PasswordMoveAbortedSourcesPreservedException)
                }
                if (choice != Choice.KEEP) {
                    // Read the physical file revision without opening the database after locking.
                    assertArrayEquals(before, targetFile.readBytes())
                }
                assertEquals(row, f.db.passwordEntryDao().getPasswordEntryById(id))
            } finally { job.cancelAndJoin() }
        } finally { model.viewModelScope.cancel(); f.close() }
    }

    @Test fun keepingWritesHistoryAndLeavesOriginal() = exercise(Choice.KEEP)
    @Test fun omissionDoesNotRunThePreservationWriter() = exercise(Choice.OMIT)
    @Test fun backingOutDoesNotCreateATarget() = exercise(Choice.BACK)
    @Test fun removingTheLockedHostDoesNotCreateATarget() = exercise(Choice.LOCK)
}
