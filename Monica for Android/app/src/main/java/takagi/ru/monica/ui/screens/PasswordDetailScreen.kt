package takagi.ru.monica.ui.screens

import takagi.ru.monica.ui.password.rememberKeePassTags
import takagi.ru.monica.ui.password.KeePassEntryTags
import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.bitwarden.displayLabel
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import takagi.ru.monica.data.model.CredentialExchangeMetadata

import takagi.ru.monica.ui.components.DetailSectionLayout
import takagi.ru.monica.ui.components.SecondaryPasswordVerificationDialog
import takagi.ru.monica.ui.components.DetailGroupItem
import takagi.ru.monica.ui.components.entryGroupShape

import takagi.ru.monica.data.passwordProjectKey
import takagi.ru.monica.data.explicitPasswordGroupId
import takagi.ru.monica.data.model.ProjectCredentialGroup
import takagi.ru.monica.data.model.PasswordContentBlocks
import takagi.ru.monica.ui.components.PasswordContentBlockCard
import takagi.ru.monica.ui.components.PasswordContentBlockDetail
import takagi.ru.monica.data.model.EmbeddedWalletContent

import takagi.ru.monica.ui.components.localizedName

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.MonicaExpandableContent
import takagi.ru.monica.ui.components.MonicaExpansionChevron
import takagi.ru.monica.ui.components.animateMonicaContentSize
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.input.ImeAction
import androidx.fragment.app.FragmentActivity
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.utils.BiometricHelper
import takagi.ru.monica.utils.ClipboardUtils
import takagi.ru.monica.utils.PasskeySupportCatalog
import takagi.ru.monica.utils.PasswordStrengthAnalyzer
import takagi.ru.monica.utils.decodeKeePassPathForDisplay

import takagi.ru.monica.ui.components.ActionStrip
import takagi.ru.monica.ui.components.ActionStripItem
import takagi.ru.monica.ui.icons.MonicaIcons
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.linkedAppBindings
import takagi.ru.monica.data.primaryLinkedAppPackageName
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordHistoryEntry
import takagi.ru.monica.data.UnmatchedIconHandlingStrategy
import takagi.ru.monica.notes.domain.NoteContentCodec
import takagi.ru.monica.ui.components.M3IdentityVerifyDialog
import takagi.ru.monica.ui.components.NotePickerBottomSheet
import takagi.ru.monica.utils.FieldValidation
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.domain.provider.PasswordSource
import takagi.ru.monica.viewmodel.CategoryFilter
import takagi.ru.monica.viewmodel.BitwardenRecoveryResult
import takagi.ru.monica.viewmodel.BitwardenSyncRawHistoryItem
import takagi.ru.monica.viewmodel.BitwardenSyncSnapshotFieldPreview
import takagi.ru.monica.viewmodel.BitwardenSyncSnapshotPreview
import takagi.ru.monica.viewmodel.BitwardenSyncSnapshotPreviewStatus
import takagi.ru.monica.viewmodel.NoteViewModel
import takagi.ru.monica.viewmodel.PasswordViewModel
import takagi.ru.monica.viewmodel.PasskeyViewModel
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.data.model.PasskeyBinding
import takagi.ru.monica.data.model.PasskeyBindingCodec
import takagi.ru.monica.ui.model.SecretValueState
import takagi.ru.monica.ui.model.PasswordReadFailure
import takagi.ru.monica.ui.components.UnreadablePasswordField
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.CompletableDeferred
import takagi.ru.monica.repository.PasswordDetailSnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.ui.components.InfoField
import takagi.ru.monica.ui.components.InfoFieldWithCopy
import takagi.ru.monica.ui.components.PasswordField
import takagi.ru.monica.ui.components.PasswordFieldActionMenuHost
import takagi.ru.monica.ui.components.rememberPasswordFieldActionMenuState
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.LoginType
import takagi.ru.monica.data.SsoProvider
import takagi.ru.monica.data.bitwarden.BitwardenFolder
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.attachments.facade.AttachmentFacade
import takagi.ru.monica.ui.icons.UnmatchedIconFallback
import takagi.ru.monica.ui.icons.rememberAutoMatchedSimpleIcon
import takagi.ru.monica.ui.icons.rememberSimpleIconBitmap
import takagi.ru.monica.ui.icons.rememberUploadedPasswordIcon
import takagi.ru.monica.ui.icons.shouldShowFallbackSlot
import takagi.ru.monica.autofill_ng.ui.rememberAppIcon
import takagi.ru.monica.autofill_ng.ui.rememberFavicon
import takagi.ru.monica.ui.password.BitwardenSyncSnapshotSection
import takagi.ru.monica.ui.password.getPasswordInfoKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import java.text.DateFormat
import java.util.Locale

private const val MONICA_USERNAME_ALIAS_FIELD_TITLE = "__monica_username_alias"
private const val MONICA_USERNAME_ALIAS_META_FIELD_TITLE = "__monica_username_alias_meta"
private const val MONICA_USERNAME_ALIAS_META_VALUE = "migrated_v1"
private const val MONICA_MANUAL_STACK_GROUP_FIELD_TITLE = "__monica_manual_stack_group"
private const val MONICA_NO_STACK_FIELD_TITLE = "__monica_no_stack"

private data class PasswordStorageInfo(
    val entryId: Long,
    val containerKey: String,
    val locationKey: String,
    val source: String,
    val database: String,
    val folderPath: String
)

internal fun resolvePasswordDetailGroupPasswords(
    entry: PasswordEntry,
    allPasswords: List<PasswordEntry>
): List<PasswordEntry> {
    val key = entry.passwordProjectKey()
    val currentAll = if (allPasswords.isEmpty()) {
        listOf(entry)
    } else {
        allPasswords.map { candidate ->
            if (candidate.id == entry.id) entry else candidate
        }
    }
    return currentAll.filter {
        it.passwordProjectKey() == key
    }.sortedWith(
        compareBy<PasswordEntry> {
            when {
                it.isLocalOnlyEntry() -> 0
                it.isKeePassEntry() -> 1
                it.isMdbxEntry() -> 2
                else -> 3
            }
        }.thenBy { it.keepassDatabaseId ?: Long.MAX_VALUE }
            .thenBy { it.mdbxDatabaseId ?: Long.MAX_VALUE }
            .thenBy { it.bitwardenVaultId ?: Long.MAX_VALUE }
            .thenBy { it.id }
    )
}

/**
 * 密码详情页 (Password Detail Screen)
 * 
 * ## Material Design 3 动态主题支持
 * - 所有颜色均使用 MaterialTheme.colorScheme 语义化颜色
 * - 支持 Dynamic Color (Material You) - 根据用户壁纸自动适配
 * - 严禁硬编码任何 Hex 颜色值
 * 
 * ## UI 结构
 * - Scaffold 背景: MaterialTheme.colorScheme.surface
 * - 头部大图标: 居中显示密码/网站图标
 * - 2FA 卡片: primaryContainer + onPrimaryContainer
 * - 信息字段: surfaceContainerHigh + primary 标签
 * 
 * @param viewModel PasswordViewModel 实例
 * @param passwordId 密码条目 ID
 * @param onNavigateBack 返回导航回调
 * @param onEditPassword 编辑密码回调
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordDetailScreen(
    viewModel: PasswordViewModel,
    passkeyViewModel: PasskeyViewModel? = null,
    noteViewModel: NoteViewModel? = null,
    passwordId: Long,
    biometricEnabled: Boolean,
    iconCardsEnabled: Boolean = false,
    unmatchedIconHandlingStrategy: UnmatchedIconHandlingStrategy = UnmatchedIconHandlingStrategy.DEFAULT_ICON,
    @Suppress("UNUSED_PARAMETER") enableSharedBounds: Boolean = true,
    onNavigateBack: () -> Unit,
    onOpenBoundNote: (Long) -> Unit = {},
    onOpenPassword: (Long) -> Unit = {},
    onCreateSend: ((title: String, text: String) -> Unit)? = null,
    onEditPassword: (Long) -> Unit,
    modifier: Modifier = Modifier,
    initialSnapshot: takagi.ru.monica.repository.PasswordDetailSnapshot? = null,
) {
    val vaultRemarks = rememberBitwardenVaultRemarks()
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val securityManager = takagi.ru.monica.ui.rememberUiSecurityManager()
    DisposableEffect(passwordId) {
        val nativeRead = viewModel.holdNativeKeePassEntryRead(passwordId)
        onDispose { nativeRead?.close() }
    }
    val coroutineScope = rememberCoroutineScope()
    val settingsManager = remember { SettingsManager(context) }
    val returned = LocalReturnedPasswordDetail.current
    val entryState = LocalPasswordDetailEntry.current
    val hostLifecycle = (androidx.activity.compose.LocalActivity.current as? androidx.lifecycle.LifecycleOwner)?.lifecycle
    val loadedSettings by settingsManager.settingsFlow.collectAsState(initial = returned?.frame?.settings ?: settingsManager.latestPresentationSettings)
    val settings = loadedSettings ?: AppSettings()
    val database = remember { PasswordDatabase.getDatabase(context.applicationContext) }
    val categories by viewModel.categories.collectAsState(initial = emptyList())
    val keepassDatabases by database.localKeePassDatabaseDao().getAllDatabases().collectAsState(initial = emptyList())
    val mdbxDatabaseState by produceState<List<takagi.ru.monica.data.LocalMdbxDatabase>?>(null, database) {
        database.localMdbxDatabaseDao().getAvailableDatabases().collect { value = it }
    }
    val mdbxDatabases = mdbxDatabaseState.orEmpty()
    val bitwardenVaults by database.bitwardenVaultDao().getAllVaultsFlow().collectAsState(initial = emptyList())
    var isLeavingDetail by remember(passwordId) { mutableStateOf(false) }
    var frame by remember(viewModel, passwordId) { mutableStateOf(returned?.frame) }
    val currentBack by rememberUpdatedState(onNavigateBack)
    val destinationLife = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    fun invalidateDetail(errorMessage: Int? = null) {
        frame = null
        entryState?.clear()
        if (isLeavingDetail) return
        isLeavingDetail = true
        // A preview can lose its source while the editor is still on top. Hide it now, but
        // leave the stack untouched unless this destination actually resumes.
        coroutineScope.launch {
            if (entryState != null) destinationLife.currentStateFlow.first { it == androidx.lifecycle.Lifecycle.State.RESUMED }
            if (errorMessage != null) Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
            currentBack()
        }
    }
    if (isLeavingDetail && frame == null) return
    val nativeDatabaseId = viewModel.nativeKeePassDatabaseId(passwordId)
    val nativeLockVersions by takagi.ru.monica.utils.KeePassKdbxService.nativeLockVersions.collectAsState()
    val originalNativeLockVersion = remember(passwordId) { nativeLockVersions[nativeDatabaseId] ?: 0L }
    LaunchedEffect(nativeDatabaseId, nativeLockVersions[nativeDatabaseId]) {
        if (nativeDatabaseId != null && (nativeLockVersions[nativeDatabaseId] ?: 0L) != originalNativeLockVersion) {
            invalidateDetail()
        }
    }
    fun requestNavigateBack() {
        if (isLeavingDetail) return
        isLeavingDetail = true
        onNavigateBack()
    }
    // A routed detail belongs to NavHost. Only an embedded detail must consume Back itself.
    BackHandler(enabled = entryState == null, onBack = ::requestNavigateBack)
    
    val passwordEntry = frame?.selected?.entry ?: initialSnapshot?.entry?.takeUnless { isLeavingDetail || it.isMdbxEntry() || it.isKeePassEntry() }
    val groupPasswords = frame?.rows.orEmpty()
    fun showEntryChange(updated: PasswordEntry) {
        val current = frame ?: return
        val snap = current.snapshots[updated.id]?.copy(entry = updated) ?: return
        frame = current.copy(selected = if (current.selected.entry.id == updated.id) snap else current.selected,
            snapshots = current.snapshots + (updated.id to snap), openings = emptyMap())
    }
    var nativeGroupLoading by remember(passwordId) { mutableStateOf(false) }
    var nativeGroupIncomplete by remember(passwordId) { mutableStateOf(false) }
    var nativeGroupJob by remember(passwordId) { mutableStateOf<Job?>(null) }
    var observedNativeRows by remember(passwordId) { mutableStateOf<List<Pair<Long, String?>>?>(null) }
    val detailSnapshots = frame?.snapshots.orEmpty()
    val credentialMetadata = frame?.metadata.orEmpty()
    val credentialPlacementKnown = frame?.placementKnown == true
    val editorOpenings = LocalPasswordEditorOpenings.current
    val displayPasswords = frame?.passwords.orEmpty()
    val initialDetailDataLoaded = frame != null
    var fieldRefresh by remember(passwordId) { mutableIntStateOf(0) }
    var bitwardenFoldersByVault by remember {
        mutableStateOf<Map<Long, List<BitwardenFolder>>>(emptyMap())
    }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showArchiveDialog by remember { mutableStateOf(false) }
    var itemToDelete by remember { mutableStateOf<PasswordEntry?>(null) } // For specific password deletion
    var historyItemToDelete by remember { mutableStateOf<PasswordHistoryEntry?>(null) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    
    // Verification State
    var showMasterPasswordDialog by remember { mutableStateOf(false) }

    
    // 自定义字段状态
    val customFields = frame?.fields.orEmpty()
    val projectContentOwnerId = credentialMetadata.entries.filter { it.value.primary }
        .minByOrNull { it.value.passwordOrder }?.key ?: passwordId
    val historyFlow = remember(viewModel, passwordId) { viewModel.getPasswordHistoryFlow(passwordId) }
    val passwordHistory by historyFlow.collectAsState(initial = emptyList())
    val passwordHistoryVisibility = remember { mutableStateMapOf<Long, Boolean>() }
    takagi.ru.monica.ui.components.SecretLifecycleLockGuard(
        active = passwordHistoryVisibility.values.any { it },
        sessionKey = passwordId,
        onClear = { passwordHistoryVisibility.clear() },
    )
    LaunchedEffect(passwordHistory.map { it.id }) {
        val retained = passwordHistory.map { it.id }.toSet()
        passwordHistoryVisibility.keys.toList().filterNot { it in retained }.forEach { passwordHistoryVisibility.remove(it) }
        if (historyItemToDelete?.id !in retained) historyItemToDelete = null
        if (passwordHistory.isEmpty()) showClearHistoryDialog = false
    }
    val bitwardenSyncRawHistoryFlow = remember(
        viewModel,
        passwordEntry?.bitwardenVaultId,
        passwordEntry?.bitwardenCipherId
    ) {
        val vaultId = passwordEntry?.bitwardenVaultId
        val cipherId = passwordEntry?.bitwardenCipherId
        if (vaultId != null && !cipherId.isNullOrBlank()) {
            viewModel.getBitwardenSyncRawHistoryFlow(vaultId, cipherId)
        } else {
            flowOf(emptyList())
        }
    }
    val bitwardenSyncRawHistory by bitwardenSyncRawHistoryFlow.collectAsState(initial = emptyList())
    val usernameAliasFallbackTitle = stringResource(R.string.autofill_username)
    val hasAliasMeta = customFields.any {
        it.title == MONICA_USERNAME_ALIAS_META_FIELD_TITLE && it.value == MONICA_USERNAME_ALIAS_META_VALUE
    }
    val separatedUsername = customFields.firstOrNull {
        it.title == MONICA_USERNAME_ALIAS_FIELD_TITLE ||
            (hasAliasMeta && it.title == usernameAliasFallbackTitle)
    }?.value?.trim().orEmpty()
    val displayCustomFields = remember(
        customFields,
        settings.separateUsernameAccountEnabled,
        hasAliasMeta,
        usernameAliasFallbackTitle
    ) {
        customFields
            .asSequence()
            .filterNot {
                it.title == MONICA_MANUAL_STACK_GROUP_FIELD_TITLE ||
                    it.title == MONICA_NO_STACK_FIELD_TITLE
            }
            .filterNot { it.title == takagi.ru.monica.data.model.PasswordUrlRules.FIELD || CredentialExchangeMetadata.ownsField(it.title) || it.title == ProjectCredentialGroup.FIELD || it.title == MONICA_USERNAME_ALIAS_META_FIELD_TITLE || EmbeddedWalletContent.isMetadata(it.title) || PasswordContentBlocks.owns(it.title) || takagi.ru.monica.data.model.TemplateCredentialDraft.ownsField(it.title) }
            .filterNot {
                settings.separateUsernameAccountEnabled &&
                    (it.title == MONICA_USERNAME_ALIAS_FIELD_TITLE ||
                        (hasAliasMeta && it.title == usernameAliasFallbackTitle))
            }
            .map { field ->
                if (!settings.separateUsernameAccountEnabled &&
                    field.title == MONICA_USERNAME_ALIAS_FIELD_TITLE
                ) {
                    field.copy(title = usernameAliasFallbackTitle)
                } else {
                    field
                }
            }
            .toList()
    }
    val userCustomFields = remember(displayCustomFields) {
        takagi.ru.monica.ui.password.PasswordDetailFieldVisibility.visibleFields(displayCustomFields)
            .filterNot { it.title == takagi.ru.monica.data.model.EntryContentFields.ORDER ||
                takagi.ru.monica.ui.components.EntrySupplementalSpecs.spec(it.title) != null }
    }
    val selectedFields = frame?.selected?.fields ?: initialSnapshot?.fields.orEmpty()
    val currentBitwardenSnapshotPreview = remember(
        passwordEntry,
        displayPasswords,
        displayCustomFields,
        selectedFields
    ) {
        passwordEntry?.takeIf {
            it.bitwardenVaultId != null && !it.bitwardenCipherId.isNullOrBlank()
        }?.let { entry ->
            BitwardenSyncSnapshotPreview(
                status = BitwardenSyncSnapshotPreviewStatus.READY,
                cipherType = entry.bitwardenCipherType,
                title = entry.title,
                username = entry.username,
                password = displayPasswords[entry.id].orEmpty(),
                totp = entry.authenticatorKey,
                websites = detailWebsiteRules(entry.website, selectedFields).map { it.url },
                notes = entry.notes,
                customFields = displayCustomFields.map { field ->
                    BitwardenSyncSnapshotFieldPreview(
                        name = field.title,
                        value = field.value,
                        hidden = field.isProtected
                    )
                }
            )
        }
    }
    
    // Helper function for deletion
    fun executeDeletion() {
        // A source refresh can start while the confirmation or biometric prompt is open.
        if (nativeGroupLoading || nativeGroupIncomplete) {
            itemToDelete = null
            return
        }
        if (itemToDelete != null) {
            // Delete specific password
            viewModel.deletePasswordEntry(itemToDelete!!)
        } else {
            // Fallback: Delete current main entry
            passwordEntry?.let { entry ->
                viewModel.deletePasswordEntry(entry)
                requestNavigateBack()
            }
        }
        showDeleteDialog = false
        itemToDelete = null
    }

    // Biometric Helper
    val biometricHelper = remember { BiometricHelper(context) }
    
    // Verification Logic calling Biometric or falling back to Password Dialog
    fun startVerificationForDeletion() {
        if (biometricEnabled && biometricHelper.isBiometricAvailable()) {
            (context as? FragmentActivity)?.let { activity ->
                biometricHelper.authenticate(
                    activity = activity,
                    title = screenStrings.get(R.string.verify_identity_to_delete),
                    onSuccess = { executeDeletion() },
                    onError = {
                        // If error is not user cancellation, show password dialog
                         showMasterPasswordDialog = true
                    },
                    onFailed = {
                        // Authentication failed (e.g. wrong finger), show password dialog
                        showMasterPasswordDialog = true
                    }
                )
            } ?: run {
                showMasterPasswordDialog = true
            }
        } else {
            showMasterPasswordDialog = true
        }
    }
    
    // 获取关联的TOTP数据
    val linkedTotp by key(viewModel, passwordId) {
        remember { viewModel.getLinkedTotpFlow(passwordId) }.collectAsState(initial = returned?.linked)
    }
    val boundPasskeys by (passkeyViewModel?.getPasskeysByBoundPasswordId(passwordId)
        ?: kotlinx.coroutines.flow.flowOf(emptyList()))
        .collectAsState(initial = emptyList())
    val passkeySupportCatalog = remember(context.applicationContext) {
        PasskeySupportCatalog(context.applicationContext)
    }
    var passkeySigninDomains by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(passkeySupportCatalog) {
        passkeySigninDomains = passkeySupportCatalog.getSigninDomains()
    }
    val availableNotes by (noteViewModel?.allNotes ?: flowOf(emptyList()))
        .collectAsState(initial = emptyList())
    val boundNoteId = passwordEntry?.boundNoteId
    val boundNoteFlow = remember(noteViewModel, boundNoteId) {
        if (noteViewModel != null && boundNoteId != null && boundNoteId > 0L) {
            noteViewModel.observeNoteById(boundNoteId)
        } else {
            flowOf(null)
        }
    }
    val boundNote by boundNoteFlow.collectAsState(initial = null)
    var showBoundNotePicker by remember { mutableStateOf(false) }
    val detailTotp = linkedTotp ?: frame?.authenticators?.get(passwordId)
    val editFromDetail: (Long) -> Unit = edit@{ id ->
        if (nativeGroupLoading || nativeGroupIncomplete) return@edit
        val opening = frame?.openings?.get(id)
        editorOpenings?.offer(viewModel, opening)
        if (opening != null) entryState?.editing(frame, linkedTotp, viewModel, hostLifecycle)
        onEditPassword(id)
    }

    
    
    // 折叠面板状态
    var personalInfoExpanded by remember(passwordId) { mutableStateOf(passwordEntry?.let(::hasPersonalInfo) ?: true) }
    var addressInfoExpanded by remember(passwordId) { mutableStateOf(passwordEntry?.let(::hasAddressInfo) ?: true) }
    
    // 密码可见性
    var passwordVisible by remember { mutableStateOf(false) }
    var isResyncingUnreadablePassword by remember { mutableStateOf(false) }
    val resyncUnreadable: (PasswordEntry) -> Unit = resync@{ targetEntry ->
                                if (isResyncingUnreadablePassword) return@resync
                                coroutineScope.launch {
                                    isResyncingUnreadablePassword = true
                                    val result = viewModel.recoverUnreadableBitwardenEntry(targetEntry.id)
                                    val message = when (result) {
                                        BitwardenRecoveryResult.Success ->
                                            screenStrings.get(R.string.bitwarden_password_resync_success)
                                        is BitwardenRecoveryResult.Error ->
                                            screenStrings.get(R.string.bitwarden_password_resync_failed, result.message)
                                        is BitwardenRecoveryResult.EmptyVaultBlocked ->
                                            screenStrings.get(R.string.bitwarden_password_resync_blocked, result.reason)
                                    }
                                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                    isResyncingUnreadablePassword = false
                                }
                            }

    val unavailablePasswordSources = frame?.unavailable.orEmpty()
    val passwordReadFailures = frame?.failures.orEmpty()
    val allPasswords by (if (passwordEntry?.isArchived == true) viewModel.archivedPasswordsForUi
        else viewModel.allPasswordsForUi).collectAsState()
    val currentEntry by rememberUpdatedState(passwordEntry)
    DisposableEffect(passwordId) {
        val listener = takagi.ru.monica.repository.Mdbx2NativeReadSessions.onRevoke {
            coroutineScope.launch {
                if (currentEntry?.isMdbxEntry() == true) {
                    invalidateDetail()
                }
            }
        }
        onDispose { listener.close() }
    }

    // Capture both inputs from this composition. Reading live delegated state inside the effect
    // can pair a newly loaded flag/snapshot with the previous composition's empty database list.
    val observedMdbxDatabases = mdbxDatabaseState
    val observedDetailSnapshot = detailSnapshots[passwordId]
    LaunchedEffect(observedMdbxDatabases, observedDetailSnapshot?.sourceIdentity) {
        val sources = observedMdbxDatabases ?: return@LaunchedEffect
        val snapshot = observedDetailSnapshot ?: return@LaunchedEffect
        val source = snapshot.entry.mdbxDatabaseId?.let { id -> sources.firstOrNull { it.id == id } }
        if (snapshot.sourceIdentity != null &&
            (source == null || snapshot.sourceIdentity != withContext(Dispatchers.IO) {
                runCatching { takagi.ru.monica.repository.MdbxOperationJournal.source(source) }.getOrNull()
            })) {
            invalidateDetail()
        }
    }

    fun detailUnavailable(error: Exception) {
        android.util.Log.w("PasswordDetailScreen", "Detail unavailable: ${error::class.simpleName}")
        invalidateDetail(passwordDetailErrorMessage(error))
    }

    suspend fun resolveDetailSnapshots(
        rows: List<PasswordEntry>,
        seed: takagi.ru.monica.repository.PasswordDetailSnapshot? = null,
    ): List<takagi.ru.monica.repository.PasswordDetailSnapshot> {
        val cached = detailSnapshots
        return withContext(Dispatchers.IO) {
            rows.mapNotNull { row ->
                if (row.id == seed?.entry?.id) seed else {
                    val previous = cached[row.id]
                    val projected = takagi.ru.monica.repository.MdbxNativeReference.decode(row.mdbxNativeRef)
                    val loaded = takagi.ru.monica.repository.MdbxNativeReference.decode(previous?.entry?.mdbxNativeRef)
                    if (row.isMdbxEntry() && previous != null && loaded != null &&
                        (projected == null || projected.sameRevision(loaded))) previous.also { it.requireCurrent() }
                    else viewModel.readPasswordDetail(row.id)
                }
            }
        }
    }

    suspend fun publishDetailSnapshots(
        snapshots: List<takagi.ru.monica.repository.PasswordDetailSnapshot>,
        projectIndex: List<PasswordEntry> = emptyList(),
        groupResolved: Boolean = false,
        verifiedPreview: Boolean = false,
    ) {
        val selected = snapshots.firstOrNull { it.entry.id == passwordId } ?: return
        snapshots.forEach { it.requireCurrent() }
        val generation = takagi.ru.monica.security.SessionManager.lockGeneration.value
        val presentation = loadedSettings
        // Reuse only the exact authorized snapshot from this in-flight native group.
        val previous = frame?.takeIf { selected.entry.isMdbxEntry() && it.selected === selected && !it.complete }
        val prepared = withContext(Dispatchers.IO) {
            val access = if (verifiedPreview || editorOpenings == null || presentation == null || selected.entry.isArchived) null
                else editorReadAccess(selected.entry, context, generation)
            val states = snapshots.associate { row ->
                val existing = if (row === selected) previous?.states?.get(passwordId) else null
                row.entry.id to (existing ?: viewModel.inspectDetailSecretState(row.entry))
            }
            val fields = snapshots.associate { it.entry.id to it.fields }
            val metadata = fields.mapNotNull { (id, values) ->
                ProjectCredentialGroup.read(values.map(takagi.ru.monica.data.CustomFieldDraft::fromCustomField))?.let { id to it }
            }.toMap()
            val opening = if (access != null && presentation != null)
                prepareDetailEditorOpenings(selected.entry, snapshots.map { it.entry }, fields, states, projectIndex,
                    presentation, securityManager, access)
                else emptyMap()
            val authenticators = snapshots.mapNotNull { row ->
                val totp = if (row === selected && previous != null) previous.authenticators[passwordId]
                    else viewModel.resolvePasswordDetailAuthenticator(row.entry)
                totp?.let { row.entry.id to it }
            }.toMap()
            val known = groupResolved || (verifiedPreview && metadata.isEmpty()) || selected.entry.explicitPasswordGroupId() == null ||
                (selected.entry.isMdbxEntry() && metadata.size == snapshots.size && metadata.values.any { it.primary })
            PasswordDetailFrame(selected, snapshots.associateBy { it.entry.id }, metadata, states, authenticators, opening,
                presentation, known, groupResolved)
        }
        if (isLeavingDetail) return
        snapshots.forEach { it.requireCurrent() }
        frame = prepared
        if (previous == null) {
            personalInfoExpanded = hasPersonalInfo(selected.entry)
            addressInfoExpanded = hasAddressInfo(selected.entry)
        }
    }

    // Prepare the selected account before starting group work. A returning editor
    // already has a complete frame and must never regress to a partial preview.
    val latestPasswords by rememberUpdatedState(allPasswords)
    fun loadNativeGroup(primary: takagi.ru.monica.repository.PasswordDetailSnapshot, publishSelected: Boolean) {
        nativeGroupJob?.cancel()
        nativeGroupIncomplete = false
        nativeGroupLoading = !primary.entry.passwordGroupId.isNullOrBlank()
        nativeGroupJob = coroutineScope.launch {
            if (publishSelected) {
                try { publishDetailSnapshots(listOf(primary), latestPasswords) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) {
                    detailUnavailable(error)
                    return@launch
                }
            }
            val preview = CompletableDeferred<List<PasswordDetailSnapshot>?>()
            val groupRead = async(Dispatchers.IO) {
                try {
                    val onVerified: ((List<PasswordDetailSnapshot>) -> Unit)? =
                        if (publishSelected) ({ members -> preview.complete(members) }) else null
                    viewModel.readMdbxPasswordDetailGroup(primary, onVerified)
                }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) {
                    android.util.Log.w("PasswordDetailScreen", "MDBX group unavailable: ${error::class.simpleName}")
                    null
                }
                finally { preview.complete(null) }
            }
            val selectedFrame = frame
            try {
                val verified = preview.await()
                if (verified != null && !groupRead.isCompleted && !isLeavingDetail) {
                    publishDetailSnapshots(verified, verifiedPreview = true)
                }
                val group = groupRead.await()
                primary.requireCurrent()
                if (group == null) {
                    if (verified != null && !isLeavingDetail) frame = selectedFrame
                    nativeGroupIncomplete = true
                }
                else if (!isLeavingDetail) {
                    val otherSources = resolvePasswordDetailGroupPasswords(primary.entry, latestPasswords)
                        .filter { !it.isMdbxEntry() || it.mdbxDatabaseId != primary.entry.mdbxDatabaseId }
                    publishDetailSnapshots(group.members + resolveDetailSnapshots(otherSources), groupResolved = group.complete)
                    nativeGroupIncomplete = !group.complete
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                groupRead.cancel()
                if (runCatching { primary.requireCurrent() }.isFailure) {
                    invalidateDetail()
                    return@launch
                }
                if (!isLeavingDetail) frame = selectedFrame
                nativeGroupIncomplete = true
                android.util.Log.w("PasswordDetailScreen", "MDBX group unavailable: ${error::class.simpleName}")
            } finally {
                if (currentCoroutineContext()[Job] == nativeGroupJob) nativeGroupLoading = false
            }
        }
    }
    DisposableEffect(viewModel, passwordId) { onDispose { nativeGroupJob?.cancel() } }

    LaunchedEffect(passwordId) {
        if (isLeavingDetail) return@LaunchedEffect
        // Back remounts this destination with its complete group. The observer below rechecks the
        // source without clearing it or publishing just the selected row.
        if (returned != null) {
            returned.frame.selected.takeIf { it.entry.isMdbxEntry() }?.let { loadNativeGroup(it, false) }
            return@LaunchedEffect
        }
        val snapshot = try {
            initialSnapshot?.also {
                require(it.entry.id == passwordId) { "Detail snapshot belongs to another entry" }
                it.requireCurrent()
            } ?: withContext(Dispatchers.IO) { viewModel.readPasswordDetail(passwordId) }
                ?: throw IllegalStateException("Entry unavailable")
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { detailUnavailable(error); return@LaunchedEffect }
        if (isLeavingDetail) return@LaunchedEffect
        val entry = snapshot.entry
        // Native selected content is usable before resolving other group members.
        if (entry.isMdbxEntry()) {
            loadNativeGroup(snapshot, true)
            return@LaunchedEffect
        }
        try { publishDetailSnapshots(listOf(snapshot), allPasswords) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { detailUnavailable(error); return@LaunchedEffect }
        if (entry.keepassDatabaseId != null && !entry.keepassEntryUuid.isNullOrBlank()) {
            launch(Dispatchers.IO) {
                runCatching {
                    AttachmentContainer.keepassReconciler(context).reconcile(
                        passwordId = entry.id, databaseId = entry.keepassDatabaseId, entryUuid = entry.keepassEntryUuid)
                }.onFailure { error ->
                    android.util.Log.w("PasswordDetailScreen", "KeePass attachment metadata reconcile failed: ${error::class.simpleName}")
                }
            }
        }
    }

    LaunchedEffect(allPasswords, initialDetailDataLoaded, loadedSettings != null, fieldRefresh) {
        if (!initialDetailDataLoaded || isLeavingDetail) return@LaunchedEffect
        val current = passwordEntry ?: return@LaunchedEffect
        val projection = allPasswords.find { it.id == passwordId } ?: current
        if (current.isMdbxEntry()) {
            // Compare the incoming identity/revision, before replacing it with the displayed native snapshot.
            val related = allPasswords.filter { it.id == passwordId || it.passwordProjectKey() == current.passwordProjectKey() }
            val version = related.map { it.id to (it.mdbxNativeRef ?: if (it.isMdbxEntry()) null else it.hashCode().toString()) }
            // An initial empty StateFlow value is not a source revision.
            if (related.none { it.id == passwordId }) return@LaunchedEffect
            val previous = observedNativeRows
            observedNativeRows = version
            if (previous == null) {
                if (related.any { it.id != passwordId && it.mdbxDatabaseId != current.mdbxDatabaseId }) {
                    detailSnapshots[passwordId]?.let { loadNativeGroup(it, false) }
                }
                return@LaunchedEffect
            }
            if (previous == version) return@LaunchedEffect
            try {
                val snapshot = withContext(Dispatchers.IO) { viewModel.readPasswordDetail(passwordId) } ?: return@LaunchedEffect
                loadNativeGroup(snapshot, true)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { detailUnavailable(error) }
            return@LaunchedEffect
        }
        val indexed = allPasswords.any { it.id == passwordId }
        // The empty initial list is not a one-account project. On a real deletion, leave detail.
        if (!indexed && frame?.complete == true) {
            val exists = try { withContext(Dispatchers.IO) { viewModel.getRawPasswordEntryById(passwordId)?.isDeleted == false } }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { detailUnavailable(e); return@LaunchedEffect }
            if (!exists) detailUnavailable(IllegalStateException("Detail removed"))
            return@LaunchedEffect
        }
        val rows = resolvePasswordDetailGroupPasswords(projection, allPasswords).ifEmpty { listOf(projection) }
        try {
            val snapshots = resolveDetailSnapshots(rows)
            check(snapshots.any { it.entry.id == passwordId && !it.entry.isDeleted }) { "Detail removed" }
            if (snapshots.size != rows.size && frame?.complete == true) return@LaunchedEffect
            publishDetailSnapshots(snapshots, allPasswords, indexed && snapshots.size == rows.size)
        }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { detailUnavailable(error) }
    }

    LaunchedEffect(groupPasswords) {
        val vaultIds = groupPasswords.mapNotNull { it.bitwardenVaultId }.distinct()
        if (vaultIds.isEmpty()) {
            bitwardenFoldersByVault = emptyMap()
        } else {
            bitwardenFoldersByVault = withContext(Dispatchers.IO) {
                vaultIds.associateWith { vaultId ->
                    database.bitwardenFolderDao().getFoldersByVault(vaultId)
                }
            }
        }
    }
    
    passwordEntry?.takeIf(takagi.ru.monica.repository.MdbxUnknownEntry::isProjection)?.let { entry ->
        MdbxUnknownEntryScreen(entry, ::requestNavigateBack)
        return
    }

    fun qrActions(id: Long): takagi.ru.monica.ui.components.QrTemplateActions = takagi.ru.monica.ui.components.QrTemplateActions(
        read = { viewModel.readQrTemplateValues(id) },
        save = { block ->
            viewModel.appendPasswordQrTemplate(id, block)
            if (id == passwordId) fieldRefresh++
        }, forEntry = ::qrActions)
    CompositionLocalProvider(takagi.ru.monica.ui.components.LocalQrTemplateActions provides qrActions(passwordId)) {
    Scaffold(
        modifier = Modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text(passwordEntry?.title ?: stringResource(R.string.password_details)) },
                navigationIcon = {
                    IconButton(onClick = ::requestNavigateBack) {
                        Icon(
                            imageVector = MonicaIcons.Navigation.back,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                actions = {}, // Moved to ActionStrip
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        floatingActionButton = {
            ActionStrip(
                actions = listOf(
                    ActionStripItem(
                        icon = if (passwordEntry?.isFavorite == true) MonicaIcons.Status.favorite else MonicaIcons.Status.favoriteBorder,
                        contentDescription = stringResource(R.string.favorite),
                        onClick = {
                            passwordEntry?.let { entry ->
                                viewModel.toggleFavorite(entry.id, !entry.isFavorite)
                                showEntryChange(entry.copy(isFavorite = !entry.isFavorite))
                            }
                        },
                        tint = if (passwordEntry?.isFavorite == true) MaterialTheme.colorScheme.primary else null
                    ),
                    ActionStripItem(
                        icon = MonicaIcons.Action.edit,
                        contentDescription = stringResource(R.string.edit),
                        onClick = { editFromDetail(passwordId) },
                        enabled = !nativeGroupLoading && !nativeGroupIncomplete
                    ),
                    ActionStripItem(
                        icon = if (passwordEntry?.isArchived == true) Icons.Default.Unarchive else Icons.Default.Archive,
                        contentDescription = if (passwordEntry?.isArchived == true) {
                            stringResource(R.string.unarchive_action)
                        } else {
                            stringResource(R.string.archive_action)
                        },
                        onClick = {
                            passwordEntry?.let { entry ->
                                if (entry.isArchived) {
                                    viewModel.unarchivePassword(entry.id)
                                    showEntryChange(entry.copy(isArchived = false, archivedAt = null))
                                } else {
                                    showArchiveDialog = true
                                }
                            }
                        }
                    ),
                    ActionStripItem(
                        icon = MonicaIcons.Action.delete,
                        contentDescription = stringResource(R.string.delete),
                        onClick = { itemToDelete = null; showDeleteDialog = true },
                        enabled = !nativeGroupLoading && !nativeGroupIncomplete,
                        tint = MaterialTheme.colorScheme.error
                    )
                ),
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    ) { paddingValues ->
        passwordEntry?.let { selectedEntry ->
            val entry = groupPasswords.firstOrNull { it.id == projectContentOwnerId } ?: selectedEntry
            val isGpgTemplate = entry.isGpgKeyEntry() || customFields.any { it.title == takagi.ru.monica.data.model.GpgEntryFields.MARKER && it.value == "GPG_KEY" }
            val isApiTemplate = entry.isApiKeyEntry() || takagi.ru.monica.data.model.ApiKeyEntryFields.isApiKey(customFields.associate { it.title to it.value })
            val storageInfoEntries = remember(
        vaultRemarks,
                groupPasswords,
                entry,
                categories,
                keepassDatabases,
                mdbxDatabases,
                bitwardenVaults,
                bitwardenFoldersByVault,
                settings,
                screenStrings
            ) {
                val entries = groupPasswords.ifEmpty { listOf(entry) }
                val infos = entries.map { candidate ->
                    buildPasswordStorageInfo(
                        vaultRemarks = vaultRemarks,
                        entry = candidate,
                        categories = categories,
                        keepassDatabases = keepassDatabases,
                        mdbxDatabases = mdbxDatabases,
                        bitwardenVaults = bitwardenVaults,
                        bitwardenFoldersByVault = bitwardenFoldersByVault,
                        localSourceLabel = screenStrings.get(R.string.database_source_local),
                        keepassSourceLabel = screenStrings.get(R.string.database_source_keepass),
                        mdbxSourceLabel = "MDBX",
                        bitwardenSourceLabel = screenStrings.get(R.string.filter_bitwarden),
                        passwordOwnerConflictShortLabel = screenStrings.get(R.string.password_owner_conflict_short),
                        passwordOwnerConflictDatabaseLabel = screenStrings.get(R.string.password_owner_conflict_database),
                        passwordOwnerConflictDisplayLabel = screenStrings.get(R.string.password_owner_conflict_display),
                        rootLabel = screenStrings.get(R.string.folder_no_folder_root)
                    )
                }
                val currentInfo = infos.firstOrNull { it.entryId == entry.id }
                    ?: buildPasswordStorageInfo(
                        vaultRemarks = vaultRemarks,
                        entry = entry,
                        categories = categories,
                        keepassDatabases = keepassDatabases,
                        mdbxDatabases = mdbxDatabases,
                        bitwardenVaults = bitwardenVaults,
                        bitwardenFoldersByVault = bitwardenFoldersByVault,
                        localSourceLabel = screenStrings.get(R.string.database_source_local),
                        keepassSourceLabel = screenStrings.get(R.string.database_source_keepass),
                        mdbxSourceLabel = "MDBX",
                        bitwardenSourceLabel = screenStrings.get(R.string.filter_bitwarden),
                        passwordOwnerConflictShortLabel = screenStrings.get(R.string.password_owner_conflict_short),
                        passwordOwnerConflictDatabaseLabel = screenStrings.get(R.string.password_owner_conflict_database),
                        passwordOwnerConflictDisplayLabel = screenStrings.get(R.string.password_owner_conflict_display),
                        rootLabel = screenStrings.get(R.string.folder_no_folder_root)
                    )
                listOf(currentInfo) + infos
                    .filterNot { it.entryId == entry.id }
                    .filterNot { it.locationKey == currentInfo.locationKey }
                    .distinctBy { it.locationKey }
            }
            val dateFormatter = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
            val createdAtText = remember(entry.createdAt) { dateFormatter.format(entry.createdAt) }
            val updatedAtText = remember(entry.updatedAt) { dateFormatter.format(entry.updatedAt) }
            val shouldShowBasicInfo = if (settings.separateUsernameAccountEnabled) {
                entry.username.isNotEmpty() || separatedUsername.isNotEmpty()
            } else {
                entry.username.isNotEmpty()
            }
            val refEntry = remember(entry.ssoRefEntryId, allPasswords) {
                entry.ssoRefEntryId?.let { refId -> allPasswords.find { it.id == refId } }
            }
            val detailPasswords = remember(entry, groupPasswords) {
                groupPasswords.ifEmpty { listOf(entry) }
            }
            val shouldShowPasswordCard = remember(detailPasswords, displayPasswords, unavailablePasswordSources) {
                detailPasswords.any { passwordEntry ->
                    !displayPasswords[passwordEntry.id].isNullOrBlank() || unavailablePasswordSources[passwordEntry.id] != null
                }
            }
            val websiteFields = frame?.fields ?: selectedFields
            val websites = remember(entry.website, websiteFields) { detailWebsites(detailWebsiteRules(entry.website, websiteFields)) }
            val primaryWebsite = websites.firstNotNullOfOrNull { it.browserUrl }
            val bindingSummaries = remember(entry.passkeyBindings, boundPasskeys) {
                val fromField = PasskeyBindingCodec.decodeList(entry.passkeyBindings)
                    .map { binding ->
                        listOf(
                            binding.rpName.ifBlank { binding.rpId },
                            binding.userDisplayName.ifBlank { binding.userName }
                        ).filter { it.isNotBlank() }.joinToString(" · ")
                    }
                    .filter { it.isNotBlank() }

                if (fromField.isNotEmpty()) {
                    fromField
                } else {
                    boundPasskeys.map { passkey ->
                        listOf(
                            passkey.rpName,
                            passkey.userDisplayName.ifBlank { passkey.userName },
                            passkey.rpId
                        ).filter { it.isNotBlank() }.joinToString(" · ")
                    }.filter { it.isNotBlank() }
                }
            }
            val shouldShowBitwardenSnapshotSection =
                entry.bitwardenVaultId != null && !entry.bitwardenCipherId.isNullOrBlank()

            LaunchedEffect(entry.id, entry.passkeyBindings, boundPasskeys) {
                if (entry.passkeyBindings.isBlank() && boundPasskeys.isNotEmpty()) {
                    val bindings = boundPasskeys.map { passkey ->
                        PasskeyBinding(
                            credentialId = passkey.credentialId,
                            rpId = passkey.rpId,
                            rpName = passkey.rpName,
                            userName = passkey.userName,
                            userDisplayName = passkey.userDisplayName
                        )
                    }
                    val encoded = PasskeyBindingCodec.encodeList(bindings)
                    viewModel.updatePasskeyBindings(entry.id, encoded)
                }
            }

            LazyColumn(
                modifier = modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (nativeGroupLoading || nativeGroupIncomplete) item("mdbx_group_status") {
                    TextButton(onClick = { if (nativeGroupIncomplete) onEditPassword(passwordId) },
                        enabled = nativeGroupIncomplete, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (nativeGroupLoading) R.string.mdbx_detail_group_loading
                            else R.string.mdbx_detail_group_incomplete))
                    }
                }
                if (isGpgTemplate) item("gpg_core") { GpgDetailContent(customFields, displayPasswords[entry.id].orEmpty(), embedded = true) }
                if (isApiTemplate) item("api_core") {
                    val keys = detailPasswords.sortedBy { credentialMetadata[it.id]?.passwordOrder ?: 0 }
                    ApiKeyDetailContent(entry, keys.map { displayPasswords[it.id] }, customFields, embedded = true)
                }
                if (entry.loginType == "SSH_KEY") item("ssh_core") {
                    val data = takagi.ru.monica.data.model.SshKeyDataCodec.decode(entry.sshKeyData)
                    var revealed by remember { mutableStateOf(false) }
                    if (data != null) SshKeyDetailBody(PaddingValues(), data, revealed, { revealed = !revealed },
                        { label, value -> ClipboardUtils.copyToClipboard(context, value, label, sensitive = true) }, emptyList(), onCreateSend, embedded = true)
                }
                if (entry.loginType == "WIFI") item("wifi_core") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HeaderSection(entry = entry, primaryWebsite = primaryWebsite, iconCardsEnabled = iconCardsEnabled,
                            unmatchedIconHandlingStrategy = unmatchedIconHandlingStrategy)
                        takagi.ru.monica.ui.components.WifiDetailContent(entry, displayPasswords[entry.id])
                    }
                }
                if (entry.loginType != "WIFI") item("header") {
                    HeaderSection(
                        entry = entry,
                        primaryWebsite = primaryWebsite,
                        iconCardsEnabled = iconCardsEnabled,
                        unmatchedIconHandlingStrategy = unmatchedIconHandlingStrategy
                    )
                }

                if (entry.keepassDatabaseId != null) item("keepass_tags") {
                    KeePassEntryTags(
                        rememberKeePassTags(entry.keepassDatabaseId, entry.id, entry.keepassEntryUuid,
                            store = viewModel.monicaKeePassStore),
                        expanded = true,
                    )
                }

                // Other sections must not occupy the account cards' positions while an explicit
                // group is unresolved. The real item header is already visible on a cold open.
                if (!entry.isMdbxEntry() && (frame == null || !credentialPlacementKnown)) return@LazyColumn
                // Show only the independently authorized login while the native group is resolving.
                // Keep its Compose identity distinct so reveal state cannot move to a different account.
                if (nativeGroupLoading && !credentialPlacementKnown && selectedEntry.isMdbxEntry() &&
                    selectedEntry.loginType == "PASSWORD" && !isApiTemplate && !isGpgTemplate &&
                    (shouldShowBasicInfo || shouldShowPasswordCard)) {
                    item("loading_credential_${selectedEntry.id}") {
                        ProjectCredentialDetailCard(listOf(selectedEntry), credentialMetadata, displayPasswords,
                            unavailablePasswordSources, context, settings, onCreateSend, editFromDetail,
                            onDelete = {}, onResyncUnreadable = resyncUnreadable,
                            isResyncingUnreadable = isResyncingUnreadablePassword, passwordReadFailures = passwordReadFailures,
                            separatedUsername = if (settings.separateUsernameAccountEnabled) separatedUsername else "")
                    }
                }
                val credentialGroups = if (credentialPlacementKnown && !isApiTemplate && (credentialMetadata.isNotEmpty() ||
                    (!entry.isSsoLogin() && !isGpgTemplate &&
                    (shouldShowBasicInfo || shouldShowPasswordCard || detailTotp != null))))
                    ProjectCredentialGroup.rowGroups(detailPasswords, credentialMetadata)
                else emptyList()
                val primaryRows = if (credentialMetadata.isEmpty()) credentialGroups.firstOrNull()
                    else credentialGroups.firstOrNull { credentialMetadata[it.first().id]?.primary == true }
                val secondaryGroups = credentialGroups.filterNot { it === primaryRows }
                val selectedAuthenticator = detailTotp?.let { selectedEntry to it }
                if (primaryRows != null) {
                    item("primary_project_credential") {
                        ProjectCredentialDetailCard(primaryRows, credentialMetadata, displayPasswords, unavailablePasswordSources,
                            context, settings, onCreateSend, editFromDetail,
                            parsedAuthenticators = frame?.authenticators.orEmpty(),
                            canDeletePassword = !nativeGroupLoading && !nativeGroupIncomplete,
                            onResyncUnreadable = resyncUnreadable, isResyncingUnreadable = isResyncingUnreadablePassword,
                            passwordReadFailures = passwordReadFailures,
                            onDelete = { itemToDelete = it; showDeleteDialog = true },
                            resolvedTotp = selectedAuthenticator?.takeIf { primaryRows.any { row -> row.id == passwordId } },
                            separatedUsername = if (credentialMetadata.isEmpty() && credentialGroups.size == 1 && settings.separateUsernameAccountEnabled) separatedUsername else "")
                    }
                }
                if (credentialPlacementKnown && shouldShowBasicInfo && credentialGroups.isEmpty()) {
                    item("basic_info") {
                        BasicInfoCard(
                            entry = entry,
                            context = context,
                            separateUsernameAccountEnabled = settings.separateUsernameAccountEnabled,
                            separatedUsername = separatedUsername,
                            onCreateSend = onCreateSend
                        )
                    }
                }

                if (entry.isSsoLogin()) {
                    item("sso_login") {
                        SsoLoginCard(
                            entry = entry,
                            refEntry = refEntry,
                            context = context
                        )
                    }
                }

                if (credentialPlacementKnown && shouldShowPasswordCard && !isGpgTemplate && !isApiTemplate && credentialGroups.isEmpty()) {
                    item("passwords") {
                        PasswordListCard(
                            passwords = detailPasswords,
                            canDeletePassword = !nativeGroupLoading && !nativeGroupIncomplete,
                            displayPasswords = displayPasswords,
                            unavailablePasswordSources = unavailablePasswordSources,
                            passwordReadFailures = passwordReadFailures,
                            onResyncUnreadable = resyncUnreadable,
                            isResyncingUnreadable = isResyncingUnreadablePassword,
                            showSecurityAnalysis = settings.passwordDetailSecurityAnalysisEnabled,
                            onDelete = { targetEntry ->
                                itemToDelete = targetEntry
                                showDeleteDialog = true
                            },
                            context = context,
                            onCreateSend = onCreateSend
                        )
                    }
                }

                if (websites.isNotEmpty()) {
                    item("websites") {
                        WebsiteCard(
                            websites = websites,
                            context = context
                        )
                    }
                }

                val savedContentOrder = displayCustomFields.firstOrNull {
                    it.title == takagi.ru.monica.data.model.EntryContentFields.ORDER
                }?.value?.split(',').orEmpty()
                val detailBlocks = PasswordContentBlocks.read(customFields.map { takagi.ru.monica.data.CustomFieldDraft(id = it.id, title = it.title, value = it.value, isProtected = it.isProtected) })
                val orderedContent = takagi.ru.monica.data.model.PasswordWalletProjection.walletOrder(savedContentOrder + secondaryGroups.map { ProjectCredentialGroup.token(ProjectCredentialGroup.rowGroupId(it, credentialMetadata)) } + detailBlocks.map { it.token } + listOf("AUTHENTICATOR", "PAYMENT", "DOCUMENT", "CUSTOM_FIELDS", "ATTACHMENTS", "NOTES", "CONTACT", "ADDRESS"))
                val walletSections = orderedContent.filter { section ->
                    val supplemental = displayCustomFields.any { field ->
                        takagi.ru.monica.ui.components.EntrySupplementalSpecs.forSection(section).any {
                            takagi.ru.monica.data.model.EntryContentFields.key(section, it.key) == field.title
                        }
                    }
                    when (section) {
                        "DOCUMENT" -> customFields.any { it.title == EmbeddedWalletContent.fieldName(EmbeddedWalletContent.Kind.DOCUMENT) &&
                            EmbeddedWalletContent.read(it.value) is EmbeddedWalletContent.ReadResult.Available }
                        "PAYMENT" -> hasPaymentInfo(entry) || supplemental || customFields.any {
                            it.title == EmbeddedWalletContent.fieldName(EmbeddedWalletContent.Kind.BANK_CARD) &&
                                EmbeddedWalletContent.read(it.value) is EmbeddedWalletContent.ReadResult.Available
                        }
                        "CONTACT" -> hasPersonalInfo(entry) || supplemental
                        "ADDRESS" -> hasAddressInfo(entry) || hasPersonalInfo(entry) || supplemental || customFields.any {
                            it.title.startsWith("monica.content.contact.") || it.title == EmbeddedWalletContent.fieldName(EmbeddedWalletContent.Kind.ADDRESS)
                        }
                        else -> false
                    }
                }
                orderedContent.forEach { section ->
                    secondaryGroups.firstOrNull { ProjectCredentialGroup.token(ProjectCredentialGroup.rowGroupId(it, credentialMetadata)) == section }?.let { rows ->
                        item(key = section) {
                            ProjectCredentialDetailCard(rows, credentialMetadata, displayPasswords, unavailablePasswordSources,
                                context, settings, onCreateSend, editFromDetail,
                            onResyncUnreadable = resyncUnreadable, isResyncingUnreadable = isResyncingUnreadablePassword,
                            passwordReadFailures = passwordReadFailures,
                                onDelete = { itemToDelete = it; showDeleteDialog = true },
                                parsedAuthenticators = frame?.authenticators.orEmpty(),
                                canDeletePassword = !nativeGroupLoading && !nativeGroupIncomplete,
                                resolvedTotp = selectedAuthenticator?.takeIf { rows.any { row -> row.id == passwordId } })
                        }
                    }
                    detailBlocks.firstOrNull { it.token == section }?.let { stored ->
                        item(key = section) {
                            var open by remember(entry.id, stored) { mutableStateOf(false) }
                            PasswordContentBlockCard(stored, onClick = { open = true })
                            if (open) PasswordContentBlockDetail(stored, onDismiss = { open = false })
                        }
                    }
                    when (section) {
                        "AUTHENTICATOR" -> {
                if (credentialPlacementKnown && credentialGroups.isEmpty()) detailTotp?.let { data ->
                    item("totp") {
                        takagi.ru.monica.ui.components.PasswordAuthenticatorCard(
                            entry, data, settings, onEdit = { editFromDetail(entry.id) })
                    }
                }
                        }
                        "PAYMENT", "CONTACT", "ADDRESS", "DOCUMENT" -> {
                            if (section == walletSections.firstOrNull()) item("wallet_content") {
                                val paymentTitle = stringResource(R.string.payment_info)
                                val addressTitle = stringResource(R.string.billing_address)
                                val snapshots = remember(entry, customFields, walletSections, paymentTitle, addressTitle) {
                                    walletSections.mapNotNull { walletSection -> passwordWalletSnapshot(
                                        walletSection, entry, customFields, paymentTitle, addressTitle) }
                                }
                                takagi.ru.monica.ui.components.DetailWalletStack(
                                    snapshots = snapshots, entry = entry,
                                    title = stringResource(R.string.password_detail_wallet_information))
                                if (snapshots.size < walletSections.size) Text(stringResource(R.string.content_block_preserved))
                            }
                        }
                        "CUSTOM_FIELDS" -> {
                if (userCustomFields.isNotEmpty()) {
                    item("custom_fields") {
                        takagi.ru.monica.ui.components.CustomFieldDisplayCard(
                            fields = userCustomFields,
                            onCreateSend = onCreateSend,
                        )
                    }
                }

                        }
                        "ATTACHMENTS" -> {
                item("attachments") {
                    // 构造附件下载/预览所需上下文
                    val bwVault = entry.bitwardenVaultId?.let { vaultId ->
                        bitwardenVaults.firstOrNull { it.id == vaultId }
                    }
                    val bwContext = takagi.ru.monica.attachments.ui.rememberAttachmentBitwardenContext(
                        bwVault, entry.bitwardenCipherId
                    )
                    val kpContext = if (entry.keepassDatabaseId != null && !entry.keepassEntryUuid.isNullOrBlank()) {
                        remember(entry.keepassDatabaseId, entry.keepassEntryUuid) {
                            AttachmentFacade.KeePassContext(
                                databaseId = entry.keepassDatabaseId,
                                entryUuid = entry.keepassEntryUuid!!
                            )
                        }
                    } else null
                    takagi.ru.monica.attachments.ui.AttachmentsDetailSection(
                        owner = takagi.ru.monica.attachments.model.AttachmentOwner.password(entry.id),
                        reuseLocalThumbnails = takagi.ru.monica.data.isLocalPasswordOwnership(
                            entry.keepassDatabaseId, entry.bitwardenVaultId, entry.mdbxDatabaseId),
                        excludedFileNames = customFields.filter { EmbeddedWalletContent.isMetadata(it.title) }.flatMap {
                            (EmbeddedWalletContent.read(it.value) as? EmbeddedWalletContent.ReadResult.Available)?.snapshot?.assets.orEmpty()
                        }.map { it.name }.toSet(),
                        bitwardenContext = bwContext,
                        keepassContext = kpContext
                    )
                }

                        }
                        "NOTES" -> {
                val embeddedNote = (EmbeddedWalletContent.read(customFields.firstOrNull {
                    it.title == EmbeddedWalletContent.fieldName(EmbeddedWalletContent.Kind.NOTE)
                }?.value) as? EmbeddedWalletContent.ReadResult.Available)?.snapshot
                if (embeddedNote != null) item("embedded_note") {
                    takagi.ru.monica.ui.components.EmbeddedWalletSavedContent(embeddedNote, entry)
                }

                if (noteViewModel != null) {
                    item("bound_note") {
                        BoundNoteCard(
                            boundNote = boundNote,
                            hasBoundNoteReference = entry.boundNoteId != null,
                            onOpenBoundNote = {
                                boundNote?.id?.let(onOpenBoundNote)
                            },
                            onChangeBoundNote = { showBoundNotePicker = true },
                            onClearBoundNote = {
                                viewModel.updateBoundNoteId(entry.id, null)
                                showEntryChange(entry.copy(boundNoteId = null))
                            }
                        )
                    }
                }

                if (entry.notes.isNotEmpty()) {
                    item("notes") {
                        NotesCard(notes = entry.notes)
                    }
                }

                        }

                    }
                }

                if (settings.passwordDetailSecurityAnalysisEnabled) {
                    item("security_analysis") {
                        PasswordDetailSecurityAnalysisCard(
                            hasTwoFactor = detailTotp != null,
                            hasBoundPasskey = boundPasskeys.isNotEmpty() || entry.passkeyBindings.isNotBlank(),
                            passkeyAvailable = isPasskeyAvailableForEntry(
                                websites = websites,
                                signinDomains = passkeySigninDomains,
                                catalog = passkeySupportCatalog
                            )
                        )
                    }
                }

                item("storage_info") {
                    StorageInfoCard(
                        currentInfo = storageInfoEntries.first(),
                        otherInfos = storageInfoEntries.drop(1),
                        onOpenPassword = onOpenPassword,
                        onEditPassword = editFromDetail
                    )
                }

                item("time_info") {
                    TimeInfoCard(
                        createdAt = createdAtText,
                        updatedAt = updatedAtText
                    )
                }

                if (entry.appPackageName.isNotEmpty() || entry.appName.isNotEmpty()) {
                    item("linked_apps") { LinkedAppsCard(entry) }
                }

                if (boundPasskeys.isNotEmpty() || bindingSummaries.isNotEmpty()) {
                    item("passkeys") {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(
                                text = stringResource(R.string.passkey_bound_label),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 12.dp)
                            )
                            PasskeyBoundCard(
                                passkeys = boundPasskeys,
                                bindingSummaries = bindingSummaries
                            )
                        }
                    }
                }

                item("password_history") {
                    MonicaExpandableContent(expanded = passwordHistory.isNotEmpty()) {
                        PasswordHistorySection(
                            history = passwordHistory,
                            nativeKeePass = nativeDatabaseId != null,
                            visibilityState = passwordHistoryVisibility,
                            context = context,
                            onDeleteHistoryItem = { item ->
                                historyItemToDelete = item
                            },
                            onClearHistory = {
                                showClearHistoryDialog = true
                            }
                        )
                    }
                }

                item("bitwarden_snapshot") {
                    MonicaExpandableContent(expanded = shouldShowBitwardenSnapshotSection) {
                        BitwardenSyncSnapshotSection(
                            currentPreview = currentBitwardenSnapshotPreview,
                            history = bitwardenSyncRawHistory,
                            context = context
                        )
                    }
                }
                
                item("bottom_spacer") {
                    Spacer(modifier = Modifier.height(80.dp))
                }
            }
        }
    }
    
    }
    // 删除确认对话框
    if (showArchiveDialog) {
        AlertDialog(
            onDismissRequest = { showArchiveDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = passwordEntry
                        showArchiveDialog = false
                        if (target != null) {
                            viewModel.archivePassword(target.id)
                            requestNavigateBack()
                        }
                    }
                ) {
                    Text(
                        text = stringResource(R.string.archive_action),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            title = { Text(stringResource(R.string.archive_password_confirmation_title)) },
            text = { Text(stringResource(R.string.archive_password_confirmation_message)) },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        startVerificationForDeletion()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            title = { Text(stringResource(R.string.delete_password)) },
            text = { Text(stringResource(R.string.delete_password_confirmation)) },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    historyItemToDelete?.let { historyItem ->
        HistoryPasswordConfirmDialog(
            title = stringResource(if (nativeDatabaseId != null) R.string.keepass_native_delete_history else R.string.delete_password_history_entry_title),
            message = stringResource(if (nativeDatabaseId != null) R.string.keepass_native_delete_history_message else R.string.delete_password_history_entry_message),
            confirmText = stringResource(R.string.delete),
            onDismiss = { historyItemToDelete = null },
            onConfirm = {
                passwordHistoryVisibility.remove(historyItem.id)
                viewModel.deletePasswordHistoryEntry(historyItem.id, passwordEntry?.bitwardenVaultId)
                historyItemToDelete = null
            }
        )
    }

    if (showClearHistoryDialog) {
        HistoryPasswordConfirmDialog(
            title = stringResource(R.string.clear_password_history_title),
            message = stringResource(if (nativeDatabaseId != null) R.string.keepass_password_history_clear_message else R.string.clear_password_history_message),
            confirmText = stringResource(R.string.clear_password_history),
            onDismiss = { showClearHistoryDialog = false },
            onConfirm = {
                passwordHistoryVisibility.clear()
                viewModel.clearPasswordHistory(passwordId, passwordEntry?.bitwardenVaultId)
                showClearHistoryDialog = false
            }
        )
    }

    if (showMasterPasswordDialog) {
        val deletionTargetId = remember { itemToDelete?.id ?: passwordEntry?.id }
        val activity = context as? FragmentActivity
        val skipIdentityVerification = settings.disablePasswordVerification
        val retryBiometricAction = if (
            !skipIdentityVerification &&
            activity != null &&
            biometricEnabled &&
            biometricHelper.isBiometricAvailable()
        ) {
            {
                biometricHelper.authenticate(
                    activity = activity,
                    title = screenStrings.get(R.string.verify_identity_to_delete),
                    onSuccess = {
                        showMasterPasswordDialog = false
                        executeDeletion()
                    },
                    onError = {
                        // keep dialog open and let user choose password retry
                    },
                    onFailed = {
                        // keep dialog open
                    }
                )
            }
        } else {
            null
        }
        if (skipIdentityVerification) {
            M3IdentityVerifyDialog(
                title = stringResource(R.string.verify_identity),
                message = stringResource(R.string.verify_identity_to_delete),
                passwordValue = "",
                onPasswordChange = {},
                onDismiss = { showMasterPasswordDialog = false },
                onConfirm = {
                    showMasterPasswordDialog = false
                    executeDeletion()
                },
                confirmText = stringResource(R.string.delete),
                destructiveConfirm = true,
                requireIdentityVerification = false,
            )
        } else {
            SecondaryPasswordVerificationDialog(
                manager = securityManager,
                title = stringResource(R.string.verify_identity),
                message = stringResource(R.string.verify_identity_to_delete),
                onDismiss = { showMasterPasswordDialog = false },
                onSuccess = {
                    showMasterPasswordDialog = false
                    executeDeletion()
                },
                isRequestCurrent = {
                    showMasterPasswordDialog && deletionTargetId != null && (itemToDelete?.id ?: passwordEntry?.id) == deletionTargetId
                },
                confirmText = stringResource(R.string.delete),
                icon = Icons.Default.Warning,
                destructiveConfirm = true,
                onBiometricClick = retryBiometricAction,
                biometricHintText = if (retryBiometricAction == null) {
                    stringResource(R.string.biometric_not_available)
                } else null,
            )
        }
    }

    if (noteViewModel != null) {
        NotePickerBottomSheet(
            visible = showBoundNotePicker,
            title = stringResource(R.string.note_picker_title),
            notes = availableNotes.filter { !it.isDeleted },
            selectedNoteId = boundNoteId,
            onSelect = { note ->
                viewModel.updateBoundNoteId(passwordId, note.id)
                passwordEntry?.let { showEntryChange(it.copy(boundNoteId = note.id)) }
                showBoundNotePicker = false
            },
            onDismiss = { showBoundNotePicker = false }
        )
    }
}

@Composable
internal fun PasswordHistorySection(
    history: List<PasswordHistoryEntry>,
    visibilityState: MutableMap<Long, Boolean>,
    context: Context,
    onDeleteHistoryItem: (PasswordHistoryEntry) -> Unit,
    onClearHistory: () -> Unit,
    nativeKeePass: Boolean = false
) {
    val dateFormatter = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    var sectionMenuExpanded by remember { mutableStateOf(false) }

    takagi.ru.monica.ui.components.DetailCardSurface {

        Column(
            modifier = Modifier
                .animateMonicaContentSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.password_history_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (nativeKeePass) stringResource(R.string.keepass_native_history_subtitle, history.size)
                            else stringResource(R.string.password_history_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    IconButton(onClick = { sectionMenuExpanded = true }) {
                        Icon(
                            imageVector = MonicaIcons.Action.more,
                            contentDescription = stringResource(R.string.more_options),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = sectionMenuExpanded,
                        onDismissRequest = { sectionMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.clear_password_history)) },
                            onClick = {
                                sectionMenuExpanded = false
                                onClearHistory()
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = MonicaIcons.Action.delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        )
                    }
                }
            }

            history.forEachIndexed { index, item ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = entryGroupShape(index, history.size),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    tonalElevation = if (index == 0) 2.dp else 1.dp
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (index == 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = stringResource(R.string.password_history_latest),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(
                                        if (nativeKeePass) R.string.modified_field else R.string.password_history_last_used,
                                        dateFormatter.format(item.lastUsedAt)
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                tonalElevation = 1.dp
                            ) {
                                IconButton(onClick = { onDeleteHistoryItem(item) }) {
                                    Icon(
                                        imageVector = MonicaIcons.Action.delete,
                                        contentDescription = stringResource(R.string.delete),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        HistoryPasswordValue(
                            stateKey = item.id,
                            value = item.password,
                            visible = visibilityState[item.id] == true,
                            onToggleVisibility = {
                                val current = visibilityState[item.id] == true
                                visibilityState[item.id] = !current
                            },
                            context = context
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryPasswordValue(
    stateKey: Any,
    value: String,
    visible: Boolean,
    onToggleVisibility: () -> Unit,
    context: Context
) {
    val hasReadableValue = value.isNotEmpty()
    val revealMotion = if (hasReadableValue) {
        takagi.ru.monica.ui.components.rememberSecretRevealMotion(expanded = visible, stateKey = stateKey)
    } else {
        null
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.password),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            if (hasReadableValue && revealMotion != null) {
                takagi.ru.monica.ui.components.ExpandableSecretSlot(
                    revealed = visible,
                    motion = revealMotion,
                    stateKey = stateKey,
                    modifier = Modifier.weight(1f).padding(top = 12.dp),
                    collapsedContent = {
                        takagi.ru.monica.ui.components.SingleLineSecretMaskText(
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    },
                    expandedContent = {
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                )
            } else {
                Text(
                    text = stringResource(R.string.password_history_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasReadableValue) {
                    IconButton(onClick = hapticClick(onToggleVisibility)) {
                        Icon(
                            imageVector = if (visible) MonicaIcons.Security.visibilityOff else MonicaIcons.Security.visibility,
                            contentDescription = if (visible) stringResource(R.string.hide) else stringResource(R.string.show),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = hapticClick {
                            ClipboardUtils.copyToClipboard(
                                context = context,
                                text = value,
                                label = context.getString(R.string.password),
                                sensitive = true
                            )
                            Toast.makeText(
                                context,
                                context.getString(R.string.password_copied),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    ) {
                        Icon(
                            imageVector = MonicaIcons.Action.copy,
                            contentDescription = stringResource(R.string.copy),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun HistoryPasswordConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp,
        icon = {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.88f),
                tonalElevation = 2.dp
            ) {
                Box(
                    modifier = Modifier.size(60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MonicaIcons.Action.delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.password_history_description),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    tonalElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 24.sp
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.delete_password_confirmation),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = onConfirm,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

// ============================================
// 🎯 头部区域组件 - 左对齐
// ============================================
@Composable
private fun HeaderSection(
    entry: PasswordEntry,
    primaryWebsite: String?,
    iconCardsEnabled: Boolean,
    unmatchedIconHandlingStrategy: UnmatchedIconHandlingStrategy
) {
    val textBlock: @Composable ColumnScope.() -> Unit = {
        Text(
            text = entry.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (primaryWebsite != null) {
            Text(
                text = primaryWebsite,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (iconCardsEnabled) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Box(Modifier.padding(8.dp)) {
                    PasswordDetailIcon(entry, unmatchedIconHandlingStrategy, primaryWebsite)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                content = textBlock
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = textBlock
        )
    }
}

@Composable
internal fun PasswordDetailIcon(
    entry: PasswordEntry,
    unmatchedIconHandlingStrategy: UnmatchedIconHandlingStrategy,
    primaryWebsite: String?,
) {
    val keePassIcon = takagi.ru.monica.ui.icons.rememberKeePassCustomIcon(entry.keepassDatabaseId, entry.keepassEntryUuid,
        enabled = entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_NONE)
    val simpleIcon = if (entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_SIMPLE) {
        rememberSimpleIconBitmap(
            slug = entry.customIconValue,
            tintColor = MaterialTheme.colorScheme.primary,
            enabled = true
        )
    } else null
    val uploadedIcon = if (entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_UPLOADED) {
        rememberUploadedPasswordIcon(entry.customIconValue)
    } else null
    val emojiIcon = entry.customIconValue.takeIf {
        entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_EMOJI
    }
    val primaryAppPackageName = entry.primaryLinkedAppPackageName()
    val appIcon = if (
        primaryAppPackageName.isNotBlank() &&
        primaryWebsite == null
    ) {
        rememberAppIcon(primaryAppPackageName)
    } else null
    val autoMatchedSimpleIcon = rememberAutoMatchedSimpleIcon(
        website = primaryWebsite.orEmpty(),
        title = entry.title,
        appPackageName = primaryAppPackageName,
        tintColor = MaterialTheme.colorScheme.primary,
        enabled = keePassIcon == null && entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_NONE
    )
    val favicon = if (!primaryWebsite.isNullOrBlank()) {
        rememberFavicon(
            url = primaryWebsite,
            enabled = keePassIcon == null && autoMatchedSimpleIcon.resolved && autoMatchedSimpleIcon.slug == null
        )
    } else null

    when {
        emojiIcon != null -> {
            takagi.ru.monica.ui.icons.EmojiIconText(
                emoji = emojiIcon,
                size = 34.dp,
                modifier = Modifier.size(52.dp)
            )
        }
        simpleIcon != null -> {
            Image(
                bitmap = simpleIcon,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(52.dp).padding(2.dp)
            )
        }
        uploadedIcon != null -> {
            Image(
                bitmap = uploadedIcon,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(52.dp).padding(2.dp)
            )
        }
        keePassIcon != null -> {
            takagi.ru.monica.ui.icons.KeePassCustomIconImage(keePassIcon, Modifier.size(52.dp).padding(2.dp))
        }
        autoMatchedSimpleIcon.bitmap != null -> {
            Image(
                bitmap = autoMatchedSimpleIcon.bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(52.dp).padding(2.dp)
            )
        }
        favicon != null -> {
            Image(
                bitmap = favicon,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(52.dp).padding(2.dp)
            )
        }
        appIcon != null -> {
            Image(
                bitmap = appIcon,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(52.dp).padding(2.dp)
            )
        }
        shouldShowFallbackSlot(unmatchedIconHandlingStrategy) -> {
            UnmatchedIconFallback(
                strategy = unmatchedIconHandlingStrategy,
                primaryText = primaryWebsite.orEmpty(),
                secondaryText = entry.title,
                defaultIcon = Icons.Default.Key,
                iconSize = 52.dp
            )
        }
    }
}

@Composable
internal fun WebsiteCard(
    websites: List<DetailWebsite>,
    context: Context
) {
    DetailSectionLayout(stringResource(R.string.website_url)) {
        websites.forEachIndexed { index, website ->
            val target = website.browserUrl
            Surface(modifier = Modifier.fillMaxWidth().then(
                if (target != null) Modifier.clip(entryGroupShape(index, websites.size)).clickable { openWebsiteInBrowser(context, target) }
                else Modifier
            ),
                shape = entryGroupShape(index, websites.size), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                ListItem(
                    headlineContent = { Text(website.label, style = MaterialTheme.typography.bodyLarge) },
                    leadingContent = { Icon(Icons.Default.Language, null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = if (target != null) ({ Icon(Icons.Default.OpenInNew, null, Modifier.size(20.dp)) }) else null,
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
        }
    }
}

@Composable
private fun PasswordDetailSecurityAnalysisCard(
    hasTwoFactor: Boolean,
    hasBoundPasskey: Boolean,
    passkeyAvailable: Boolean
) {
    val colorScheme = MaterialTheme.colorScheme

    DetailSectionLayout(stringResource(R.string.security_analysis)) {
        DetailGroupItem(0, 2) {
            SecurityStatusChip(
                icon = Icons.Default.Key,
                label = stringResource(R.string.inactive_passkeys_short),
                value = when {
                    hasBoundPasskey -> stringResource(R.string.passkey_bound_label)
                    passkeyAvailable -> stringResource(R.string.inactive_passkeys)
                    else -> stringResource(R.string.biometric_not_available)
                },
                color = when {
                    hasBoundPasskey -> colorScheme.primary
                    passkeyAvailable -> colorScheme.tertiary
                    else -> colorScheme.onSurfaceVariant
                },
                modifier = Modifier.fillMaxWidth()
            )

        }
        DetailGroupItem(1, 2) {
            SecurityStatusChip(
                icon = Icons.Default.Lock,
                label = "2FA",
                value = if (hasTwoFactor) {
                    stringResource(R.string.supports_twofa)
                } else {
                    stringResource(R.string.no_twofa)
                },
                color = if (hasTwoFactor) colorScheme.primary else colorScheme.error,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SecurityStatusChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,

            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = color,
                fontWeight = FontWeight.SemiBold,

            )
        }
    }
}

private fun isPasskeyAvailableForEntry(
    websites: List<DetailWebsite>,
    signinDomains: List<String>,
    catalog: PasskeySupportCatalog
): Boolean {
    return websites.any { website ->
        val host = website.browserUrl?.let { Uri.parse(it).host } ?: return@any false
        catalog.findMatchingDomain(host, signinDomains) != null
    }
}

@Composable
private fun StorageInfoCard(
    currentInfo: PasswordStorageInfo,
    otherInfos: List<PasswordStorageInfo>,
    onOpenPassword: (Long) -> Unit,
    onEditPassword: (Long) -> Unit
) {
    DetailSectionLayout(stringResource(R.string.password_detail_storage_info)) {
        Surface(onClick = { onEditPassword(currentInfo.entryId) }, shape = entryGroupShape(0, 1 + otherInfos.size),
            color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailInfoRow(stringResource(R.string.database_source_label), currentInfo.source)
                DetailInfoRow(stringResource(R.string.password_picker_filter_database), currentInfo.database)
                DetailInfoRow(stringResource(R.string.password_picker_filter_folder), currentInfo.folderPath)
                Text(stringResource(R.string.edit), Modifier.align(Alignment.End), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
        otherInfos.forEachIndexed { index, info ->
            Surface(onClick = { onOpenPassword(info.entryId) }, shape = entryGroupShape(index + 1, 1 + otherInfos.size),
                color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                ListItem(headlineContent = { Text(info.database) }, supportingContent = { Text(info.folderPath) },
                    leadingContent = { Icon(Icons.Default.Folder, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent))
            }
        }
    }
}

@Composable
private fun OtherStorageLocationRow(
    info: PasswordStorageInfo,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${info.source} · ${info.database}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = info.folderPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.password_detail_open_location),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun TimeInfoCard(
    createdAt: String,
    updatedAt: String
) {
    DetailSectionLayout(stringResource(R.string.password_detail_time_info)) {
        DetailGroupItem(0, 2) { DetailInfoRow(stringResource(R.string.created_at), createdAt) }
        DetailGroupItem(1, 2) { DetailInfoRow(stringResource(R.string.password_detail_last_modified), updatedAt) }
    }
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

// ============================================
// 🔐 基本信息卡片
// ============================================
@Composable
internal fun BasicInfoCard(
    entry: PasswordEntry,
    context: Context,
    separateUsernameAccountEnabled: Boolean,
    separatedUsername: String,
    onCreateSend: ((title: String, text: String) -> Unit)?
) {
    val fields = buildList {
        if (entry.username.isNotEmpty()) add(stringResource(R.string.field_account) to entry.username)
        if (separateUsernameAccountEnabled && separatedUsername.isNotEmpty())
            add(stringResource(R.string.autofill_username) to separatedUsername)
    }
    DetailSectionLayout {
        fields.forEachIndexed { index, (label, value) ->
            DetailGroupItem(index, fields.size) {
                InfoFieldWithCopy(label = label, value = value, context = context, onCreateSend = onCreateSend)
            }
        }
    }
}

// ============================================
// 🔗 SSO 第三方登录卡片
// ============================================
@Composable
private fun SsoLoginCard(
    entry: PasswordEntry,
    refEntry: PasswordEntry?,
    context: Context
) {
    val provider = entry.getSsoProviderEnum() ?: SsoProvider.OTHER
    DetailSectionLayout(stringResource(R.string.sso_login_btn)) {
        DetailGroupItem(0, if (refEntry == null) 1 else 2) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(getSsoProviderIcon(provider), null, tint = MaterialTheme.colorScheme.primary)
                Text(provider.localizedName(), style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (refEntry != null) DetailGroupItem(1, 2) {
            Text(refEntry.title, style = MaterialTheme.typography.titleSmall)
            if (refEntry.username.isNotEmpty()) InfoFieldWithCopy(stringResource(R.string.sso_ref_account), refEntry.username, context = context)
        }
    }
}

/**
 * 获取 SSO 提供商图标
 */
@Composable
private fun getSsoProviderIcon(provider: SsoProvider): androidx.compose.ui.graphics.vector.ImageVector {
    return when (provider) {
        SsoProvider.GOOGLE -> Icons.Default.Email
        SsoProvider.APPLE -> Icons.Default.Phone
        SsoProvider.FACEBOOK -> Icons.Default.Person
        SsoProvider.MICROSOFT -> Icons.Default.Settings
        SsoProvider.GITHUB -> Icons.Default.Build
        SsoProvider.TWITTER -> Icons.Default.Send
        SsoProvider.WECHAT -> Icons.Default.Chat
        SsoProvider.QQ -> Icons.Default.Group
        SsoProvider.WEIBO -> Icons.Default.Public
        SsoProvider.OTHER -> Icons.Default.Lock
    }
}

// ============================================
// 🔑 2FA / TOTP 高亮卡片
// ============================================
// ============================================
// 🔑 2FA / TOTP 高亮卡片
// ============================================
@Composable
private fun LinkedAppsCard(entry: PasswordEntry) {
    val apps = entry.linkedAppBindings()
    if (apps.isEmpty()) return
    DetailSectionLayout(stringResource(R.string.linked_app)) {
        apps.forEachIndexed { index, app ->
            DetailGroupItem(index, apps.size) { InfoField(app.appName.ifBlank { app.packageName }, app.packageName) }
        }
    }
}

@Composable
private fun PasskeyBoundCard(
    passkeys: List<takagi.ru.monica.data.PasskeyEntry>,
    bindingSummaries: List<String> = emptyList()
) {
    DetailSectionLayout {
        if (passkeys.isNotEmpty()) {
            passkeys.forEachIndexed { index, passkey ->
                DetailGroupItem(index, passkeys.size) {
                    Text(listOf(passkey.rpName, passkey.userDisplayName.ifBlank { passkey.userName }, passkey.rpId)
                        .filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
                    if (passkey.isKeePassCompatible()) {
                        PasskeyFormatBadge(stringResource(R.string.passkey_format_keepass))
                        Text(stringResource(R.string.passkey_format_keepass_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else bindingSummaries.forEachIndexed { index, summary ->
            DetailGroupItem(index, bindingSummaries.size) { Text(summary, style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

@Composable
private fun PasskeyFormatBadge(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

// ============================================
// 📧 个人信息内容
// ============================================
@Composable
private fun PersonalInfoContent(
    entry: PasswordEntry,
    context: Context,
    onCreateSend: ((title: String, text: String) -> Unit)?
) {
    val emailLabel = stringResource(R.string.email)
    val phoneLabel = stringResource(R.string.phone)
    val fields = entry.email.split("|").filter { it.isNotBlank() }.map { emailLabel to it } +
        entry.phone.split("|").filter { it.isNotBlank() }.map { phoneLabel to FieldValidation.formatPhone(it) }
    DetailSectionLayout {
        fields.forEachIndexed { index, (label, value) ->
            DetailGroupItem(index, fields.size) {
                InfoFieldWithCopy(label, value, context = context, onCreateSend = onCreateSend)
            }
        }
    }
}

// ============================================
// 🏠 地址信息内容
// ============================================
@Composable
private fun AddressInfoContent(entry: PasswordEntry) {
    val fields = listOf(
        stringResource(R.string.address_line) to entry.addressLine,
        stringResource(R.string.city) to entry.city,
        stringResource(R.string.state) to entry.state,
        stringResource(R.string.zip_code) to entry.zipCode,
        stringResource(R.string.country) to entry.country,
    ).filter { it.second.isNotEmpty() }
    DetailSectionLayout {
        fields.forEachIndexed { index, (label, value) -> DetailGroupItem(index, fields.size) { InfoField(label, value) } }
    }
}

// ============================================
// 💳 支付信息内容
// ============================================


// ============================================
// 📝 备注卡片
// ============================================
@Composable
internal fun NotesCard(notes: String) {
    DetailSectionLayout(stringResource(R.string.notes)) {
        DetailGroupItem(0, 1) {
            SelectionContainer {
                Text(notes, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoundNoteCard(
    boundNote: takagi.ru.monica.data.SecureItem?,
    hasBoundNoteReference: Boolean,
    onOpenBoundNote: () -> Unit,
    onChangeBoundNote: () -> Unit,
    onClearBoundNote: () -> Unit
) {
    val notePreview = remember(boundNote) {
        boundNote?.let { note ->
            val decoded = NoteContentCodec.decodeFromItem(note)
            NoteContentCodec.toPlainPreview(
                content = decoded.content,
                isMarkdown = decoded.isMarkdown
            ).replace("\n", " ").trim()
        }.orEmpty()
    }

    takagi.ru.monica.ui.components.DetailCardSurface() {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.password_bound_note_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            if (boundNote != null) {
                Surface(
                    onClick = onOpenBoundNote,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = boundNote.title.ifBlank { stringResource(R.string.untitled) },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (notePreview.isNotBlank()) {
                            Text(
                                text = notePreview,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = onOpenBoundNote) {
                        Text(stringResource(R.string.open_bound_note))
                    }
                    OutlinedButton(onClick = onChangeBoundNote) {
                        Text(stringResource(R.string.change_bound_note))
                    }
                    TextButton(onClick = onClearBoundNote) {
                        Text(stringResource(R.string.unbind_note))
                    }
                }
            } else if (hasBoundNoteReference) {
                Text(
                    text = stringResource(R.string.bound_note_missing_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = onChangeBoundNote) {
                        Text(stringResource(R.string.change_bound_note))
                    }
                    TextButton(onClick = onClearBoundNote) {
                        Text(stringResource(R.string.unbind_note))
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.password_bound_note_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(onClick = onChangeBoundNote) {
                    Text(stringResource(R.string.bind_note))
                }
            }
        }
    }
}

// ============================================
// 🔧 可折叠区块组件
// ============================================
@Composable
private fun CollapsibleSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(onClick = onToggle, shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
            ListItem(
                headlineContent = { Text(title, style = MaterialTheme.typography.titleSmall) },
                leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
                trailingContent = { MonicaExpansionChevron(expanded = expanded,
                    contentDescription = stringResource(if (expanded) R.string.collapse else R.string.expand)) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent))
        }
        MonicaExpandableContent(expanded = expanded) { content() }
    }
}



// ============================================
// 🔧 辅助函数
// ============================================

private fun openWebsiteInBrowser(context: Context, target: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(
            context,
            context.getString(R.string.cannot_open_browser),
            Toast.LENGTH_SHORT
        ).show()
    }
}

private fun buildPasswordStorageInfo(
    entry: PasswordEntry,
    categories: List<takagi.ru.monica.data.Category>,
    keepassDatabases: List<takagi.ru.monica.data.LocalKeePassDatabase>,
    mdbxDatabases: List<takagi.ru.monica.data.LocalMdbxDatabase>,
    bitwardenVaults: List<takagi.ru.monica.data.bitwarden.BitwardenVault>,
    bitwardenFoldersByVault: Map<Long, List<BitwardenFolder>>,
    localSourceLabel: String,
    keepassSourceLabel: String,
    mdbxSourceLabel: String,
    bitwardenSourceLabel: String,
    passwordOwnerConflictShortLabel: String,
    passwordOwnerConflictDatabaseLabel: String,
    passwordOwnerConflictDisplayLabel: String,
    rootLabel: String,
    vaultRemarks: Map<String, String> = emptyMap(),
): PasswordStorageInfo {
    val containerKey = when {
        entry.hasOwnershipConflict() -> "conflict:${entry.id}"
        entry.bitwardenVaultId != null -> "bw:${entry.bitwardenVaultId}"
        entry.keepassDatabaseId != null -> "kp:${entry.keepassDatabaseId}"
        entry.mdbxDatabaseId != null -> "mdbx:${entry.mdbxDatabaseId}"
        else -> "local"
    }
    val categoryPath = categories.firstOrNull { it.id == entry.categoryId }?.name
    val keepassDatabaseName = keepassDatabases.firstOrNull { it.id == entry.keepassDatabaseId }?.name
    val mdbxDatabaseName = mdbxDatabases.firstOrNull { it.id == entry.mdbxDatabaseId }?.name
    val bitwardenVaultName = bitwardenVaults
        .firstOrNull { it.id == entry.bitwardenVaultId }
        ?.let { vault -> vault.displayLabel(vaultRemarks) }
    val bitwardenFolderName = entry.bitwardenVaultId
        ?.let { vaultId ->
            bitwardenFoldersByVault[vaultId]
                ?.firstOrNull { it.bitwardenFolderId == entry.bitwardenFolderId }
                ?.name
        }

    val sourceName = when {
        entry.hasOwnershipConflict() -> passwordOwnerConflictShortLabel
        entry.isBitwardenEntry() -> bitwardenSourceLabel
        entry.isKeePassEntry() -> keepassSourceLabel
        entry.isMdbxEntry() -> mdbxSourceLabel
        else -> localSourceLabel
    }
    val databaseName = when {
        entry.hasOwnershipConflict() -> passwordOwnerConflictDatabaseLabel
        entry.isBitwardenEntry() -> bitwardenVaultName ?: bitwardenSourceLabel
        entry.isKeePassEntry() -> keepassDatabaseName ?: keepassSourceLabel
        entry.isMdbxEntry() -> mdbxDatabaseName ?: mdbxSourceLabel
        else -> localSourceLabel
    }
    val folderPath = when {
        entry.hasOwnershipConflict() -> passwordOwnerConflictDisplayLabel
        entry.isBitwardenEntry() -> bitwardenFolderName
            ?: entry.bitwardenFolderId
            ?: rootLabel
        entry.isKeePassEntry() -> entry.keepassGroupPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::decodeKeePassPathForDisplay)
            ?: rootLabel
        entry.isMdbxEntry() -> categoryPath
            ?.takeIf { it.isNotBlank() }
            ?: rootLabel
        else -> categoryPath
            ?.takeIf { it.isNotBlank() }
            ?: rootLabel
    }

    return PasswordStorageInfo(
        entryId = entry.id,
        containerKey = containerKey,
        locationKey = "$containerKey|$folderPath",
        source = sourceName,
        database = databaseName,
        folderPath = folderPath
    )
}

/**
 * 检查是否有个人信息
 */
private fun hasPersonalInfo(entry: PasswordEntry): Boolean {
    return entry.email.isNotEmpty() || entry.phone.isNotEmpty()
}

/**
 * 检查是否有地址信息
 */
private fun hasAddressInfo(entry: PasswordEntry): Boolean {
    return entry.addressLine.isNotEmpty() ||
           entry.city.isNotEmpty() ||
           entry.state.isNotEmpty() ||
           entry.zipCode.isNotEmpty() ||
           entry.country.isNotEmpty()
}

/**
 * 检查是否有支付信息
 */
private fun hasPaymentInfo(entry: PasswordEntry): Boolean {
    return entry.creditCardNumber.isNotEmpty() ||
           entry.creditCardHolder.isNotEmpty() ||
           entry.creditCardExpiry.isNotEmpty() ||
           entry.creditCardCVV.isNotEmpty()
}


@Composable
internal fun ProjectCredentialDetailCard(
    rows: List<PasswordEntry>, metadata: Map<Long, ProjectCredentialGroup.Metadata>,
    values: Map<Long, String>, unavailable: Map<Long, PasswordSource>, context: Context,
    settings: AppSettings, onCreateSend: ((String, String) -> Unit)?, onEdit: (Long) -> Unit,
    onDelete: (PasswordEntry) -> Unit,
    resolvedTotp: Pair<PasswordEntry, TotpData>? = null, separatedUsername: String = "",
    onResyncUnreadable: (PasswordEntry) -> Unit, isResyncingUnreadable: Boolean,
    passwordReadFailures: Map<Long, PasswordReadFailure> = emptyMap(),
    parsedAuthenticators: Map<Long, TotpData> = emptyMap(),
    canDeletePassword: Boolean = true,
) {
    val ordered = rows.sortedBy { metadata[it.id]?.passwordOrder ?: 0 }
    val first = ordered.first()
    val info = metadata[first.id]
    val totp = resolvedTotp?.second ?: parsedAuthenticators[first.id]
    val totpOwner = resolvedTotp?.first ?: first
    val accounts = buildList {
        if (first.username.isNotEmpty()) add(stringResource(R.string.username) to first.username)
        if (separatedUsername.isNotEmpty()) add(stringResource(R.string.autofill_username) to separatedUsername)
    }
    // Group rows come from sanitized list metadata; secret availability lives in values.
    val passwordRows = ordered.filter { !values[it.id].isNullOrBlank() || unavailable[it.id] != null }
    val note = info?.note.orEmpty()
    val hasNote = note.isNotBlank()
    val count = accounts.size + passwordRows.size + (if (totp != null) 1 else 0) + (if (hasNote) 1 else 0)
    CompositionLocalProvider(takagi.ru.monica.ui.components.LocalCompactCredentialFields provides true) {
    DetailSectionLayout(info?.label?.ifBlank { stringResource(R.string.project_credential) }
        ?: stringResource(R.string.project_credential), Modifier.testTag("detail_account_${first.id}")) {
        accounts.forEachIndexed { index, (label, value) ->
            DetailGroupItem(index, count) {
                InfoFieldWithCopy(label, value, context = context, onCreateSend = onCreateSend)
            }
        }
        passwordRows.forEachIndexed { index, row -> key(row.id) {
            DetailGroupItem(index + accounts.size, count) {
                PasswordItemRow(entry = row, displayPassword = values[row.id].orEmpty(), unavailableSource = unavailable[row.id],
                    readFailure = passwordReadFailures[row.id] ?: PasswordReadFailure.UNKNOWN,
                    onResyncUnreadable = { onResyncUnreadable(row) }, isResyncingUnreadable = isResyncingUnreadable,
                    showSecurityAnalysis = settings.passwordDetailSecurityAnalysisEnabled, index = index + 1,
                    showIndex = passwordRows.size > 1, onDelete = { onDelete(row) }, context = context,
                    canDelete = canDeletePassword && metadata.isEmpty() && passwordRows.size > 1, onCreateSend = onCreateSend)
            }
        } }
        totp?.let {
            takagi.ru.monica.ui.components.PasswordAuthenticatorCard(totpOwner, it, settings,
                onEdit = { onEdit(totpOwner.id) }, connected = accounts.isNotEmpty() || passwordRows.isNotEmpty(),
                hasFollowingContent = hasNote)
        }
        if (hasNote) DetailGroupItem(count - 1, count) {
            CredentialDetailNoteContent(note, context,
                Modifier.testTag("credential_note_card_${info?.groupId ?: first.id}"))
        }
    }
}
}

@Composable
internal fun CredentialDetailNoteContent(note: String, context: Context, modifier: Modifier = Modifier) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Notes, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.credential_note), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall)
                if (note.isNotBlank()) IconButton(onClick = hapticClick {
                    ClipboardUtils.copyToClipboard(context, note, context.getString(R.string.credential_note), sensitive = true)
                }, modifier = Modifier.testTag("credential_note_copy")) {
                    Icon(MonicaIcons.Action.copy, stringResource(R.string.copy), Modifier.size(20.dp))
                }
            }
            SelectionContainer {
                Text(note, style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface)
            }
        }
}

@Composable
private fun PasswordListCard(
    passwords: List<PasswordEntry>,
    canDeletePassword: Boolean,
    displayPasswords: Map<Long, String>,
    unavailablePasswordSources: Map<Long, PasswordSource>,
    passwordReadFailures: Map<Long, PasswordReadFailure>,
    onResyncUnreadable: (PasswordEntry) -> Unit,
    isResyncingUnreadable: Boolean,
    showSecurityAnalysis: Boolean,
    onDelete: (PasswordEntry) -> Unit,
    context: Context,
    onCreateSend: ((title: String, text: String) -> Unit)?
) {
    DetailSectionLayout(stringResource(R.string.password)) {
            passwords.forEachIndexed { index, entry ->
                DetailGroupItem(index, passwords.size) {
                PasswordItemRow(
                    entry = entry,
                    displayPassword = displayPasswords[entry.id].orEmpty(),
                    unavailableSource = unavailablePasswordSources[entry.id],
                    readFailure = passwordReadFailures[entry.id] ?: PasswordReadFailure.UNKNOWN,
                    onResyncUnreadable = { onResyncUnreadable(entry) },
                    isResyncingUnreadable = isResyncingUnreadable,
                    showSecurityAnalysis = showSecurityAnalysis,
                    index = index + 1,
                    showIndex = passwords.size > 1,
                    onDelete = { onDelete(entry) },
                    context = context,
                    canDelete = canDeletePassword && passwords.size > 1,
                    onCreateSend = onCreateSend
                )
                }
            }
    }
}

@Composable
internal fun PasswordItemRow(
    entry: PasswordEntry,
    displayPassword: String,
    unavailableSource: PasswordSource?,
    onResyncUnreadable: () -> Unit,
    isResyncingUnreadable: Boolean,
    showSecurityAnalysis: Boolean,
    index: Int,
    showIndex: Boolean,
    onDelete: () -> Unit,
    context: Context,
    canDelete: Boolean,
    onCreateSend: ((title: String, text: String) -> Unit)?,
    readFailure: PasswordReadFailure = PasswordReadFailure.UNKNOWN,
) {
    var visible by remember(entry.id, displayPassword, unavailableSource) { mutableStateOf(false) }
    takagi.ru.monica.ui.components.SecretLifecycleLockGuard(
        active = visible,
        sessionKey = entry.id,
        onClear = { visible = false },
    )
    val actionMenuState = rememberPasswordFieldActionMenuState()
    val isUnavailable = unavailableSource != null
    val recoverableBitwardenSource = (unavailableSource as? PasswordSource.Bitwarden)
        ?.takeIf { it.vaultId != null && !it.cipherId.isNullOrBlank() }
    val isBitwardenUnreadable = recoverableBitwardenSource != null
    val unavailableMessage = when {
        isBitwardenUnreadable -> stringResource(R.string.bitwarden_password_unreadable_display)
        unavailableSource is PasswordSource.Conflict -> stringResource(R.string.password_owner_conflict_display)
        unavailableSource != null -> stringResource(R.string.password_unreadable_display)
        else -> stringResource(R.string.password_unreadable_display)
    }
    val unavailableCopyMessage = when {
        isBitwardenUnreadable -> stringResource(R.string.bitwarden_password_unreadable_copy)
        unavailableSource is PasswordSource.Conflict -> stringResource(R.string.password_owner_conflict_copy)
        unavailableSource != null -> stringResource(R.string.password_unreadable_copy)
        else -> stringResource(R.string.password_unreadable_copy)
    }
    val hasPasswordValue = displayPassword.isNotBlank()
    val strength = remember(displayPassword) {
        PasswordStrengthAnalyzer.calculateStrength(displayPassword)
    }
    val strengthLevel = remember(strength) {
        PasswordStrengthAnalyzer.getStrengthLevel(strength)
    }
    val strengthText = PasswordStrengthAnalyzer.getStrengthLevelText(strengthLevel, context)
    val strengthColor = when (strengthLevel) {
        PasswordStrengthAnalyzer.StrengthLevel.VERY_WEAK,
        PasswordStrengthAnalyzer.StrengthLevel.WEAK -> MaterialTheme.colorScheme.error
        PasswordStrengthAnalyzer.StrengthLevel.FAIR -> MaterialTheme.colorScheme.tertiary
        PasswordStrengthAnalyzer.StrengthLevel.STRONG -> MaterialTheme.colorScheme.secondary
        PasswordStrengthAnalyzer.StrengthLevel.VERY_STRONG -> MaterialTheme.colorScheme.primary
    }

    Column(modifier = Modifier.testTag("detail_password_${entry.id}"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (hasPasswordValue && !isUnavailable) {
            val qrActions = takagi.ru.monica.ui.components.LocalQrTemplateActions.current
            CompositionLocalProvider(takagi.ru.monica.ui.components.LocalQrTemplateActions provides qrActions?.forEntry?.invoke(entry.id)) {
            PasswordField(
                label = if (showIndex) stringResource(R.string.password) + " $index" else stringResource(R.string.password),
                value = displayPassword, visible = visible, onToggleVisibility = { visible = !visible },
                context = context, onCreateSend = onCreateSend, stateKey = entry.id,
            )
            }
        } else if (unavailableSource != null) {
            key(entry.id) { UnreadablePasswordField(
                label = if (showIndex) stringResource(R.string.password) + " $index" else stringResource(R.string.password),
                source = unavailableSource,
                failure = readFailure,
            ) }
        } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (showIndex) stringResource(R.string.password) + " $index" else stringResource(R.string.password),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Row {
                if (hasPasswordValue) {
                    IconButton(onClick = hapticClick { visible = !visible }) {
                        Icon(
                            if (visible) MonicaIcons.Security.visibilityOff else MonicaIcons.Security.visibility,
                            contentDescription = stringResource(if (visible) R.string.hide else R.string.show),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                
                IconButton(onClick = hapticClick {
                    if (isUnavailable || !hasPasswordValue) {
                        Toast.makeText(
                            context,
                            if (isUnavailable) unavailableCopyMessage else context.getString(R.string.permission_status_unavailable),
                            Toast.LENGTH_SHORT
                        ).show()
                        return@hapticClick
                    }
                    ClipboardUtils.copyToClipboard(
                        context = context,
                        text = displayPassword,
                        label = context.getString(R.string.password),
                        sensitive = true
                    )
                    Toast.makeText(context, context.getString(R.string.password_copied), Toast.LENGTH_SHORT).show()
                }) {
                    Icon(MonicaIcons.Action.copy, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                
            }
        }
        
        Box(Modifier.fillMaxWidth().animateMonicaContentSize()) {
            if (hasPasswordValue && !isUnavailable) {
                PasswordFieldActionMenuHost(
                    state = actionMenuState,
                    label = if (showIndex) stringResource(R.string.password) + " $index" else stringResource(R.string.password),
                    value = displayPassword,
                    displayValue = if (visible) displayPassword else "•".repeat(8),
                    context = context,
                    includeVisibilityToggle = true,
                    isVisible = visible,
                    onToggleVisibility = { visible = !visible },
                    onCreateSend = onCreateSend
                )
            }
            Text(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .clickable(enabled = hasPasswordValue && !isUnavailable) { actionMenuState.open() }
                .padding(vertical = 6.dp),
            text = when {
                isUnavailable -> unavailableMessage
                !hasPasswordValue -> stringResource(R.string.permission_status_unavailable)
                visible -> displayPassword
                else -> "•".repeat(8)
            },
            style = MaterialTheme.typography.bodyLarge.copy(
                textDirection = if (hasPasswordValue && !isUnavailable) androidx.compose.ui.text.style.TextDirection.Ltr else androidx.compose.ui.text.style.TextDirection.Content,
                fontFamily = if (visible && hasPasswordValue) androidx.compose.ui.text.font.FontFamily.Monospace else androidx.compose.ui.text.font.FontFamily.Default
            ),
            maxLines = if (visible || isUnavailable || !hasPasswordValue) Int.MAX_VALUE else 1,
            color = MaterialTheme.colorScheme.onSurface
            )
        }

        }

        val showStrength = showSecurityAnalysis && hasPasswordValue && !isUnavailable
        if (showStrength || canDelete) {
            Row(Modifier.fillMaxWidth()
                .padding(start = if (takagi.ru.monica.ui.components.LocalCompactCredentialFields.current) 36.dp else 0.dp)
                .testTag("detail_password_footer_${entry.id}"), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (showStrength) Surface(
                        modifier = Modifier.testTag("detail_password_strength_${entry.id}"),
                        shape = RoundedCornerShape(8.dp),
                        color = strengthColor.copy(alpha = 0.16f), contentColor = strengthColor
                    ) {
                        Text(strengthText, Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (canDelete) IconButton(onClick = onDelete,
                    modifier = Modifier.size(48.dp).testTag("detail_password_delete_${entry.id}")) {
                    Icon(MonicaIcons.Action.delete, stringResource(R.string.delete),
                        Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (isBitwardenUnreadable) {
            TextButton(
                onClick = onResyncUnreadable,
                enabled = !isResyncingUnreadable,
                contentPadding = PaddingValues(0.dp)
            ) {
                if (isResyncingUnreadable) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(stringResource(R.string.bitwarden_password_resync_action))
            }
        }
    }
}

// ============================================
// 🗑️ 多选删除确认对话框
// ============================================
@Composable
private fun MultiDeleteConfirmDialog(
    passwords: List<PasswordEntry>,
    selectedIds: Set<Long>,
    onSelectionChange: (Long, Boolean) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val allSelected = selectedIds.size == passwords.size && passwords.isNotEmpty()
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.multi_del_batch_delete)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // 全选控制
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectAll(!allSelected) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = allSelected,
                        onCheckedChange = { onSelectAll(it) }
                    )
                    Text(
                        text = stringResource(R.string.multi_del_select_all),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                HorizontalDivider()
                
                // 密码列表
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp) // 限制最大高度
                ) {
                    items(passwords.size) { index ->
                        val password = passwords[index]
                        val isSelected = selectedIds.contains(password.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectionChange(password.id, !isSelected) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = isSelected,
                                onCheckedChange = { onSelectionChange(password.id, it) }
                            )
                            Column {
                                Text(
                                    text = if (password.username.isNotEmpty()) password.username else password.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "•".repeat(8),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                
                if (selectedIds.isEmpty()) {
                    Text(
                        text = stringResource(R.string.multi_del_select_items),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = selectedIds.isNotEmpty(),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text(stringResource(R.string.delete) + if (selectedIds.isNotEmpty()) " (${selectedIds.size})" else "")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
}






/** Projects the existing fields only. No wallet item, binding, or database record is created. */
private fun passwordWalletSnapshot(
    section: String, entry: PasswordEntry,
    customFields: List<takagi.ru.monica.data.CustomField>, paymentTitle: String, addressTitle: String,
): EmbeddedWalletContent.Snapshot? = runCatching {
    val fields = customFields.map { takagi.ru.monica.data.CustomFieldDraft.fromCustomField(it) }
    when (section) {
        "DOCUMENT" -> (EmbeddedWalletContent.read(fields.firstOrNull {
            it.title == EmbeddedWalletContent.fieldName(EmbeddedWalletContent.Kind.DOCUMENT)
        }?.value) as? EmbeddedWalletContent.ReadResult.Available)?.snapshot
        "PAYMENT" -> when (val saved = EmbeddedWalletContent.read(fields.firstOrNull {
            it.title == EmbeddedWalletContent.fieldName(EmbeddedWalletContent.Kind.BANK_CARD)
        }?.value)) {
            is EmbeddedWalletContent.ReadResult.Available -> saved.snapshot
            is EmbeddedWalletContent.ReadResult.Unavailable -> null
            else -> takagi.ru.monica.data.model.PasswordWalletProjection.payment(entry, fields, paymentTitle)
        }
        "CONTACT", "ADDRESS" -> takagi.ru.monica.data.model.PasswordWalletProjection.address(entry, fields, addressTitle)
        else -> null
    }
}.getOrNull()
