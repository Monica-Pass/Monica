package takagi.ru.monica.ui.timeline

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager

class TimelineInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: PasswordDatabase
    private lateinit var journal: LoginTimeline
    private val entries get() = db.passwordEntryDao()
    private val logs get() = db.operationLogDao()
    private val sample = PasswordEntry(title = "Timeline", website = "example.invalid", username = "qa",
        password = "synthetic", notes = "First note")

    @Before fun prepare() = runBlocking {
        org.junit.Assume.assumeTrue(context.packageName.endsWith(".uiprobe") ||
            (context.packageName.endsWith(".folderbackupwebdav") &&
                context.packageName == InstrumentationRegistry.getArguments().getString("isolatedPackage")))
        check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
        val security = SecurityManager(context)
        check(!security.isMasterPasswordSet())
        db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        journal = LoginTimeline(db) { security }
        db.loginTimeline = journal
        SessionManager.markUnlocked()
    }

    @After fun close() {
        if (::db.isInitialized) {
            SessionManager.markLocked()
            db.close()
        }
    }

    private suspend fun edited(): NoteRevision {
        val id = entries.insertPasswordEntry(sample)
        entries.updatePasswordEntry(sample.copy(id = id, notes = "Second note", username = "updated"))
        val log = logs.getAllLogsSync().single()
        assertEquals("", log.itemTitle)
        assertFalse(log.changesJson.contains("First note"))
        assertFalse(log.changesJson.contains("Second note"))
        return journal.read(log.id, id, TimelineAccess())
    }

    @Test fun restoreChangesOnlyNoteAndCreatesAnUndoVersion() = runBlocking {
        val note = edited()
        journal.restore(note, TimelineAccess())
        val current = entries.getPasswordEntryById(note.log.itemId)!!
        assertEquals(sample.copy(id = current.id, username = "updated", updatedAt = current.updatedAt), current)
        val undo = logs.timelineChanges().first().first()
        assertEquals("RESTORE", undo.operation)
        assertEquals("Second note", journal.read(undo.id, current.id, TimelineAccess()).before)
    }

    @Test fun changedOrDeletedTargetAndOldSessionAreRejected() = runBlocking {
        val note = edited()
        val id = note.log.itemId
        val stale = TimelineAccess()
        SessionManager.markLocked()
        SessionManager.markUnlocked()
        assertTrue(runCatching { journal.restore(note, stale) }.isFailure)
        entries.softDelete(id)
        assertTrue(runCatching { journal.restore(note, TimelineAccess()) }.isFailure)
        entries.restore(id)
        entries.update(sample.copy(id = id, notes = "Newer"))
        assertTrue(runCatching { journal.restore(note, TimelineAccess()) }.isFailure)
        assertEquals("Newer", entries.getPasswordEntryById(id)?.notes)
        entries.deletePasswordEntryById(id)
        assertTrue(logs.getAllLogsSync().isEmpty())
    }

    @Test fun failedTransactionAndUnreadableRevisionLeaveLoginIntact() = runBlocking {
        val note = edited()
        val id = note.log.itemId
        runCatching {
            entries.commitLocalPasswordSave {
                entries.update(sample.copy(id = id, notes = "Aborted"))
                throw kotlinx.coroutines.CancellationException()
            }
        }
        assertEquals(1, logs.getAllLogsSync().size)
        logs.delete(note.log)
        logs.insert(note.log.copy(changesJson = "{}"))
        assertTrue(runCatching { journal.restore(note, TimelineAccess()) }.isFailure)
        assertEquals("Second note", entries.getPasswordEntryById(id)?.notes)
    }

    @Test fun deletedPasskeyOpensItsOwnTrashSheetAndRestoresSigning() {
        val fixture = takagi.ru.monica.credentialexchange.TransferFixture()
        try {
            val row = runBlocking {
                val key = takagi.ru.monica.credentialexchange.TargetedImportCoordinator.exchangeContent(fixture.decoded())
                    .passkeys.single().copy(id = 0, boundPasswordId = null, rpName = fixture.prefix)
                fixture.passkeys.savePasskey(key)
                val persisted = fixture.db.passkeyDao().getLocalPasskeyById(key.credentialId)!!
                val model = takagi.ru.monica.viewmodel.PasskeyViewModel(fixture.passkeys, context,
                    strings = takagi.ru.monica.utils.AppLocaleStringResolver(context))
                model.deletePasskey(persisted).getOrThrow()
                assertNull(fixture.db.passkeyDao().getPasskeyByRecordId(persisted.id))
                persisted
            }
            val event = runBlocking {
                timelineItems(context, fixture.db, context.resources, mapOf("local" to TimelineSource("Local"))).first()
                    .single { it.itemId == "passkey:${row.id}" && it.kind == EventKind.DELETE }
            }
            assertTrue(event.inTrash)
            compose.setContent {
                MaterialTheme {
                    takagi.ru.monica.ui.screens.TrashScreen(initialTrashScopeKey = event.vault, initialTimelineItem = event.itemId)
                }
            }
            val restore = context.getString(takagi.ru.monica.R.string.timeline_restore_this_item)
            compose.waitUntil(10000) { compose.onAllNodesWithText(restore).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(restore).assertIsDisplayed().performClick()
            compose.waitUntil(10000) { runBlocking { fixture.db.passkeyDao().getPasskeyByRecordId(row.id) != null } }
            val active = runBlocking { fixture.db.passkeyDao().getPasskeyByRecordId(row.id)!! }
            fixture.assertKeySigns(takagi.ru.monica.passkey.PasskeyPrivateKeyStore.resolve(context, active.privateKeyAlias))
        } finally {
            runBlocking { fixture.close() }
        }
    }

    @Test fun calendarFiltersAndRestoreConfirmation() {
        val sources = mapOf("local" to TimelineSource("Local"))
        val records = runBlocking {
            edited()
            timelineEvents(context.resources, sources, logs.timelineLogins(emptyList()).first(),
                logs.timelineChanges().first(), emptyMap(), emptyList())
        }
        val note = records.single { it.kind == EventKind.NOTE }
        val access = TimelineAccess()
        compose.setContent { MaterialTheme { TimelineContent(records, sources, journal, access, {}, {}, {}) } }
        fun click(tag: String) = compose.onNodeWithTag(tag).performClick()
        click("tl_calendar")
        click("tl_calendar_handle")
        click("tl_list")
        click("tl_filters")
        compose.onNodeWithTag("tl_search").performTextInput("Time")
        compose.onNodeWithTag("tl_apply").performScrollTo().performClick()
        compose.waitUntil(8000) { compose.onAllNodesWithTag("tl_apply").fetchSemanticsNodes().isEmpty() }
        compose.waitForIdle()
        compose.onNodeWithTag("tl_event_${note.id}").assertIsDisplayed().performClick()
        compose.waitUntil(8000) { compose.onAllNodesWithTag("tl_history").fetchSemanticsNodes().isNotEmpty() }
        access.verify()
        compose.waitUntil(8000) { compose.onAllNodesWithTag("tl_restore").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("First note").assertExists()
        compose.onNodeWithText("Second note").assertExists()
        compose.onNodeWithTag("tl_restore").performScrollTo().performClick()
        compose.onNodeWithTag("tl_confirm").performScrollTo().performClick()
        compose.waitUntil(8000) { compose.onAllNodesWithTag("tl_confirm").fetchSemanticsNodes().isEmpty() }
        runBlocking { assertEquals("First note", entries.getPasswordEntryById(note.itemId.toLong())?.notes) }
    }
}
