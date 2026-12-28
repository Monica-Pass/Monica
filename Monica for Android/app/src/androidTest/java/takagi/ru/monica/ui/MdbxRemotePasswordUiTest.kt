package takagi.ru.monica.ui

import android.app.Application
import android.os.Bundle
import android.os.SystemClock.elapsedRealtime
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.password.StackCardMode
import takagi.ru.monica.ui.screens.AddEditPasswordScreen
import takagi.ru.monica.ui.screens.PasswordDetailScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.utils.WebDavMdbxRemoteTransport
import takagi.ru.monica.viewmodel.*
import takagi.ru.monica.workers.MdbxAutoSyncPreferences
import uniffi.mdbx_ffi.MdbxWriteCommand
import uniffi.mdbx_ffi.openVault

/** The WebDAV case requires a loopback fixture delaying segment PUTs by at least three seconds. */
class MdbxRemotePasswordUiTest : MdbxAutofillFixture() {
    @get:Rule val compose = createComposeRule()
    override val useAppDatabaseForNativeWriters = true

    private fun seed(local: Fixture) {
        openVault(local.file.path, vaultPassword, "editor-seed").use { vault ->
            val records = List(299) { index ->
                val login = LOGIN.replace("native-user", "seed-$index").replace("native.example", "$index.example")
                MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), local.folderId, "login", "Seed $index", login)
            }
            for (batch in records.chunked(100)) {
                vault.executeWriteOperation(UUID.randomUUID().toString(), "seed", batch)
            }
        }
    }

    @Test fun queuedLocalSaveStaysBusyUntilPublicationFinishes() = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val local = fixture()
        val dao = database.localMdbxDatabaseDao()
        val uri = StaleSizeContentProvider.uriFor(InstrumentationRegistry.getInstrumentation().context, false)
        val id = local.databaseId
        try {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> local.file.inputStream().use { it.copyTo(out) } }
            val row = requireNotNull(dao.getDatabaseById(id)).copy(sourceType = MdbxSourceType.LOCAL_EXTERNAL.name,
                filePath = uri.toString(), workingCopyPath = local.file.path, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name)
            dao.updateDatabase(row)
            val databases = dao.getAllDatabases()
            compose.setContent {
                val current = databases.collectAsState(initial = listOf(row)).value.firstOrNull { it.id == id }
                if (current != null) MdbxPathSyncActions(MdbxPathSyncState(id, current.mdbxPathPendingSyncCount(),
                    current.lastSyncStatus) { error("Automatic publication should not need a click") })
            }
            val button = compose.onNodeWithContentDescription(context.getString(R.string.legacy_ui_sync_mdbx))
            fun label() = button.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
            MdbxOperationJournal(context, security, "external-publish").withLock(id) {
                Mdbx2Repository(context, dao, security).saveNativeObjectLocally(id, null, TITLE, "login", LOGIN,
                    targetCollectionId = local.folderId)
                compose.waitUntil(3000) { label().isNotEmpty() }
                assertEquals(context.getString(R.string.keepass_remote_sync_status_syncing), label())
                button.assertTextEquals(context.getString(R.string.vault_saved_locally))
                button.assertIsNotEnabled()
                assertEquals(MdbxSyncStatus.PENDING_UPLOAD.name, dao.getDatabaseById(id)?.lastSyncStatus)
            }
            compose.waitUntil(5000) { label().isEmpty() }
            assertEquals(MdbxSyncStatus.IN_SYNC.name, dao.getDatabaseById(id)?.lastSyncStatus)
        } finally {
            WorkManager.getInstance(context).cancelUniqueWork("mdbx-external-$id").result.get()
            Mdbx2NativeReadSessions.updateForeground(false)
            context.contentResolver.delete(uri, null, null)
        }
    }

    @Test fun firstLocalPasswordSettlesInListWithoutManualSync() = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val local = fixture(mode = uniffi.mdbx_ffi.MdbxTigaMode.MULTI)
        val dao = database.localMdbxDatabaseDao()
        val uri = StaleSizeContentProvider.uriFor(InstrumentationRegistry.getInstrumentation().context, false)
        val copy = File(context.cacheDir, "readback-${UUID.randomUUID()}.mdbx")
        val settings = SettingsManager(context)
        val banner = settings.settingsFlow.first().passwordListQuickFolderPathBannerEnabled
        try {
            settings.updatePasswordListQuickFolderPathBannerEnabled(true)
            seed(local)
            uniffi.mdbx_ffi.createPortableBackup(local.file.path, copy.path)
            context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> copy.inputStream().use { it.copyTo(out) } }
            val row = requireNotNull(dao.getDatabaseById(local.databaseId)).copy(
                sourceType = MdbxSourceType.LOCAL_EXTERNAL.name, storageLocation = MdbxStorageLocation.EXTERNAL.name,
                filePath = uri.toString(), workingCopyPath = local.file.path, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name)
            dao.updateDatabase(row)
            val started = saveAndOpen(row, local.folderId)
            val saved = database.passwordEntryDao().getByMdbxDatabaseIdSync(row.id).single { it.title == TITLE }
            context.contentResolver.openInputStream(uri)!!.use { input -> copy.outputStream().use { input.copyTo(it) } }
            openVault(copy.path, vaultPassword, "external-reader").use { vault ->
                val detail = readMdbxNativeObject(vault, requireNotNull(saved.replicaGroupId))
                assertEquals("synthetic-after", org.json.JSONObject(detail.payload).getString("password_plain"))
                assertEquals(301, readMdbxNativeBrowser(vault).objects.size)
            }
            report("readbackMs=${elapsedRealtime() - started}")
        } finally {
            settings.updatePasswordListQuickFolderPathBannerEnabled(banner)
            WorkManager.getInstance(context).cancelUniqueWork("mdbx-external-${local.databaseId}").result.get()
            context.contentResolver.delete(uri, null, null)
            copy.delete()
            Mdbx2NativeReadSessions.updateForeground(false)
        }
    }

    @Test fun newPasswordIsClickableBeforeSegmentUploadCompletes() = runBlocking {
        val url = InstrumentationRegistry.getArguments().getString("mdbxWebDavUrl").orEmpty()
        org.junit.Assume.assumeTrue("Requires a delayed loopback WebDAV fixture", url.isNotBlank())
        require(java.net.URI(url).host == "127.0.0.1")
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val local = fixture()
        seed(local)
        val peer = fixture()
        val dao = database.localMdbxDatabaseDao()
        val sources = database.mdbxRemoteSourceDao()
        val path = "editor-${UUID.randomUUID()}/vault.mdbx"
        val root = File(context.cacheDir, path.substringBefore('/'))
        val source = sources.insertSource(MdbxRemoteSource(displayName = "Loopback", remotePath = path, baseUrl = url,
            usernameEncrypted = security.encryptData("synthetic"), passwordEncrypted = security.encryptData("synthetic")))
        val state = MdbxSyncStateStore(database.mdbxSyncStateDao())
        val repo = Mdbx2Repository(context, dao, security)
        val strings = AppLocaleStringResolver(context)
        val transport = WebDavMdbxRemoteTransport(url, "synthetic", "synthetic", strings)
        val preferences = MdbxAutoSyncPreferences(context)
        val id = local.databaseId
        val restore = Mdbx2RealWebDavInstrumentedTest().configureLoopbackHttpFixture(context, url, UUID.randomUUID().toString())
        fun coordinator(name: String) = Mdbx2RemoteSyncCoordinator(File(root, name), Mdbx2RepositorySyncSessionProvider(repo), state)
        try {
            for (f in listOf(local, peer)) {
                val row = requireNotNull(dao.getDatabaseById(f.databaseId))
                dao.updateDatabase(row.copy(sourceId = source, sourceType = MdbxSourceType.REMOTE_WEBDAV.name,
                    storageLocation = MdbxStorageLocation.REMOTE_WEBDAV.name, filePath = path,
                    workingCopyPath = f.file.path, cacheCopyPath = f.file.path, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name))
            }
            val sender = coordinator("sender")
            val receiver = coordinator("receiver")
            sender.publishBootstrap(id, path, transport)
            sender.downloadBootstrapTo(path, transport, peer.file)
            receiver.registerDownloadedBootstrap(peer.databaseId, path)
            val started = saveAndOpen(requireNotNull(dao.getDatabaseById(id)), local.folderId)
            assertEquals(MdbxSyncStatus.PENDING_UPLOAD.name, dao.getDatabaseById(id)?.lastSyncStatus)
            val saved = database.passwordEntryDao().getByMdbxDatabaseIdSync(id).single { it.title == TITLE }
            withTimeout(30000) {
                while (dao.getDatabaseById(id)?.lastSyncStatus != MdbxSyncStatus.IN_SYNC.name) delay(25)
            }
            report("syncMs=${elapsedRealtime() - started}")
            receiver.synchronize(peer.databaseId, path, transport)
            val vault = openVault(peer.file.path, vaultPassword, "editor-independent-reader")
            try {
                val detail = readMdbxNativeObject(vault, requireNotNull(saved.replicaGroupId))
                assertEquals("synthetic-after", org.json.JSONObject(detail.payload).getString("password_plain"))
            } finally { vault.close() }
        } finally {
            preferences.setEnabled(id, false)
            WorkManager.getInstance(context).cancelUniqueWork("mdbx-auto-$id").result.get()
            state.delete(id)
            state.delete(peer.databaseId)
            sources.deleteSourceById(source)
            root.deleteRecursively()
            Mdbx2NativeReadSessions.updateForeground(false)
            restore()
        }
    }

    private suspend fun saveAndOpen(row: LocalMdbxDatabase, folder: String): Long {
        val settings = SettingsViewModel(SettingsManager(context))
        val app = context.applicationContext as Application
        val libraries = LocalKeePassViewModel(app, database.localKeePassDatabaseDao(), security)
        val vaults = MdbxViewModel(app, database.localMdbxDatabaseDao(), database.mdbxRemoteSourceDao(),
            database.passwordEntryDao(), database.secureItemDao(), database.passkeyDao(), database.attachmentDao(),
            database.customFieldDao(), security, backgroundOnly = true)
        val native = MdbxRepositoryFactory.create(context, database, security)
        val model = withContext(Dispatchers.Main) { PasswordViewModel(
            PasswordRepository(database.passwordEntryDao(), database.categoryDao(), mdbxRepository = native), security,
            secureItemRepository = SecureItemRepository(database.secureItemDao()),
            customFieldRepository = CustomFieldRepository(database.customFieldDao()), context = context,
            localKeePassDatabaseDao = database.localKeePassDatabaseDao(), strings = AppLocaleStringResolver(context)) }
        val visible = mutableStateOf(true)
        val editing = mutableStateOf(false)
        val detailId = mutableStateOf<Long?>(null)
        val returned = AtomicLong()
        val clicked = AtomicLong()
        try {
            check(SessionManager.isUnlocked.value)
            vaults.refreshDeviceSyncProjection(row.id)
            assertEquals(300, database.passwordEntryDao().getByMdbxDatabaseIdSync(row.id).size)
            model.restoreAuthenticatedUiState()
            val field = PasswordViewModel::class.java.getDeclaredField("_categoryFilter").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            (field.get(model) as MutableStateFlow<CategoryFilter>).value = CategoryFilter.MdbxFolderFilter(row.id, folder)
            compose.setContent { if (visible.value) MonicaTheme {
                val databases = vaults.availableDatabases.collectAsState().value
                val selectedId = detailId.value
                if (selectedId != null) {
                    PasswordDetailScreen(model, passwordId = selectedId, biometricEnabled = false,
                        onNavigateBack = { detailId.value = null }, onEditPassword = {})
                } else if (editing.value) {
                    AddEditPasswordScreen(model, passwordId = null, initialStorageExplicit = true,
                        initialMdbxDatabaseId = row.id, initialMdbxFolderId = folder,
                        onNavigateBack = { returned.set(elapsedRealtime()); editing.value = false })
                } else {
                    PasswordListContent(viewModel = model, settingsViewModel = settings, securityManager = security,
                        keepassDatabases = emptyList(), mdbxDatabases = databases.filter { it.id == row.id }, bitwardenVaults = emptyList(),
                        localKeePassViewModel = libraries, mdbxViewModel = vaults, stackCardMode = StackCardMode.ALWAYS_EXPANDED,
                        onRenameCategory = {}, onDeleteCategory = {},
                        onPasswordClick = {
                            check(it.title == TITLE)
                            clicked.set(elapsedRealtime())
                            detailId.value = it.id
                        },
                        onSelectionModeChange = { _, _, _, _, _, _, _, _ -> })
                }
            } }
            compose.waitUntil(15000) { compose.onAllNodesWithText("Seed ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.runOnIdle { editing.value = true }
            if (row.isRemoteSource()) check(MdbxAutoSyncPreferences(context).setEnabled(row.id, true))
            compose.waitUntil(15000) { compose.onAllNodesWithTag("password_editor_title").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("password_editor_title").performTextReplacement(TITLE)
            compose.onNodeWithTag("password_editor_value_0").performTextReplacement("synthetic-after")
            val save = requireNotNull(compose.onNodeWithTag("password_editor_save").assertIsEnabled()
                .fetchSemanticsNode().config[SemanticsActions.OnClick].action)
            val started = elapsedRealtime()
            compose.runOnUiThread { assertTrue(save()) }
            compose.waitUntil(5000) { returned.get() != 0L }
            report("returnMs=${returned.get() - started}")
            val rows = withTimeout(5000) { model.passwordEntries.first { entries -> entries.any { it.title == TITLE } } }
            assertEquals(301, rows.size)
            report("modelMs=${elapsedRealtime() - started}")
            compose.waitUntil(5000) { compose.onAllNodesWithText("Seed ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            val ready = elapsedRealtime()
            if (row.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL) {
                val label = context.getString(R.string.legacy_ui_sync_mdbx)
                val button = compose.onNodeWithContentDescription(label)
                compose.waitUntil(5000) {
                    button.fetchSemanticsNode().config[SemanticsProperties.StateDescription].isEmpty() &&
                        vaults.availableDatabases.value.single { it.id == row.id }.lastSyncStatus == MdbxSyncStatus.IN_SYNC.name
                }
                report("indicatorMs=${elapsedRealtime() - started}")
                button.assertIsDisplayed().assertIsEnabled()
            }
            compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Seed ", substring = true)))
                .performScrollToNode(hasText(TITLE))
            compose.onNodeWithText(TITLE).assertIsDisplayed().performClick()
            assertTrue(clicked.get() > 0)
            val detail = hasContentDescription(context.getString(R.string.show)) and
                hasAnyAncestor(hasTestTag("detail_password_${detailId.value}"))
            compose.waitUntil(5000) { compose.onAllNodes(detail).fetchSemanticsNodes().isNotEmpty() }
            val detailReady = elapsedRealtime()
            compose.onNodeWithText("synthetic-after").assertDoesNotExist()
            report("listMs=${ready - started} clickMs=${clicked.get() - started} detailMs=${detailReady - started}")
            return started
        } finally {
            compose.runOnIdle { visible.value = false }
            model.viewModelScope.cancel()
            settings.viewModelScope.cancel()
            libraries.viewModelScope.cancel()
            vaults.viewModelScope.cancel()
        }
    }

    private fun report(timing: String) = InstrumentationRegistry.getInstrumentation().sendStatus(2, Bundle().apply {
        putString("stream", "MDBX_EDITOR $timing\n")
    })

    private companion object { const val TITLE = "A new remote login" }
}
