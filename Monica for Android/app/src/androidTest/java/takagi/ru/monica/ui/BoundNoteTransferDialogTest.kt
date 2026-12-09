package takagi.ru.monica.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.credentialexchange.LocalBitwardenMoveIssue189Test
import takagi.ru.monica.credentialexchange.TransferFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.*
import takagi.ru.monica.ui.components.*
import takagi.ru.monica.ui.password.*
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.PasswordViewModel

class BoundNoteTransferDialogTest {
    @get:Rule val compose = createComposeRule()
    private enum class Choice { KEEP, OMIT, CANCEL, IMAGE, EDIT_DURING_REVIEW }

    private fun exercise(choice: Choice) = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
        val security = SecurityManager(context)
        val master = LocalBitwardenMoveIssue189Test.MASTER
        assertTrue(if (security.isMasterPasswordSet()) security.unlockVaultWithPassword(master) else security.setMasterPassword(master))
        val f = TransferFixture()
        val passwords = f.db.passwordEntryDao()
        val notes = f.db.secureItemDao()
        val fields = f.db.customFieldDao()
        val model = PasswordViewModel(PasswordRepository(passwords, passwordHistoryDao = f.db.passwordHistoryDao()),
            f.security, customFieldRepository = CustomFieldRepository(fields), context = context,
            strings = AppLocaleStringResolver(context), runStartupMaintenance = false)
        try {
            val noteId = notes.insertItem(SecureItem(itemType = ItemType.NOTE, title = f.prefix + "-private-title",
                itemData = """{"content":"synthetic private body"}""", imagePaths = if (choice == Choice.IMAGE) """["private-image"]""" else ""))
            val note = requireNotNull(notes.getItemById(noteId))
            val id = passwords.insertPasswordEntry(PasswordEntry(title = f.prefix, website = "", username = "",
                password = security.encryptData("synthetic"), boundNoteId = noteId))
            val source = requireNotNull(passwords.getPasswordEntryById(id))
            val target = UnifiedMoveCategoryTarget.BitwardenVaultTarget(requireNotNull(f.bitwarden().databaseId))
            val gate = MappingDegradationGate()
            compose.setContent { MaterialTheme { MappingDegradationGateHost(gate) } }
            val job = async(Dispatchers.Main) { runCatching {
                val batch = gate.asSourceDeleteGate()
                check(!reviewPasswordTransferBeforeWrite(context, model, batch, target, emptyMap(), listOf(source), UnifiedMoveAction.MOVE, true))
                model.movePasswordsToBitwardenFolderAwait(listOf(id), target.vaultId, "", batch)
            } }
            try {
                compose.waitUntil(12_000) { gate.prompt != null || job.isCompleted }
                assertFalse("List review exited without displaying its dialog", job.isCompleted)
                compose.onNodeWithTag("move_confirm_dialog", useUnmergedTree = true).assertExists()
                compose.onNodeWithTag("move_confirm_proceed").assertIsDisplayed()
                compose.onAllNodesWithText(note.title, useUnmergedTree = true).assertCountEquals(0)
                compose.onAllNodesWithText("synthetic private body", useUnmergedTree = true).assertCountEquals(0)
                assertEquals(source, passwords.getPasswordEntryById(id))
                assertTrue(fields.getFieldsByEntryIdSync(id).isEmpty())
                val toggle = compose.onNodeWithTag("move_confirm_preserve")
                when (choice) {
                    Choice.IMAGE -> { toggle.assertIsNotEnabled(); compose.onNodeWithTag("move_confirm_cancel").performClick() }
                    Choice.CANCEL -> compose.onNodeWithTag("move_confirm_cancel").performClick()
                    Choice.KEEP, Choice.OMIT, Choice.EDIT_DURING_REVIEW -> {
                        toggle.assertIsOn()
                        if (choice == Choice.OMIT) toggle.performScrollTo().performClick().assertIsOff()
                        if (choice == Choice.EDIT_DURING_REVIEW) notes.updateItem(note.copy(notes = "changed"))
                        compose.onNodeWithTag("move_confirm_proceed").performClick()
                    }
                }
                val result = withTimeout(15_000) { job.await() }
                if (choice == Choice.KEEP || choice == Choice.OMIT) {
                    result.getOrThrow()
                    assertEquals(target.vaultId, passwords.getPasswordEntryById(id)!!.bitwardenVaultId)
                    assertEquals(if (choice == Choice.KEEP) 1 else 0, fields.getFieldsByEntryIdSync(id).size)
                } else {
                    if (choice == Choice.EDIT_DURING_REVIEW) assertEquals(context.getString(R.string.transfer_binding_changed), result.exceptionOrNull()?.message)
                    else assertTrue(result.exceptionOrNull() is PasswordMoveAbortedSourcesPreservedException)
                    assertEquals(source, passwords.getPasswordEntryById(id))
                    assertTrue(fields.getFieldsByEntryIdSync(id).isEmpty())
                }
                if (choice != Choice.EDIT_DURING_REVIEW) assertEquals(note, notes.getItemById(noteId))
            } finally { job.cancelAndJoin() }
        } finally { model.viewModelScope.cancel(); f.close() }
    }

    @Test fun preserveButtonWritesOnlyAfterConfirmation() = exercise(Choice.KEEP)
    @Test fun turningOffPreservationDoesNotCopyNote() = exercise(Choice.OMIT)
    @Test fun cancelKeepsOriginalNoteAndPassword() = exercise(Choice.CANCEL)
    @Test fun imageNoteDoesNotOfferAnIncompleteField() = exercise(Choice.IMAGE)
    @Test fun editingNoteWhileDialogIsOpenInvalidatesConsent() = exercise(Choice.EDIT_DURING_REVIEW)

    @Test fun realListSheetStillShowsNoteReviewAfterPickerAndSelectionDismiss() = exerciseSheet(false)

    @Test fun freeAccountAttachedPasswordAndIndependentNoteBothFinish() = exerciseSheet(true)

    @Test fun rejectedAttachmentFreeCopyDoesNotCountAsSuccess() = exerciseSheet(true, rejectCopy = true)

    @Test fun standaloneNoteImageExplainsTheBlockBeforeMovingAnySelectedItem() = exerciseSheet(false, noteHasImage = true)

    private fun exerciseSheet(withAttachment: Boolean, rejectCopy: Boolean = false, noteHasImage: Boolean = false) = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
        val security = SecurityManager(context)
        val master = LocalBitwardenMoveIssue189Test.MASTER
        assertTrue(if (security.isMasterPasswordSet()) security.unlockVaultWithPassword(master) else security.setMasterPassword(master))
        val f = TransferFixture()
        val dao = f.db.passwordEntryDao()
        val vm = PasswordViewModel(PasswordRepository(dao, passwordHistoryDao = f.db.passwordHistoryDao()), security,
            customFieldRepository = CustomFieldRepository(f.db.customFieldDao()), context = context,
            strings = AppLocaleStringResolver(context), runStartupMaintenance = false)
        val kp = takagi.ru.monica.viewmodel.LocalKeePassViewModel(context.applicationContext as android.app.Application,
            f.db.localKeePassDatabaseDao(), security)
        val noteVm = takagi.ru.monica.viewmodel.NoteViewModel(f.secureItems, context = context, securityManager = security,
            strings = AppLocaleStringResolver(context))
        try {
            val note = f.db.secureItemDao().insertItem(SecureItem(itemType = ItemType.NOTE, title = f.prefix + "-sheet-note",
                itemData = """{"content":"sheet note"}""", imagePaths = if (noteHasImage) """["fixture-image"]""" else ""))
            val id = dao.insertPasswordEntry(PasswordEntry(title = f.prefix + "-sheet", website = "", username = "",
                password = security.encryptData("synthetic"), boundNoteId = note.takeUnless { withAttachment || noteHasImage }))
            val row = requireNotNull(dao.getPasswordEntryById(id))
            val selectedNote = requireNotNull(f.db.secureItemDao().getItemById(note))
            val vault = requireNotNull(f.db.bitwardenVaultDao().getVaultById(requireNotNull(f.bitwarden().databaseId)))
            if (rejectCopy) f.db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER reject_fixture_copy BEFORE INSERT ON password_entries " +
                    "WHEN NEW.bitwarden_vault_id = ${vault.id} AND NEW.title = '${row.title}' " +
                    "BEGIN SELECT RAISE(ABORT, 'fixture copy rejected'); END")
            val attachmentId = if (withAttachment) f.db.attachmentDao().insert(takagi.ru.monica.attachments.model.Attachment(
                parentPasswordId = id, source = "LOCAL", fileName = "fixture.txt", mimeType = "text/plain", sizeBytes = 1,
                downloadState = "CACHED", createdAt = 1L, updatedAt = 1L)) else null
            val empty = PasswordListAggregateUiState(emptyList(), emptySet(), emptySet(), emptyList(), emptySet(), false,
                PasswordAggregateCardStyle(false, UnmatchedIconHandlingStrategy.DEFAULT_ICON, PasswordCardDisplayMode.SHOW_ALL,
                    emptyList(), false, false, 0, false), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
                emptyList(), null, null, null, null, null, null)
            var visible by mutableStateOf(true)
            var selected by mutableStateOf(setOf(id))
            var clearCount = 0
            val finished = CompletableDeferred<Unit>()
            val extra = if (withAttachment || noteHasImage) listOf(PasswordAggregateListItemUi("note-$note", row, PasswordPageContentType.NOTE,
                "", androidx.compose.ui.graphics.Color.Gray, 0L, secureItemId = note)) else emptyList()
            val aggregate = empty.copy(notes = listOf(selectedNote), noteViewModel = noteVm)
            PasswordBatchTransferProgressTracker.clear()
            compose.setContent { MaterialTheme {
                PasswordBatchMoveSheet(visible = visible, initialSource = UnifiedMoveInitialSource.BitwardenVault(vault.id),
                    categories = emptyList(), keepassDatabases = emptyList(), bitwardenVaults = listOf(vault),
                    database = f.db, localKeePassViewModel = kp, securityManager = security, selectedPasswords = selected,
                    selectedSupplementaryItems = if (selected.isNotEmpty()) extra else emptyList(), passwordEntries = listOf(row), aggregateUiState = aggregate,
                    viewModel = vm, bitwardenRepository = takagi.ru.monica.bitwarden.repository.BitwardenRepository.getInstance(context),
                    context = context, coroutineScope = rememberCoroutineScope(), onRenameCategory = {}, onDeleteCategory = {},
                    onDismiss = { visible = false }, onSelectionCleared = {
                        selected = emptySet()
                        if (++clearCount == 2) finished.complete(Unit)
                    })
            } }
            compose.onNodeWithText(context.getString(R.string.folder_no_folder_root)).performClick()
            compose.onNodeWithTag("transfer_confirm").performClick()
            if (noteHasImage) {
                val reason = context.getString(R.string.transfer_note_files_blocked)
                compose.waitUntil(12_000) { compose.onAllNodesWithText(reason).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText(reason).assertIsDisplayed()
                compose.onNodeWithText(context.getString(R.string.ok)).performClick()
                compose.onNodeWithText(reason).assertDoesNotExist()
                assertEquals(row, dao.getPasswordEntryById(id))
                assertEquals(selectedNote, f.db.secureItemDao().getItemById(note))
                assertTrue(dao.getAllPasswordEntriesSync().none { it.bitwardenVaultId == vault.id })
                return@runBlocking
            }
            if (withAttachment) {
                val confirm = context.getString(R.string.attachment_move_dialog_confirm)
                compose.waitUntil(12_000) { compose.onAllNodesWithText(confirm).fetchSemanticsNodes().isNotEmpty() }
                assertEquals(row, dao.getPasswordEntryById(id))
                assertEquals(selectedNote, f.db.secureItemDao().getItemById(note))
                compose.onNodeWithText(confirm).performClick()
                withTimeout(15_000) { finished.await() }
                compose.waitForIdle()
                assertEquals("The separate note must move in the same batch", vault.id, f.db.secureItemDao().getItemById(note)?.bitwardenVaultId)
                assertEquals(row, dao.getPasswordEntryById(id))
                assertEquals(attachmentId, f.db.attachmentDao().getActiveByParents(listOf(id)).single().id)
                val copies = dao.getAllPasswordEntriesSync().filter { it.title == row.title && it.bitwardenVaultId == vault.id }
                if (rejectCopy) {
                    assertTrue(copies.isEmpty())
                    assertNull(PasswordBatchTransferProgressTracker.progress.value)
                } else {
                    assertEquals(2, PasswordBatchTransferProgressTracker.progress.value?.successCount)
                    assertTrue(f.db.attachmentDao().getActiveByParents(listOf(copies.single().id)).isEmpty())
                }
                return@runBlocking
            }
            compose.waitUntil(12_000) { compose.onAllNodesWithTag("move_confirm_dialog", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("move_confirm_proceed").assertIsDisplayed()
            compose.runOnIdle { assertFalse(visible); assertTrue(selected.isEmpty()) }
            assertEquals(row, dao.getPasswordEntryById(id))
            compose.onNodeWithTag("move_confirm_proceed").performClick()
            withTimeout(12_000) {
                while (dao.getPasswordEntryById(id)?.bitwardenVaultId != vault.id) delay(40)
            }
            assertEquals(1, f.db.customFieldDao().getFieldsByEntryIdSync(id).size)
            assertNotNull(f.db.secureItemDao().getItemById(note))
        } finally {
            if (rejectCopy) f.db.openHelper.writableDatabase.execSQL("DROP TRIGGER IF EXISTS reject_fixture_copy")
            vm.viewModelScope.cancel(); kp.viewModelScope.cancel(); noteVm.viewModelScope.cancel(); f.close()
        }
    }

    @Test fun attachmentCopyDetailsAllowRepeatedTitlesAndDescribeACopy() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var cancelled = false
        compose.setContent { MaterialTheme {
            takagi.ru.monica.attachments.ui.AttachmentAwareMoveDialog(
                takagi.ru.monica.attachments.facade.AttachmentBatchMoveAdvisor.Classification(listOf(3), listOf(1, 2), emptyList()),
                listOf("Same title", "Same title"), total = 3, copy = true,
                onConfirm = { error("unexpected write") }, onDismiss = { cancelled = true })
        } }
        compose.onNodeWithText(context.getString(R.string.attachment_copy_without_files, 3, 2)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.attachment_move_dialog_details)).performClick()
        compose.onAllNodesWithText("• Same title").assertCountEquals(2)
        compose.onNodeWithText(context.getString(R.string.attachment_move_dialog_cancel)).performClick()
        assertTrue(cancelled)
    }
}
