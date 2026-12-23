package takagi.ru.monica.credentialexchange

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.repository.CustomFieldRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.*
import takagi.ru.monica.ui.password.*
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.ui.vaultv2.VaultV2QuickStatusBar
import takagi.ru.monica.ui.vaultv2.*
import takagi.ru.monica.viewmodel.*

/** Shared production state and status components, real account and KeePass authorization. */
class DatabaseLockStatusUiTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val owner = object : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }
    private var filter by mutableStateOf<CategoryFilter>(CategoryFilter.Local)
    private var open by mutableStateOf(true)
    private var currentStatus: DatabaseLockStatus? = null
    private var read: KeePassListRead? = null
    private val master = "Batch328-synthetic-master!"

    private fun scenario(block: suspend (TransferFixture, PasswordViewModel, LocalKeePassViewModel, BitwardenRepository) -> Unit) = runBlocking {
        check(takagi.ru.monica.security.SecureStorageStartup.prepareForEntry(context) is takagi.ru.monica.security.SecureStartupResult.Ready)
        val security = SecurityManager(context)
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(master))
        check(security.unlockVaultWithPassword(master));security.markVaultAuthenticated()
        val f = TransferFixture()
        val repository = BitwardenRepository.getInstance(context)
        val previousSync = repository.isAutoSyncEnabled
        repository.isAutoSyncEnabled = false
        val model = PasswordViewModel(f.passwords, security,
            customFieldRepository = CustomFieldRepository(f.db.customFieldDao()), context = context,
            localKeePassDatabaseDao = f.db.localKeePassDatabaseDao(),
            strings = takagi.ru.monica.utils.AppLocaleStringResolver(context))
        val local = withContext(Dispatchers.Main) { LocalKeePassViewModel(context.applicationContext as Application,
            f.db.localKeePassDatabaseDao(), security) }
        try { block(f, model, local, repository) }
        finally {
            compose.runOnIdle { open = false }
            model.viewModelScope.cancel();local.viewModelScope.cancel()
            f.close();repository.isAutoSyncEnabled = previousSync
        }
    }

    private fun show(f: TransferFixture, model: PasswordViewModel, local: LocalKeePassViewModel,
        selection: CategoryFilter, vaultLayout: Boolean = false, largeDark: Boolean = false) {
        filter = selection
        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.RESUMED }
        compose.setContent {
            if (open) CompositionLocalProvider(LocalLifecycleOwner provides owner,
                LocalUiSecurityManager provides f.security,
                LocalDensity provides Density(LocalDensity.current.density, if (largeDark) 1.5f else 1f)) {
                MonicaTheme(darkTheme = largeDark) {
                    val vaults by f.db.bitwardenVaultDao().getAllVaultsFlow().collectAsState(initial = emptyList())
                    val keepassId = takagi.ru.monica.keepass.KeePassPasswordNativeScope.from(filter)?.databaseId
                    val state = rememberKeePassListRead(keepassId, model, local)
                    val status = rememberDatabaseLockStatus(filter, vaults, state, f.security, model)
                    SideEffect { currentStatus = status; read = state }
                    Column {
                        val crumbs = listOf(PasswordQuickFolderBreadcrumb("synthetic", "Private path", filter, true))
                        if (vaultLayout) VaultV2QuickStatusBar(false, "Private path", "A", crumbs, filter,
                            null, null, null, {}, null, databaseLockStatus = status)
                        else PasswordQuickFolderBreadcrumbBanner(crumbs, filter, {},
                            databaseLockStatus = status,
                            bitwardenSyncState = QuickStatusBitwardenSyncState("Synthetic account", true))
                    }
                }
            }
        }
    }

    private fun assertLocked() {
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("database-unlock").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("database-unlock").assertIsDisplayed().assertHasClickAction()
        compose.onAllNodesWithText("Private path", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("Synthetic account", substring = true).assertCountEquals(0)
    }
    private fun unlock(password: String) {
        compose.onNode(hasSetTextAction()).performTextReplacement(password)
        compose.onNodeWithTag("delete_confirm").assertTextContains(context.getString(R.string.unlock))
            .apply { if (hasAnyAncestor(hasScrollAction()).matches(fetchSemanticsNode())) performScrollTo() }
            .assertIsDisplayed().performClick()
    }
    private fun shot(name: String, dialog: Boolean = false) {
        compose.waitForIdle()
        File(context.filesDir, name + ".png").outputStream().use {
            val bitmap = if (dialog) InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                else compose.onRoot().captureToImage().asAndroidBitmap()
            requireNotNull(bitmap).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun bitwardenPasswordListRejectsWrongPasswordThenUnlocks() = bitwarden(false)
    @Test fun bitwardenVaultLayoutSupportsLargeDarkTextAndUnlocks() = bitwarden(true)
    private fun bitwarden(vaultLayout: Boolean) = scenario { f, model, local, bw ->
        val id = requireNotNull(f.bitwarden().databaseId)
        val entry = PasswordEntry(title = f.prefix, username = "synthetic", website = "", password = f.security.encryptData("synthetic-secret"),bitwardenVaultId = id)
        val row = entry.copy(id = f.db.passwordEntryDao().insertPasswordEntry(entry))
        bw.forceLock(id)
        show(f,model,local,CategoryFilter.BitwardenFolderFilter("synthetic-folder", id),vaultLayout,vaultLayout)
        assertLocked();shot(if (vaultLayout) "locked-large-dark" else "locked-light")
        compose.onNodeWithText(context.getString(R.string.legacy_ui_database_locked)).performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { action ->
            val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            assertTrue(action(results));assertFalse(results.single().hasVisualOverflow)
        }
        compose.onNodeWithTag("database-unlock").performClick()
        compose.onNodeWithTag("database-unlock-dialog").assertIsDisplayed()
        unlock("wrong-synthetic")
        compose.waitUntil(10_000) { compose.onAllNodesWithText(context.getString(R.string.ime_unlock_error)).fetchSemanticsNodes().isNotEmpty() }
        assertFalse(bw.isVaultUnlocked(id))
        unlock("Synthetic transfer fixture password")
        compose.waitUntil(10_000) { currentStatus == null }
        compose.onNodeWithTag("database-locked-status").assertDoesNotExist()
        assertTrue(bw.isVaultUnlocked(id));assertFalse(requireNotNull(f.db.bitwardenVaultDao().getVaultById(id)).isLocked)
        assertEquals(row,f.db.passwordEntryDao().getPasswordEntryById(row.id))
    }

    @Test fun cancelLeavesVaultLockedAndAllBitwardenFiltersShowAction() = scenario { f, model, local, bw ->
        val id = requireNotNull(f.bitwarden().databaseId);bw.forceLock(id)
        show(f,model,local,CategoryFilter.BitwardenVault(id))
        for (selection in listOf(CategoryFilter.BitwardenVault(id),CategoryFilter.BitwardenVaultStarred(id),
            CategoryFilter.BitwardenVaultUncategorized(id),CategoryFilter.BitwardenFolderFilter("synthetic",id))) {
            compose.runOnIdle { filter = selection }
            assertLocked();compose.onNodeWithTag("database-unlock").performClick()
            compose.onNodeWithText(context.getString(R.string.cancel)).performClick()
            compose.onNodeWithTag("database-unlock-dialog").assertDoesNotExist()
            assertFalse(bw.isVaultUnlocked(id))
        }
    }

    @Test fun switchingVaultDuringPendingUnlockCannotUnlockEitherAccount() = canceledPending(false)
    @Test fun backgroundDuringPendingUnlockCannotPublishSession() = canceledPending(true)
    private fun canceledPending(background: Boolean) = scenario { f, model, local, bw ->
        val id = requireNotNull(f.bitwarden().databaseId);bw.forceLock(id)
        val other = requireNotNull(f.bitwarden().databaseId);bw.forceLock(other)
        show(f,model,local,CategoryFilter.BitwardenVault(id))
        assertLocked();compose.onNodeWithTag("database-unlock").performClick()
        coroutineScope {
            val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
            val blocker=launch(Dispatchers.IO) { f.db.withTransaction { entered.complete(Unit);release.await() } }
            try {
                entered.await();unlock("Synthetic transfer fixture password")
                compose.runOnIdle {
                    if (background) owner.registry.currentState=Lifecycle.State.CREATED
                    else filter=CategoryFilter.BitwardenVault(other)
                }
                compose.onNodeWithTag("database-unlock-dialog").assertDoesNotExist()
            } finally { release.complete(Unit);blocker.join() }
        }
        compose.waitForIdle()
        // A following transaction drains queued reads/publications; canceled work cannot grant later.
        f.db.withTransaction {
            assertTrue(requireNotNull(f.db.bitwardenVaultDao().getVaultById(id)).isLocked)
            assertTrue(requireNotNull(f.db.bitwardenVaultDao().getVaultById(other)).isLocked)
        }
        assertFalse(bw.isVaultUnlocked(id));assertFalse(bw.isVaultUnlocked(other))
    }

    @Test fun keepassUsesExistingVerificationAndReadsOriginalFile() = scenario { f, model, local, _ ->
        val id=requireNotNull(f.keepass().databaseId)
        show(f,model,local,CategoryFilter.KeePassDatabase(id))
        compose.waitUntil(20_000) { read?.snapshot != null }
        val before=f.keepassEntries(id)
        compose.runOnIdle { local.lockKeePassDatabase(id) }
        assertLocked();compose.onNodeWithTag("database-unlock").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement(master)
        compose.onAllNodesWithText(context.getString(R.string.kp_list_unlock)).filter(hasClickAction()).onLast().performClick()
        compose.waitUntil(20_000) { currentStatus==null && read?.snapshot!=null }
        assertEquals(before,f.keepassEntries(id))
    }

    @Test fun monicaApplicationLockShowsVerificationAndCancelKeepsLocked() = applicationLock(false)
    @Test fun mdbxApplicationLockUsesMonicaVerificationWithoutDatabaseChanges() = applicationLock(true)
    private fun applicationLock(mdbx: Boolean) = scenario { f, model, local, _ ->
        val id=if (mdbx) requireNotNull(f.mdbx().databaseId) else null
        val before=id?.let { f.db.localMdbxDatabaseDao().getDatabaseById(it) }
        SessionManager.markLocked()
        show(f,model,local,if(id!=null)CategoryFilter.MdbxDatabase(id) else CategoryFilter.Local)
        assertLocked();compose.onNodeWithTag("database-unlock").performClick()
        compose.onNodeWithText(context.getString(R.string.cancel)).performClick()
        assertFalse(SessionManager.isUnlocked.value)
        compose.onNodeWithTag("database-unlock").performClick();unlock(master)
        compose.waitUntil(10_000) { currentStatus==null && SessionManager.isUnlocked.value }
        if(id!=null)assertEquals(before,f.db.localMdbxDatabaseDao().getDatabaseById(id))
    }

    @Test fun realPasswordListShowsLockEvenWhenBreadcrumbSettingIsOff() = realEntry(false)
    @Test fun realVaultPaneUnlocksAndRelocksWithoutReopeningDialog() = realEntry(true)

    private fun realEntry(vaultLayout: Boolean) = scenario { f, model, local, bw ->
        val settings = takagi.ru.monica.utils.SettingsManager(context)
        val previous = settings.exportPageAdjustmentSettings()
        val previousFilter = settings.categoryFilterStateFlow("vault_v2").first()
        val models = mutableListOf<ViewModel>()
        fun <T : ViewModel> keep(vm: T): T = vm.also { models += it }
        val strings = takagi.ru.monica.utils.AppLocaleStringResolver(context)
        val encryptor = takagi.ru.monica.security.SensitiveValueEncryptor { f.security.encryptData(it) }
        try {
            settings.updatePasswordListQuickFolderPathBannerEnabled(false)
            val id = requireNotNull(f.bitwarden().databaseId)
            bw.forceLock(id)
            val settingsModel = keep(SettingsViewModel(settings))
            val totp = keep(TotpViewModel(f.secureItems, f.passwords, strings = strings, sensitiveValueEncryptor = encryptor))
            val cards = keep(BankCardViewModel(f.secureItems, strings = strings, sensitiveValueEncryptor = encryptor))
            val documents = keep(DocumentViewModel(f.secureItems, strings = strings, sensitiveValueEncryptor = encryptor))
            val addresses = keep(BillingAddressViewModel(f.secureItems))
            val notes = keep(NoteViewModel(f.secureItems, strings = strings))
            val passkeys = keep(PasskeyViewModel(f.passkeys, strings = strings))
            compose.runOnUiThread {
                owner.registry.currentState = Lifecycle.State.RESUMED
                model.restoreAuthenticatedUiState()
                model.setCategoryFilter(CategoryFilter.BitwardenVault(id))
            }
            compose.setContent {
                if (open) CompositionLocalProvider(LocalLifecycleOwner provides owner, LocalUiSecurityManager provides f.security) {
                    MonicaTheme {
                        val vaults by f.db.bitwardenVaultDao().getAllVaultsFlow().collectAsState(initial = emptyList())
                        if (vaultLayout) {
                            val state = rememberVaultV2PaneState(remember { VaultV2RetainedState() })
                            LaunchedEffect(id) { state.updateStorageFilter("bitwarden_vault", id) }
                            VaultV2Pane(model, totp, cards, documents, addresses, notes, passkeys,
                                keepassDatabases = emptyList(), mdbxDatabases = emptyList(), bitwardenVaults = vaults,
                                localKeePassViewModel = local, settingsViewModel = settingsModel, state = state,
                                onOpenPassword = {}, onOpenTotp = {}, onOpenBankCard = {}, onOpenDocument = {},
                                onOpenBillingAddress = {}, onOpenNote = {}, onOpenPasskey = {}, onOpenMdbxCommitHistory = {},
                                onOpenTrashPage = {}, onOpenArchivePage = {}, onOpenCommonAccountTemplates = {},
                                appSettings = takagi.ru.monica.data.AppSettings(vaultOverviewEnabled = false),
                                securityManager = f.security, biometricEnabled = false, modifier = Modifier.fillMaxSize())
                        } else Column(Modifier.fillMaxSize()) {
                            PasswordListContent(viewModel = model, settingsViewModel = settingsModel, securityManager = f.security,
                                keepassDatabases = emptyList(), mdbxDatabases = emptyList(), bitwardenVaults = vaults,
                                localKeePassViewModel = local, stackCardMode = StackCardMode.ALWAYS_EXPANDED,
                                onRenameCategory = {}, onDeleteCategory = {}, onPasswordClick = {},
                                onSelectionModeChange = { _, _, _, _, _, _, _, _ -> })
                        }
                    }
                }
            }
            assertLocked()
            shot(if (vaultLayout) "real-vault-locked" else "real-password-locked")
            compose.onNodeWithTag("database-unlock").performClick()
            compose.onNodeWithTag("database-unlock-dialog").assertIsDisplayed()
            shot(if (vaultLayout) "real-vault-dialog" else "real-password-dialog", dialog = true)
            unlock("Synthetic transfer fixture password")
            compose.waitUntil(15_000) { bw.isVaultUnlocked(id) && compose.onAllNodesWithTag("database-locked-status").fetchSemanticsNodes().isEmpty() }
            bw.forceLock(id)
            assertLocked()
            compose.onNodeWithTag("database-unlock-dialog").assertDoesNotExist()
        } finally {
            compose.runOnIdle { open = false }
            models.forEach { it.viewModelScope.cancel() }
            settings.importPageAdjustmentSettings(previous)
            settings.updateCategoryFilterState("vault_v2", previousFilter)
        }
    }
}
