package takagi.ru.monica.repository

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import java.io.File
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.MdbxPathSyncState
import takagi.ru.monica.ui.mdbxPathPendingSyncCount
import takagi.ru.monica.ui.password.design.PasswordLocation
import uniffi.mdbx_ffi.createPortableBackup
import uniffi.mdbx_ffi.openVault

class MdbxExternalSaveStatusTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun refreshFinishingDuringSaveKeepsSyncBusyUntilDocumentIsPublished() = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val f = fixture()
        val id = f.databaseId
        val uri = StaleSizeContentProvider.uriFor(InstrumentationRegistry.getInstrumentation().context, false)
        val copy = File(context.cacheDir, "external-readback-${UUID.randomUUID()}.mdbx")
        val dao = database.localMdbxDatabaseDao()
        val resolver = context.contentResolver
        val refreshing = mutableStateOf(true)
        val action = compose.activity.getString(R.string.legacy_ui_sync_mdbx)
        val syncing = compose.activity.getString(R.string.keepass_remote_sync_status_syncing)
        val busy = hasContentDescription(action) and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, syncing)
        try {
            resolver.call(uri, "write-fault", "disabled", null)
            createPortableBackup(f.file.path, copy.path)
            resolver.openOutputStream(uri, "wt")!!.use { out -> copy.inputStream().use { it.copyTo(out) } }
            val row = checkNotNull(dao.getDatabaseById(id)).copy(sourceType = MdbxSourceType.LOCAL_EXTERNAL.name,
                filePath = uri.toString(), workingCopyPath = f.file.path, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name)
            dao.updateDatabase(row)
            val rows = dao.getAllDatabases()
            compose.setContent {
                MaterialTheme {
                    val current = rows.collectAsState(listOf(row)).value.firstOrNull { it.id == id } ?: return@MaterialTheme
                    val state = MdbxPathSyncState(id, current.mdbxPathPendingSyncCount(), refreshing.value,
                        current.lastSyncStatus) { error("No manual publication expected") }
                    PasswordLocation(emptyList(), false, {}, state, null)
                }
            }
            // Hold only the publication lease, like a previous refresh finishing provider I/O.
            val saved = MdbxOperationJournal(context, security, "external-publish").withLock(id) {
                val draft = PasswordEntry(title = "New login", website = "", username = "", password = "",
                    mdbxDatabaseId = id, mdbxFolderId = f.folderId)
                val editor = MdbxPasswordEditor(context, database, security)
                val result = editor.begin().use { editor.saveLocally(id, listOf(draft to emptyList())).single() }
                assertEquals(MdbxSyncStatus.PENDING_UPLOAD.name, dao.getDatabaseById(id)?.lastSyncStatus)
                compose.runOnIdle { refreshing.value = false }
                compose.waitForIdle()
                compose.onNode(busy).assertExists()
                checkNotNull(MdbxNativeReference.decode(result.mdbxNativeRef)).objectId
            }
            withTimeout(15_000) {
                while (dao.getDatabaseById(id)?.lastSyncStatus != MdbxSyncStatus.IN_SYNC.name) delay(50)
            }
            compose.waitUntil(5_000) { compose.onAllNodes(busy).fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithContentDescription(action).assertIsEnabled()
            resolver.openInputStream(uri)!!.use { input -> copy.outputStream().use { input.copyTo(it) } }
            val reopened = openVault(copy.path, vaultPassword, "external-readback")
            try { assertNotNull(reopened.getObjectSummary(saved)) } finally { reopened.close() }
        } finally {
            WorkManager.getInstance(context).cancelUniqueWork("mdbx-external-$id").result.get()
            Mdbx2NativeReadSessions.updateForeground(false)
            resolver.delete(uri, null, null)
            copy.delete()
        }
    }
}
