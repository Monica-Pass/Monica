package takagi.ru.monica.ui

import android.os.SystemClock
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.screens.PasswordDetailScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.PasswordViewModel
import uniffi.mdbx_ffi.MdbxTigaMode
import uniffi.mdbx_ffi.MdbxWriteCommand
import uniffi.mdbx_ffi.openVault

/** Actual ordinary detail composable and repository; wrapper observes calls without changing results. */
class MdbxPasswordDetailPathTimingTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    @get:Rule val compose = createComposeRule()

    @Test fun ordinaryDetailWithoutGroup() = measure(false)
    @Test fun ordinaryDetailWithSingleMemberGroup() = measure(true)
    @Test fun ordinaryDetailWithSingleMemberGroupAfterFullVaultLoad() = measure(true, true)

    @Test fun liveNativeRevisionRefreshesButUnrelatedRoomChangeDoesNotReadAgain() = measure(false, scenario = "revision")
    @Test fun completedGroupShowsAllCredentialsThenLockHidesEverything() = measure(true, scenario = "group-lock")
    @Test fun warmGroupShowsAllCredentialsThenLockHidesEverything() = measure(true, true, "group-lock")
    @Test fun lockDuringGroupScanHidesVerifiedCards() = measure(true, scenario = "preview-lock")
    @Test fun removedSourceClearsVisibleNativeDetail() = measure(false, scenario = "source")

    private fun measure(grouped: Boolean, warmIndex: Boolean = false, scenario: String = ""): Unit = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val payload = if (grouped) LOGIN.dropLast(1) + ",\"password_group_id\":\"synthetic-single-member-group\"}" else LOGIN
        val f = fixture(payload = payload, mode = MdbxTigaMode.MULTI)
        val vault = openVault(f.file.path, vaultPassword, "detail-ui-diagnostic")
        try {
            (0 until 500).chunked(50).forEach { batch ->
                vault.executeWriteOperation(UUID.randomUUID().toString(), "synthetic-detail-ui-seed", batch.map { index ->
                    MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "login", "Unrelated $index", LOGIN)
                })
            }
        } finally { vault.close() }
        val id = database.passwordEntryDao().insertPasswordEntry(PasswordEntry(
            title = "Stale projection", website = "", username = "stale", password = "",
            mdbxDatabaseId = f.databaseId, mdbxFolderId = f.folderId, replicaGroupId = f.objectId))
        val multiple = scenario == "group-lock" || scenario == "preview-lock"
        if (multiple) {
            val member = UUID.randomUUID().toString()
            val peer = openVault(f.file.path, vaultPassword, "detail-ui-group")
            try { peer.executeWriteOperation(UUID.randomUUID().toString(), "sibling", listOf(
                MdbxWriteCommand.CreateEntry(member, f.folderId, "login", "Second credential", payload.replace("native-user", "second-user"))))
            } finally { peer.close() }
            database.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = "Second stale projection", website = "",
                username = "stale-sibling", password = "", mdbxDatabaseId = f.databaseId, replicaGroupId = member))
        }
        database.passwordHistoryDao().insert(takagi.ru.monica.data.PasswordHistoryEntry(
            entryId = id, password = security.encryptDataLegacyCompat("synthetic-previous-secret")))
        val native = MdbxRepositoryFactory.create(context, database, security)
        if (warmIndex) native.readStoredEntries(f.databaseId)
        val calls = CopyOnWriteArrayList<JSONObject>()
        val activeLoads = AtomicInteger()
        val editorLoads = AtomicInteger()
        val observed = object : MdbxRepository by native {
            override suspend fun loadNativePassword(entry: PasswordEntry): PasswordEntry {
                editorLoads.incrementAndGet()
                return native.loadNativePassword(entry)
            }
            override suspend fun readPasswordDetailGroup(
                primary: PasswordDetailSnapshot,
                onVerifiedMembers: ((List<PasswordDetailSnapshot>) -> Unit)?,
            ): PasswordDetailGroupSnapshot {
                activeLoads.incrementAndGet()
                try { return native.readPasswordDetailGroup(primary, onVerifiedMembers) } finally { activeLoads.decrementAndGet() }
            }
            override suspend fun readPasswordDetail(entry: PasswordEntry): PasswordDetailSnapshot {
                val at = SystemClock.elapsedRealtimeNanos()
                activeLoads.incrementAndGet()
                try { return native.readPasswordDetail(entry).also {
                    calls += JSONObject().put("durationMs", (SystemClock.elapsedRealtimeNanos() - at) / 1_000_000.0)
                } } finally { activeLoads.decrementAndGet() }
            }
        }
        // The harness does not launch MainActivity's startup gate; prepare the same prerequisite explicitly.
        check(takagi.ru.monica.security.SecureStorageStartup.prepareWithRetry(context) is
            takagi.ru.monica.security.SecureStartupResult.Ready)
        val model = withContext(Dispatchers.Main) {
            PasswordViewModel(PasswordRepository(database.passwordEntryDao(), database.categoryDao(), mdbxRepository = observed),
                security, secureItemRepository = SecureItemRepository(database.secureItemDao()),
                customFieldRepository = CustomFieldRepository(database.customFieldDao()), context = context,
                localKeePassDatabaseDao = database.localKeePassDatabaseDao(), strings = AppLocaleStringResolver(context),
                runStartupMaintenance = false)
        }
        val visible = mutableStateOf(false)
        var started = 0L
        try {
            // Warm native handle before the click; detail must not need a cold reopen merely to check deletion.
            Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
                .withNativeReadVault(f.databaseId) { _, handle -> readMdbxNativeObject(handle, f.objectId) }
            compose.setContent { MonicaTheme {
                if (visible.value) PasswordDetailScreen(model, passwordId = id, biometricEnabled = false,
                    onNavigateBack = { visible.value = false }, onEditPassword = {})
                else Button(modifier = Modifier.testTag("open_synthetic_detail"), onClick = {
                    started = SystemClock.elapsedRealtimeNanos(); visible.value = true
                }) { Text("Open synthetic detail") }
            } }
            repeat(if (scenario.isEmpty()) 5 else 1) { sample ->
                calls.clear(); editorLoads.set(0)
            compose.onNodeWithTag("open_synthetic_detail").performClick()
            compose.waitUntil(30000) { compose.onAllNodesWithText("native-user").fetchSemanticsNodes().isNotEmpty() }
            val firstContentMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0
            compose.waitUntil(30000) {
                compose.onAllNodes(hasContentDescription(context.getString(R.string.show)) and
                    hasAnyAncestor(hasTestTag("detail_password_$id"))).fetchSemanticsNodes().isNotEmpty()
            }
            val passwordReadyMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0
            compose.onNodeWithText("native-secret").assertDoesNotExist()
            val atReady = calls.toList()
            if (scenario == "revision") {
                val before = calls.size
                val unrelated = database.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = "Unrelated local",
                    username = "unrelated", password = security.encryptData("synthetic-other"), website = ""))
                try {
                    compose.waitUntil(10000) { model.allPasswordsForUi.value.any { it.id == unrelated } }
                    compose.waitForIdle()
                    assertEquals("Unrelated projection does not re-read selected native object", before, calls.size)
                    replace(f, payload = LOGIN.replace("native-user", "updated-native-user"))
                    val peer = openVault(f.file.path, vaultPassword, "detail-ui-peer")
                    val ref = try { MdbxNativeReference.from(f.databaseId, peer.info().vaultId, peer.getObjectSummary(f.objectId)!!).encode() }
                        finally { peer.close() }
                    val row = database.passwordEntryDao().getPasswordEntryById(id)!!
                    database.passwordEntryDao().updatePasswordEntry(row.copy(mdbxNativeRef = ref))
                    compose.waitUntil(10000) { compose.onAllNodesWithText("updated-native-user").fetchSemanticsNodes().isNotEmpty() }
                    assertEquals(before + 1, calls.size)
                } finally { database.passwordEntryDao().deletePasswordEntryById(unrelated) }
            }
            var groupReadyMs: Double? = null
            var secondContentMs: Double? = null
            if (multiple) {
                val list = compose.onNode(hasScrollToIndexAction())
                // The second card can be off screen in landscape. Wait for the real account
                // layout to replace the selected-only card, then bring the sibling into view.
                compose.waitUntil(20000) {
                    val index = list.fetchSemanticsNode().config[SemanticsProperties.IndexForKey]
                    compose.runOnIdle { index("primary_project_credential") >= 0 }
                }
                compose.onNodeWithText("native-user").assertExists()
                if (!compose.onNodeWithText("second-user").isDisplayed()) {
                    list.performScrollToNode(hasText("second-user"))
                }
                compose.onNodeWithText("second-user").assertIsDisplayed()
                secondContentMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0
                compose.onNodeWithText("stale-sibling").assertDoesNotExist()
                val edit = hasContentDescription(context.getString(R.string.edit))
                if (scenario == "preview-lock") {
                    compose.onNode(edit).assertIsNotEnabled()
                    assertTrue("The scan must still be running at lock", activeLoads.get() > 0)
                } else {
                    compose.waitUntil(20000) {
                        activeLoads.get() == 0 && compose.onAllNodes(edit and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                    }
                    compose.onNodeWithText(context.getString(R.string.mdbx_detail_group_incomplete)).assertDoesNotExist()
                    compose.onNodeWithText("second-user").assertExists()
                    groupReadyMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0
                }
                compose.runOnIdle { SessionManager.markLocked(); Mdbx2NativeReadSessions.clear() }
                compose.waitUntil(10000) { !visible.value }
                compose.onNodeWithText("native-user").assertDoesNotExist()
                compose.onNodeWithText("second-user").assertDoesNotExist()
            }
            if (scenario == "source") {
                database.localMdbxDatabaseDao().deleteDatabaseById(f.databaseId)
                compose.waitUntil(10000) { !visible.value }
                compose.onNodeWithText("native-user").assertDoesNotExist()
            }
            compose.runOnIdle { visible.value = false }
            val output = JSONObject().put("sample", sample).put("grouped", grouped).put("unrelated", 500)
                .put("warmIndex", warmIndex).put("firstContentObservedMs", firstContentMs).put("passwordReadyObservedMs", passwordReadyMs)
                .put("secondContentObservedMs", secondContentMs).put("groupReadyMs", groupReadyMs)
                .put("completedNativeLoadsAtReady", atReady.size).put("nativeLoads", JSONArray(atReady)).toString()
            InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
                putString("stream", "MDBX_DETAIL_UI $output\n")
            })
            assertEquals("One selected detail must load once", 1, atReady.size)
            assertEquals("Viewing including history must not prepare an editor", 0, editorLoads.get())
            assertEquals("Viewing must not rewrite the Room projection", "stale",
                database.passwordEntryDao().getPasswordEntryById(id)!!.username)
                compose.waitForIdle()
                withTimeout(15000) { while (activeLoads.get() != 0) delay(10) }
            }
        } finally {
            compose.runOnIdle { visible.value = false }
            compose.waitForIdle()
            withContext(Dispatchers.Main) { model.viewModelScope.coroutineContext[Job]!!.cancelAndJoin() }
            // A native call may finish after Compose cancellation. Keep its synthetic file until it exits.
            withTimeout(15000) { while (activeLoads.get() != 0) delay(10) }
            Mdbx2NativeReadSessions.updateForeground(false)
            SessionManager.markLocked()
        }
    }
}
