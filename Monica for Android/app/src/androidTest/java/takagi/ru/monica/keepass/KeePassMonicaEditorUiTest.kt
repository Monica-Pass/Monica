package takagi.ru.monica.keepass

import androidx.compose.runtime.mutableStateOf
import android.os.SystemClock.elapsedRealtime
import kotlinx.coroutines.flow.first
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import takagi.ru.monica.data.KeePassSyncStatus
import androidx.compose.runtime.collectAsState
import app.keemobile.kotpass.database.KeePassDatabase
import takagi.ru.monica.ui.PasswordListContent
import takagi.ru.monica.ui.password.StackCardMode
import takagi.ru.monica.utils.SettingsManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.screens.AddEditPasswordScreen
import takagi.ru.monica.ui.screens.PasswordDetailScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import app.keemobile.kotpass.database.modifiers.modifyCustomIcons
import app.keemobile.kotpass.database.modifiers.modifyParentGroup
import androidx.compose.ui.graphics.asAndroidBitmap

/** The real Monica editor must remain in use for an original-vault password. */
class KeePassMonicaEditorUiTest {
    @get:Rule val compose = createComposeRule()

    private fun selectDatabase(model: PasswordViewModel, id: Long) {
        // Keep the fixture selection in memory, without persisting it to app settings.
        val field = PasswordViewModel::class.java.getDeclaredField("_categoryFilter").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (field.get(model) as MutableStateFlow<CategoryFilter>).value = CategoryFilter.KeePassDatabase(id)
    }

    @Test fun newRemotePasswordIsUsableWhileUploadIsBlocked() = runBlocking {
        lateinit var source: KeePassDatabase.Ver4x
        KeePassDeleteInvestigationTest().scenario(databaseTransform = {
            source = it as KeePassDatabase.Ver4x
            it
        }) { model, _, _, _, _ ->
            KeePassConflictMergeInstrumentedTest().scenario {
                startInSync(source)
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                val db = PasswordDatabase.getDatabase(context)
                val security = SecurityManager(context)
                val settings = SettingsViewModel(SettingsManager(context))
                val libraries = LocalKeePassViewModel(context.applicationContext as android.app.Application,
                    db.localKeePassDatabaseDao(), security)
                val title = "New cloud credential"
                val editing = mutableStateOf(false)
                val detailId = mutableStateOf<Long?>(null)
                val returned = AtomicLong()
                val clicked = AtomicLong()
                val blocked = CountDownLatch(1)
                val release = CountDownLatch(1)
                val hold = model.holdNativeKeePassRead(id)
                val visible = mutableStateOf(true)
                val store = requireNotNull(model.monicaKeePassStore)
                val refresh = store.javaClass.getDeclaredField("mutex").apply { isAccessible = true }
                    .get(store) as kotlinx.coroutines.sync.Mutex
                val owner = Any()
                val wasForeground = Mdbx2NativeReadSessions.isForeground
                Mdbx2NativeReadSessions.updateForeground(true)
                try {
                    withContext(Dispatchers.Main) { selectDatabase(model, id) }
                    withTimeout(15000) { model.passwordEntries.first { it.size == 300 } }
                    // Enter the editor while the list's on-visible sync is waiting for the server.
                    remote.onRead = {
                        blocked.countDown()
                        check(release.await(25, TimeUnit.SECONDS))
                    }
                    compose.setContent { if (visible.value) MonicaTheme {
                        val selectedId = detailId.value
                        if (selectedId != null) {
                            PasswordDetailScreen(model, passwordId = selectedId, biometricEnabled = false,
                                onNavigateBack = { detailId.value = null }, onEditPassword = {})
                        } else if (editing.value) {
                            AddEditPasswordScreen(model, localKeePassViewModel = libraries, passwordId = null,
                                initialStorageExplicit = true, initialKeePassDatabaseId = id,
                                onNavigateBack = {
                                    // The editor has published the new revision. Hold the next read until after the click.
                                    check(refresh.tryLock(owner))
                                    returned.set(elapsedRealtime())
                                    editing.value = false
                                })
                        } else {
                            PasswordListContent(viewModel = model, settingsViewModel = settings, securityManager = security,
                                keepassDatabases = libraries.allDatabases.collectAsState().value,
                                mdbxDatabases = emptyList(), bitwardenVaults = emptyList(),
                                localKeePassViewModel = libraries, stackCardMode = StackCardMode.ALWAYS_EXPANDED,
                                onRenameCategory = {}, onDeleteCategory = {},
                                onPasswordClick = {
                                    check(it.title == title)
                                    clicked.set(elapsedRealtime())
                                    detailId.value = it.id
                                },
                                onSelectionModeChange = { _, _, _, _, _, _, _, _ -> })
                        }
                    } }
                    compose.waitUntil(15000) { compose.onAllNodesWithText("Synthetic 0").fetchSemanticsNodes().isNotEmpty() }
                    assertTrue(blocked.await(10, TimeUnit.SECONDS))
                    compose.runOnIdle { editing.value = true }
                    compose.waitUntil(15000) { compose.onAllNodesWithTag("password_editor_title").fetchSemanticsNodes().isNotEmpty() }
                    compose.onNodeWithTag("password_editor_title").performTextReplacement(title)
                    compose.onNodeWithTag("password_editor_value_0").performTextReplacement("synthetic-after")
                    remote.responseDelayMs = InstrumentationRegistry.getArguments()
                        .getString("cloudResponseMs")?.toLong() ?: 0L
                    val save = requireNotNull(compose.onNodeWithTag("password_editor_save").assertIsEnabled()
                        .fetchSemanticsNode().config[SemanticsActions.OnClick].action)
                    val started = elapsedRealtime()
                    compose.runOnUiThread { assertTrue(save()) }
                    try {
                        compose.waitUntil(5000) { returned.get() != 0L }
                        compose.waitUntil(5000) { compose.onAllNodesWithText("Synthetic 0").fetchSemanticsNodes().isNotEmpty() }
                        val listReady = elapsedRealtime()
                        // Original vault order appends the new credential after the existing 300.
                        compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Synthetic 0")))
                            .performScrollToIndex(300)
                        compose.onNodeWithText(title).assertIsDisplayed().performClick()
                        assertTrue(clicked.get() > 0)
                        val detail = hasContentDescription(context.getString(takagi.ru.monica.R.string.show)) and
                            hasAnyAncestor(hasTestTag("detail_password_${detailId.value}"))
                        compose.waitUntil(5000) { compose.onAllNodes(detail).fetchSemanticsNodes().isNotEmpty() }
                        val detailReady = elapsedRealtime()
                        compose.onNodeWithText("synthetic-after").assertDoesNotExist()
                        val entries = decode(working.readBytes()).content.group.entries
                        assertEquals(301, entries.size)
                        assertEquals(1, entries.count { it.fields["Title"]?.content == title })
                        assertTrue(remote.putConditions.isEmpty())
                        assertTrue(requireNotNull(db.keepassRemoteSyncStateDao().getState(id)).hasLocalChanges)
                        assertEquals(KeePassSyncStatus.PENDING_UPLOAD, db.localKeePassDatabaseDao().getDatabaseById(id)!!.lastSyncStatus)
                        InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
                            putString("stream", "REMOTE_CREATE returnMs=${returned.get() - started} listMs=${listReady - started} cardClickMs=${clicked.get() - started} detailMs=${detailReady - started}\n")
                        })
                    } finally {
                        if (refresh.holdsLock(owner)) refresh.unlock(owner)
                        release.countDown()
                    }
                    withTimeout(20000 + 6 * remote.responseDelayMs) {
                        db.keepassRemoteSyncStateDao().getStateFlow(id).first { it?.hasLocalChanges == false }
                    }
                    assertArrayEquals(working.readBytes(), remote.bytes)
                    assertEquals(1, remote.putConditions.size)
                    InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
                        putString("stream", "REMOTE_CREATE verifiedMs=${elapsedRealtime() - started}\n")
                    })
                } finally {
                    if (refresh.holdsLock(owner)) refresh.unlock(owner)
                    if (!wasForeground) Mdbx2NativeReadSessions.updateForeground(false)
                    release.countDown()
                    compose.runOnIdle { visible.value = false }
                    compose.waitForIdle()
                    hold.close()
                    settings.viewModelScope.cancel()
                    libraries.viewModelScope.cancel()
                }
            }
        }
    }

    @Test fun standardEditorSavesOriginalVaultAndRevokesDraftWhenLocked() = runBlocking {
        val customIconUuid = UUID.randomUUID()
        val customIconBytes = java.io.ByteArrayOutputStream().use { out ->
            val bitmap = android.graphics.Bitmap.createBitmap(32, 32, android.graphics.Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.MAGENTA)
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            out.toByteArray()
        }
        KeePassDeleteInvestigationTest().scenario(databaseTransform = { source ->
            source.modifyCustomIcons { it + (customIconUuid to app.keemobile.kotpass.models.CustomIcon(data = customIconBytes, name = "Test", lastModified = null)) }
                .modifyParentGroup { copy(entries = entries.map { it.copy(customIconUuid = customIconUuid) }) }
        }) { model, service, id, room, uri ->
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val comparing = InstrumentationRegistry.getArguments().getString("compareKeePassDx") == "true"
            if (comparing) {
                val fixture = java.io.File(context.cacheDir, COMPARISON_FIXTURE)
                context.contentResolver.openInputStream(uri)!!.use { source ->
                    fixture.outputStream().use { destination -> source.copyTo(destination) }
                }
            }
            val security = SecurityManager(context)
            val dao = PasswordDatabase.getDatabase(context).localKeePassDatabaseDao()
            val libraries = LocalKeePassViewModel(context.applicationContext as android.app.Application, dao, security)
            val repository = SecureItemRepository(room.secureItemDao())
            val banks = BankCardViewModel(repository, context, dao, security, strings = AppLocaleStringResolver(context))
            val notes = NoteViewModel(repository, context = context, localKeePassDatabaseDao = dao, securityManager = security, strings = AppLocaleStringResolver(context))
            val visible = mutableStateOf(true)
            var backCount = 0
            val saveStarted = AtomicLong(0L)
            val saveReturned = AtomicLong(0L)
            model.holdNativeKeePassRead(id).use {
                withContext(Dispatchers.Main) { selectDatabase(model, id) }
                withTimeout(30000) { while (model.passwordEntries.value.size != 300) delay(25) }
                val row = model.passwordEntries.value.first()
                try {
                    compose.setContent { MonicaTheme {
                        if (visible.value) AddEditPasswordScreen(model, bankCardViewModel = banks, noteViewModel = notes, localKeePassViewModel = libraries,
                            passwordId = row.id, onSaveCompleted = {}, onNavigateBack = {
                                if (saveStarted.get() != 0L) {
                                    saveReturned.compareAndSet(0L, android.os.SystemClock.elapsedRealtime())
                                }
                                backCount++; visible.value = false
                            })
                    } }
                    compose.waitUntil(15000) { compose.onAllNodes(hasTestTag("password_editor_title") and hasText(row.title)).fetchSemanticsNodes().isNotEmpty() }
                    compose.onAllNodesWithTag("native_entry_editor").assertCountEquals(0)
                    compose.onNodeWithTag("entry_icon_picker").performScrollTo()
                    compose.waitUntil(15000) { compose.onAllNodesWithTag("keepass_custom_icon", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
                    java.io.File(context.getExternalFilesDir(null), "keepass-custom-icons-editor.png").outputStream().use {
                        compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                    }
                    compose.onNodeWithTag("password_editor_title").performScrollTo().performTextReplacement("Monica UI original vault")
                    val saveAction = requireNotNull(compose.onNodeWithTag("password_editor_save")
                        .assertIsEnabled().fetchSemanticsNode().config[SemanticsActions.OnClick].action)
                    fun commits(): Int = context.contentResolver.query(uri, arrayOf("commits"), null, null, null)!!.use {
                        it.moveToFirst(); it.getInt(0)
                    }
                    setSaveComparisonReadDelay(context.contentResolver, uri)
                    val commitsBeforeSave = commits()
                    // Invoke the same semantics action used by performClick, but time the
                    // handler and navigation callback separately from Compose idle waits.
                    compose.runOnUiThread {
                        saveStarted.set(android.os.SystemClock.elapsedRealtime())
                        assertTrue(saveAction())
                    }
                    try { compose.waitUntil(30000) { backCount > 0 } }
                    catch (error: Throwable) {
                        InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
                            val roots = compose.onAllNodes(isRoot()).fetchSemanticsNodes().indices.joinToString("\n") { index -> compose.onAllNodes(isRoot())[index].printToString() }
                            putString("stream", "MONICA_EDITOR_SYNTHETIC_TREE\n" + roots + "\n")
                        })
                        throw error
                    }
                    val writeStarted = context.contentResolver.query(uri, arrayOf("commit_started_ms"), null, null, null)!!.use {
                        it.moveToFirst(); it.getLong(0)
                    }
                    val writeFinished = context.contentResolver.query(uri, arrayOf("write_finished_ms"), null, null, null)!!.use {
                        it.moveToFirst(); it.getLong(0)
                    }
                    InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
                        putString("stream", "KDBX_SAVE_PERF stage=monica_editor_save_handler_until_return ms=${saveReturned.get() - saveStarted.get()}\n" +
                            "KDBX_SAVE_PERF stage=monica_editor_until_target_write_open ms=${writeStarted - saveStarted.get()}\n" +
                            "KDBX_SAVE_PERF stage=monica_editor_until_target_write_close ms=${writeFinished - saveStarted.get()}\n" +
                            "KDBX_SAVE_PERF stage=monica_editor_write_open_until_return ms=${saveReturned.get() - writeStarted}\n" +
                            "KDBX_SAVE_PERF stage=monica_editor_test_wait_until_idle ms=${android.os.SystemClock.elapsedRealtime() - saveStarted.get()}\n")
                    })
                    assertTrue(writeStarted >= saveStarted.get())
                    assertTrue(writeFinished >= writeStarted)
                    assertTrue(saveReturned.get() >= writeStarted)
                    assertTrue(saveReturned.get() >= saveStarted.get())
                    assertEquals("The standard editor must commit its 300-entry KDBX once", 1, commits() - commitsBeforeSave)
                    assertEquals("Monica UI original vault", service.openNativeBrowser(id, true).getOrThrow().entry(
                        KeePassNativeEntryIdentity(id, UUID.fromString(row.keepassEntryUuid)))!!.title)
                    assertTrue(room.passwordEntryDao().getPasswordEntriesByKeePassDatabaseSync(id).isEmpty())
                    val saved = service.openNativeBrowser(id).getOrThrow().entry(
                        KeePassNativeEntryIdentity(id, UUID.fromString(row.keepassEntryUuid)))!!
                    if (comparing) assertComparisonKdf(context.contentResolver, uri)
                    assertEquals(customIconUuid, saved.customIconUuid)
                    assertArrayEquals(customIconBytes, saved.customIcon!!.data)
                    compose.runOnIdle { visible.value = true }
                    compose.waitUntil(15000) { compose.onAllNodesWithTag("password_editor_title").fetchSemanticsNodes().isNotEmpty() }
                    compose.onNodeWithTag("password_editor_title").performScrollTo().performTextReplacement("Unsaved draft")
                    val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    compose.runOnIdle { service.lockDatabase(id) }
                    compose.waitUntil(10000) { backCount == 2 }
                    assertFalse(service.isDatabaseUnlocked(id))
                    assertArrayEquals(bytes, context.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
                } finally {
                    compose.runOnIdle { visible.value = false }
                    banks.viewModelScope.cancel(); notes.viewModelScope.cancel(); libraries.viewModelScope.cancel()
                }
            }
        }
    }
}
