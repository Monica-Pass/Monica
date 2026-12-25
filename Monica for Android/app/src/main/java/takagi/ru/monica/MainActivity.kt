package takagi.ru.monica

import takagi.ru.monica.data.dockLayout
import takagi.ru.monica.data.DockEntry

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavOptionsBuilder
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.CancellationException
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.utils.LocaleHelper

import takagi.ru.monica.navigation.nearbySyncDestinations

import takagi.ru.monica.utils.AppLocaleStringResolver

import takagi.ru.monica.R
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import takagi.ru.monica.ui.navigation.slideInFromRight
import takagi.ru.monica.ui.navigation.parallaxExitToLeft
import takagi.ru.monica.ui.navigation.parallaxEnterFromLeft
import takagi.ru.monica.ui.navigation.slideOutToRight
import takagi.ru.monica.ui.navigation.easyNotesScreenEnter
import takagi.ru.monica.ui.navigation.easyNotesScreenExit
import takagi.ru.monica.ui.screens.passwordDetailWasSaved
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import takagi.ru.monica.navigation.monicaDestination as composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import takagi.ru.monica.navigation.addRetiredFeatureDestinations
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.data.PasswordHistoryManager
import takagi.ru.monica.data.ThemeMode
import takagi.ru.monica.data.ColorScheme
import takagi.ru.monica.data.model.LOGIN_TYPE_BARCODE
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.data.model.isBarcodeEntry
import takagi.ru.monica.data.model.isSshKeyEntry
import takagi.ru.monica.external.ExternalTotpImportController
import takagi.ru.monica.external.ExternalTotpImportRequest
import takagi.ru.monica.keepass.KeePassNativeResolvedRoute
import takagi.ru.monica.ui.components.navigateEntryTemplate
import takagi.ru.monica.navigation.Screen
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.PasskeyRepository
import takagi.ru.monica.repository.MdbxRepository
import takagi.ru.monica.repository.MdbxRepositoryFactory
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SensitiveFieldMigrationManager
import takagi.ru.monica.security.lock.MainAppAccessState
import takagi.ru.monica.security.lock.MainAppLockPolicy
import takagi.ru.monica.perf.PowerSaveModeController
import takagi.ru.monica.ui.SimpleMainScreen
import takagi.ru.monica.ui.screens.AddEditBankCardScreen
import takagi.ru.monica.ui.screens.AddEditBillingAddressScreen
import takagi.ru.monica.ui.screens.AddEditDocumentScreen
import takagi.ru.monica.ui.screens.AddEditPasswordScreen
import takagi.ru.monica.ui.screens.AddEditSendScreen
import takagi.ru.monica.ui.screens.AddEditTotpScreen
import takagi.ru.monica.ui.screens.AutofillBlockedFieldsScreen
import takagi.ru.monica.ui.screens.AutofillSaveBlockedTargetsScreen
import takagi.ru.monica.ui.screens.AutofillSettingsV2Screen
import takagi.ru.monica.ui.screens.BankCardDetailScreen
import takagi.ru.monica.ui.screens.BillingAddressDetailScreen
import takagi.ru.monica.ui.screens.BottomNavSettingsScreen
import takagi.ru.monica.ui.screens.ChangePasswordScreen
import takagi.ru.monica.ui.screens.DocumentDetailScreen
import takagi.ru.monica.ui.screens.ExportDataScreen
import takagi.ru.monica.ui.screens.ForgotPasswordScreen
import takagi.ru.monica.ui.screens.ImportDataScreen
import takagi.ru.monica.ui.screens.LoginScreen
import takagi.ru.monica.ui.screens.MasterPasswordLockingSettingsScreen
import takagi.ru.monica.ui.screens.QrScannerScreen
import takagi.ru.monica.ui.screens.QuickSetupScreen
import takagi.ru.monica.ui.screens.ResetPasswordScreen
import takagi.ru.monica.ui.screens.SecurityAnalysisScreen
import takagi.ru.monica.ui.screens.SecurityQuestionsSetupScreen
import takagi.ru.monica.ui.screens.SecurityQuestionsVerificationScreen
import takagi.ru.monica.ui.screens.SettingsScreen
import takagi.ru.monica.ui.screens.PermissionManagementScreen
import takagi.ru.monica.ui.screens.MonicaPlusScreen
import takagi.ru.monica.ui.screens.PaymentScreen
import takagi.ru.monica.ui.screens.SupportAuthorScreen
import takagi.ru.monica.ui.screens.OneDriveBackupScreen
import takagi.ru.monica.ui.screens.GoogleDriveBackupScreen
import takagi.ru.monica.ui.screens.WebDavBackupScreen
import takagi.ru.monica.ui.screens.MdbxManagerScreen
import takagi.ru.monica.ui.screens.MdbxManagerInitialPage
import takagi.ru.monica.ui.screens.MdbxLocalCreateScreen
import takagi.ru.monica.ui.screens.MdbxLocalOpenScreen
import takagi.ru.monica.ui.screens.MdbxOneDriveCreateScreen
import takagi.ru.monica.ui.screens.MdbxOneDriveOpenScreen
import takagi.ru.monica.ui.screens.MdbxWebDavCreateScreen
import takagi.ru.monica.ui.screens.MdbxWebDavOpenScreen
import takagi.ru.monica.ui.screens.KeePassKdbxViewModel
import takagi.ru.monica.ui.screens.rememberScreenStrings
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.ui.scale.ProvideMonicaInterfaceScale
import takagi.ru.monica.steam.ui.SteamQrScannerScreen
import takagi.ru.monica.viewmodel.BankCardViewModel
import takagi.ru.monica.viewmodel.BillingAddressViewModel
import takagi.ru.monica.viewmodel.DocumentViewModel
import takagi.ru.monica.viewmodel.GeneratorViewModel
import takagi.ru.monica.viewmodel.PasswordViewModel
import takagi.ru.monica.viewmodel.SecurityAnalysisViewModel
import takagi.ru.monica.viewmodel.SettingsViewModel
import takagi.ru.monica.viewmodel.TotpCategoryFilter
import takagi.ru.monica.viewmodel.CategoryFilter
import takagi.ru.monica.viewmodel.TotpViewModel
import androidx.compose.foundation.isSystemInDarkTheme
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.utils.ScreenshotProtection
import takagi.ru.monica.ui.base.BaseMonicaActivity
import takagi.ru.monica.security.SessionManager
import androidx.compose.runtime.collectAsState
import takagi.ru.monica.security.lock.DocumentPickerActivity
import takagi.ru.monica.security.lock.DocumentPickerReturn
import takagi.ru.monica.security.lock.hasVerifiedPickerReturn
import takagi.ru.monica.util.FileOperationHelper
import takagi.ru.monica.util.PhotoPickerHelper
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.utils.AutoBackupManager

private val PLUS_ONLY_COLOR_SCHEMES = setOf(
    ColorScheme.WATER_LILIES,
    ColorScheme.IMPRESSION_SUNRISE,
    ColorScheme.JAPANESE_BRIDGE,
    ColorScheme.HAYSTACKS,
    ColorScheme.ROUEN_CATHEDRAL,
    ColorScheme.PARLIAMENT_FOG,
    ColorScheme.CATPPUCCIN_LATTE,
    ColorScheme.CATPPUCCIN_FRAPPE,
    ColorScheme.CATPPUCCIN_MACCHIATO,
    ColorScheme.CATPPUCCIN_MOCHA,
)

private fun effectiveColorSchemeForPlusAccess(settings: AppSettings): ColorScheme {
    return if (!settings.isPlusActivated && settings.colorScheme in PLUS_ONLY_COLOR_SCHEMES) {
        ColorScheme.DEFAULT
    } else {
        settings.colorScheme
    }
}

private data class PendingAddStorageDefaults(
    val categoryId: Long? = null,
    val keepassDatabaseId: Long? = null,
    val keepassGroupPath: String? = null,
    val mdbxDatabaseId: Long? = null,
    val mdbxFolderId: String? = null,
    val bitwardenVaultId: Long? = null,
    val bitwardenFolderId: String? = null,
    val explicit: Boolean = false,
) : java.io.Serializable

private fun nativeTokenCreateRoute(filter: CategoryFilter): String = when (filter) {
    is CategoryFilter.MdbxDatabase -> Screen.AddEditApiToken.createRoute(filter.databaseId)
    is CategoryFilter.MdbxFolderFilter -> Screen.AddEditApiToken.createRoute(filter.databaseId, folderId = filter.folderId)
    else -> Screen.AddEditApiToken.createRoute()
}

private data class PendingSendDraft(
    val title: String? = null,
    val text: String? = null,
    val notes: String? = null
)

private const val KEY_PENDING_ADD_EXPLICIT = "pending_add_explicit"
private const val KEY_PENDING_ADD_CATEGORY_ID = "pending_add_category_id"
private const val KEY_PENDING_ADD_KEEPASS_DATABASE_ID = "pending_add_keepass_database_id"
private const val KEY_PENDING_ADD_KEEPASS_GROUP_PATH = "pending_add_keepass_group_path"
private const val KEY_PENDING_ADD_MDBX_DATABASE_ID = "pending_add_mdbx_database_id"
private const val KEY_PENDING_ADD_MDBX_FOLDER_ID = "pending_add_mdbx_folder_id"
private const val KEY_PENDING_ADD_BITWARDEN_VAULT_ID = "pending_add_bitwarden_vault_id"
private const val KEY_PENDING_ADD_BITWARDEN_FOLDER_ID = "pending_add_bitwarden_folder_id"
private const val KEY_PENDING_SEND_TITLE = "pending_send_title"
private const val KEY_PENDING_SEND_TEXT = "pending_send_text"
private const val KEY_PENDING_SEND_NOTES = "pending_send_notes"

private fun PendingAddStorageDefaults.hasAnyValue(): Boolean {
    return explicit || categoryId != null ||
        keepassDatabaseId != null ||
        !keepassGroupPath.isNullOrBlank() ||
        mdbxDatabaseId != null ||
        !mdbxFolderId.isNullOrBlank() ||
        bitwardenVaultId != null ||
        !bitwardenFolderId.isNullOrBlank()
}

private fun PendingSendDraft.hasAnyValue(): Boolean {
    return !title.isNullOrBlank() ||
        !text.isNullOrBlank() ||
        !notes.isNullOrBlank()
}

@Composable
private fun rememberInitialAddStorage(vararg inputs: Any?, consume: () -> PendingAddStorageDefaults?): PendingAddStorageDefaults? =
    rememberSaveable(*inputs) { consume() ?: PendingAddStorageDefaults() }.takeIf { it.hasAnyValue() }

private fun SavedStateHandle.clearPendingAddStorageDefaults() {
    remove<Boolean>(KEY_PENDING_ADD_EXPLICIT)
    remove<Long>(KEY_PENDING_ADD_CATEGORY_ID)
    remove<Long>(KEY_PENDING_ADD_KEEPASS_DATABASE_ID)
    remove<String>(KEY_PENDING_ADD_KEEPASS_GROUP_PATH)
    remove<Long>(KEY_PENDING_ADD_MDBX_DATABASE_ID)
    remove<String>(KEY_PENDING_ADD_MDBX_FOLDER_ID)
    remove<Long>(KEY_PENDING_ADD_BITWARDEN_VAULT_ID)
    remove<String>(KEY_PENDING_ADD_BITWARDEN_FOLDER_ID)
}

private fun SavedStateHandle.clearPendingSendDraft() {
    remove<String>(KEY_PENDING_SEND_TITLE)
    remove<String>(KEY_PENDING_SEND_TEXT)
    remove<String>(KEY_PENDING_SEND_NOTES)
}

private fun SavedStateHandle.setPendingAddStorageDefaults(defaults: PendingAddStorageDefaults?) {
    if (defaults == null || !defaults.hasAnyValue()) {
        clearPendingAddStorageDefaults()
        return
    }

    set(KEY_PENDING_ADD_EXPLICIT, defaults.explicit)
    if (defaults.categoryId != null) {
        set(KEY_PENDING_ADD_CATEGORY_ID, defaults.categoryId)
    } else {
        remove<Long>(KEY_PENDING_ADD_CATEGORY_ID)
    }
    if (defaults.keepassDatabaseId != null) {
        set(KEY_PENDING_ADD_KEEPASS_DATABASE_ID, defaults.keepassDatabaseId)
    } else {
        remove<Long>(KEY_PENDING_ADD_KEEPASS_DATABASE_ID)
    }
    val keepassGroupPath = defaults.keepassGroupPath?.takeIf { it.isNotBlank() }
    if (keepassGroupPath != null) {
        set(KEY_PENDING_ADD_KEEPASS_GROUP_PATH, keepassGroupPath)
    } else {
        remove<String>(KEY_PENDING_ADD_KEEPASS_GROUP_PATH)
    }
    if (defaults.mdbxDatabaseId != null) {
        set(KEY_PENDING_ADD_MDBX_DATABASE_ID, defaults.mdbxDatabaseId)
    } else {
        remove<Long>(KEY_PENDING_ADD_MDBX_DATABASE_ID)
    }
    val mdbxFolderId = defaults.mdbxFolderId?.takeIf { it.isNotBlank() }
    if (mdbxFolderId != null) {
        set(KEY_PENDING_ADD_MDBX_FOLDER_ID, mdbxFolderId)
    } else {
        remove<String>(KEY_PENDING_ADD_MDBX_FOLDER_ID)
    }
    if (defaults.bitwardenVaultId != null) {
        set(KEY_PENDING_ADD_BITWARDEN_VAULT_ID, defaults.bitwardenVaultId)
    } else {
        remove<Long>(KEY_PENDING_ADD_BITWARDEN_VAULT_ID)
    }
    val bitwardenFolderId = defaults.bitwardenFolderId?.takeIf { it.isNotBlank() }
    if (bitwardenFolderId != null) {
        set(KEY_PENDING_ADD_BITWARDEN_FOLDER_ID, bitwardenFolderId)
    } else {
        remove<String>(KEY_PENDING_ADD_BITWARDEN_FOLDER_ID)
    }
}

private fun SavedStateHandle.setPendingSendDraft(draft: PendingSendDraft?) {
    if (draft == null || !draft.hasAnyValue()) {
        clearPendingSendDraft()
        return
    }

    val title = draft.title?.takeIf { it.isNotBlank() }
    if (title != null) {
        set(KEY_PENDING_SEND_TITLE, title)
    } else {
        remove<String>(KEY_PENDING_SEND_TITLE)
    }
    val text = draft.text?.takeIf { it.isNotBlank() }
    if (text != null) {
        set(KEY_PENDING_SEND_TEXT, text)
    } else {
        remove<String>(KEY_PENDING_SEND_TEXT)
    }
    val notes = draft.notes?.takeIf { it.isNotBlank() }
    if (notes != null) {
        set(KEY_PENDING_SEND_NOTES, notes)
    } else {
        remove<String>(KEY_PENDING_SEND_NOTES)
    }
}

private fun SavedStateHandle.consumePendingAddStorageDefaults(): PendingAddStorageDefaults? {
    val defaults = PendingAddStorageDefaults(
        categoryId = get<Long>(KEY_PENDING_ADD_CATEGORY_ID),
        keepassDatabaseId = get<Long>(KEY_PENDING_ADD_KEEPASS_DATABASE_ID),
        keepassGroupPath = get<String>(KEY_PENDING_ADD_KEEPASS_GROUP_PATH)?.takeIf { it.isNotBlank() },
        mdbxDatabaseId = get<Long>(KEY_PENDING_ADD_MDBX_DATABASE_ID),
        mdbxFolderId = get<String>(KEY_PENDING_ADD_MDBX_FOLDER_ID)?.takeIf { it.isNotBlank() },
        bitwardenVaultId = get<Long>(KEY_PENDING_ADD_BITWARDEN_VAULT_ID),
        bitwardenFolderId = get<String>(KEY_PENDING_ADD_BITWARDEN_FOLDER_ID)?.takeIf { it.isNotBlank() },
        explicit = get<Boolean>(KEY_PENDING_ADD_EXPLICIT) ?: false
    )
    clearPendingAddStorageDefaults()
    return defaults.takeIf { it.hasAnyValue() }
}

private fun SavedStateHandle.consumePendingSendDraft(): PendingSendDraft? {
    val draft = PendingSendDraft(
        title = get<String>(KEY_PENDING_SEND_TITLE)?.takeIf { it.isNotBlank() },
        text = get<String>(KEY_PENDING_SEND_TEXT)?.takeIf { it.isNotBlank() },
        notes = get<String>(KEY_PENDING_SEND_NOTES)?.takeIf { it.isNotBlank() }
    )
    clearPendingSendDraft()
    return draft.takeIf { it.hasAnyValue() }
}

@Composable
private fun AnimatedContentScope.AddEditRouteContent(
    content: @Composable () -> Unit
) {
    // The NavHost already animates this destination. Compose the editor immediately
    // instead of waiting for a second visibility state and restarting its entrance.
    androidx.compose.runtime.CompositionLocalProvider(
        takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
    ) {
        content()
    }
}

class MainActivity : BaseMonicaActivity() {
    private var pickerReturn: DocumentPickerReturn? = null
    internal fun hasVerifiedPickerReturn() = pickerReturn?.verified(this) == true

    override fun shouldEnforceSharedSessionLock() = !hasVerifiedPickerReturn()

    @Deprecated("Also intercept legacy import and ActivityResultRegistry document requests")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        if (requestCode < 0 || cachedSettings?.autoLockMinutes != 0 ||
            cachedSettings?.disablePasswordVerification != false || !SessionManager.isUnlocked.value ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || !DocumentPickerReturn.isDocumentPicker(intent)) {
            super.startActivityForResult(intent, requestCode, options)
            return
        }
        val ticket = DocumentPickerReturn.begin(this, requestCode, intent)
        pickerReturn = ticket
        val launcher = activityResultRegistry.register(ticket.id, androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
            if (pickerReturn === ticket && ticket.current(this)) ticket.result = it
        }
        ticket.unregister = launcher::unregister
        try {
            launcher.launch(Intent(this, DocumentPickerActivity::class.java).putExtra(DocumentPickerReturn.TOKEN, ticket.id))
        } catch (error: RuntimeException) {
            ticket.close()
            throw error
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        val ticket = pickerReturn ?: return
        val result = ticket.result.takeIf { ticket.verified(this) }
        pickerReturn = null
        ticket.close()
        if (result != null) onActivityResult(ticket.requestCode, result.resultCode, result.data)
    }

    private var secureStartupReady = false
    private var nfcCardEntry: takagi.ru.monica.nfc.card.NfcCardEntryController? = null
    private lateinit var permissionLauncher: ActivityResultLauncher<String>
    private val externalTotpImportController = ExternalTotpImportController()

    companion object {
        private const val TAG = "MainActivity"
        private const val AUTO_BACKUP_PREFS_NAME = "webdav_config"
        private const val KEY_AUTO_BACKUP_ENABLED = "auto_backup_enabled"
        private const val KEY_LAST_BACKUP_TIME = "last_backup_time"
        private const val AUTO_BACKUP_INIT_DELAY_MS = 1500L
        private const val AUTO_BACKUP_INTERVAL_HOURS = 12L
    }

    // attachBaseContext 已由 BaseMonicaActivity 统一处理（语言、超时保护）

    override fun onStart() {
        super.onStart()
        takagi.ru.monica.repository.Mdbx2NativeReadSessions.updateForeground(true)
        if (secureStartupReady) takagi.ru.monica.autofill_ng.protection.AutofillProtection.restoreIfEnabled(this)
    }

    override fun onDestroy() {
        pickerReturn?.close()
        takagi.ru.monica.security.MainTaskSessionGuard.onMainTaskDestroyed(this)
        super.onDestroy()
    }

    override fun onStop() {
        super.onStop()
        takagi.ru.monica.repository.Mdbx2NativeReadSessions.updateForeground(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        takagi.ru.monica.security.MainTaskSessionGuard.onMainTaskCreated(this)
        super.onCreate(savedInstanceState) // BaseMonicaActivity 已调用 enableEdgeToEdge()
        nfcCardEntry = takagi.ru.monica.nfc.card.NfcCardEntryController(this)
        nfcCardEntry?.receive(intent)
        takagi.ru.monica.security.RuntimeDiagnostics.mainActivityCreated()
        handleExternalTotpIntent(intent)
        takagi.ru.monica.transfer.DataTaskNavigation.receive(this, intent)
        takagi.ru.monica.notifications.LoginRequestNotifications.receive(intent)

        // 注意：enableEdgeToEdge() 已在基类调用，这里不再重复

        // Keep the existing splash while secure storage opens off the UI thread.
        var startupPending = true
        splash.setKeepOnScreenCondition { startupPending }
        lifecycleScope.launch {
            val startup = takagi.ru.monica.security.SecureStorageStartup.prepareWithRetry(this@MainActivity)
            startupPending = false
            completeSecureStartup(startup)
        }
    }

    private fun completeSecureStartup(startup: takagi.ru.monica.security.SecureStartupResult) {
        val securityManager = when (startup) {
            is takagi.ru.monica.security.SecureStartupResult.Ready -> startup.manager
            is takagi.ru.monica.security.SecureStartupResult.Blocked -> {
                Log.w(TAG, "Secure storage startup blocked: ${startup.failure.reason}")
                val diagnostic = takagi.ru.monica.security.SecureStorageStartup.diagnostic(startup.failure, startup.attempts, startup.recoveryMaterial)
                // Availability was checked inside the bounded worker. A late provider call may
                // still hold the recovery lock; never reacquire it on the UI thread after timeout.
                val canRecover = startup.recoveryAvailable
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                setContent {
                    takagi.ru.monica.ui.theme.MonicaTheme {
                        takagi.ru.monica.ui.screens.SecureStorageRecoveryScreen(
                            failureReason = startup.failure.reason,
                            recoveryMaterial = startup.recoveryMaterial,
                            onRetry = { recreate() },
                            onCopyDiagnostic = {
                                getSystemService(android.content.ClipboardManager::class.java)
                                    .setPrimaryClip(android.content.ClipData.newPlainText("Monica diagnostic", diagnostic))
                            },
                            onExit = { finish() },
                            onRecoverWithoutKeystore = if (canRecover) { password ->
                                val recovered = takagi.ru.monica.security.ConfirmedStorageRecovery.recover(
                                    this@MainActivity, password, withoutKeystore = true)
                                if (recovered) withContext(Dispatchers.Main.immediate) { recreate() }
                                recovered
                            } else null,
                            onRecover = if (canRecover) { password ->
                                val recovered = takagi.ru.monica.security.ConfirmedStorageRecovery.recover(this@MainActivity, password)
                                if (recovered) withContext(Dispatchers.Main.immediate) { recreate() }
                                recovered
                            } else null
                        )
                    }
                }
                return
            }
        }
        secureStartupReady = true
        // Async initialization may finish after onStart has already run.
        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            takagi.ru.monica.autofill_ng.protection.AutofillProtection.restoreIfEnabled(this)
        }
        val database = PasswordDatabase.getDatabase(this)
        val mdbxRepository: MdbxRepository = MdbxRepositoryFactory.create(
            context = applicationContext,
            database = database,
            securityManager = securityManager
        )
        val repository = PasswordRepository(
            database.passwordEntryDao(), 
            database.categoryDao(),
            database.bitwardenFolderDao(),
            database.secureItemDao(),
            database.passkeyDao(),
            database.passwordArchiveSyncMetaDao(),
            database.passwordHistoryDao(),
            mdbxRepository = mdbxRepository
        )
        val secureItemRepository = takagi.ru.monica.repository.SecureItemRepository(
            database.secureItemDao(),
            mdbxRepository,
            securityManager::decryptDataIfMonicaCiphertext,
            takagi.ru.monica.attachments.repository.AttachmentRepository(database.attachmentDao())
        )
        val settingsManager = SettingsManager(this)

        // Initialize auto backup if enabled (deferred to reduce cold-start contention)
        initializeAutoBackupDeferred()

        // Notification Validator is temporarily disabled for stability.
        lifecycleScope.launch {
            settingsManager.resetNotificationValidator()
            val intent = Intent(this@MainActivity, takagi.ru.monica.service.NotificationValidatorService::class.java)
            stopService(intent)
        }

        setContent {
            takagi.ru.monica.ui.SecureStoreGenerationGate(securityManager, onReload = {
                // Activity recreation otherwise retains ViewModels holding retired credentials.
                viewModelStore.clear()
                recreate()
            }) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.nfc.card.LocalNfcCardEntry provides nfcCardEntry
            ) {
            takagi.ru.monica.ui.components.DialogBackdropHost {
                MonicaApp(
                    repository = repository,
                    secureItemRepository = secureItemRepository,
                    securityManager = securityManager,
                    settingsManager = settingsManager,
                    database = database,
                    mdbxRepository = mdbxRepository,
                    externalTotpImportController = externalTotpImportController
                )
            }
            }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        nfcCardEntry?.focus(hasFocus)
    }

    override fun onNewIntent(intent: Intent) {
        pickerReturn?.close()
        super.onNewIntent(intent)
        nfcCardEntry?.receive(intent)
        handleExternalTotpIntent(intent)
        takagi.ru.monica.transfer.DataTaskNavigation.receive(this, intent)
        takagi.ru.monica.notifications.LoginRequestNotifications.receive(intent)
    }

    private fun handleExternalTotpIntent(incomingIntent: Intent?) {
        if (!ExternalTotpImportController.isExternalOtpAuthIntent(incomingIntent)) return
        val accepted = externalTotpImportController.offer(incomingIntent)
        incomingIntent?.data = null
        if (!accepted) {
            Toast.makeText(this, getString(R.string.qr_invalid_authenticator), Toast.LENGTH_SHORT).show()
        }
    }
    
    /**
     * 初始化自动备份
     * 检查是否需要执行备份(每天首次打开时,如果距离上次备份超过24小时)
     */
    private fun initializeAutoBackupDeferred() {
        lifecycleScope.launch(Dispatchers.Default) {
            try {
                delay(AUTO_BACKUP_INIT_DELAY_MS)
                val prefs = getSharedPreferences(AUTO_BACKUP_PREFS_NAME, Context.MODE_PRIVATE)
                val autoBackupEnabled = prefs.getBoolean(KEY_AUTO_BACKUP_ENABLED, false)
                if (!autoBackupEnabled) return@launch

                val lastBackupTime = prefs.getLong(KEY_LAST_BACKUP_TIME, 0L)
                val currentTime = System.currentTimeMillis()
                if (shouldTriggerAutoBackup(lastBackupTime, currentTime)) {
                    Log.d(TAG, "Auto backup needed, triggering backup...")
                    AutoBackupManager(this@MainActivity).triggerBackupNow()
                } else {
                    Log.d(TAG, "Auto backup not needed")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Auto backup init skipped: ${e.message}")
            }
        }
    }

    private fun shouldTriggerAutoBackup(lastBackupTime: Long, currentTime: Long): Boolean {
        if (lastBackupTime == 0L) return true

        val calendar = java.util.Calendar.getInstance()
        calendar.timeInMillis = lastBackupTime
        val lastBackupDay = calendar.get(java.util.Calendar.DAY_OF_YEAR)
        val lastBackupYear = calendar.get(java.util.Calendar.YEAR)

        calendar.timeInMillis = currentTime
        val currentDay = calendar.get(java.util.Calendar.DAY_OF_YEAR)
        val currentYear = calendar.get(java.util.Calendar.YEAR)

        val isNewDay = (currentYear > lastBackupYear) ||
            (currentYear == lastBackupYear && currentDay > lastBackupDay)
        if (isNewDay) return true

        val hoursSinceLastBackup = (currentTime - lastBackupTime) / (1000 * 60 * 60)
        return hoursSinceLastBackup >= AUTO_BACKUP_INTERVAL_HOURS
    }

    // enableEdgeToEdge() 已由 BaseMonicaActivity 统一处理

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        
        // 处理照片选择器的权限请求结果
        if (PhotoPickerHelper.handlePermissionResult(requestCode, permissions, grantResults)) return
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        // 处理文件导出/导入结果
        FileOperationHelper.handleExportResult(requestCode, resultCode, data)
        FileOperationHelper.handleImportResult(requestCode, resultCode, data)

        // 处理照片选择结果
        if (PhotoPickerHelper.handleCameraResult(requestCode, resultCode, data)) return
        if (PhotoPickerHelper.handleGalleryResult(requestCode, resultCode, data)) return
    }
}

@Composable
fun MonicaApp(
    repository: PasswordRepository,
    secureItemRepository: takagi.ru.monica.repository.SecureItemRepository,
    securityManager: SecurityManager,
    settingsManager: SettingsManager,
    database: PasswordDatabase,
    mdbxRepository: MdbxRepository,
    externalTotpImportController: ExternalTotpImportController
) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val navController = rememberNavController()
    val pendingExternalTotpImport by externalTotpImportController.pendingRequest.collectAsState()

    // 创建权限共享 launcher
    var pendingSupportPermissionCallback by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val sharedSupportPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        pendingSupportPermissionCallback?.invoke(granted)
        pendingSupportPermissionCallback = null
    }

    val viewModel: PasswordViewModel = viewModel {
        val customFieldRepository = takagi.ru.monica.repository.CustomFieldRepository(database.customFieldDao())
        PasswordViewModel(
            repository,
            securityManager,
            secureItemRepository,
            customFieldRepository,
            navController.context,
            database.localKeePassDatabaseDao(),
            strings = AppLocaleStringResolver(context),
        )
    }
    val totpViewModel: takagi.ru.monica.viewmodel.TotpViewModel = viewModel {
        takagi.ru.monica.viewmodel.TotpViewModel(
            secureItemRepository,
            repository,
            navController.context,
            database.localKeePassDatabaseDao(),
            securityManager,
            strings = AppLocaleStringResolver(context),
        )
    }
    val bankCardViewModel: takagi.ru.monica.viewmodel.BankCardViewModel = viewModel {
        takagi.ru.monica.viewmodel.BankCardViewModel(
            secureItemRepository,
            navController.context,
            database.localKeePassDatabaseDao(),
            securityManager,
            strings = AppLocaleStringResolver(context),
        )
    }
    val documentViewModel: takagi.ru.monica.viewmodel.DocumentViewModel = viewModel {
        takagi.ru.monica.viewmodel.DocumentViewModel(
            secureItemRepository,
            navController.context,
            database.localKeePassDatabaseDao(),
            securityManager,
            strings = AppLocaleStringResolver(context),
        )
    }
    val billingAddressViewModel: BillingAddressViewModel = viewModel {
        BillingAddressViewModel(
            secureItemRepository,
            securityManager,
            navController.context.applicationContext
        )
    }
    val passwordHistoryManager = remember { PasswordHistoryManager(navController.context) }
    val generatorPreferencesManager = remember { takagi.ru.monica.data.GeneratorPreferencesManager(navController.context) }
    val settingsViewModel: SettingsViewModel = viewModel {
        SettingsViewModel(settingsManager, secureItemRepository)
    }
    val generatorViewModel: GeneratorViewModel = viewModel {
        GeneratorViewModel(generatorPreferencesManager)
    }
    val noteViewModel: takagi.ru.monica.viewmodel.NoteViewModel = viewModel {
        takagi.ru.monica.viewmodel.NoteViewModel(
            secureItemRepository,
            repository,
            navController.context,
            database.localKeePassDatabaseDao(),
            securityManager,
            strings = AppLocaleStringResolver(context),
        )
    }
    val bitwardenViewModel: takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel = viewModel(
        viewModelStoreOwner = activity
    )
    
    // Passkey 通行密钥
    val passkeyRepository = remember {
        takagi.ru.monica.repository.PasskeyRepository(
            database.passkeyDao(),
            mdbxRepository,
            context.applicationContext
        )
    }
    viewModel.monicaKeePassStore?.let(passkeyRepository::bindMonicaKeePassStore)
    val passkeyViewModel: takagi.ru.monica.viewmodel.PasskeyViewModel = viewModel {
        takagi.ru.monica.viewmodel.PasskeyViewModel(
            repository = passkeyRepository,
            context = navController.context,
            localKeePassDatabaseDao = database.localKeePassDatabaseDao(),
            securityManager = securityManager,
            strings = AppLocaleStringResolver(context),
        )
    }
    
    // KeePass KDBX 导出/导入
    val keePassViewModel = remember { KeePassKdbxViewModel() }
    
    // 本地 KeePass 数据库管理
    val localKeePassViewModel: takagi.ru.monica.viewmodel.LocalKeePassViewModel = viewModel {
        takagi.ru.monica.viewmodel.LocalKeePassViewModel(
            context.applicationContext as android.app.Application,
            database.localKeePassDatabaseDao(),
            securityManager
        )
    }

    // MDBX 数据库管理
    val mdbxViewModel: takagi.ru.monica.viewmodel.MdbxViewModel = viewModel {
        takagi.ru.monica.viewmodel.MdbxViewModel(
            context.applicationContext as android.app.Application,
            database.localMdbxDatabaseDao(),
            database.mdbxRemoteSourceDao(),
            database.passwordEntryDao(),
            database.secureItemDao(),
            database.passkeyDao(),
            database.attachmentDao(),
            database.customFieldDao(),
            securityManager
        )
    }

    var startupAuthState by remember { mutableStateOf<MainAppAccessState?>(null) }
    LaunchedEffect(passkeyRepository) {
        withContext(Dispatchers.IO) {
            runCatching { passkeyRepository.protectPlaintextPrivateKeys() }
        }
    }

    LaunchedEffect(viewModel, settingsManager) {
        val startupLockGeneration = SessionManager.lockGeneration.value
        val loadedState = withContext(Dispatchers.IO) {
            val settingsSnapshot = runCatching {
                settingsManager.settingsFlow.first()
            }.getOrElse { AppSettings() }
            runCatching {
                SessionManager.updateAutoLockTimeout(settingsSnapshot.autoLockMinutes)
                if (settingsSnapshot.disablePasswordVerification) {
                    securityManager.unlockVaultForDeveloperBypass(settingsSnapshot.autoLockMinutes)
                }
                MainAppLockPolicy.resolveAccessState(
                    securityManager,
                    context.applicationContext,
                    settingsSnapshot.autoLockMinutes,
                    settingsSnapshot.disablePasswordVerification
                )
            }.getOrElse {
                MainAppAccessState(
                    isFirstTime = false,
                    bypassEnabled = false,
                    canRestoreSession = false,
                    reason = "startup_load_error"
                )
            }
        }
        var admittedState = loadedState
        if (loadedState.bypassEnabled) {
            android.util.Log.w(
                "MonicaAuthGate",
                "Startup allowed via ${loadedState.reason}"
            )
            viewModel.markAuthenticatedForBypass()
        } else if (loadedState.canRestoreSession) {
            val restored = SessionManager.publishAtGeneration(startupLockGeneration) {
                viewModel.restoreAuthenticatedUiState()
                true
            } == true
            if (restored) {
                android.util.Log.d(
                    "MonicaAuthGate",
                    "Startup restored via ${loadedState.reason}"
                )
            } else {
                admittedState = loadedState.copy(
                    canRestoreSession = false,
                    reason = "startup_session_changed"
                )
            }
        } else {
            android.util.Log.d(
                "MonicaAuthGate",
                "Startup requires authentication via ${loadedState.reason}"
            )
        }
        startupAuthState = admittedState
    }

    val settings by settingsViewModel.settings.collectAsState()
    val appearanceReady by settingsViewModel.settingsLoaded.collectAsState()
    val isSystemInDarkTheme = isSystemInDarkTheme()
    val powerSaveController = remember(context) { PowerSaveModeController(context) }
    val powerSavePolicy by powerSaveController.policy.collectAsState()
    DisposableEffect(powerSaveController) {
        onDispose { powerSaveController.close() }
    }

    val darkTheme = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    ProvideMonicaInterfaceScale(
        scalePercent = settings.interfaceScalePercent,
        displayPercent = settings.interfaceScaleDisplayPercent,
        animationsEnabled = !settings.reduceAnimations
    ) {
        MonicaTheme(
            darkTheme = darkTheme,
            animateThemeChanges = appearanceReady && !settings.reduceAnimations,
            oledPureBlackEnabled = settings.oledPureBlackEnabled,
            colorScheme = effectiveColorSchemeForPlusAccess(settings),
            customPrimaryColor = settings.customPrimaryColor,
            customSecondaryColor = settings.customSecondaryColor,
            customTertiaryColor = settings.customTertiaryColor,
            customNeutralColor = settings.customNeutralColor,
            customNeutralVariantColor = settings.customNeutralVariantColor
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.theme.LocalPowerSavePolicy provides powerSavePolicy
            ) {
            // 应用防截屏保护
            ScreenshotProtection(enabled = settings.screenshotProtectionEnabled)

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                val authState = startupAuthState
                if (authState == null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    MonicaContent(
                        navController = navController,
                        viewModel = viewModel,
                        totpViewModel = totpViewModel,
                        bankCardViewModel = bankCardViewModel,
                        documentViewModel = documentViewModel,
                        billingAddressViewModel = billingAddressViewModel,
                        settingsViewModel = settingsViewModel,
                        generatorViewModel = generatorViewModel,
                        noteViewModel = noteViewModel,
                        bitwardenViewModel = bitwardenViewModel,
                        passkeyViewModel = passkeyViewModel,
                        keePassViewModel = keePassViewModel,
                        localKeePassViewModel = localKeePassViewModel,
                        mdbxViewModel = mdbxViewModel,
                        mdbxRepository = mdbxRepository,
                        securityManager = securityManager,
                        repository = repository,
                        database = database,
                        secureItemRepository = secureItemRepository,
                        passwordHistoryManager = passwordHistoryManager,
                        pendingExternalTotpImport = pendingExternalTotpImport,
                        onConsumeExternalTotpImport = externalTotpImportController::consume,
                        initialAuthState = authState,
                        onPermissionRequested = { permission, callback ->
                            pendingSupportPermissionCallback = callback
                            sharedSupportPermissionLauncher.launch(permission)
                        }
                    )
                }
            }
            }
        }
    }
}

@Composable
fun MonicaContent(
    navController: androidx.navigation.NavHostController,
    viewModel: PasswordViewModel,
    totpViewModel: takagi.ru.monica.viewmodel.TotpViewModel,
    bankCardViewModel: takagi.ru.monica.viewmodel.BankCardViewModel,
    documentViewModel: takagi.ru.monica.viewmodel.DocumentViewModel,
    billingAddressViewModel: BillingAddressViewModel,
    settingsViewModel: SettingsViewModel,
    generatorViewModel: GeneratorViewModel,
    noteViewModel: takagi.ru.monica.viewmodel.NoteViewModel,
    bitwardenViewModel: takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel,
    passkeyViewModel: takagi.ru.monica.viewmodel.PasskeyViewModel,
    keePassViewModel: KeePassKdbxViewModel,
    localKeePassViewModel: takagi.ru.monica.viewmodel.LocalKeePassViewModel,
    mdbxViewModel: takagi.ru.monica.viewmodel.MdbxViewModel,
    mdbxRepository: MdbxRepository,
    securityManager: SecurityManager,
    repository: PasswordRepository,
    database: PasswordDatabase,
    secureItemRepository: SecureItemRepository,
    passwordHistoryManager: PasswordHistoryManager,
    pendingExternalTotpImport: ExternalTotpImportRequest?,
    onConsumeExternalTotpImport: (Long) -> Unit,
    initialAuthState: MainAppAccessState =
        MainAppAccessState(
            isFirstTime = false,
            bypassEnabled = false,
            canRestoreSession = false,
            reason = "default"
        ),
    onPermissionRequested: (String, (Boolean) -> Unit) -> Unit
) {
    var pendingRecoveryPermit by remember { mutableStateOf<takagi.ru.monica.security.RecoveryPermit?>(null) }
    val context = LocalContext.current
    val clearDataViewModel: takagi.ru.monica.viewmodel.ClearDataViewModel = viewModel {
        val clearData = takagi.ru.monica.data.ClearDataUseCase(
            repository, secureItemRepository, passwordHistoryManager::clearHistory,
        )
        takagi.ru.monica.viewmodel.ClearDataViewModel(clearData::execute)
    }
    val clearDataProgress by clearDataViewModel.progress.collectAsState()
    clearDataProgress?.let { progress ->
        takagi.ru.monica.ui.components.ClearDataProgressSheet(progress, clearDataViewModel::dismiss)
    }
    val viewModelAuthenticated by viewModel.isAuthenticated.collectAsState()
    val mainSessionUnlocked by SessionManager.isUnlocked.collectAsState()
    val mainSessionLockGeneration by SessionManager.lockGeneration.collectAsState()
    val settings by settingsViewModel.settings.collectAsState()
    val settingsLoaded by settingsViewModel.settingsLoaded.collectAsState()
    // Bootstrap already read the real setting; do not replace it with AppSettings defaults.
    val developerBypassEnabled = if (settingsLoaded) {
        settings.disablePasswordVerification
    } else {
        initialAuthState.bypassEnabled
    }
    // Preserve the explicit developer bypass while revoking ordinary UI admission on lock.
    val isAuthenticated = viewModelAuthenticated && (developerBypassEnabled || mainSessionUnlocked)
    val lifecycleOwner = LocalLifecycleOwner.current
    val conflicts = localKeePassViewModel.conflictResolution
    if (isAuthenticated) {
        DisposableEffect(conflicts, mainSessionLockGeneration, lifecycleOwner) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) conflicts.invalidate()
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                conflicts.invalidate()
            }
        }
        val review by conflicts.state.collectAsState()
        review?.let { state ->
            takagi.ru.monica.ui.screens.KeePassConflictResolutionSheet(
                state, conflicts::dismiss, conflicts::refresh, conflicts::submit
            )
        }
    }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(navController) {
        takagi.ru.monica.ui.screens.DatabaseManagerNavigation.requests.collect { key ->
            navController.navigate("database_manager?database=${android.net.Uri.encode(key)}") { launchSingleTop = true }
        }
    }
    LaunchedEffect(localKeePassViewModel, navController) {
        localKeePassViewModel.nativeManagerOpenRequests.collect {
            if (navController.currentDestination?.route != Screen.LocalKeePass.route) {
                navController.navigate(Screen.LocalKeePass.route) {
                    launchSingleTop = true
                }
            }
        }
    }
    LaunchedEffect(localKeePassViewModel, viewModel) {
        localKeePassViewModel.nativeOverviewRefreshRequests.collect { databaseId ->
            viewModel.refreshKeePassOverviewAfterNativeRead(databaseId)
            bankCardViewModel.syncKeePassCards(databaseId)
            documentViewModel.syncKeePassDocuments(databaseId)
            noteViewModel.syncKeePassNotes(databaseId)
            passkeyViewModel.refreshKeePassAfterNativeRead(databaseId)
        }
    }
    val sensitiveFieldMigrationManager = remember(database, securityManager) {
        SensitiveFieldMigrationManager(
            context = context.applicationContext,
            database = database,
            securityManager = securityManager
        )
    }

    LaunchedEffect(isAuthenticated, mainSessionUnlocked, mainSessionLockGeneration, lifecycleOwner, sensitiveFieldMigrationManager) {
        if (isAuthenticated && mainSessionUnlocked) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                sensitiveFieldMigrationManager.observeWhileUnlocked()
            }
        }
    }

    val isFirstTime = initialAuthState.isFirstTime
    val currentRoute = navBackStackEntry?.destination?.route
    var quickSetupDismissedThisSession by remember { mutableStateOf(false) }
    val authRouteSet = remember {
        setOf(
            Screen.Login.route,
            Screen.ForgotPassword.route,
            Screen.ResetPassword.route,
            Screen.SecurityQuestionsSetup.route,
            Screen.SecurityQuestionsVerification.route
        )
    }
    var hasRenderedLoginFirstFrame by remember { mutableStateOf(false) }
    // Session unlock is emitted before the login callback acknowledges UI authentication.
    // Rendering that intermediate state must not run the mutating re-entry policy: timeout
    // zero would revoke the new session. Bootstrap and ON_START own session restoration.
    val mainAppAccessState = remember(isAuthenticated, developerBypassEnabled, isFirstTime) {
        if (!isAuthenticated && developerBypassEnabled) {
            // Re-read setup/storage state for the explicit bypass, including after first-time
            // setup in this Activity. This branch returns before any session-restoration check.
            MainAppLockPolicy.resolveAccessState(
                securityManager,
                context.applicationContext,
                settings.autoLockMinutes,
                disablePasswordVerification = true
            )
        } else {
            MainAppAccessState(
                isFirstTime = isFirstTime,
                bypassEnabled = false,
                canRestoreSession = isAuthenticated,
                reason = if (isAuthenticated) "already_authenticated" else "authentication_required"
            )
        }
    }
    val shouldRequireAuthentication = !isAuthenticated && !mainAppAccessState.canEnterMainApp
    val isOnAuthRoute = currentRoute != null && currentRoute in authRouteSet
    val showAuthTransitionGate = shouldRequireAuthentication && (
        !isOnAuthRoute ||
            (currentRoute == Screen.Login.route && !hasRenderedLoginFirstFrame)
        )

    takagi.ru.monica.bitwarden.ui.BitwardenForegroundNotificationEffect(
        enabled = !shouldRequireAuthentication && !isOnAuthRoute,
        onSyncRequested = { vaultId, stillValid -> bitwardenViewModel.requestNotificationSync(vaultId, stillValid) }
    )

    LaunchedEffect(shouldRequireAuthentication, currentRoute) {
        if (!shouldRequireAuthentication || currentRoute != Screen.Login.route) {
            hasRenderedLoginFirstFrame = false
        }
    }
    
    // 使用 rememberUpdatedState 确保生命周期观察者闭包始终访问最新值
    val currentIsAuthenticated by rememberUpdatedState(isAuthenticated)
    val currentSettings by rememberUpdatedState(settings)
    val appearanceDirection by rememberUpdatedState(
        if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -1 else 1
    )
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    // This return has already passed the main password/biometric verifier.
                    if (currentIsAuthenticated && context.hasVerifiedPickerReturn()) {
                        viewModel.refreshKeePassFromSourceForCurrentContext()
                        return@LifecycleEventObserver
                    }
                    val accessState = MainAppLockPolicy.resolveAccessState(
                        securityManager,
                        context.applicationContext,
                        currentSettings.autoLockMinutes,
                        currentSettings.disablePasswordVerification
                    )

                    if (!currentIsAuthenticated && accessState.canEnterMainApp) {
                        android.util.Log.d(
                            "MonicaAuthGate",
                            "ON_START allowed while unauthenticated via ${accessState.reason}"
                        )
                        if (accessState.bypassEnabled) {
                            securityManager.unlockVaultForDeveloperBypass(currentSettings.autoLockMinutes)
                            viewModel.markAuthenticatedForBypass()
                        } else if (accessState.canRestoreSession) {
                            viewModel.restoreAuthenticatedUiState()
                        }
                    }

                    if (currentIsAuthenticated && !accessState.canEnterMainApp) {
                        android.util.Log.w(
                            "MonicaAuthGate",
                            "ON_START revoked authenticated UI state via ${accessState.reason}"
                        )
                        viewModel.logout()
                        return@LifecycleEventObserver
                    }

                    if (currentIsAuthenticated || accessState.bypassEnabled) {
                        viewModel.refreshKeePassFromSourceForCurrentContext()
                    }
                    if (!currentIsAuthenticated && !accessState.canEnterMainApp) {
                        android.util.Log.d(
                            "MonicaAuthGate",
                            "ON_START navigating to auth via ${accessState.reason}"
                        )
                        navController.navigate(Screen.Login.route) {
                            launchSingleTop = true
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    
    // 使用固定的 startDestination 避免竞态条件
    // 认证状态变化时通过 LaunchedEffect 处理导航
    val fixedStartDestination = remember(initialAuthState.canEnterMainApp) {
        if (initialAuthState.canEnterMainApp) {
            Screen.Main.createRoute()
        } else {
            Screen.Login.route
        }
    }
    
    // 当认证状态变化时处理导航
    LaunchedEffect(isAuthenticated) {
        if (isAuthenticated) takagi.ru.monica.credentialexchange.CredentialExchangeRegistrar.register(context)
    }

    LaunchedEffect(isAuthenticated) {
        if (isAuthenticated) {
            val currentRoute = navController.currentDestination?.route
            if (currentRoute == Screen.Login.route) {
                navController.navigate(Screen.Main.createRoute()) {
                    popUpTo(Screen.Login.route) { inclusive = true }
                }
            }
            // The visible page owns Bitwarden auto-sync, including its startup delay.
            // Authentication alone does not identify a database to sync.
            withContext(Dispatchers.IO) {
                takagi.ru.monica.bitwarden.crypto.BitwardenVaultSecrets(securityManager).migrateAll(database)
                // Visible note text depends on this small repair, so it does not wait for the startup delay.
                runCatching {
                    takagi.ru.monica.notes.domain.NoteCiphertextRepair.run(database.secureItemDao(), securityManager)
                }.onFailure { error ->
                    Log.w("SensitiveMigration", "Note ciphertext repair failed: ${error.javaClass.simpleName}")
                }
                runCatching {
                    delay(15_000)
                    securityManager.migrateProtectedDeviceCiphertexts()
                    takagi.ru.monica.security.PortableLocalCipherMigration.run(database, securityManager)
                    takagi.ru.monica.security.PortablePreferenceCipherMigration.run(context, securityManager)
                    runCatching { takagi.ru.monica.security.RecoverableBitwardenSettings.open(context) }
                    takagi.ru.monica.data.PasswordHistoryManager(context).exportHistoryJson()
                    takagi.ru.monica.data.CommonAccountPreferences(context).defaultEmail.first()
                    takagi.ru.monica.utils.KeePassKeyFileStore(context).migrateDeviceEncryptedCopies()
                    if (context.getDatabasePath("steam_database").exists()) {
                        takagi.ru.monica.security.PortableLocalCipherMigration.run(
                            takagi.ru.monica.steam.data.SteamDatabase.getDatabase(context), securityManager, steam = true)
                    }
                }.onFailure { error ->
                    Log.w(
                        "SensitiveMigration",
                        "Unlocked sensitive field migration failed: ${error.javaClass.simpleName}"
                    )
                }
            }
        } else {
            if (mainAppAccessState.bypassEnabled) {
                android.util.Log.w(
                    "MonicaAuthGate",
                    "Auth effect allowed via ${mainAppAccessState.reason}"
                )
                viewModel.markAuthenticatedForBypass()
                return@LaunchedEffect
            }
            if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                return@LaunchedEffect
            }
            val currentRoute = navController.currentDestination?.route
            if (currentRoute != Screen.Login.route) {
                navController.navigate(Screen.Login.route) {
                    launchSingleTop = true
                    popUpTo(0) { inclusive = true }
                }
            }
        }
    }

    takagi.ru.monica.nfc.card.NfcCardEntryHost(
        authorized = isAuthenticated && !shouldRequireAuthentication && !isOnAuthRoute,
        route = currentRoute,
        onNewBankCard = { navController.navigate(Screen.AddEditBankCard.createRoute()) },
    )

    val pendingDataTask by takagi.ru.monica.transfer.DataTaskNavigation.pending.collectAsState()
    LaunchedEffect(pendingDataTask, isAuthenticated, shouldRequireAuthentication, currentRoute) {
        val kind = pendingDataTask ?: return@LaunchedEffect
        if (!isAuthenticated || shouldRequireAuthentication || isOnAuthRoute) return@LaunchedEffect
        val route = when (kind) {
            takagi.ru.monica.transfer.DataTaskKind.IMPORT -> Screen.ImportData.createRoute(fromApps = false)
            takagi.ru.monica.transfer.DataTaskKind.EXPORT -> Screen.ExportData.route
            takagi.ru.monica.transfer.DataTaskKind.WEBDAV_BACKUP -> Screen.WebDavBackup.route
            takagi.ru.monica.transfer.DataTaskKind.FOLDER_BACKUP -> Screen.FolderBackup.route
        }
        takagi.ru.monica.transfer.DataTaskNavigation.consumed()
        navController.navigate(route) { launchSingleTop = true }
    }

    var lastExternalTotpNavigationId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(
        pendingExternalTotpImport?.id,
        isAuthenticated,
        shouldRequireAuthentication,
        currentRoute
    ) {
        val request = pendingExternalTotpImport ?: return@LaunchedEffect
        if (!isAuthenticated || shouldRequireAuthentication || isOnAuthRoute) return@LaunchedEffect
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            return@LaunchedEffect
        }
        if (lastExternalTotpNavigationId == request.id) return@LaunchedEffect

        lastExternalTotpNavigationId = request.id
        navController.navigate(Screen.AddEditTotp.createRoute())
    }

    LaunchedEffect(settings.quickSetupCompleted, shouldRequireAuthentication, currentRoute) {
        if (
            !settings.quickSetupCompleted &&
            isFirstTime &&
            !quickSetupDismissedThisSession &&
            !shouldRequireAuthentication &&
            currentRoute == Screen.Main.routePattern
        ) {
            navController.navigate(Screen.QuickSetup.route) {
                launchSingleTop = true
            }
        }
    }

    val settingsSearchNavigation = takagi.ru.monica.ui.screens.rememberSettingsSearchNavigation(navController)
    val appUpdateController = takagi.ru.monica.update.rememberAppUpdateController {
        settingsViewModel.settingsLoaded.value && viewModel.isAuthenticated.value &&
            (settingsViewModel.settings.value.disablePasswordVerification || SessionManager.isUnlocked.value) &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    }

    // Emergency safe mode: disable global shared transition lookahead to avoid
    // "Placement happened before lookahead" crashes on affected devices/builds.
    @OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
    androidx.compose.runtime.CompositionLocalProvider(
        takagi.ru.monica.ui.screens.LocalPasswordEditorOpenings provides takagi.ru.monica.ui.screens.rememberPasswordEditorOpenings(),
        takagi.ru.monica.attachments.ui.LocalRecentAttachmentThumbnails provides takagi.ru.monica.attachments.ui.rememberRecentAttachmentThumbnails(),
        takagi.ru.monica.ui.screens.LocalSettingsSearchNavigation provides settingsSearchNavigation,
        takagi.ru.monica.ui.accountsync.LocalAccounts provides remember(settings.isPlusActivated, navController) {
            takagi.ru.monica.ui.accountsync.AccountHost(bitwardenViewModel, localKeePassViewModel, mdbxViewModel,
                settings.isPlusActivated) { route -> navController.navigate(route) { launchSingleTop = true } }
        },
        takagi.ru.monica.update.LocalAppUpdateController provides appUpdateController,
        takagi.ru.monica.ui.password.LocalNearbySyncMenu provides
            takagi.ru.monica.navigation.rememberNearbySyncMenu(navController),
        takagi.ru.monica.ui.LocalUiSecurityManager provides securityManager,
        takagi.ru.monica.ui.components.LocalTemplateTargets provides
            takagi.ru.monica.ui.components.decodeTemplateTargets(navBackStackEntry?.savedStateHandle?.get<ArrayList<String>>(takagi.ru.monica.ui.components.TEMPLATE_TARGETS_KEY)),
        takagi.ru.monica.ui.components.LocalTemplateNavigation provides { type, targets ->
            navController.navigateEntryTemplate(type, targets)
        },
        takagi.ru.monica.navigation.LocalCommitOnlyBack provides
            navController.takeUnless { settings.predictiveBackEnabled && !settings.reduceAnimations && android.os.Build.VERSION.SDK_INT >= 34 },
        takagi.ru.monica.ui.LocalSharedTransitionScope provides null,
        takagi.ru.monica.ui.LocalReduceAnimations provides true,
        takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled provides !settings.reduceAnimations,
        takagi.ru.monica.ui.LocalHapticFeedbackStrength provides settings.hapticFeedbackStrength,
        takagi.ru.monica.ui.LocalHapticFeedbackEnabled provides settings.hapticFeedbackEnabled
    ) {
        takagi.ru.monica.ui.screens.NearbyDeletionReviewHost()
        if (settingsLoaded && isAuthenticated && !shouldRequireAuthentication && !isOnAuthRoute) {
            takagi.ru.monica.bitwarden.ui.LoginRequestPrompt(autoOpen = currentRoute != "bitwarden/account/{vaultId}")
            if (settings.bottomNavVisibility.steam || settings.dockLayout().owner(DockEntry.STEAM) != null) {
                val mainEntry = remember(navBackStackEntry, navController) {
                    runCatching { navController.getBackStackEntry(Screen.Main.routePattern) }.getOrNull()
                }
                if (mainEntry != null) takagi.ru.monica.steam.ui.SteamLoginPrompt(mainEntry, currentRoute == Screen.Main.routePattern)
            }
        }
        takagi.ru.monica.update.AppUpdateHost(
            controller = appUpdateController,
            eligible = settingsLoaded && isAuthenticated && !shouldRequireAuthentication && !isOnAuthRoute,
            allowAutomatic = currentRoute == Screen.Main.routePattern && settings.quickSetupCompleted,
        )
        takagi.ru.monica.ui.common.layout.AdaptiveAppLayout(
            wideContent = currentRoute == Screen.Main.routePattern || currentRoute == Screen.Login.route
        ) {
            NavHost(
                navController = navController,
                startDestination = fixedStartDestination,
                predictivePopEnterTransition = { edge ->
                    if (currentSettings.reduceAnimations) EnterTransition.None
                    else androidx.navigation.compose.DefaultNavTransitions.predictivePopEnterTransition(this, edge)
                },
                predictivePopExitTransition = { edge ->
                    if (currentSettings.reduceAnimations) ExitTransition.None
                    else androidx.navigation.compose.DefaultNavTransitions.predictivePopExitTransition(this, edge)
                },
            ) {
            composable(
                route = Screen.Login.route,
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { ExitTransition.None }
            ) {
                LoginScreen(
                    viewModel = viewModel,
                    settingsViewModel = settingsViewModel,
                    onFirstFrameRendered = {
                        hasRenderedLoginFirstFrame = true
                    },
                    onForgotPassword = {
                        navController.navigate(Screen.ForgotPassword.route)
                    }
                )
            }

        composable(
            route = Screen.Main.routePattern,
            arguments = listOf(
                navArgument("tab") {
                    type = NavType.IntType
                    defaultValue = 0
                }
            ),
            exitTransition = { when {
                    targetState.destination.route != Screen.ColorSchemeSelection.route -> easyNotesScreenExit()
                    currentSettings.reduceAnimations -> ExitTransition.None
                    else -> parallaxExitToLeft(appearanceDirection)
                } },
            popEnterTransition = { when {
                    initialState.destination.route != Screen.ColorSchemeSelection.route -> easyNotesScreenEnter()
                    currentSettings.reduceAnimations -> EnterTransition.None
                    else -> parallaxEnterFromLeft(appearanceDirection)
                } }
        ) { backStackEntry ->
            val tab = backStackEntry.arguments?.getInt("tab") ?: 0
            val scope = rememberCoroutineScope()
            val mainQrResult = navController.currentBackStackEntry
                ?.savedStateHandle
                ?.get<String>("qr_result")
            val steamQrResult = navController.currentBackStackEntry
                ?.savedStateHandle
                ?.get<String>("steam_qr_result")
            val steamQrAccountId = navController.currentBackStackEntry
                ?.savedStateHandle
                ?.get<Long>("steam_qr_account_id")

            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            // V1 经典本地密码库界面
            SimpleMainScreen(
                onCreateApiToken = { target ->
                    navController.navigate(target?.let { Screen.AddEditApiToken.createRoute(it.databaseId, folderId = it.folderId) }
                        ?: nativeTokenCreateRoute(viewModel.categoryFilter.value))
                },
                onOpenApiTokens = { id, tokenId -> navController.navigate(Screen.ApiTokens.createRoute(id, tokenId)) },
                passwordViewModel = viewModel,
                settingsViewModel = settingsViewModel,
                totpViewModel = totpViewModel,
                bankCardViewModel = bankCardViewModel,
                documentViewModel = documentViewModel,
                billingAddressViewModel = billingAddressViewModel,
                generatorViewModel = generatorViewModel,
                noteViewModel = noteViewModel,
                bitwardenViewModel = bitwardenViewModel,
                passkeyViewModel = passkeyViewModel,
                localKeePassViewModel = localKeePassViewModel,
                mdbxViewModel = mdbxViewModel,
                securityManager = securityManager,
                onNavigateToStandaloneSettings = {
                    navController.navigate(Screen.Settings.route)
                },
                onNavigateToAddPassword = { passwordId ->
                    navController.navigate(Screen.AddEditPassword.createRoute(passwordId)) {
                        launchSingleTop = true
                    }
                },
                onNavigateToAddWifi = { passwordId ->
                    navController.navigate(Screen.AddEditWifi.createRoute(passwordId)) {
                        launchSingleTop = true
                    }
                },
                onNavigateToAddSshKey = { passwordId ->
                    navController.navigate(Screen.AddEditSshKey.createRoute(passwordId)) {
                        launchSingleTop = true
                    }
                },
                onNavigateToAddTotp = { totpId ->
                    navController.navigate(Screen.AddEditTotp.createRoute(totpId))
                },
                onNavigateToQuickTotpScan = {
                    navController.navigate(Screen.QuickTotpScan.route)
                },
                pendingSteamQrResult = steamQrResult,
                pendingSteamQrAccountId = steamQrAccountId,
                onConsumePendingSteamQrResult = {
                    navController.currentBackStackEntry
                        ?.savedStateHandle
                        ?.remove<String>("steam_qr_result")
                    navController.currentBackStackEntry
                        ?.savedStateHandle
                        ?.remove<Long>("steam_qr_account_id")
                },
                onScanSteamQrCode = { accountId ->
                    navController.navigate(Screen.SteamQrScan.createRoute(accountId)) {
                        launchSingleTop = true
                    }
                },
                pendingPasswordAuthenticatorQrResult = mainQrResult,
                onConsumePendingPasswordAuthenticatorQrResult = {
                    navController.currentBackStackEntry
                        ?.savedStateHandle
                        ?.remove<String>("qr_result")
                },
                onScanPasswordAuthenticatorQrCode = {
                    navController.navigate(Screen.QrScanner.route) {
                        launchSingleTop = true
                    }
                },
                onNavigateToFidoQrScan = {
                    navController.navigate(Screen.FidoQrScan.route)
                },
                onNavigateToAddBankCard = { cardId ->
                    navController.navigate(Screen.AddEditBankCard.createRoute(cardId))
                },
                onNavigateToAddDocument = { documentId ->
                    navController.navigate(Screen.AddEditDocument.createRoute(documentId))
                },
                onNavigateToAddBillingAddress = { addressId ->
                    navController.navigate(Screen.AddEditBillingAddress.createRoute(addressId))
                },
                onNavigateToWalletAdd = { initialType ->
                    navController.navigate(Screen.WalletAdd.createRoute(initialType.name))
                },
                onPreparePasswordAddStorageDefaults = { categoryId, keepassDatabaseId, keepassGroupPath, mdbxDatabaseId, mdbxFolderId, bitwardenVaultId, bitwardenFolderId, explicit ->
                    navController.currentBackStackEntry
                        ?.savedStateHandle
                        ?.setPendingAddStorageDefaults(
                            PendingAddStorageDefaults(
                                categoryId = categoryId,
                                keepassDatabaseId = keepassDatabaseId,
                                keepassGroupPath = keepassGroupPath,
                                mdbxDatabaseId = mdbxDatabaseId,
                                mdbxFolderId = mdbxFolderId,
                                bitwardenVaultId = bitwardenVaultId,
                                bitwardenFolderId = bitwardenFolderId,
                                explicit = explicit
                            )
                        )
                },
                onPrepareTotpAddStorageDefaults = { categoryId, keepassDatabaseId, keepassGroupPath, mdbxDatabaseId, mdbxFolderId, bitwardenVaultId, bitwardenFolderId, explicit ->
                    navController.currentBackStackEntry
                        ?.savedStateHandle
                        ?.setPendingAddStorageDefaults(
                            PendingAddStorageDefaults(
                                categoryId = categoryId,
                                keepassDatabaseId = keepassDatabaseId,
                                keepassGroupPath = keepassGroupPath,
                                mdbxDatabaseId = mdbxDatabaseId,
                                mdbxFolderId = mdbxFolderId,
                                bitwardenVaultId = bitwardenVaultId,
                                bitwardenFolderId = bitwardenFolderId,
                                explicit = explicit
                            )
                        )
                },
                onPrepareNoteAddStorageDefaults = { categoryId, keepassDatabaseId, keepassGroupPath, mdbxDatabaseId, mdbxFolderId, bitwardenVaultId, bitwardenFolderId, explicit ->
                    navController.currentBackStackEntry
                        ?.savedStateHandle
                        ?.setPendingAddStorageDefaults(
                            PendingAddStorageDefaults(
                                categoryId = categoryId,
                                keepassDatabaseId = keepassDatabaseId,
                                keepassGroupPath = keepassGroupPath,
                                mdbxDatabaseId = mdbxDatabaseId,
                                mdbxFolderId = mdbxFolderId,
                                bitwardenVaultId = bitwardenVaultId,
                                bitwardenFolderId = bitwardenFolderId,
                                explicit = explicit
                            )
                        )
                },
                onPrepareWalletAddStorageDefaults = { categoryId, keepassDatabaseId, keepassGroupPath, mdbxDatabaseId, mdbxFolderId, bitwardenVaultId, bitwardenFolderId, explicit ->
                    navController.currentBackStackEntry
                        ?.savedStateHandle
                        ?.setPendingAddStorageDefaults(
                            PendingAddStorageDefaults(
                                categoryId = categoryId,
                                keepassDatabaseId = keepassDatabaseId,
                                keepassGroupPath = keepassGroupPath,
                                mdbxDatabaseId = mdbxDatabaseId,
                                mdbxFolderId = mdbxFolderId,
                                bitwardenVaultId = bitwardenVaultId,
                                bitwardenFolderId = bitwardenFolderId,
                                explicit = explicit
                            )
                        )
                },
                onNavigateToAddNote = { noteId ->
                    if (noteId == null) {
                        navController.navigate(Screen.AddEditNote.createRoute()) {
                            launchSingleTop = true
                        }
                    } else {
                        navController.navigate(Screen.NoteDetail.createRoute(noteId)) {
                            launchSingleTop = true
                        }
                    }
                },
                onNavigateToSearchedNote = { noteId, highlightQuery ->
                    navController.navigate(Screen.NoteDetail.createRoute(noteId, highlightQuery)) {
                        launchSingleTop = true
                    }
                },
                onNavigateToPasswordDetail = { passwordId ->
                    navController.navigate(Screen.PasswordDetail.createRoute(passwordId)) {
                        launchSingleTop = true
                    }
                },
                onNavigateToMdbxCommitHistory = { databaseId ->
                    navController.navigate(
                        Screen.MdbxManager.createRoute(
                            databaseId = databaseId,
                            page = Screen.MdbxManager.PAGE_COMMIT_HISTORY
                        )
                    ) {
                        launchSingleTop = true
                    }
                },
                onNavigateToPasskeyDetail = { recordId ->
                    navController.navigate(Screen.PasskeyDetail.createRoute(recordId))
                },
                onNavigateToBankCardDetail = { cardId ->
                    navController.navigate("bank_card_detail/$cardId")
                },
                onNavigateToDocumentDetail = { documentId ->
                    navController.navigate(Screen.DocumentDetail.createRoute(documentId))
                },
                onNavigateToBillingAddressDetail = { addressId ->
                    navController.navigate(Screen.BillingAddressDetail.createRoute(addressId))
                },
                onNavigateToChangePassword = {
                    navController.navigate(Screen.ChangePassword.route)
                },
                onNavigateToSecurityQuestion = {
                    navController.navigate(Screen.SecurityQuestion.route)
                },
                onNavigateToMasterPasswordLocking = {
                    navController.navigate(Screen.MasterPasswordLockingSettings.route)
                },
                onNavigateToSyncBackup = {
                    navController.navigate(Screen.SyncBackup.route)
                },
                onNavigateToAutofill = {
                    navController.navigate(Screen.AutofillSettings.route)
                },
                onNavigateToPasskeySettings = {
                    navController.navigate(Screen.PasskeySettings.route)
                },
                onNavigateToBottomNavSettings = {
                    navController.navigate(Screen.BottomNavSettings.route)
                },
                onNavigateToColorScheme = {
                    navController.navigate(Screen.ColorSchemeSelection.route)
                },
                onSecurityAnalysis = {
                    navController.navigate(Screen.SecurityAnalysis.route)
                },
                onNavigateToDeveloperSettings = {
                    navController.navigate(Screen.DeveloperSettings.route)
                },
                onNavigateToOpenSourceLicenses = { navController.navigate(Screen.OpenSourceLicenses.route) },
                onNavigateToPermissionManagement = {
                    navController.navigate(Screen.PermissionManagement.route)
                },
                onNavigateToSupportAuthor = { navController.navigate(Screen.SupportAuthor.route) },
                onNavigateToMonicaPlus = {
                    android.util.Log.d("MainActivity", "Navigating to Monica Plus"); navController.navigate(Screen.MonicaPlus.route)
                },
                onNavigateToExtensions = {
                    navController.navigate(Screen.Extensions.route)
                },
                onNavigateToTimeline = { navController.navigate(Screen.Timeline.route) },
                onNavigateToCommonAccountTemplates = {
                    navController.navigate(Screen.CommonAccountTemplates.route)
                },
                onNavigateToPageCustomization = {
                    navController.navigate(Screen.PageAdjustmentCustomization.route)
                },
                onNavigateToAddSend = {
                    navController.navigate(Screen.AddEditSend.createRoute()) {
                        launchSingleTop = true
                    }
                },
                onClearAllData = { passwords, totp, notes, documents, bankCards, history ->
                    clearDataViewModel.start(takagi.ru.monica.data.ClearDataSelection(
                        passwords, totp, notes, documents, bankCards, history,
                    ))
                },
                initialTab = tab
            )
            } // end CompositionLocalProvider
        }

        composable(
            route = Screen.AddEditPassword.route,
            arguments = listOf(
                navArgument("passwordId") {
                    type = NavType.StringType
                },
                navArgument("initialType") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            ),
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            AddEditRouteContent {
            val passwordId = backStackEntry.arguments?.getString("passwordId")?.toLongOrNull() ?: -1L
            val initialType = backStackEntry.arguments?.getString("initialType")
            val pendingStorageDefaults = rememberInitialAddStorage(backStackEntry, passwordId) {
                if (passwordId > 0) {
                    navController.previousBackStackEntry?.savedStateHandle?.clearPendingAddStorageDefaults()
                    null
                } else {
                    navController.previousBackStackEntry?.savedStateHandle?.consumePendingAddStorageDefaults()
                }
            }
            val qrResult by backStackEntry.savedStateHandle
                .getStateFlow<String?>("qr_result", null)
                .collectAsState()
            var replacementPasswordDetailId by remember(backStackEntry, passwordId) {
                mutableStateOf<Long?>(null)
            }
            val navigateBackFromAddEditPassword = {
                val replacementId = replacementPasswordDetailId
                replacementPasswordDetailId = null
                if (passwordId > 0 && replacementId != null && replacementId != passwordId) {
                    navController.navigate(Screen.PasswordDetail.createRoute(replacementId)) {
                        popUpTo(Screen.PasswordDetail.route) { inclusive = true }
                        launchSingleTop = true
                    }
                } else {
                    val popped = navController.popBackStack()
                    if (!popped) {
                        navController.navigate(Screen.Main.createRoute()) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
            }
            key(passwordId) {
                AddEditPasswordScreen(
                    onSwitchToApiToken = { target ->
                        val route = target?.let { Screen.AddEditApiToken.createRoute(it.databaseId, folderId = it.folderId) }
                            ?: nativeTokenCreateRoute(viewModel.categoryFilter.value)
                        navController.navigate(route) {
                            popUpTo(Screen.AddEditPassword.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    viewModel = viewModel,
                    totpViewModel = totpViewModel,
                    bankCardViewModel = bankCardViewModel,
                    noteViewModel = noteViewModel,
                    localKeePassViewModel = localKeePassViewModel,
                    localMdbxViewModel = mdbxViewModel,
                    passwordId = if (passwordId == -1L) null else passwordId,
                    initialCategoryId = pendingStorageDefaults?.categoryId,
                    initialStorageExplicit = pendingStorageDefaults?.explicit == true,
                    initialKeePassDatabaseId = pendingStorageDefaults?.keepassDatabaseId,
                    initialKeePassGroupPath = pendingStorageDefaults?.keepassGroupPath,
                    initialMdbxDatabaseId = pendingStorageDefaults?.mdbxDatabaseId,
                    initialMdbxFolderId = pendingStorageDefaults?.mdbxFolderId,
                    initialBitwardenVaultId = pendingStorageDefaults?.bitwardenVaultId,
                    initialBitwardenFolderId = pendingStorageDefaults?.bitwardenFolderId,
                    pendingQrResult = qrResult,
                    initialLoginType = initialType,
                    onConsumePendingQrResult = {
                        backStackEntry.savedStateHandle.remove<String>("qr_result")
                    },
                    onScanAuthenticatorQrCode = {
                        navController.navigate(Screen.QrScanner.route) {
                            launchSingleTop = true
                        }
                    },
                    onSwitchToWifi = { targetId ->
                        val route = Screen.AddEditWifi.createRoute(targetId)
                        navController.navigate(route) {
                            popUpTo(Screen.AddEditPassword.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onSwitchToSshKey = { targetId ->
                        val route = Screen.AddEditSshKey.createRoute(targetId)
                        navController.navigate(route) {
                            popUpTo(Screen.AddEditPassword.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onSaveCompleted = { savedPasswordId ->
                        navController.passwordDetailWasSaved()
                        replacementPasswordDetailId = savedPasswordId
                    },
                    onNavigateBack = navigateBackFromAddEditPassword
                )
            }
            }
        }

        composable(
            route = Screen.AddEditWifi.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            AddEditRouteContent {
            val passwordIdArg = backStackEntry.arguments?.getString("passwordId")?.toLongOrNull() ?: -1L
            val navigateBack = {
                val popped = navController.popBackStack()
                if (!popped) {
                    navController.navigate(Screen.Main.createRoute()) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            val qrResult = navController.currentBackStackEntry
                ?.savedStateHandle
                ?.get<String>("qr_result")
            takagi.ru.monica.ui.screens.AddEditWifiScreen(
                onNavigateToApiToken = {
                    navController.navigate(nativeTokenCreateRoute(viewModel.categoryFilter.value)) {
                        popUpTo(Screen.AddEditWifi.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                viewModel = viewModel,
                localKeePassViewModel = localKeePassViewModel,
                passwordId = if (passwordIdArg == -1L) null else passwordIdArg,
                pendingQrResult = qrResult,
                onConsumePendingQrResult = {
                    navController.currentBackStackEntry
                        ?.savedStateHandle
                        ?.remove<String>("qr_result")
                },
                onScanQrCode = {
                    navController.navigate(Screen.QrScanner.route) {
                        launchSingleTop = true
                    }
                },
                onNavigateBack = navigateBack,
                onNavigateToPassword = {
                    navController.navigate(Screen.AddEditPassword.createRoute(null)) {
                        popUpTo(Screen.AddEditWifi.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToBarcode = {
                    navController.navigate(Screen.AddEditPassword.createRoute(null, LOGIN_TYPE_BARCODE)) {
                        popUpTo(Screen.AddEditWifi.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToSshKey = {
                    navController.navigate(Screen.AddEditSshKey.createRoute(null)) {
                        popUpTo(Screen.AddEditWifi.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
            }
        }

        composable(
            route = Screen.WifiDetail.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val wifiId = backStackEntry.arguments?.getString("passwordId")?.toLongOrNull() ?: -1L
            if (wifiId > 0) {
                val navigateBack = {
                    val popped = navController.popBackStack()
                    if (!popped) {
                        navController.navigate(Screen.Main.createRoute()) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
                takagi.ru.monica.ui.screens.WifiDetailScreen(
                    viewModel = viewModel,
                    passwordId = wifiId,
                    onNavigateBack = navigateBack,
                    onEdit = { id ->
                        navController.navigate(Screen.AddEditWifi.createRoute(id)) {
                            launchSingleTop = true
                        }
                    },
                    onCreateSend = { title, text ->
                        navController.currentBackStackEntry
                            ?.savedStateHandle
                            ?.setPendingSendDraft(
                                PendingSendDraft(
                                    title = title,
                                    text = text
                                )
                            )
                        navController.navigate(Screen.AddEditSend.createRoute()) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(
            route = Screen.AddEditSshKey.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            AddEditRouteContent {
            val passwordIdArg = backStackEntry.arguments?.getString("passwordId")?.toLongOrNull() ?: -1L
            val navigateBack = {
                val popped = navController.popBackStack()
                if (!popped) {
                    navController.navigate(Screen.Main.createRoute()) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            val pendingStorageDefaults = rememberInitialAddStorage(backStackEntry, passwordIdArg) {
                if (passwordIdArg > 0) {
                    navController.previousBackStackEntry?.savedStateHandle?.clearPendingAddStorageDefaults()
                    null
                } else {
                    navController.previousBackStackEntry?.savedStateHandle?.consumePendingAddStorageDefaults()
                }
            }
            takagi.ru.monica.ui.screens.AddEditSshKeyScreen(
                onNavigateToApiToken = {
                    navController.navigate(nativeTokenCreateRoute(viewModel.categoryFilter.value)) {
                        popUpTo(Screen.AddEditSshKey.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                viewModel = viewModel,
                localKeePassViewModel = localKeePassViewModel,
                passwordId = if (passwordIdArg == -1L) null else passwordIdArg,
                initialCategoryId = pendingStorageDefaults?.categoryId,
                initialKeePassDatabaseId = pendingStorageDefaults?.keepassDatabaseId,
                initialKeePassGroupPath = pendingStorageDefaults?.keepassGroupPath,
                initialBitwardenVaultId = pendingStorageDefaults?.bitwardenVaultId,
                initialBitwardenFolderId = pendingStorageDefaults?.bitwardenFolderId,
                onNavigateBack = navigateBack,
                onNavigateToPassword = {
                    navController.navigate(Screen.AddEditPassword.createRoute(null)) {
                        popUpTo(Screen.AddEditSshKey.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToBarcode = {
                    navController.navigate(Screen.AddEditPassword.createRoute(null, LOGIN_TYPE_BARCODE)) {
                        popUpTo(Screen.AddEditSshKey.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToWifi = {
                    navController.navigate(Screen.AddEditWifi.createRoute(null)) {
                        popUpTo(Screen.AddEditSshKey.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
            }
        }

        composable(
            route = Screen.SshKeyDetail.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val sshId = backStackEntry.arguments?.getString("passwordId")?.toLongOrNull() ?: -1L
            if (sshId > 0) {
                val navigateBack = {
                    val popped = navController.popBackStack()
                    if (!popped) {
                        navController.navigate(Screen.Main.createRoute()) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
                takagi.ru.monica.ui.screens.SshKeyDetailScreen(
                    viewModel = viewModel,
                    passwordId = sshId,
                    onNavigateBack = navigateBack,
                    onEdit = { id ->
                        navController.navigate(Screen.AddEditSshKey.createRoute(id)) {
                            launchSingleTop = true
                        }
                    },
                    onCreateSend = { title, text ->
                        navController.currentBackStackEntry
                            ?.savedStateHandle
                            ?.setPendingSendDraft(
                                PendingSendDraft(
                                    title = title,
                                    text = text
                                )
                            )
                        navController.navigate(Screen.AddEditSend.createRoute()) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(
            route = Screen.BarcodeDetail.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val barcodeId = backStackEntry.arguments?.getString("passwordId")?.toLongOrNull() ?: -1L
            if (barcodeId > 0) {
                val navigateBack = {
                    val popped = navController.popBackStack()
                    if (!popped) {
                        navController.navigate(Screen.Main.createRoute()) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
                takagi.ru.monica.ui.screens.BarcodeDetailScreen(
                    viewModel = viewModel,
                    passwordId = barcodeId,
                    onNavigateBack = navigateBack,
                    onEdit = { id ->
                        navController.navigate(Screen.AddEditPassword.createRoute(id)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(
            route = Screen.AddEditTotp.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            AddEditRouteContent {
            val totpId = backStackEntry.arguments?.getString("totpId")?.toLongOrNull() ?: 0L
            val currentTotpFilter by totpViewModel.categoryFilter.collectAsState()
            val pendingStorageDefaults = rememberInitialAddStorage(backStackEntry, totpId) {
                if (totpId != 0L) {
                    navController.previousBackStackEntry?.savedStateHandle?.clearPendingAddStorageDefaults()
                    null
                } else {
                    navController.previousBackStackEntry?.savedStateHandle?.consumePendingAddStorageDefaults()
                }
            }

            var initialData by remember { mutableStateOf<takagi.ru.monica.data.model.TotpData?>(null) }
            var initialTitle by remember { mutableStateOf("") }
            var initialNotes by remember { mutableStateOf("") }
            var initialKeePassGroupPath by remember { mutableStateOf<String?>(null) }
            var initialMdbxDatabaseIdFromItem by remember { mutableStateOf<Long?>(null) }
            var initialMdbxFolderIdFromItem by remember { mutableStateOf<String?>(null) }
            var initialBitwardenVaultId by remember { mutableStateOf<Long?>(null) }
            var initialBitwardenFolderId by remember { mutableStateOf<String?>(null) }
            var initialReplicaGroupId by remember { mutableStateOf<String?>(null) }
            var initialMdbxRef by remember { mutableStateOf<String?>(null) }
            var initialIsFavorite by remember { mutableStateOf(false) }
            var isLoading by remember { mutableStateOf(true) }

            // 从QR扫描获取的数据
            val qrResult = navController.currentBackStackEntry
                ?.savedStateHandle
                ?.get<String>("qr_result")
            val externalTotpImport = pendingExternalTotpImport?.takeIf { totpId == 0L }
            val externalQrResult = externalTotpImport?.uri?.takeIf { qrResult == null }
            val pendingTotpImportResult = qrResult ?: externalQrResult

            LaunchedEffect(totpId) {
                val item = if (totpId == 0L) null else totpViewModel.loadTotpForEditor(totpId)
                if (totpId != 0L && item == null) {
                    navController.popBackStack()
                    return@LaunchedEffect
                }
                if (totpId < 0 && item?.bitwardenVaultId != null) {
                    navController.navigate(Screen.AddEditPassword.createRoute(-totpId)) {
                        popUpTo(backStackEntry.destination.id) { inclusive = true }
                    }
                    return@LaunchedEffect
                }
                if (item != null) {
                    initialTitle = item.title
                    initialNotes = item.notes
                    initialKeePassGroupPath = item.keepassGroupPath
                    initialMdbxDatabaseIdFromItem = item.mdbxDatabaseId
                    initialMdbxFolderIdFromItem = item.mdbxFolderId
                    initialBitwardenVaultId = item.bitwardenVaultId
                    initialBitwardenFolderId = item.bitwardenFolderId
                    initialReplicaGroupId = item.replicaGroupId
                    initialMdbxRef = item.mdbxNativeRef
                    initialIsFavorite = item.isFavorite
                    initialData = totpViewModel.parseTotpDataForDisplay(item)
                }
                isLoading = false
            }

            if (!isLoading) {
                val totpCategories by totpViewModel.categories.collectAsState()
                data class TotpStorageDefaults(
                    val categoryId: Long? = null,
                    val keepassDatabaseId: Long? = null,
                    val keepassGroupPath: String? = null,
                    val mdbxDatabaseId: Long? = null,
                    val bitwardenVaultId: Long? = null,
                    val bitwardenFolderId: String? = null
                )
                val filterDefaults = remember(currentTotpFilter) {
                    when (val filter = currentTotpFilter) {
                        is takagi.ru.monica.viewmodel.TotpCategoryFilter.Custom -> {
                            TotpStorageDefaults(categoryId = filter.categoryId)
                        }
                        is takagi.ru.monica.viewmodel.TotpCategoryFilter.KeePassDatabase -> {
                            TotpStorageDefaults(keepassDatabaseId = filter.databaseId)
                        }
                        is takagi.ru.monica.viewmodel.TotpCategoryFilter.KeePassDatabaseStarred -> {
                            TotpStorageDefaults(keepassDatabaseId = filter.databaseId)
                        }
                        is takagi.ru.monica.viewmodel.TotpCategoryFilter.KeePassDatabaseUncategorized -> {
                            TotpStorageDefaults(keepassDatabaseId = filter.databaseId)
                        }
                        is takagi.ru.monica.viewmodel.TotpCategoryFilter.KeePassGroupFilter -> {
                            TotpStorageDefaults(
                                keepassDatabaseId = filter.databaseId,
                                keepassGroupPath = filter.groupPath
                            )
                        }
                        is takagi.ru.monica.viewmodel.TotpCategoryFilter.MdbxDatabase -> {
                            TotpStorageDefaults(mdbxDatabaseId = filter.databaseId)
                        }
                        is takagi.ru.monica.viewmodel.TotpCategoryFilter.BitwardenVault -> {
                            TotpStorageDefaults(bitwardenVaultId = filter.vaultId)
                        }
                        is takagi.ru.monica.viewmodel.TotpCategoryFilter.BitwardenVaultStarred -> {
                            TotpStorageDefaults(bitwardenVaultId = filter.vaultId)
                        }
                        is takagi.ru.monica.viewmodel.TotpCategoryFilter.BitwardenVaultUncategorized -> {
                            TotpStorageDefaults(bitwardenVaultId = filter.vaultId)
                        }
                        is takagi.ru.monica.viewmodel.TotpCategoryFilter.BitwardenFolderFilter -> {
                            TotpStorageDefaults(
                                bitwardenVaultId = filter.vaultId,
                                bitwardenFolderId = filter.folderId
                            )
                        }
                        else -> TotpStorageDefaults()
                    }
                }
                val hasPendingStorageDefaults = pendingStorageDefaults?.hasAnyValue() == true
                val initialCategoryId = when {
                    initialData?.categoryId != null -> initialData?.categoryId
                    hasPendingStorageDefaults -> pendingStorageDefaults?.categoryId
                    else -> filterDefaults.categoryId
                }
                val initialKeePassDatabaseId = when {
                    initialData?.keepassDatabaseId != null -> initialData?.keepassDatabaseId
                    hasPendingStorageDefaults -> pendingStorageDefaults?.keepassDatabaseId
                    else -> filterDefaults.keepassDatabaseId
                }
                val resolvedInitialKeePassGroupPath = when {
                    !initialKeePassGroupPath.isNullOrBlank() -> initialKeePassGroupPath
                    hasPendingStorageDefaults -> pendingStorageDefaults?.keepassGroupPath
                    else -> filterDefaults.keepassGroupPath
                }
                val initialMdbxDatabaseId = when {
                    initialMdbxDatabaseIdFromItem != null -> initialMdbxDatabaseIdFromItem
                    hasPendingStorageDefaults -> pendingStorageDefaults?.mdbxDatabaseId
                    else -> filterDefaults.mdbxDatabaseId
                }
                val initialVaultId = when {
                    initialBitwardenVaultId != null -> initialBitwardenVaultId
                    hasPendingStorageDefaults -> pendingStorageDefaults?.bitwardenVaultId
                    else -> filterDefaults.bitwardenVaultId
                }
                val initialFolderId = when {
                    !initialBitwardenFolderId.isNullOrBlank() -> initialBitwardenFolderId
                    hasPendingStorageDefaults -> pendingStorageDefaults?.bitwardenFolderId
                    else -> filterDefaults.bitwardenFolderId
                }
                key(totpId) {
                takagi.ru.monica.ui.screens.AddEditTotpScreen(
                    totpId = if (totpId > 0) totpId else null,
                    initialData = initialData,
                    initialTitle = initialTitle,
                    initialNotes = initialNotes,
                    initialCategoryId = initialCategoryId,
                    initialStorageExplicit = pendingStorageDefaults?.explicit == true,
                    initialKeePassDatabaseId = initialKeePassDatabaseId,
                    initialKeePassGroupPath = resolvedInitialKeePassGroupPath,
                    initialMdbxDatabaseId = initialMdbxDatabaseId,
                    initialMdbxFolderId = initialMdbxFolderIdFromItem ?: pendingStorageDefaults?.mdbxFolderId,
                    initialBitwardenVaultId = initialVaultId,
                    initialBitwardenFolderId = initialFolderId,
                    initialReplicaGroupId = initialReplicaGroupId,
                    initialIsFavorite = initialIsFavorite,
                    categories = totpCategories,
                    passwordViewModel = viewModel,
                    totpViewModel = totpViewModel,
                    localKeePassViewModel = localKeePassViewModel,
                    pendingQrResult = pendingTotpImportResult,
                    onConsumePendingQrResult = {
                        if (externalQrResult != null) {
                            onConsumeExternalTotpImport(externalTotpImport.id)
                        } else {
                            navController.currentBackStackEntry
                                ?.savedStateHandle
                                ?.remove<String>("qr_result")
                        }
                    },
                    onSave = { title, notes, totpData, isFavorite, targets, onComplete ->
                        totpViewModel.saveTotpAcrossTargets(
                            expectedMdbxRef = initialMdbxRef,
                            onFailure = totpViewModel::showEditorFailure,
                            id = if (totpId > 0) totpId else null,
                            title = title,
                            notes = notes,
                            totpData = totpData,
                            isFavorite = isFavorite,
                            targets = targets,
                            onComplete = { saved ->
                                if (saved) {
                                    totpViewModel.revealSavedTotpTargets(targets)
                                    navController.popBackStack()
                                }
                                onComplete(saved)
                            }
                        )
                    },
                    onBatchImport = { items, targets, onComplete ->
                        totpViewModel.saveTotpMigrationBatch(
                            items = items,
                            targets = targets,
                            onComplete = { result ->
                                if (result.importedCount > 0) {
                                    totpViewModel.revealSavedTotpTargets(targets)
                                }
                                onComplete(result)
                            }
                        )
                    },
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    onScanQrCode = {
                        navController.navigate(Screen.QrScanner.route)
                    }
                )
                }
            }
            }
        }

        composable(
            route = Screen.WalletAdd.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            AddEditRouteContent {
            val initialTypeRaw = backStackEntry.arguments?.getString("initialType").orEmpty()
            val initialType = runCatching {
                takagi.ru.monica.ui.screens.CardWalletTab.valueOf(initialTypeRaw)
            }.getOrDefault(takagi.ru.monica.ui.screens.CardWalletTab.BANK_CARDS)
            val pendingStorageDefaults = rememberInitialAddStorage(backStackEntry) {
                navController.previousBackStackEntry?.savedStateHandle?.consumePendingAddStorageDefaults()
            }
            val walletAddStateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            var selectedType by androidx.compose.runtime.saveable.rememberSaveable(initialTypeRaw) {
                mutableStateOf(initialType)
            }
            takagi.ru.monica.ui.UnifiedWalletAddScreen(
                selectedType = selectedType,
                onTypeSelected = { selectedType = it },
                onNavigateBack = {
                    navController.popBackStack()
                },
                bankCardViewModel = bankCardViewModel,
                documentViewModel = documentViewModel,
                billingAddressViewModel = billingAddressViewModel,
                stateHolder = walletAddStateHolder,
                initialCategoryId = pendingStorageDefaults?.categoryId,
                initialStorageExplicit = pendingStorageDefaults?.explicit == true,
                initialKeePassDatabaseId = pendingStorageDefaults?.keepassDatabaseId,
                initialKeePassGroupPath = pendingStorageDefaults?.keepassGroupPath,
                initialMdbxDatabaseId = pendingStorageDefaults?.mdbxDatabaseId,
                initialMdbxFolderId = pendingStorageDefaults?.mdbxFolderId,
                initialBitwardenVaultId = pendingStorageDefaults?.bitwardenVaultId,
                initialBitwardenFolderId = pendingStorageDefaults?.bitwardenFolderId
            )
            }
        }

        composable(
            route = Screen.AddEditBankCard.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            AddEditRouteContent {
            val cardId = backStackEntry.arguments?.getString("cardId")?.toLongOrNull() ?: -1L
            val pendingStorageDefaults = rememberInitialAddStorage(backStackEntry, cardId) {
                if (cardId > 0) {
                    navController.previousBackStackEntry?.savedStateHandle?.clearPendingAddStorageDefaults()
                    null
                } else {
                    navController.previousBackStackEntry?.savedStateHandle?.consumePendingAddStorageDefaults()
                }
            }

            takagi.ru.monica.ui.screens.AddEditBankCardScreen(
                viewModel = bankCardViewModel,
                cardId = if (cardId > 0) cardId else null,
                initialCategoryId = pendingStorageDefaults?.categoryId,
                initialStorageExplicit = pendingStorageDefaults?.explicit == true,
                initialKeePassDatabaseId = pendingStorageDefaults?.keepassDatabaseId,
                initialKeePassGroupPath = pendingStorageDefaults?.keepassGroupPath,
                initialMdbxDatabaseId = pendingStorageDefaults?.mdbxDatabaseId,
                initialMdbxFolderId = pendingStorageDefaults?.mdbxFolderId,
                initialBitwardenVaultId = pendingStorageDefaults?.bitwardenVaultId,
                initialBitwardenFolderId = pendingStorageDefaults?.bitwardenFolderId,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
            }
        }

        composable(
            route = Screen.AddEditDocument.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            AddEditRouteContent {
            val documentId = backStackEntry.arguments?.getString("documentId")?.toLongOrNull() ?: -1L
            val pendingStorageDefaults = rememberInitialAddStorage(backStackEntry, documentId) {
                if (documentId > 0) {
                    navController.previousBackStackEntry?.savedStateHandle?.clearPendingAddStorageDefaults()
                    null
                } else {
                    navController.previousBackStackEntry?.savedStateHandle?.consumePendingAddStorageDefaults()
                }
            }

            takagi.ru.monica.ui.screens.AddEditDocumentScreen(
                viewModel = documentViewModel,
                documentId = if (documentId > 0) documentId else null,
                initialCategoryId = pendingStorageDefaults?.categoryId,
                initialStorageExplicit = pendingStorageDefaults?.explicit == true,
                initialKeePassDatabaseId = pendingStorageDefaults?.keepassDatabaseId,
                initialKeePassGroupPath = pendingStorageDefaults?.keepassGroupPath,
                initialMdbxDatabaseId = pendingStorageDefaults?.mdbxDatabaseId,
                initialMdbxFolderId = pendingStorageDefaults?.mdbxFolderId,
                initialBitwardenVaultId = pendingStorageDefaults?.bitwardenVaultId,
                initialBitwardenFolderId = pendingStorageDefaults?.bitwardenFolderId,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
            }
        }

        composable(
            route = Screen.AddEditBillingAddress.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            AddEditRouteContent {
            val addressId = backStackEntry.arguments?.getString("addressId")?.toLongOrNull() ?: -1L
            val pendingStorageDefaults = rememberInitialAddStorage(backStackEntry, addressId) {
                if (addressId > 0) {
                    navController.previousBackStackEntry?.savedStateHandle?.clearPendingAddStorageDefaults()
                    null
                } else {
                    navController.previousBackStackEntry?.savedStateHandle?.consumePendingAddStorageDefaults()
                }
            }

            AddEditBillingAddressScreen(
                viewModel = billingAddressViewModel,
                addressId = if (addressId > 0) addressId else null,
                initialCategoryId = pendingStorageDefaults?.categoryId,
                initialMdbxDatabaseId = pendingStorageDefaults?.mdbxDatabaseId,
                initialMdbxFolderId = pendingStorageDefaults?.mdbxFolderId,
                requiresSupportedLocation = pendingStorageDefaults?.keepassDatabaseId != null || pendingStorageDefaults?.bitwardenVaultId != null,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
            }
        }

        composable(
            route = "bank_card_detail/{cardId}",
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val cardId = backStackEntry.arguments?.getString("cardId")?.toLongOrNull() ?: -1L

            if (cardId > 0) {
                takagi.ru.monica.ui.screens.BankCardDetailScreen(
                    viewModel = bankCardViewModel,
                    cardId = cardId,
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    onEditCard = { id ->
                        navController.navigate(Screen.AddEditBankCard.createRoute(id))
                    }
                )
            }
        }

        composable(
            route = Screen.AddEditNote.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            AddEditRouteContent {
            val noteId = backStackEntry.arguments?.getString("noteId")?.toLongOrNull() ?: -1L
            val pendingStorageDefaults = rememberInitialAddStorage(backStackEntry, noteId) {
                if (noteId > 0) {
                    navController.previousBackStackEntry?.savedStateHandle?.clearPendingAddStorageDefaults()
                    null
                } else {
                    navController.previousBackStackEntry?.savedStateHandle?.consumePendingAddStorageDefaults()
                }
            }

            takagi.ru.monica.ui.screens.AddEditNoteScreen(
                noteId = noteId,
                initialCategoryId = pendingStorageDefaults?.categoryId,
                initialStorageExplicit = pendingStorageDefaults?.explicit == true,
                initialKeePassDatabaseId = pendingStorageDefaults?.keepassDatabaseId,
                initialKeePassGroupPath = pendingStorageDefaults?.keepassGroupPath,
                initialMdbxDatabaseId = pendingStorageDefaults?.mdbxDatabaseId,
                initialMdbxFolderId = pendingStorageDefaults?.mdbxFolderId,
                initialBitwardenVaultId = pendingStorageDefaults?.bitwardenVaultId,
                initialBitwardenFolderId = pendingStorageDefaults?.bitwardenFolderId,
                onNavigateBack = {
                    navController.popBackStack()
                },
                viewModel = noteViewModel
            )
            }
        }

        composable(
            route = Screen.AddEditSend.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            AddEditRouteContent {
            val pendingSendDraft = remember(backStackEntry) {
                navController.previousBackStackEntry?.savedStateHandle?.consumePendingSendDraft()
            }

            AddEditSendScreen(
                sendState = bitwardenViewModel.sendState.collectAsState().value,
                sendCreateSuccessVersion = bitwardenViewModel.sendCreateSuccessVersion.collectAsState().value,
                vaults = bitwardenViewModel.vaults.collectAsState().value,
                activeVault = bitwardenViewModel.activeVault.collectAsState().value,
                unlockStateByVault = bitwardenViewModel.unlockStateByVault.collectAsState().value,
                initialTitle = pendingSendDraft?.title.orEmpty(),
                initialText = pendingSendDraft?.text.orEmpty(),
                initialNotes = pendingSendDraft?.notes.orEmpty(),
                localDrafts = bitwardenViewModel.localSendDrafts.collectAsState().value,
                draftsUnavailable = bitwardenViewModel.localSendDraftsUnavailable.collectAsState().value,
                onRefreshDrafts = bitwardenViewModel::refreshLocalSendDrafts,
                onDiscardDraft = bitwardenViewModel::discardLocalSendDraft,
                onSubmitStoredDraft = bitwardenViewModel::submitStoredSendDraft,
                    onLeaveForeground = bitwardenViewModel::leaveSendEditorForeground,
                onSaveDraft = { vaultId, draft, uri, fileName ->
                    bitwardenViewModel.saveSendDraft(vaultId, draft, fileUri = uri, fileName = fileName)
                },
                onNavigateBack = {
                    navController.popBackStack()
                },
                onCreate = { vaultId, title, text, notes, password, maxAccessCount, hideEmail, hiddenText, expireInDays ->
                    bitwardenViewModel.createTextSend(
                        vaultId = vaultId,
                        title = title,
                        text = text,
                        notes = notes,
                        password = password,
                        maxAccessCount = maxAccessCount,
                        hideEmail = hideEmail,
                        hiddenText = hiddenText,
                        expireInDays = expireInDays
                    )
                },
                onCreateFile = { vaultId, title, fileUri, fileName, notes, password, maxAccessCount, hideEmail, expireInDays ->
                    bitwardenViewModel.createFileSend(
                        vaultId = vaultId,
                        title = title,
                        fileUri = fileUri,
                        fileName = fileName,
                        notes = notes,
                        password = password,
                        maxAccessCount = maxAccessCount,
                        hideEmail = hideEmail,
                        expireInDays = expireInDays
                    )
                }
            )
            }
        }

        composable(
            route = Screen.NoteDetail.route,
            arguments = listOf(
                navArgument("highlight") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            ),
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val noteId = backStackEntry.arguments?.getString("noteId")?.toLongOrNull() ?: -1L
            val highlightQuery = backStackEntry.arguments
                ?.getString("highlight")
                ?.trim()
                ?.takeIf { it.isNotBlank() }

            if (noteId > 0) {
                takagi.ru.monica.ui.screens.NoteDetailScreen(
                    viewModel = noteViewModel,
                    noteId = noteId,
                    initialHighlightQuery = highlightQuery,
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    onEditNote = { id ->
                        navController.navigate(Screen.AddEditNote.createRoute(id))
                    },
                    onCreateSend = { title, text ->
                        navController.currentBackStackEntry
                            ?.savedStateHandle
                            ?.setPendingSendDraft(
                                PendingSendDraft(
                                    title = title,
                                    text = text
                                )
                            )
                        navController.navigate(Screen.AddEditSend.createRoute()) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(
            route = Screen.DocumentDetail.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val documentId = backStackEntry.arguments?.getString("documentId")?.toLongOrNull() ?: -1L

            if (documentId > 0) {
                takagi.ru.monica.ui.screens.DocumentDetailScreen(
                    viewModel = documentViewModel,
                    documentId = documentId,
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    onEditDocument = { id ->
                        navController.navigate(Screen.AddEditDocument.createRoute(id))
                    }
                )
            }
        }

        composable(
            route = Screen.BillingAddressDetail.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val addressId = backStackEntry.arguments?.getString("addressId")?.toLongOrNull() ?: -1L

            if (addressId > 0) {
                BillingAddressDetailScreen(
                    viewModel = billingAddressViewModel,
                    addressId = addressId,
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    onEditAddress = { id ->
                        navController.navigate(Screen.AddEditBillingAddress.createRoute(id))
                    }
                )
            }
        }

        composable(
            route = Screen.PasswordDetail.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val passwordId = backStackEntry.arguments?.getString("passwordId")?.toLongOrNull() ?: -1L
            val scope = rememberCoroutineScope()

            if (passwordId > 0) {
                val navigateBackFromPasswordDetail = back@{
                    if (navController.currentBackStackEntry !== backStackEntry) return@back
                    val popped = navController.popBackStack()
                    if (!popped) {
                        navController.navigate(Screen.Main.createRoute()) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
                takagi.ru.monica.ui.screens.PasswordDetailDestination(viewModel, passwordId,
                    onUnavailable = { message ->
                        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                        navigateBackFromPasswordDetail()
                    },
                    redirect = { entry ->
                        val target = when {
                            entry.isWifiEntry() -> Screen.WifiDetail.createRoute(passwordId)
                            entry.isSshKeyEntry() -> Screen.SshKeyDetail.createRoute(passwordId)
                            entry.isBarcodeEntry() -> Screen.BarcodeDetail.createRoute(passwordId)
                            else -> null
                        }
                        if (target != null) scope.launch {
                            backStackEntry.lifecycle.currentStateFlow.first { it == androidx.lifecycle.Lifecycle.State.RESUMED }
                            if (navController.currentBackStackEntry === backStackEntry) navController.navigate(target) {
                                popUpTo(Screen.PasswordDetail.route) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                        target != null
                    }
                ) { initialDetailSnapshot ->
                    androidx.compose.runtime.CompositionLocalProvider(
                        takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
                    ) {
                        takagi.ru.monica.ui.screens.PasswordDetailScreen(
                        viewModel = viewModel,
                        passkeyViewModel = passkeyViewModel,
                        noteViewModel = noteViewModel,
                        passwordId = passwordId,
                        initialSnapshot = initialDetailSnapshot,
                        biometricEnabled = settings.biometricEnabled,
                        iconCardsEnabled = settings.iconCardsEnabled && settings.passwordPageIconEnabled,
                        unmatchedIconHandlingStrategy = settings.unmatchedIconHandlingStrategy,
                        enableSharedBounds = false,
                        onNavigateBack = navigateBackFromPasswordDetail,
                        onOpenBoundNote = { noteId ->
                            scope.launch {
                                navController.navigate(Screen.NoteDetail.createRoute(noteId)) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onOpenPassword = { targetPasswordId ->
                            scope.launch {
                                navController.navigate(Screen.PasswordDetail.createRoute(targetPasswordId)) {
                                    popUpTo(Screen.PasswordDetail.route) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        },
                        onCreateSend = { title, text ->
                            navController.currentBackStackEntry
                                ?.savedStateHandle
                                ?.setPendingSendDraft(
                                    PendingSendDraft(
                                        title = title,
                                        text = text
                                    )
                                )
                            navController.navigate(Screen.AddEditSend.createRoute()) {
                                launchSingleTop = true
                            }
                        },
                        onEditPassword = { id ->
                            scope.launch {
                                navController.navigate(Screen.AddEditPassword.createRoute(id)) {
                                    launchSingleTop = true
                                }
                            }
                        }
                    )
                    }
                }
            }
        }

        composable(Screen.QrScanner.route) {
            takagi.ru.monica.ui.screens.QrScannerScreen(
                onQrCodeScanned = { qrData ->
                    // 将QR码数据保存到前一个页面的savedStateHandle
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set("qr_result", qrData)
                    navController.popBackStack()
                },
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = Screen.SteamQrScan.route,
            arguments = listOf(
                navArgument(Screen.SteamQrScan.ARG_ACCOUNT_ID) {
                    type = NavType.LongType
                    defaultValue = 0L
                }
            ),
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val initialSteamAccountId = backStackEntry.arguments
                ?.getLong(Screen.SteamQrScan.ARG_ACCOUNT_ID)
                ?.takeIf { it != 0L }
            SteamQrScannerScreen(
                initialAccountId = initialSteamAccountId,
                onQrCodeScanned = { qrData, accountId ->
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set("steam_qr_result", qrData)
                    if (accountId != null) {
                        navController.previousBackStackEntry
                            ?.savedStateHandle
                            ?.set("steam_qr_account_id", accountId)
                    }
                    navController.popBackStack()
                },
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.FidoQrScan.route) {
            takagi.ru.monica.ui.scanner.UnifiedQrScannerScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // 快速扫码添加验证器：单条直接保存，迁移二维码先预览再批量保存
        composable(Screen.QuickTotpScan.route) {
            val context = LocalContext.current
            val screenStrings = rememberScreenStrings()
            var pendingMigrationItems by remember {
                mutableStateOf<List<takagi.ru.monica.util.TotpParseResult>?>(null)
            }
            var isMigrationSaving by remember { mutableStateOf(false) }

            fun quickScanTargetsForCurrentFilter(): List<StorageTarget> {
                return when (val filter = totpViewModel.categoryFilter.value) {
                    TotpCategoryFilter.All,
                    TotpCategoryFilter.Local,
                    TotpCategoryFilter.Starred,
                    TotpCategoryFilter.Uncategorized,
                    TotpCategoryFilter.LocalStarred,
                    TotpCategoryFilter.LocalUncategorized -> listOf(StorageTarget.MonicaLocal(null))
                    is TotpCategoryFilter.Custom -> listOf(StorageTarget.MonicaLocal(filter.categoryId))
                    is TotpCategoryFilter.KeePassDatabase -> listOf(StorageTarget.KeePass(filter.databaseId, null))
                    is TotpCategoryFilter.KeePassGroupFilter -> listOf(StorageTarget.KeePass(filter.databaseId, filter.groupPath))
                    is TotpCategoryFilter.KeePassDatabaseStarred -> listOf(StorageTarget.KeePass(filter.databaseId, null))
                    is TotpCategoryFilter.KeePassDatabaseUncategorized -> listOf(StorageTarget.KeePass(filter.databaseId, null))
                    is TotpCategoryFilter.BitwardenVault -> listOf(StorageTarget.Bitwarden(filter.vaultId, null))
                    is TotpCategoryFilter.BitwardenFolderFilter -> listOf(StorageTarget.Bitwarden(filter.vaultId, filter.folderId))
                    is TotpCategoryFilter.BitwardenVaultStarred -> listOf(StorageTarget.Bitwarden(filter.vaultId, null))
                    is TotpCategoryFilter.BitwardenVaultUncategorized -> listOf(StorageTarget.Bitwarden(filter.vaultId, null))
                    is TotpCategoryFilter.MdbxDatabase -> listOf(StorageTarget.Mdbx(filter.databaseId))
                }
            }

            if (pendingMigrationItems == null) {
                takagi.ru.monica.ui.scanner.UnifiedQrScannerScreen(
                    onAuthenticatorScanned = onQrCodeScanned@{ qrData ->
                    fun resolveTitle(item: takagi.ru.monica.util.TotpParseResult): String {
                        return item.suggestedTitle.ifBlank { screenStrings.get(R.string.untitled) }
                    }

                    fun saveScannedTotp(
                        title: String,
                        totpData: takagi.ru.monica.data.model.TotpData,
                        onComplete: (Boolean, String?) -> Unit
                    ) {
                        var failureMessage: String? = null
                        totpViewModel.saveTotpAcrossTargets(
                            id = null,
                            title = title,
                            notes = "",
                            totpData = totpData,
                            isFavorite = false,
                            targets = quickScanTargetsForCurrentFilter(),
                            onFailure = { message -> failureMessage = message },
                            onComplete = { saved -> onComplete(saved, failureMessage) }
                        )
                    }

                    when (val scanResult = takagi.ru.monica.util.TotpUriParser.parseScannedContent(qrData)) {
                        is takagi.ru.monica.util.TotpScanParseResult.Single -> {
                            val title = resolveTitle(scanResult.item)
                            val existingItem = totpViewModel.findTotpBySecret(scanResult.item.totpData.secret)
                            if (existingItem != null) {
                                Toast.makeText(
                                    context,
                                    screenStrings.get(R.string.qr_authenticator_duplicate, existingItem.title),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                saveScannedTotp(title, scanResult.item.totpData) { saved, failureMessage ->
                                    Toast.makeText(
                                        context,
                                        if (saved) {
                                            screenStrings.get(R.string.qr_authenticator_added, title)
                                        } else {
                                            failureMessage
                                                ?: screenStrings.get(R.string.save_failed_with_error, title)
                                        },
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                        is takagi.ru.monica.util.TotpScanParseResult.Multiple -> {
                            pendingMigrationItems = scanResult.items
                            return@onQrCodeScanned
                        }
                        is takagi.ru.monica.util.TotpScanParseResult.MigrationFailure -> {
                            Toast.makeText(
                                context,
                                screenStrings.get(
                                    takagi.ru.monica.ui.components.migrationFailureMessageRes(scanResult.reason)
                                ),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        takagi.ru.monica.util.TotpScanParseResult.UnsupportedPhoneFactor -> {
                            Toast.makeText(
                                context,
                                screenStrings.get(R.string.qr_phonefactor_not_supported),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        takagi.ru.monica.util.TotpScanParseResult.InvalidFormat -> {
                            Toast.makeText(
                                context,
                                screenStrings.get(R.string.qr_invalid_authenticator),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    navController.popBackStack()
                    },
                    onNavigateBack = {
                        navController.popBackStack()
                    }
                )
            } else {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface
                ) {}
            }

            pendingMigrationItems?.let { migrationItems ->
                val targets = quickScanTargetsForCurrentFilter()
                takagi.ru.monica.ui.components.TotpMigrationReviewDialog(
                    items = migrationItems,
                    existingTitleFor = { data ->
                        totpViewModel.findTotpByData(data, targets)?.title
                    },
                    isSaving = isMigrationSaving,
                    onDismiss = {
                        pendingMigrationItems = null
                        isMigrationSaving = false
                        navController.popBackStack()
                    },
                    onImport = { selectedItems ->
                        isMigrationSaving = true
                        totpViewModel.saveTotpMigrationBatch(
                            items = selectedItems,
                            targets = targets,
                            onComplete = { result ->
                                isMigrationSaving = false
                                Toast.makeText(
                                    context,
                                    screenStrings.get(
                                        R.string.qr_authenticator_migration_result,
                                        result.importedCount,
                                        result.duplicateCount,
                                        result.failedCount
                                    ),
                                    Toast.LENGTH_LONG
                                ).show()
                                if (result.importedCount > 0) {
                                    totpViewModel.revealSavedTotpTargets(targets)
                                    pendingMigrationItems = null
                                    navController.popBackStack()
                                }
                            }
                        )
                    }
                )
            }
        }

        // 导出数据
        composable(
            route = Screen.ExportData.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            val dataExportImportViewModel: takagi.ru.monica.viewmodel.DataExportImportViewModel = viewModel {
                takagi.ru.monica.viewmodel.DataExportImportViewModel(
                    secureItemRepository,
                    repository,
                    navController.context
                )
            }
            val settings by settingsViewModel.settings.collectAsState()
            takagi.ru.monica.ui.screens.ExportDataScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onExportZip = { uri, preferences, password, source, progress ->
                    dataExportImportViewModel.exportZipBackup(uri, preferences, password, source, progress)
                },
                onExportKdbx = { uri, password, source, progress ->
                    dataExportImportViewModel.exportKdbxBackup(uri, password, source, progress)
                },
                onExportBitwardenJson = { uri, password, source, permit, progress ->
                    dataExportImportViewModel.exportBitwardenJson(uri, password, source, permit, progress)
                },
                biometricEnabled = settings.biometricEnabled,
                onLoadSteamMaFileCandidates = { source ->
                    dataExportImportViewModel.loadSteamMaFileExportCandidates(source)
                },
                onExportSteamMaFile = { uri, accountIds, source, progress ->
                    dataExportImportViewModel.exportSteamMaFile(uri, accountIds, source, progress)
                }
            )
        }

        // 导入数据
        composable(
            route = Screen.ImportData.routePattern,
            arguments = listOf(navArgument("fromApps") {
                type = NavType.BoolType
                defaultValue = true
            }),
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val dataExportImportViewModel: takagi.ru.monica.viewmodel.DataExportImportViewModel = viewModel {
                takagi.ru.monica.viewmodel.DataExportImportViewModel(
                    secureItemRepository,
                    repository,
                    navController.context
                )
            }
            var importDestinationKey by androidx.compose.runtime.saveable.rememberSaveable {
                mutableStateOf(takagi.ru.monica.credentialexchange.ImportDestination.Local.key)
            }
            val importDestination = takagi.ru.monica.credentialexchange.ImportDestination.fromKey(importDestinationKey)
            val importSummary by dataExportImportViewModel.lastImportSummary.collectAsState()
            val importProgress by dataExportImportViewModel.importProgress.collectAsState()
            takagi.ru.monica.ui.screens.ImportDataScreen(
                authenticatorModel = totpViewModel,
                initialApplicationSource = backStackEntry.arguments?.getBoolean("fromApps") ?: true,
                destination = importDestination,
                onDestinationChange = { importDestinationKey = it.key; dataExportImportViewModel.clearImportSummary() },
                importSummary = importSummary,
                importProgress = importProgress,
                onResetSummary = { dataExportImportViewModel.clearImportSummary() },
                onImportExchange = { dataExportImportViewModel.importCredentialExchange(it, importDestination) },
                onNavigateBack = {
                    navController.popBackStack()
                },
                onImport = { uri ->
                    dataExportImportViewModel.importData(uri, destination = importDestination)
                },
                onImportChromeCsv = { uri ->
                    dataExportImportViewModel.importChromeCsv(uri, destination = importDestination)
                },
                onImportKeePassCsv = { uri ->
                    dataExportImportViewModel.importKeePassCsv(uri, destination = importDestination)
                },
                onImportBitwardenCsv = { uri ->
                    dataExportImportViewModel.importBitwardenCsv(uri, destination = importDestination)
                },
                onPreviewBitwardenJson = { uri, password ->
                    dataExportImportViewModel.previewBitwardenJson(uri, password)
                },
                onImportBitwardenJson = { uri, password, approved ->
                    dataExportImportViewModel.importBitwardenJson(uri, password, importDestination, approved)
                },
                onImportBitwardenAuthenticatorCsv = { uri ->
                    dataExportImportViewModel.importBitwardenAuthenticatorCsv(uri, destination = importDestination)
                },
                onImportOnePassword = { uri ->
                    dataExportImportViewModel.importOnePassword(uri, importDestination)
                },
                onImportProtonPassCsv = { uri ->
                    dataExportImportViewModel.importProtonPassCsv(uri, destination = importDestination)
                },
                onImportPasswordKeyboardCsv = { uri, tagHandling ->
                    dataExportImportViewModel.importPasswordKeyboardCsv(uri, tagHandling, destination = importDestination)
                },
                onImportAegis = { uri ->
                    dataExportImportViewModel.importAegisJson(uri, destination = importDestination)
                },
                onImportEncryptedAegis = { uri, password ->
                    dataExportImportViewModel.importEncryptedAegisJson(uri, password, destination = importDestination)
                },
                onImportSteamMaFile = { uri ->
                    dataExportImportViewModel.importSteamMaFile(uri)
                },
                onBeginSteamLoginImport = { userName, password, customName ->
                    dataExportImportViewModel.beginSteamLoginImport(userName, password, customName)
                },
                onSubmitSteamLoginImportCode = { pendingSessionId, code, confirmationType, customName ->
                    dataExportImportViewModel.submitSteamLoginImportCode(
                        pendingSessionId = pendingSessionId,
                        code = code,
                        confirmationType = confirmationType,
                        customName = customName
                    )
                },
                onConfirmSteamLoginImport = dataExportImportViewModel::confirmSteamLoginImport,
                onClearSteamLoginImportSession = { sessionId ->
                    dataExportImportViewModel.clearSteamLoginImportSession(sessionId)
                },
                onImportZip = { uri, password, restoreConfig ->
                    dataExportImportViewModel.importZipBackup(uri, password, destination = importDestination,
                        restoreMonicaConfig = restoreConfig)
                },
                onImportStratum = { uri, password ->
                    dataExportImportViewModel.importStratum(uri, password, destination = importDestination)
                },
                onImportKdbx = { uri, password, keyFileUri ->
                    val ctx = navController.context.applicationContext
                    val result = keePassViewModel.importFromLocalKdbx(
                        context = ctx,
                        sourceUri = uri,
                        kdbxPassword = password,
                        keyFileUri = keyFileUri
                    )
                    result.fold(
                        onSuccess = { count: Int -> Result.success(count) },
                        onFailure = { error: Throwable -> Result.failure(error) }
                    )
                }
            )
        }

        composable(
            route = Screen.ChangePassword.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
                takagi.ru.monica.ui.screens.ChangePasswordScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    securityManager = securityManager
                )
            }
        }

        composable(
            route = Screen.SecurityQuestion.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
                SecurityQuestionsSetupScreen(
                    securityManager = securityManager,
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    onSetupComplete = {
                        navController.popBackStack()
                    }
                )
            }
        }

        composable(
            route = Screen.Settings.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { when {
                    targetState.destination.route != Screen.ColorSchemeSelection.route -> easyNotesScreenExit()
                    currentSettings.reduceAnimations -> ExitTransition.None
                    else -> parallaxExitToLeft(appearanceDirection)
                } },
            popEnterTransition = { when {
                    initialState.destination.route != Screen.ColorSchemeSelection.route -> easyNotesScreenEnter()
                    currentSettings.reduceAnimations -> EnterTransition.None
                    else -> parallaxEnterFromLeft(appearanceDirection)
                } },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            val scope = rememberCoroutineScope()

            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            SettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onResetPassword = {
                    navController.navigate(Screen.ResetPassword.createRoute()) {
                        launchSingleTop = true
                    }
                },
                onSecurityQuestions = {
                    navController.navigate(Screen.SecurityQuestionsSetup.route) {
                        launchSingleTop = true
                    }
                },
                onNavigateToMasterPasswordLocking = {
                    navController.navigate(Screen.MasterPasswordLockingSettings.route) {
                        launchSingleTop = true
                    }
                },
                onNavigateToSyncBackup = {
                    navController.navigate(Screen.SyncBackup.route)
                },
                onNavigateToAutofill = {
                    navController.navigate(Screen.AutofillSettings.route)
                },
                onNavigateToPasskeySettings = {
                    navController.navigate(Screen.PasskeySettings.route)
                },
                onNavigateToBottomNavSettings = {
                    navController.navigate(Screen.BottomNavSettings.route)
                },
                onNavigateToColorScheme = {
                    navController.navigate(Screen.ColorSchemeSelection.route)
                },
                onSecurityAnalysis = {
                    navController.navigate(Screen.SecurityAnalysis.route)
                },
                onNavigateToDeveloperSettings = {
                    navController.navigate(Screen.DeveloperSettings.route)
                },
                onNavigateToOpenSourceLicenses = { navController.navigate(Screen.OpenSourceLicenses.route) },
                onNavigateToPermissionManagement = {
                    navController.navigate(Screen.PermissionManagement.route)
                },
                onNavigateToSupportAuthor = { navController.navigate(Screen.SupportAuthor.route) },
                onNavigateToMonicaPlus = {
                    android.util.Log.d("MainActivity", "Navigating to Monica Plus"); navController.navigate(Screen.MonicaPlus.route)
                },
                onNavigateToExtensions = {
                    navController.navigate(Screen.Extensions.route)
                },
                onNavigateToPageCustomization = {
                    navController.navigate(Screen.PageAdjustmentCustomization.route)
                },
                onNavigateToMdbx = {
                    navController.navigate(Screen.MdbxManager.createRoute()) {
                        popUpTo(Screen.MdbxManager.routePattern) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onClearAllData = { passwords, totp, notes, documents, bankCards, history ->
                    clearDataViewModel.start(takagi.ru.monica.data.ClearDataSelection(
                        passwords, totp, notes, documents, bankCards, history,
                    ))
                }
            )
            }
        }

        composable(
            route = Screen.MasterPasswordLockingSettings.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
                MasterPasswordLockingSettingsScreen(
                    viewModel = settingsViewModel,
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    onResetPassword = {
                        navController.navigate(Screen.ResetPassword.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onSecurityQuestions = {
                        navController.navigate(Screen.SecurityQuestionsSetup.route) {
                            launchSingleTop = true
                        }
                    },
                    onBackup = { navController.navigate(Screen.SyncBackup.route) { launchSingleTop = true } }
                )
            }
        }

        composable(
            route = Screen.BottomNavSettings.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            BottomNavSettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
            }
        }

        composable(
            route = Screen.ResetPassword.route,
            arguments = listOf(navArgument("skipCurrentPassword") {
                type = NavType.BoolType
                defaultValue = false
            }),
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val skipCurrentPassword = backStackEntry.arguments?.getBoolean("skipCurrentPassword") ?: false
            val recoveryPermit = remember(backStackEntry) { pendingRecoveryPermit }
            DisposableEffect(backStackEntry) {
                onDispose {
                    recoveryPermit?.let(securityManager::cancelRecovery)
                    if (pendingRecoveryPermit === recoveryPermit) pendingRecoveryPermit = null
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            ResetPasswordScreen(
                securityManager = securityManager,
                skipCurrentPassword = skipCurrentPassword,
                recoveryPermit = recoveryPermit,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onResetSuccess = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                }
            )
            }
        }

        composable(Screen.ForgotPassword.route) {
            // Check if security questions are set and route accordingly
            LaunchedEffect(Unit) {
                if (securityManager.areSecurityQuestionsSet()) {
                    navController.navigate(Screen.SecurityQuestionsVerification.route) {
                        popUpTo(Screen.ForgotPassword.route) { inclusive = true }
                    }
                }
            }

            // Show full reset option if no security questions are set
            if (!securityManager.areSecurityQuestionsSet()) {
                ForgotPasswordScreen(
                    viewModel = viewModel,
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    onResetComplete = {
                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }
        }

        composable(
            route = Screen.SecurityQuestionsSetup.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            SecurityQuestionsSetupScreen(
                securityManager = securityManager,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onSetupComplete = {
                    navController.popBackStack()
                }
            )
            }
        }

        composable(
            route = Screen.SecurityQuestionsVerification.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            SecurityQuestionsVerificationScreen(
                securityManager = securityManager,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onVerificationSuccess = { permit ->
                    pendingRecoveryPermit?.let(securityManager::cancelRecovery)
                    pendingRecoveryPermit = permit
                    navController.navigate(Screen.ResetPassword.createRoute(skipCurrentPassword = true)) {
                        popUpTo(Screen.SecurityQuestionsVerification.route) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Screen.SupportAuthor.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            SupportAuthorScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onRequestPermission = onPermissionRequested
            )
        }

        composable(
            route = Screen.FolderBackup.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            takagi.ru.monica.ui.screens.FolderBackupScreen(
                onNavigateBack = { navController.popBackStack() },
                passwordRepository = repository,
                secureItemRepository = secureItemRepository,
            )
        }

        composable(
            route = Screen.WebDavBackup.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            WebDavBackupScreen(
                passwordRepository = repository,
                secureItemRepository = secureItemRepository,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = Screen.OneDriveBackup.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            OneDriveBackupScreen(
                passwordRepository = repository,
                secureItemRepository = secureItemRepository,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = Screen.GoogleDriveBackup.route,
            enterTransition = { easyNotesScreenEnter() }, exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() }, popExitTransition = { easyNotesScreenExit() },
        ) {
            GoogleDriveBackupScreen(repository, secureItemRepository) { navController.popBackStack() }
        }

        composable(
            route = Screen.MdbxManager.routePattern,
            arguments = listOf(
                navArgument(Screen.MdbxManager.ARG_DATABASE_ID) {
                    type = NavType.LongType
                    defaultValue = -1L
                },
                navArgument(Screen.MdbxManager.ARG_PAGE) {
                    type = NavType.StringType
                    defaultValue = Screen.MdbxManager.PAGE_HOME
                }
            ),
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val initialDatabaseId = backStackEntry.arguments
                ?.getLong(Screen.MdbxManager.ARG_DATABASE_ID)
                ?.takeIf { it > 0L }
            val initialPage = when (
                backStackEntry.arguments?.getString(Screen.MdbxManager.ARG_PAGE)
            ) {
                Screen.MdbxManager.PAGE_COMMIT_HISTORY -> MdbxManagerInitialPage.COMMIT_HISTORY
                else -> if (initialDatabaseId != null) {
                    MdbxManagerInitialPage.DETAIL
                } else {
                    MdbxManagerInitialPage.HOME
                }
            }
            MdbxManagerScreen(
                viewModel = mdbxViewModel,
                initialDatabaseId = initialDatabaseId,
                initialPage = initialPage,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToLocalCreate = {
                    navController.navigate(Screen.MdbxLocalCreate.route)
                },
                onNavigateToLocalOpen = {
                    navController.navigate(Screen.MdbxLocalOpen.route)
                },
                onNavigateToWebDavCreate = {
                    navController.navigate(Screen.MdbxWebDavCreate.route)
                },
                onNavigateToWebDavOpen = {
                    navController.navigate(Screen.MdbxWebDavOpen.route)
                },
                onNavigateToOneDriveCreate = {
                    navController.navigate(Screen.MdbxOneDriveCreate.route)
                },
                onNavigateToOneDriveOpen = {
                    navController.navigate(Screen.MdbxOneDriveOpen.route)
                },
                onNavigateToGoogleDriveCreate = { navController.navigate(Screen.MdbxGoogleDriveCreate.route) },
                onNavigateToGoogleDriveOpen = { navController.navigate(Screen.MdbxGoogleDriveOpen.route) }
            )
        }

        composable(
            route = Screen.ApiTokens.route,
            arguments = listOf(navArgument("databaseId") { type = NavType.LongType; defaultValue = -1L }),
            enterTransition = { easyNotesScreenEnter() }, exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() }, popExitTransition = { easyNotesScreenExit() },
        ) { entry ->
            takagi.ru.monica.ui.screens.NativeApiTokensScreen(
                viewModel = mdbxViewModel,
                appSettings = settings,
                initialDatabaseId = entry.arguments?.getLong("databaseId")?.takeIf { it > 0 },
                onNavigateBack = { navController.popBackStack() },
                onOpen = { id, tokenId -> navController.navigate(Screen.ApiTokenDetail.createRoute(id, tokenId)) },
                onCreate = { id -> navController.navigate(Screen.AddEditApiToken.createRoute(id)) },
                onManageDatabases = { navController.navigate(Screen.MdbxManager.createRoute()) },
            )
        }

        composable(
            route = Screen.ApiTokenDetail.route,
            arguments = listOf(navArgument("databaseId") { type = NavType.LongType }, navArgument("entryId") { type = NavType.StringType }),
            enterTransition = { easyNotesScreenEnter() }, exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() }, popExitTransition = { easyNotesScreenExit() },
        ) { entry ->
            val databaseId = entry.arguments!!.getLong("databaseId")
            val entryId = entry.arguments!!.getString("entryId")!!
            takagi.ru.monica.ui.screens.ApiTokenDetailScreen(mdbxViewModel, databaseId, entryId,
                onNavigateBack = { navController.popBackStack() },
                onEdit = { navController.navigate(Screen.AddEditApiToken.createRoute(databaseId, entryId)) })
        }

        composable(
            route = Screen.AddEditApiToken.route,
            arguments = listOf(
                navArgument("databaseId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("entryId") { type = NavType.StringType; defaultValue = "" },
                navArgument("folderId") { type = NavType.StringType; defaultValue = "" },
            ),
            enterTransition = { easyNotesScreenEnter() }, exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() }, popExitTransition = { easyNotesScreenExit() },
        ) { entry ->
            val databaseId = entry.arguments?.getLong("databaseId")?.takeIf { it > 0 }
            val entryId = entry.arguments?.getString("entryId")?.takeIf { it.isNotBlank() }
            takagi.ru.monica.ui.screens.AddEditApiTokenScreen(mdbxViewModel, databaseId, entryId,
                initialFolderId = entry.arguments?.getString("folderId")?.takeIf { it.isNotBlank() },
                onNavigateBack = { navController.popBackStack() },
                onSaved = { saved ->
                    if (entryId != null) navController.popBackStack()
                    else navController.navigate(Screen.ApiTokenDetail.createRoute(saved.databaseId, saved.entryId)) {
                        popUpTo(Screen.AddEditApiToken.route) { inclusive = true }
                    }
                },
                onSwitchType = { type, selectedDatabaseId, selectedFolderId ->
                    val route = when (type) {
                        takagi.ru.monica.ui.components.EntryTypeChipOption.PASSWORD -> Screen.AddEditPassword.createRoute()
                        takagi.ru.monica.ui.components.EntryTypeChipOption.WIFI -> Screen.AddEditWifi.createRoute()
                        takagi.ru.monica.ui.components.EntryTypeChipOption.SSH_KEY -> Screen.AddEditSshKey.createRoute()
                        takagi.ru.monica.ui.components.EntryTypeChipOption.BARCODE -> Screen.AddEditPassword.createRoute(initialType = "barcode")
                        takagi.ru.monica.ui.components.EntryTypeChipOption.GPG_KEY -> Screen.AddEditPassword.createRoute(initialType = "GPG_KEY")
                        takagi.ru.monica.ui.components.EntryTypeChipOption.API_KEY -> Screen.AddEditPassword.createRoute(initialType = "API_KEY")
                        takagi.ru.monica.ui.components.EntryTypeChipOption.API_TOKEN -> null
                    }
                    if (route != null) {
                        if (type == takagi.ru.monica.ui.components.EntryTypeChipOption.PASSWORD ||
                            type == takagi.ru.monica.ui.components.EntryTypeChipOption.API_KEY ||
                            type == takagi.ru.monica.ui.components.EntryTypeChipOption.BARCODE) {
                            navController.previousBackStackEntry?.savedStateHandle?.setPendingAddStorageDefaults(
                                PendingAddStorageDefaults(mdbxDatabaseId = selectedDatabaseId,
                                    mdbxFolderId = selectedFolderId, explicit = selectedDatabaseId != null))
                        }
                        navController.navigate(route) {
                            popUpTo(Screen.AddEditApiToken.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                },
                onManageDatabases = { navController.navigate(Screen.MdbxManager.createRoute()) },
            )
        }

        composable(
            route = Screen.MdbxLocalCreate.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            MdbxLocalCreateScreen(
                viewModel = mdbxViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.MdbxLocalOpen.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            MdbxLocalOpenScreen(
                viewModel = mdbxViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.MdbxWebDavCreate.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            MdbxWebDavCreateScreen(
                viewModel = mdbxViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.MdbxWebDavOpen.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            MdbxWebDavOpenScreen(
                viewModel = mdbxViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.MdbxOneDriveCreate.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            MdbxOneDriveCreateScreen(
                viewModel = mdbxViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.MdbxOneDriveOpen.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            MdbxOneDriveOpenScreen(
                viewModel = mdbxViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.MdbxGoogleDriveCreate.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            MdbxOneDriveCreateScreen(
                viewModel = mdbxViewModel,
                google = true,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.MdbxGoogleDriveOpen.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            MdbxOneDriveOpenScreen(
                viewModel = mdbxViewModel,
                google = true,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.AutofillSettings.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
                AutofillSettingsV2Screen(
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    onNavigateToBlockedFields = {
                        navController.navigate(Screen.AutofillBlockedFields.route)
                    },
                    onNavigateToSaveBlockedTargets = {
                        navController.navigate(Screen.AutofillSaveBlockedTargets.route)
                    }
                )
            }
        }

        composable(
            route = Screen.AutofillBlockedFields.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
                AutofillBlockedFieldsScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    }
                )
            }
        }

        composable(
            route = Screen.AutofillSaveBlockedTargets.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
                AutofillSaveBlockedTargetsScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    }
                )
            }
        }

        composable(
            route = Screen.PasskeySettings.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
                takagi.ru.monica.ui.screens.PasskeySettingsScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    }
                )
            }
        }

        composable(
            route = Screen.PasskeyDetail.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val recordId = backStackEntry.arguments?.getString("recordId")?.toLongOrNull() ?: -1L
            takagi.ru.monica.ui.screens.PasskeyDetailScreen(
                recordId = recordId,
                passkeyViewModel = passkeyViewModel,
                passwordViewModel = viewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToPasswordDetail = { passwordId ->
                    navController.navigate(Screen.PasswordDetail.createRoute(passwordId))
                }
            )
        }

        composable(
            route = Screen.SecurityAnalysis.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            val context = LocalContext.current
            val passkeySupportCatalog = remember(context.applicationContext) {
                takagi.ru.monica.utils.PasskeySupportCatalog(context.applicationContext)
            }
            val securityViewModel: takagi.ru.monica.viewmodel.SecurityAnalysisViewModel = viewModel {
                takagi.ru.monica.viewmodel.SecurityAnalysisViewModel(
                    repository,
                    securityManager,
                    database.localKeePassDatabaseDao(),
                    database.bitwardenVaultDao(),
                    database.passkeyDao(),
                    passkeySupportCatalog,
                    labelContext = context.applicationContext
                )
            }
            val securitySettings by settingsViewModel.settings.collectAsState()
            val analysisData by securityViewModel.analysisData.collectAsState()
            var walletRefresh by rememberSaveable { mutableIntStateOf(0) }
            val walletScan = takagi.ru.monica.ui.cardwallet.rememberWalletExpiryScan(
                secureItemRepository, database, securityManager, bitwardenViewModel,
                securitySettings.securityAnalysisAutoEnabled, walletRefresh,
            )
            LaunchedEffect(securitySettings.securityAnalysisAutoEnabled) {
                securityViewModel.setAutoAnalysisEnabled(securitySettings.securityAnalysisAutoEnabled)
            }

            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            takagi.ru.monica.ui.screens.SecurityAnalysisScreen(
                analysisData = analysisData,
                autoAnalysisEnabled = securitySettings.securityAnalysisAutoEnabled,
                walletScan = walletScan,
                onScanWallet = { walletRefresh++ },
                onOpenWallet = { record ->
                    val route = if (record.type == takagi.ru.monica.data.ItemType.BANK_CARD) "bank_card_detail/${record.id}"
                        else Screen.DocumentDetail.createRoute(record.id)
                    navController.navigate(route) { launchSingleTop = true }
                },
                onStartAnalysis = {
                    walletRefresh++
                    securityViewModel.refreshRealtimeAnalysis()
                },
                onAutoAnalysisEnabledChange = { enabled ->
                    settingsViewModel.updateSecurityAnalysisAutoEnabled(enabled)
                },
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToPassword = { passwordId ->
                    navController.navigate(Screen.PasswordDetail.createRoute(passwordId))
                },
                onSelectScope = { scopeKey ->
                    securityViewModel.selectScope(scopeKey)
                }
            )
            }
        }
        
        composable(
            route = Screen.QuickSetup.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            val closeQuickSetup = {
                quickSetupDismissedThisSession = true
                if (!navController.popBackStack()) {
                    navController.navigate(Screen.Main.createRoute()) {
                        launchSingleTop = true
                    }
                }
            }
            QuickSetupScreen(
                settingsViewModel = settingsViewModel,
                securityManager = securityManager,
                onSkip = closeQuickSetup,
                onFinish = closeQuickSetup,
                onOpenMasterPassword = {
                    navController.navigate(
                        if (securityManager.isMasterPasswordSet()) {
                            Screen.ChangePassword.route
                        } else {
                            Screen.ResetPassword.createRoute(skipCurrentPassword = true)
                        }
                    )
                },
                onOpenSecurityQuestions = {
                    navController.navigate(Screen.SecurityQuestionsSetup.route)
                },
                onOpenAutofillSettings = {
                    navController.navigate(Screen.AutofillSettings.route)
                },
                onOpenBitwardenSettings = {
                    navController.navigate(Screen.BitwardenSettings.route)
                },
                onOpenWebDavBackup = {
                    navController.navigate(Screen.WebDavBackup.route)
                },
                onOpenLocalKeePass = {
                    navController.navigate(Screen.LocalKeePass.route)
                },
                onOpenImportData = { fromApps ->
                    navController.navigate(Screen.ImportData.createRoute(fromApps)) {
                        launchSingleTop = true
                    }
                },
                onOpenMonicaPlus = {
                    navController.navigate(Screen.MonicaPlus.route)
                }
            )
        }

        composable(
            route = Screen.DeveloperSettings.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            takagi.ru.monica.ui.screens.DeveloperSettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToLogs = { navController.navigate(Screen.DeveloperLogs.route) { launchSingleTop = true } },
                onNavigateToMdbx = {
                    navController.navigate(Screen.MdbxManager.createRoute()) {
                        popUpTo(Screen.MdbxManager.routePattern) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
            }
        }
        
        composable(
            route = Screen.DeveloperLogs.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            takagi.ru.monica.ui.screens.DeveloperLogsScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable(
            route = Screen.Extensions.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            val settings by settingsViewModel.settings.collectAsState()
            val totpItems by totpViewModel.totpItems.collectAsState()
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            takagi.ru.monica.ui.screens.ExtensionsScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToMonicaPlus = {
                    navController.navigate(Screen.MonicaPlus.route)
                },
                onNavigateToQuickSetup = {
                    navController.navigate(Screen.QuickSetup.route)
                },
                isPlusActivated = settings.isPlusActivated,
                hapticFeedbackEnabled = settings.hapticFeedbackEnabled,
                hapticFeedbackStrength = settings.hapticFeedbackStrength,
                onHapticStrengthChange = settingsViewModel::updateHapticFeedbackStrength,
                predictiveBackEnabled = settings.predictiveBackEnabled,
                onPredictiveBackChange = settingsViewModel::updatePredictiveBack,
                onHapticFeedbackChange = { enabled ->
                    settingsViewModel.updateHapticFeedbackEnabled(enabled)
                },
                validatorVibrationEnabled = settings.validatorVibrationEnabled,
                onValidatorVibrationChange = { enabled ->
                    settingsViewModel.updateValidatorVibrationEnabled(enabled)
                },
                copyNextCodeWhenExpiring = settings.copyNextCodeWhenExpiring,
                onCopyNextCodeWhenExpiringChange = { enabled ->
                    settingsViewModel.updateCopyNextCodeWhenExpiring(enabled)
                },
                smartDeduplicationEnabled = settings.smartDeduplicationEnabled,
                onSmartDeduplicationEnabledChange = { enabled ->
                    settingsViewModel.updateSmartDeduplicationEnabled(enabled)
                },
                clipboardAutoClearSeconds = settings.clipboardAutoClearSeconds,
                onClipboardAutoClearSecondsChange = { seconds ->
                    settingsViewModel.updateClipboardAutoClearSeconds(seconds)
                },
                passwordDetailSecurityAnalysisEnabled = settings.passwordDetailSecurityAnalysisEnabled,
                onPasswordDetailSecurityAnalysisEnabledChange = { enabled ->
                    settingsViewModel.updatePasswordDetailSecurityAnalysisEnabled(enabled)
                },
                steamMiniProfileBackgroundEnabled = settings.steamMiniProfileBackgroundEnabled,
                onSteamMiniProfileBackgroundEnabledChange = { enabled ->
                    settingsViewModel.updateSteamMiniProfileBackgroundEnabled(enabled)
                },
                passwordSwipeSelectionMode = settings.passwordSwipeSelectionMode,
                onPasswordSwipeSelectionModeChange = { mode ->
                    settingsViewModel.updatePasswordSwipeSelectionMode(mode)
                },
                passwordCardDisplayMode = settings.passwordCardDisplayMode,
                onPasswordCardDisplayModeChange = { mode ->
                    settingsViewModel.updatePasswordCardDisplayMode(mode)
                },
                validatorUnifiedProgressBar = settings.validatorUnifiedProgressBar,
                onValidatorUnifiedProgressBarChange = { mode ->
                    settingsViewModel.updateValidatorUnifiedProgressBar(mode)
                },
                // 通知栏验证器参数
                notificationValidatorEnabled = settings.notificationValidatorEnabled,
                notificationValidatorAutoMatch = settings.notificationValidatorAutoMatch,
                notificationValidatorId = settings.notificationValidatorId,
                totpItems = totpItems,
                onNotificationValidatorEnabledChange = { enabled ->
                    settingsViewModel.updateNotificationValidatorEnabled(enabled)
                },
                onNotificationValidatorAutoMatchChange = { enabled ->
                    settingsViewModel.updateNotificationValidatorAutoMatch(enabled)
                },
                onNotificationValidatorSelected = { id ->
                    settingsViewModel.updateNotificationValidatorId(id)
                }
            )
            }
        }

        composable(
            route = Screen.Timeline.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            takagi.ru.monica.ui.timeline.TimelineRoute(
                database, viewModel, bitwardenViewModel, localKeePassViewModel, mdbxViewModel,
                onMdbxHistory = { id ->
                    navController.navigate(Screen.MdbxManager.createRoute(
                        databaseId = id, page = Screen.MdbxManager.PAGE_COMMIT_HISTORY
                    ))
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Screen.CommonAccountTemplates.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            takagi.ru.monica.ui.screens.CommonAccountTemplatesScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
            }
        }

        composable(
            route = Screen.PageAdjustmentCustomization.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            takagi.ru.monica.ui.screens.PageAdjustmentCustomizationScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToPasswordListCustomization = {
                    navController.navigate(Screen.PasswordListCustomization.route)
                },
                onNavigateToPasswordCardAdjustment = {
                    navController.navigate(Screen.PasswordCardAdjustment.route)
                },
                onNavigateToAuthenticatorCardAdjustment = {
                    navController.navigate(Screen.AuthenticatorCardAdjustment.route)
                },
                onNavigateToPasswordFieldCustomization = {
                    navController.navigate(Screen.PasswordFieldCustomization.route)
                },
                onNavigateToIconSettings = {
                    navController.navigate(Screen.IconSettings.route)
                }
            )
        }

        composable(
            route = Screen.AddButtonCustomization.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            takagi.ru.monica.ui.screens.AddButtonCustomizationScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = Screen.PasswordListCustomization.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            takagi.ru.monica.ui.screens.PasswordListCustomizationScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = Screen.PasswordCardAdjustment.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            takagi.ru.monica.ui.screens.PasswordCardAdjustmentScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = Screen.AuthenticatorCardAdjustment.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            takagi.ru.monica.ui.screens.AuthenticatorCardAdjustmentScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = Screen.IconSettings.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            takagi.ru.monica.ui.screens.IconSettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
        
        // 添加密码页面字段定制页面
        composable(
            route = Screen.PasswordFieldCustomization.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            takagi.ru.monica.ui.screens.PasswordFieldCustomizationScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
        
        nearbySyncDestinations(navController)

        composable(takagi.ru.monica.ui.accountsync.ACCOUNTS_ROUTE,
            enterTransition = { easyNotesScreenEnter() }, popExitTransition = { easyNotesScreenExit() }) {
            takagi.ru.monica.ui.accountsync.AccountSyncScreen { navController.popBackStack() }
        }

        composable(
            route = Screen.SyncBackup.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            takagi.ru.monica.ui.screens.SyncBackupScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToExportData = {
                    navController.navigate(Screen.ExportData.route)
                },
                onNavigateToImportData = {
                    navController.navigate(Screen.ImportData.route)
                },
                onNavigateToFolderBackup = { navController.navigate(Screen.FolderBackup.route) },
                onNavigateToWebDav = {
                    navController.navigate(Screen.WebDavBackup.route)
                },
                onNavigateToOneDrive = {
                    navController.navigate(Screen.OneDriveBackup.route)
                },
                onNavigateToGoogleDrive = { navController.navigate(Screen.GoogleDriveBackup.route) },
                onNavigateToLocalKeePass = {
                    navController.navigate(Screen.LocalKeePass.route)
                },
                onNavigateToMdbx = {
                    navController.navigate(Screen.MdbxManager.createRoute()) {
                        popUpTo(Screen.MdbxManager.routePattern) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToBitwarden = {
                    navController.navigate(Screen.BitwardenSettings.route)
                },
                onNavigateToLanSync = { navController.navigate(Screen.LanSync.route) },
                isPlusActivated = settingsViewModel.settings.collectAsState().value.isPlusActivated
            )
            }
        }

        addRetiredFeatureDestinations(navController)

        composable(
            route = "database_manager?database={database}",
            arguments = listOf(navArgument("database") { type = NavType.StringType; nullable = true; defaultValue = null }),
            enterTransition = { easyNotesScreenEnter() }, exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() }, popExitTransition = { easyNotesScreenExit() }
        ) { entry ->
            takagi.ru.monica.ui.screens.DatabaseManagerScreen(
                initialDatabaseKey = entry.arguments?.getString("database"),
                mdbxViewModel = mdbxViewModel, keepassViewModel = localKeePassViewModel,
                onManageDatabase = { database ->
                    if (database.mdbxId != null) navController.navigate(Screen.MdbxManager.createRoute(databaseId = database.databaseId))
                    else navController.navigate(Screen.LocalKeePass.route)
                },
                onBack = { navController.popBackStack() },
                onNativeEntry = { route ->
                    when (route) {
                        is KeePassNativeResolvedRoute.Password ->
                            navController.navigate(Screen.PasswordDetail.createRoute(route.id)) { launchSingleTop = true }
                        is KeePassNativeResolvedRoute.Totp ->
                            navController.navigate(Screen.AddEditTotp.createRoute(route.id)) { launchSingleTop = true }
                        is KeePassNativeResolvedRoute.Note ->
                            navController.navigate(Screen.NoteDetail.createRoute(route.id)) { launchSingleTop = true }
                        is KeePassNativeResolvedRoute.BankCard ->
                            navController.navigate("bank_card_detail/${route.id}") { launchSingleTop = true }
                        is KeePassNativeResolvedRoute.Document ->
                            navController.navigate(Screen.DocumentDetail.createRoute(route.id)) { launchSingleTop = true }
                        is KeePassNativeResolvedRoute.Passkey ->
                            navController.navigate(Screen.PasskeyDetail.createRoute(route.recordId)) { launchSingleTop = true }
                        KeePassNativeResolvedRoute.Generic -> Unit
                    }
                }
            )
        }

        composable(
            route = Screen.LocalKeePass.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            takagi.ru.monica.ui.screens.LocalKeePassScreen(
                viewModel = localKeePassViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateNativeEntry = { route ->
                    when (route) {
                        is KeePassNativeResolvedRoute.Password ->
                            navController.navigate(Screen.PasswordDetail.createRoute(route.id)) { launchSingleTop = true }
                        is KeePassNativeResolvedRoute.Totp ->
                            navController.navigate(Screen.AddEditTotp.createRoute(route.id)) { launchSingleTop = true }
                        is KeePassNativeResolvedRoute.Note ->
                            navController.navigate(Screen.NoteDetail.createRoute(route.id)) { launchSingleTop = true }
                        is KeePassNativeResolvedRoute.BankCard ->
                            navController.navigate("bank_card_detail/${route.id}") { launchSingleTop = true }
                        is KeePassNativeResolvedRoute.Document ->
                            navController.navigate(Screen.DocumentDetail.createRoute(route.id)) { launchSingleTop = true }
                        is KeePassNativeResolvedRoute.Passkey ->
                            navController.navigate(Screen.PasskeyDetail.createRoute(route.recordId)) { launchSingleTop = true }
                        KeePassNativeResolvedRoute.Generic -> Unit
                    }
                }
            )
        }
        
        composable(
            route = Screen.ColorSchemeSelection.route,
            enterTransition = { if (currentSettings.reduceAnimations) EnterTransition.None else slideInFromRight(appearanceDirection) },
            exitTransition = { if (currentSettings.reduceAnimations) ExitTransition.None else parallaxExitToLeft(appearanceDirection) },
            popEnterTransition = { if (currentSettings.reduceAnimations) EnterTransition.None else parallaxEnterFromLeft(appearanceDirection) },
            popExitTransition = { if (currentSettings.reduceAnimations) ExitTransition.None else slideOutToRight(appearanceDirection) }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            takagi.ru.monica.ui.screens.ColorSchemeSelectionScreen(
                settingsViewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToCustomColors = {
                    navController.navigate(Screen.CustomColorSettings.route)
                }
            )
            }
        }
        
        composable(
            route = Screen.CustomColorSettings.route,
            enterTransition = { if (currentSettings.reduceAnimations) EnterTransition.None else slideInFromRight(appearanceDirection) },
            exitTransition = { if (currentSettings.reduceAnimations) ExitTransition.None else parallaxExitToLeft(appearanceDirection) },
            popEnterTransition = { if (currentSettings.reduceAnimations) EnterTransition.None else parallaxEnterFromLeft(appearanceDirection) },
            popExitTransition = { if (currentSettings.reduceAnimations) ExitTransition.None else slideOutToRight(appearanceDirection) }
        ) {
            takagi.ru.monica.ui.screens.CustomColorSettingsScreen(
                settingsViewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
        
        // 添加生成器页面的导航支持
        composable(Screen.Generator.route) {
            takagi.ru.monica.ui.screens.GeneratorScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                passwordViewModel = viewModel
            )
        }
        
        composable(
            route = Screen.OpenSourceLicenses.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            val context = androidx.compose.ui.platform.LocalContext.current
            takagi.ru.monica.ui.screens.OpenSourceLicensesScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenLink = { url ->
                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                        .onFailure { android.widget.Toast.makeText(context, R.string.cannot_open_browser, android.widget.Toast.LENGTH_SHORT).show() }
                },
            )
        }

        // 权限管理页面
        composable(
            route = Screen.PermissionManagement.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            PermissionManagementScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
            }
        }

        composable(
            route = Screen.MonicaPlus.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            val settings by settingsViewModel.settings.collectAsState()
            androidx.compose.runtime.CompositionLocalProvider(
                takagi.ru.monica.ui.LocalAnimatedVisibilityScope provides this
            ) {
            MonicaPlusScreen(
                isPlusActivated = settings.isPlusActivated,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToPayment = {
                    navController.navigate(Screen.Payment.route)
                },
                onDeactivatePlus = {
                    settingsViewModel.updatePlusActivated(false)
                }
            )
        }
        }

        composable(
            route = Screen.Payment.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {

            PaymentScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onActivatePlus = {
                    settingsViewModel.updatePlusActivated(true)
                }
            )
        }
        
        // Bitwarden 登录页面
        composable(
            route = Screen.BitwardenLogin.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            val bitwardenViewModel: takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel = 
                androidx.lifecycle.viewmodel.compose.viewModel()
            val bitwardenTotpSuggestions by totpViewModel.allParsedTotpItems.collectAsState()
            takagi.ru.monica.bitwarden.ui.BitwardenLoginScreen(
                viewModel = bitwardenViewModel,
                totpSuggestions = bitwardenTotpSuggestions,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onLoginSuccess = {
                    navController.navigate(Screen.BitwardenSettings.route) {
                        popUpTo(Screen.BitwardenLogin.route) { inclusive = true }
                    }
                }
            )
        }
        
        // Bitwarden 设置/管理页面
        composable(
            route = Screen.BitwardenSettings.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            val bitwardenViewModel: takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel = 
                androidx.lifecycle.viewmodel.compose.viewModel()
            takagi.ru.monica.bitwarden.ui.BitwardenSettingsScreen(
                viewModel = bitwardenViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToLogin = {
                    navController.navigate(Screen.BitwardenLogin.route)
                },
                onNavigateToVault = { vaultId ->
                    // 未来可以添加 Vault 详情页面
                    // 目前保持空实现
                },
                onNavigateToAccount = { vaultId -> navController.navigate("bitwarden/account/$vaultId") },
                onNavigateToItem = { route -> navController.navigate(route) { launchSingleTop = true } },
                onNavigateToSyncQueue = {
                    navController.navigate(Screen.SyncQueue.route)
                }
            )
        }
        
        composable(
            route = "bitwarden/account/{vaultId}",
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) { backStackEntry ->
            val vaultId = backStackEntry.arguments?.getString("vaultId")?.toLongOrNull()
            if (vaultId != null) {
                val accountViewModel: takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel =
                    androidx.lifecycle.viewmodel.compose.viewModel()
                takagi.ru.monica.bitwarden.ui.BitwardenAccountScreen(accountViewModel, vaultId) {
                    navController.popBackStack()
                }
            }
        }

        // 同步队列管理页面
        composable(
            route = Screen.SyncQueue.route,
            enterTransition = { easyNotesScreenEnter() },
            exitTransition = { easyNotesScreenExit() },
            popEnterTransition = { easyNotesScreenEnter() },
            popExitTransition = { easyNotesScreenExit() }
        ) {
            val queueViewModel: takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel =
                androidx.lifecycle.viewmodel.compose.viewModel()
            takagi.ru.monica.bitwarden.ui.BitwardenSyncQueueScreen(queueViewModel,
                onNavigateToItem = { route -> navController.navigate(route) { launchSingleTop = true } }) {
                navController.popBackStack()
            }
            }
        }

            if (showAuthTransitionGate) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}

/**
 * 安全的视图填充函数，添加错误处理和降级方案
 */
private fun inflateViewSafely(
    layoutInflater: LayoutInflater,
    layoutId: Int,
    parent: ViewGroup?,
    attachToRoot: Boolean
): android.view.View? {
    try {
        return layoutInflater.inflate(layoutId, parent, attachToRoot)
    } catch (e: Exception) {
        Log.e("MainActivity", "Error inflating layout: $layoutId", e)
        // 返回一个简单的降级视图
        return TextView(parent?.context ?: layoutInflater.context).apply {
            text = context.getString(R.string.legacy_ui_view_load_failed)
            gravity = Gravity.CENTER
        }
    }
}
