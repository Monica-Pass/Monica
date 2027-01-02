package takagi.ru.monica.ui.screens

import takagi.ru.monica.notes.domain.NoteContentCodec
import kotlinx.serialization.json.jsonObject
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.attachments.facade.AttachmentFacade
import takagi.ru.monica.attachments.model.AttachmentOwner
import takagi.ru.monica.attachments.model.AttachmentSource
import takagi.ru.monica.attachments.ui.AttachmentPendingDraft
import takagi.ru.monica.attachments.ui.AttachmentsEditSection
import takagi.ru.monica.attachments.ui.flushPendingDraftsTo
import takagi.ru.monica.bitwarden.BitwardenVaultPremiumStore
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.NoteCodeBlockCollapseMode
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.CustomFieldDraft
import takagi.ru.monica.ui.components.CustomFieldEditorSection
import takagi.ru.monica.ui.components.SecondaryPasswordVerificationDialog
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.data.model.toStorageTarget
import takagi.ru.monica.notes.domain.NoteDraftStore
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.components.ImageImportConfirmDialog
import takagi.ru.monica.ui.components.ImageDialog
import takagi.ru.monica.ui.components.M3IdentityVerifyDialog
import takagi.ru.monica.ui.components.MultiStorageTargetPickerBottomSheet
import takagi.ru.monica.ui.components.MultiStorageTargetSelectorCard
import takagi.ru.monica.ui.components.buildMultiStorageTarget
import takagi.ru.monica.util.ImageManager
import takagi.ru.monica.utils.BiometricHelper
import takagi.ru.monica.utils.RememberedStorageTarget
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.viewmodel.NoteEditorViewModel
import takagi.ru.monica.viewmodel.LocalKeePassViewModel
import takagi.ru.monica.viewmodel.NoteViewModel

private const val ADD_EDIT_NOTE_SCREEN_TAG = "AddEditNoteScreen"

private data class PendingNoteImageImport(
    val bitmap: Bitmap,
    val originalSizeBytes: Long?
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AddEditNoteScreen(
    noteId: Long,
    onNavigateBack: () -> Unit,
    initialCategoryId: Long? = null,
    initialStorageExplicit: Boolean = false,
    initialKeePassDatabaseId: Long? = null,
    initialKeePassGroupPath: String? = null,
    initialMdbxDatabaseId: Long? = null,
    initialMdbxFolderId: String? = null,
    initialBitwardenVaultId: Long? = null,
    initialBitwardenFolderId: String? = null,
    viewModel: NoteViewModel = viewModel(),
    editorViewModel: NoteEditorViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "note-editor-$noteId"
    ),
    embeddedDraft: takagi.ru.monica.data.model.EmbeddedWalletContent.Snapshot? = null,
    embeddedImageLoader: (suspend (String) -> Bitmap?)? = null,
    embeddedAttachmentsContent: (@Composable () -> Unit)? = null,
    onEmbeddedSave: (suspend (takagi.ru.monica.attachments.EmbeddedWalletEditorResult) -> Unit)? = null
) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    takagi.ru.monica.lansync.DeviceSyncEditorLease()
    val draftStore = remember { NoteDraftStore.init(context) }
    val biometricHelper = remember { BiometricHelper(context) }
    val securityManager = takagi.ru.monica.ui.rememberUiSecurityManager()
    val database = remember { PasswordDatabase.getDatabase(context) }
    val localKeePassViewModel: LocalKeePassViewModel = viewModel {
        LocalKeePassViewModel(
            context.applicationContext as android.app.Application,
            database.localKeePassDatabaseDao(),
            securityManager
        )
    }
    val settingsManager = remember { SettingsManager(context) }
    val appSettings by settingsManager.settingsFlow.collectAsState(
        initial = AppSettings(biometricEnabled = false)
    )
    val editorState by editorViewModel.uiState.collectAsState()

    val noteImageBitmaps = remember { mutableStateMapOf<String, Bitmap>() }
    val pendingAttachmentDrafts = remember { mutableStateListOf<AttachmentPendingDraft>() }

    var showNoteImageDialog by remember { mutableStateOf<String?>(null) } // 存文件名
    var showConfirmDelete by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }

    var showAddImageDialog by remember { mutableStateOf(false) }
    var showRestoreNewNoteDraftDialog by rememberSaveable(noteId) { mutableStateOf(false) }
    var pendingImageInsertionCursor by rememberSaveable { mutableStateOf(-1) }
    var pendingCameraImagePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraImageUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingNoteImageImport by remember { mutableStateOf<PendingNoteImageImport?>(null) }
    var isSavingPendingNoteImage by remember { mutableStateOf(false) }
    var isFullScreenEditor by rememberSaveable { mutableStateOf(false) }
    var hasToggledFullScreen by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val modeEntranceScale = remember { Animatable(1f) }
    val modeEntranceAlpha = remember { Animatable(1f) }
    val normalEditorScrollState = rememberScrollState()
    val imageManager = remember { ImageManager(context) }
    val isEditing = embeddedDraft == null && noteId != -1L
    val isBitwardenNoteTarget = editorState.selectedStorageTargets.any { it is StorageTarget.Bitwarden } ||
        (editorState.selectedStorageTargets.isEmpty() && editorState.bitwardenVaultId != null)
    val isMarkdown = embeddedDraft?.itemData?.get("isMarkdown")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toBooleanStrictOrNull() } ?: true
    val canSave = editorViewModel.canSave()
    
    val categories by database.categoryDao().getAllCategories().collectAsState(initial = emptyList())
    val keepassDatabases by database.localKeePassDatabaseDao().getAllDatabases().collectAsState(initial = emptyList())
    val bitwardenVaults by database.bitwardenVaultDao().getAllVaultsFlow().collectAsState(initial = emptyList())
    val allNotes by viewModel.allNotes.collectAsState(initial = emptyList())
    val attachmentOwnerItem = if (embeddedDraft != null) null else editorState.currentNote?.takeIf { isEditing }
    val attachmentBitwardenVault = remember(attachmentOwnerItem?.bitwardenVaultId, bitwardenVaults) {
        attachmentOwnerItem?.bitwardenVaultId?.let { vaultId ->
            bitwardenVaults.firstOrNull { it.id == vaultId }
        }
    }
    val attachmentBitwardenContext = takagi.ru.monica.attachments.ui.rememberAttachmentBitwardenContext(
        attachmentBitwardenVault, attachmentOwnerItem?.bitwardenCipherId
    )
    val attachmentKeePassContext = remember(
        attachmentOwnerItem?.keepassDatabaseId,
        attachmentOwnerItem?.keepassEntryUuid
    ) {
        val databaseId = attachmentOwnerItem?.keepassDatabaseId
        val entryUuid = attachmentOwnerItem?.keepassEntryUuid?.takeIf { it.isNotBlank() }
        if (databaseId != null && entryUuid != null) {
            AttachmentFacade.KeePassContext(databaseId = databaseId, entryUuid = entryUuid)
        } else {
            null
        }
    }
    val draftStorageTarget by viewModel.draftStorageTarget.collectAsState()
    val rememberedStorageTarget by settingsManager
        .rememberedStorageTargetFlow(SettingsManager.StorageTargetScope.NOTE)
        .collectAsState(initial = null as RememberedStorageTarget?)
    var showStorageTargetSheet by remember { mutableStateOf(false) }
    var hasInitializedReplicaTargets by rememberSaveable(noteId) { mutableStateOf(false) }

    fun clearPendingNoteImageImport(resetInsertionCursor: Boolean) {
        pendingNoteImageImport?.bitmap?.let { bitmap ->
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
        pendingNoteImageImport = null
        isSavingPendingNoteImage = false
        if (resetInsertionCursor) {
            pendingImageInsertionCursor = -1
        }
    }

    fun applySelectedStorageTargets(targets: List<StorageTarget>) {
        if (targets.any { it is StorageTarget.Bitwarden } && editorState.noteImagePaths.isNotEmpty()) {
            Toast.makeText(
                context,
                screenStrings.get(R.string.note_bitwarden_inline_image_disabled_toast),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        editorViewModel.setSelectedStorageTargets(targets)
    }

    suspend fun prepareSelectedNoteImage(uri: Uri) {
        try {
            Log.d(ADD_EDIT_NOTE_SCREEN_TAG, "Preparing note image import")
            if (editorState.bitwardenVaultId != null) {
                Log.w(ADD_EDIT_NOTE_SCREEN_TAG, "Skipped note image import because Bitwarden target is active")
                Toast.makeText(
                    context,
                    screenStrings.get(R.string.note_bitwarden_inline_image_disabled_toast),
                    Toast.LENGTH_SHORT
                ).show()
                return
            }

            val preparedImport = imageManager.prepareImageImport(uri)
            if (preparedImport != null) {
                clearPendingNoteImageImport(resetInsertionCursor = false)
                pendingNoteImageImport = PendingNoteImageImport(
                    bitmap = preparedImport.bitmap,
                    originalSizeBytes = preparedImport.originalSizeBytes
                )
            } else {
                Log.w(ADD_EDIT_NOTE_SCREEN_TAG, "prepareImageImport returned null")
                Toast.makeText(
                    context,
                    screenStrings.get(R.string.photo_save_failed),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } catch (e: Exception) {
            Log.e(ADD_EDIT_NOTE_SCREEN_TAG, "Failed to prepare note image", e)
            Toast.makeText(
                context,
                screenStrings.get(R.string.photo_process_failed, e.message ?: e.javaClass.simpleName),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    suspend fun confirmPendingNoteImageImport(quality: Int) {
        val importRequest = pendingNoteImageImport ?: return
        try {
            if (editorState.bitwardenVaultId != null) {
                clearPendingNoteImageImport(resetInsertionCursor = true)
                Toast.makeText(
                    context,
                    screenStrings.get(R.string.note_bitwarden_inline_image_disabled_toast),
                    Toast.LENGTH_SHORT
                ).show()
                return
            }

            isSavingPendingNoteImage = true
            Log.d(
                ADD_EDIT_NOTE_SCREEN_TAG,
                "Confirming note image import quality=$quality insertionCursor=$pendingImageInsertionCursor"
            )
            val fileName = imageManager.saveImage(
                bitmap = importRequest.bitmap,
                compressionFormat = Bitmap.CompressFormat.JPEG,
                compressionQuality = quality
            )
            if (fileName != null) {
                editorViewModel.insertInlineImage(
                    imageId = fileName,
                    insertionIndex = pendingImageInsertionCursor.takeIf { it >= 0 }
                )
                clearPendingNoteImageImport(resetInsertionCursor = true)
            } else {
                isSavingPendingNoteImage = false
                Log.w(ADD_EDIT_NOTE_SCREEN_TAG, "confirmPendingNoteImageImport returned null")
                Toast.makeText(
                    context,
                    screenStrings.get(R.string.photo_save_failed),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } catch (e: Exception) {
            isSavingPendingNoteImage = false
            Log.e(ADD_EDIT_NOTE_SCREEN_TAG, "confirmPendingNoteImageImport failed", e)
            Toast.makeText(
                context,
                screenStrings.get(R.string.photo_process_failed, e.message ?: e.javaClass.simpleName),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val noteGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        Log.d(ADD_EDIT_NOTE_SCREEN_TAG, "Gallery result received=${uri != null}")
        if (uri == null) {
            pendingImageInsertionCursor = -1
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            prepareSelectedNoteImage(uri)
        }
    }

    val noteGalleryFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        Log.d(ADD_EDIT_NOTE_SCREEN_TAG, "Fallback gallery result received=${uri != null}")
        if (uri == null) {
            pendingImageInsertionCursor = -1
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            prepareSelectedNoteImage(uri)
        }
    }

    val noteCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val tempPath = pendingCameraImagePath
        val tempUri = pendingCameraImageUri
        pendingCameraImagePath = null
        pendingCameraImageUri = null
        Log.d(ADD_EDIT_NOTE_SCREEN_TAG, "Camera result success=$success hasTemp=${tempPath != null}")
        if (!success || tempPath.isNullOrBlank()) {
            tempPath?.let { path: String -> java.io.File(path).delete() }
            pendingImageInsertionCursor = -1
            return@rememberLauncherForActivityResult
        }
        val resolvedTempPath = tempPath
        val resolvedTempUri = tempUri
        scope.launch {
            val tempFile = java.io.File(resolvedTempPath)
            try {
                if (!tempFile.exists() || tempFile.length() == 0L) {
                    Toast.makeText(
                        context,
                        screenStrings.get(R.string.photo_file_missing_or_empty),
                        Toast.LENGTH_SHORT
                    ).show()
                    pendingImageInsertionCursor = -1
                    return@launch
                }
                prepareSelectedNoteImage(resolvedTempUri?.let(Uri::parse) ?: Uri.fromFile(tempFile))
            } finally {
                tempFile.delete()
            }
        }
    }

    val launchNoteCameraCapture: () -> Unit = {
        runCatching {
            val (tempFile, tempUri) = imageManager.createTempPhotoCaptureRequest()
            pendingCameraImagePath = tempFile.absolutePath
            pendingCameraImageUri = tempUri.toString()
            Log.d(ADD_EDIT_NOTE_SCREEN_TAG, "Launching camera for note image")
            noteCameraLauncher.launch(tempUri)
        }.onFailure { error ->
            pendingCameraImagePath = null
            pendingCameraImageUri = null
            pendingImageInsertionCursor = -1
            Log.e(ADD_EDIT_NOTE_SCREEN_TAG, "Camera launch failed", error)
            Toast.makeText(
                context,
                screenStrings.get(R.string.photo_process_failed, error.message ?: error.javaClass.simpleName),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val noteCameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        Log.d(ADD_EDIT_NOTE_SCREEN_TAG, "Camera permission result granted=$granted")
        if (granted) {
            launchNoteCameraCapture()
        } else {
            pendingCameraImagePath = null
            pendingCameraImageUri = null
            pendingImageInsertionCursor = -1
            Toast.makeText(context, screenStrings.get(R.string.camera_permission_required), Toast.LENGTH_SHORT).show()
        }
    }

    var noteReady by remember(noteId) { mutableStateOf(false) }
    var restoredLegacy by remember(noteId) { mutableStateOf(false) }
    var verifyLegacy by remember(noteId) { mutableStateOf(false) }
    LaunchedEffect(noteId, isEditing) {
        editorViewModel.manageRecovery(securityManager.isMasterPasswordSet() || embeddedDraft != null)
        if (embeddedDraft != null) {
            editorViewModel.loadForEdit(embeddedDraft.displayItem())
            return@LaunchedEffect
        }
        if (!isEditing) {
            hasInitializedReplicaTargets = false
            editorViewModel.resetForNewNote()
            showRestoreNewNoteDraftDialog = kotlinx.coroutines.withContext(Dispatchers.IO) { draftStore.hasDraft(noteId) }
            noteReady = true
            return@LaunchedEffect
        }
        showRestoreNewNoteDraftDialog = false
        val note = viewModel.getNoteById(noteId)
        note?.let {
            editorViewModel.loadForEdit(it)
            showRestoreNewNoteDraftDialog = kotlinx.coroutines.withContext(Dispatchers.IO) { draftStore.hasDraft(noteId) }
            noteReady = true
            hasInitializedReplicaTargets = false
        }
    }

    LaunchedEffect(
        attachmentOwnerItem?.id,
        attachmentOwnerItem?.keepassDatabaseId,
        attachmentOwnerItem?.keepassEntryUuid
    ) {
        val item = attachmentOwnerItem ?: return@LaunchedEffect
        if (item.keepassDatabaseId == null || item.keepassEntryUuid.isNullOrBlank()) {
            return@LaunchedEffect
        }
        launch(Dispatchers.IO) {
            runCatching {
                AttachmentContainer.keepassReconciler(context).reconcile(
                    owner = AttachmentOwner.secureItem(item.id),
                    databaseId = item.keepassDatabaseId,
                    entryUuid = item.keepassEntryUuid
                )
            }.onFailure { error ->
                Log.w(
                    ADD_EDIT_NOTE_SCREEN_TAG,
                    "KeePass attachment metadata reconcile failed: ${error::class.simpleName}"
                )
            }
        }
    }

    val draftTarget = editorState.selectedStorageTargets.singleOrNull()
    var restoredRevision by remember(noteId) { mutableStateOf(false) }
    val recovery = EditorRecovery("note:" + noteId + ":" + draftTarget?.stableKey,
        remember(editorState.currentNote) { editorState.currentNote?.let {
            recoveryDigest(listOf(it.createdAt.time, it.updatedAt.time, it.title, it.itemData, it.notes, it.mdbxNativeRef).joinToString())
        }.orEmpty() },
        noteReady && embeddedDraft == null && draftTarget != null && !showRestoreNewNoteDraftDialog && !verifyLegacy &&
            (if (isEditing) hasInitializedReplicaTargets && editorState.currentNote?.id == noteId &&
                editorState.currentNote?.toStorageTarget()?.stableKey == draftTarget.stableKey else editorState.hasAppliedInitialStorage),
        securityManager, unchanged = { !isEditing || viewModel.getNoteById(noteId) == editorState.currentNote },
        snapshot = { RecoveryForm(editorState.title, editorState.contentField.text, editorState.isFavorite,
            editorState.customFields.map(::RecoveryField), tags = editorState.tagsText) },
        apply = { draft ->
            editorViewModel.recoverForm(draft.title, draft.text, draft.tags, draft.fields.map { it.decode() }, draft.favorite)
            restoredRevision = true
        })
    if (verifyLegacy) takagi.ru.monica.ui.components.SecondaryPasswordVerificationDialog(securityManager,
        requirePassword = securityManager.isMasterPasswordSet(), onDismiss = { verifyLegacy = false }, onSuccess = {
            verifyLegacy = false
            editorViewModel.restoreDraft(noteId)
            restoredLegacy = true
        })

    LaunchedEffect(isEditing, allNotes, editorState.currentNote?.id, hasInitializedReplicaTargets) {
        if (!isEditing || hasInitializedReplicaTargets) return@LaunchedEffect
        val currentNote = editorState.currentNote ?: return@LaunchedEffect
        if (allNotes.none { it.id == currentNote.id }) return@LaunchedEffect

        val selectedTargets = if (!currentNote.replicaGroupId.isNullOrBlank()) {
            allNotes
                .filter { note ->
                    note.replicaGroupId == currentNote.replicaGroupId && !note.isDeleted
                }
                .map { it.toStorageTarget() }
                .distinctBy(StorageTarget::stableKey)
                .ifEmpty { listOf(currentNote.toStorageTarget()) }
        } else {
            listOf(currentNote.toStorageTarget())
        }
        editorViewModel.setSelectedStorageTargets(
            targets = selectedTargets,
            existingTargetKeys = selectedTargets.map(StorageTarget::stableKey).toSet(),
            replicaGroupId = currentNote.replicaGroupId
        )
        hasInitializedReplicaTargets = true
    }

    LaunchedEffect(
        isEditing,
        initialCategoryId,
        initialStorageExplicit,
        initialKeePassDatabaseId,
        initialKeePassGroupPath,
        initialMdbxDatabaseId,
        initialMdbxFolderId,
        initialBitwardenVaultId,
        initialBitwardenFolderId,
        draftStorageTarget,
        rememberedStorageTarget,
        editorState.hasAppliedInitialStorage
    ) {
        editorViewModel.applyInitialStorageIfNeeded(
            isEditing = isEditing,
            initialCategoryId = initialCategoryId,
            initialStorageExplicit = initialStorageExplicit,
            initialKeePassDatabaseId = initialKeePassDatabaseId,
            initialKeePassGroupPath = initialKeePassGroupPath,
            initialMdbxDatabaseId = initialMdbxDatabaseId,
            initialMdbxFolderId = initialMdbxFolderId,
            initialBitwardenVaultId = initialBitwardenVaultId,
            initialBitwardenFolderId = initialBitwardenFolderId,
            draftStorageTarget = draftStorageTarget,
            rememberedStorageTarget = rememberedStorageTarget
        )
    }

    LaunchedEffect(editorState.noteImagePaths) {
        editorState.noteImagePaths.forEach { fileName ->
            if (!noteImageBitmaps.containsKey(fileName)) {
                val bitmap = if (embeddedDraft?.assets?.any { it.name == fileName } == true) embeddedImageLoader?.invoke(fileName) else imageManager.loadImage(fileName)
                if (bitmap != null) {
                    noteImageBitmaps[fileName] = bitmap
                }
            }
        }
    }

    val expressiveMotionEnabled = noteExpressiveMotionEnabled()
    val modeSpatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val modeEffectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    LaunchedEffect(isFullScreenEditor, expressiveMotionEnabled) {
        if (!hasToggledFullScreen || !expressiveMotionEnabled) {
            modeEntranceScale.snapTo(1f)
            modeEntranceAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        modeEntranceScale.snapTo(0.975f)
        modeEntranceAlpha.snapTo(0.2f)
        launch {
            modeEntranceScale.animateTo(1f, animationSpec = modeSpatialSpec)
        }
        launch {
            modeEntranceAlpha.animateTo(1f, animationSpec = modeEffectsSpec)
        }
    }

    fun animateEditorModeChange(targetFullScreen: Boolean) {
        if (isFullScreenEditor == targetFullScreen) return
        hasToggledFullScreen = true
        isFullScreenEditor = targetFullScreen
    }

    fun togglePreviewTask(lineIndex: Int, checked: Boolean) {
        val updatedContent = toggleTaskLine(
            content = editorState.contentField.text,
            lineIndex = lineIndex,
            checked = checked
        ) ?: return
        if (updatedContent == editorState.contentField.text) return
        editorViewModel.updateContent(editorState.contentField.copy(text = updatedContent))
    }

    BackHandler(enabled = isFullScreenEditor) {
        animateEditorModeChange(false)
    }

    fun commitNote(shouldNavigateBack: Boolean) {
        if (!editorViewModel.tryStartSaving()) return
        val currentState = editorViewModel.uiState.value
        val payload = editorViewModel.buildSavePayload(isMarkdown = isMarkdown)
        if (embeddedDraft != null && onEmbeddedSave != null) {
            scope.launch {
                try {
                    val encoded = NoteContentCodec.encode(payload.content, payload.tags, payload.isMarkdown, payload.customFields).first
                    val data = kotlinx.serialization.json.Json.parseToJsonElement(encoded).jsonObject
                    onEmbeddedSave(takagi.ru.monica.attachments.EmbeddedWalletEditorResult(
                        embeddedDraft.edited(payload.title, embeddedDraft.notes, data).withFavorite(currentState.isFavorite),
                        NoteContentCodec.decodeImagePaths(payload.imagePathsJson), pendingAttachmentDrafts.toList()))
                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
                } catch (_: Exception) { Toast.makeText(context, R.string.embedded_copy_failed, Toast.LENGTH_LONG).show()
                } finally { editorViewModel.stopSaving() }
            }
            return
        }
        val effectiveTargets = currentState.selectedStorageTargets.ifEmpty {
            listOf(
                buildMultiStorageTarget(
                    categoryId = currentState.selectedCategoryId,
                    keepassDatabaseId = currentState.keepassDatabaseId,
                    keepassGroupPath = currentState.keepassGroupPath,
                    mdbxDatabaseId = currentState.mdbxDatabaseId,
                    bitwardenVaultId = currentState.bitwardenVaultId,
                    bitwardenFolderId = currentState.bitwardenFolderId
                )
            )
        }
        val hasBitwardenTarget = effectiveTargets.any { it is StorageTarget.Bitwarden }

        if (hasBitwardenTarget && currentState.noteImagePaths.isNotEmpty()) {
            Toast.makeText(
                context,
                screenStrings.get(R.string.note_bitwarden_inline_image_disabled_toast),
                Toast.LENGTH_SHORT
            ).show()
            editorViewModel.stopSaving()
            return
        }


        val shouldFlushAttachmentDrafts = shouldNavigateBack && !isEditing && pendingAttachmentDrafts.isNotEmpty()
        viewModel.saveNotesAcrossTargets(
            expectedMdbxRef = editorState.currentNote?.mdbxNativeRef,
            id = noteId.takeIf { isEditing },
            content = payload.content,
            title = payload.title,
            tags = payload.tags,
            customFields = payload.customFields,
            isMarkdown = payload.isMarkdown,
            isFavorite = currentState.isFavorite,
            createdAt = currentState.createdAt,
            imagePaths = payload.imagePathsJson,
            targets = effectiveTargets,
            onSingleCommitted = {
                if (shouldNavigateBack) EditorRecoveryStore.retire(recovery)
                if (restoredLegacy || !securityManager.isMasterPasswordSet()) editorViewModel.clearDraft(noteId)
            },
            onPrimaryCreated = if (shouldFlushAttachmentDrafts) {
                { newId ->
                    val savedItem = viewModel.getNoteById(newId)
                    val savedKeePassContext = savedItem?.let { item ->
                        val databaseId = item.keepassDatabaseId
                        val entryUuid = item.keepassEntryUuid?.takeIf { it.isNotBlank() }
                        if (databaseId != null && entryUuid != null) {
                            AttachmentFacade.KeePassContext(databaseId, entryUuid)
                        } else {
                            null
                        }
                    }
                    val savedVault = savedItem?.bitwardenVaultId?.let { vaultId ->
                        bitwardenVaults.firstOrNull { it.id == vaultId }
                    }
                    val savedBitwardenContext = savedVault?.let { vault ->
                        viewModel.getAttachmentBitwardenContext(vault, savedItem?.bitwardenCipherId)
                    }
                    flushPendingDraftsTo(
                        context = context,
                        owner = AttachmentOwner.secureItem(newId),
                        pendingDrafts = pendingAttachmentDrafts,
                        isPlusActivated = appSettings.isPlusActivated,
                        attachmentSource = when {
                            savedBitwardenContext != null -> AttachmentSource.BITWARDEN
                            savedKeePassContext != null -> AttachmentSource.KEEPASS
                            else -> AttachmentSource.LOCAL
                        },
                        bitwardenContext = savedBitwardenContext,
                        bitwardenPremium = savedVault?.let {
                            BitwardenVaultPremiumStore.isPremium(context, it.id)
                        } ?: true,
                        keepassContext = savedKeePassContext
                    )
                    onNavigateBack()
                }
            } else {
                {}
            }
        )
        if (currentState.deletedImagePaths.isNotEmpty()) {
            viewModel.cleanupUnreferencedNoteImages(currentState.deletedImagePaths)
        }
        editorViewModel.stopSaving()
        if (shouldNavigateBack && !shouldFlushAttachmentDrafts) {
            onNavigateBack()
        }
    }

    fun saveNote(shouldNavigateBack: Boolean = true) {
        if (!isEditing || !(restoredRevision || restoredLegacy)) return commitNote(shouldNavigateBack)
        val generation = takagi.ru.monica.security.SessionManager.lockGeneration.value
        scope.launch {
            val unchanged = try { viewModel.getNoteById(noteId) == editorState.currentNote }
                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { false }
            if (!takagi.ru.monica.security.SessionManager.isUnlocked.value ||
                generation != takagi.ru.monica.security.SessionManager.lockGeneration.value) return@launch
            if (unchanged) commitNote(shouldNavigateBack)
            else Toast.makeText(context, R.string.recovery_conflict, Toast.LENGTH_LONG).show()
        }
    }

    val storageSelectorContent: @Composable () -> Unit = {
        if (embeddedDraft == null) MultiStorageTargetSelectorCard(
            selectedTargets = editorState.selectedStorageTargets,
            existingTargetKeys = editorState.existingReplicaTargetKeys,
            categories = categories,
            keepassDatabases = keepassDatabases,
            bitwardenVaults = bitwardenVaults,
            bitwardenFolderDao = database.bitwardenFolderDao(),
            isEditing = isEditing,
            onAddTargetClick = { showStorageTargetSheet = true },
            onRemoveTarget = { target -> editorViewModel.removeSelectedStorageTarget(target) }
        )
    }
    val attachmentsContent: @Composable () -> Unit = {
        val draftAttachmentTarget = editorState.selectedStorageTargets.firstOrNull()
            ?: buildMultiStorageTarget(
                categoryId = editorState.selectedCategoryId,
                keepassDatabaseId = editorState.keepassDatabaseId,
                keepassGroupPath = editorState.keepassGroupPath,
                mdbxDatabaseId = editorState.mdbxDatabaseId,
                bitwardenVaultId = editorState.bitwardenVaultId,
                bitwardenFolderId = editorState.bitwardenFolderId
            )
        embeddedAttachmentsContent?.invoke()
        AttachmentsEditSection(
            owner = attachmentOwnerItem?.let { AttachmentOwner.secureItem(it.id) },
            isPlusActivated = appSettings.isPlusActivated,
            attachmentSource = when {
                attachmentOwnerItem?.bitwardenVaultId != null -> AttachmentSource.BITWARDEN
                attachmentOwnerItem?.keepassDatabaseId != null -> AttachmentSource.KEEPASS
                !isEditing && draftAttachmentTarget is StorageTarget.KeePass -> AttachmentSource.KEEPASS
                else -> AttachmentSource.LOCAL
            },
            bitwardenContext = attachmentBitwardenContext,
            bitwardenPremium = attachmentBitwardenVault?.let {
                BitwardenVaultPremiumStore.isPremium(context, it.id)
            } ?: true,
            keepassContext = attachmentKeePassContext,
            pendingDrafts = if (isEditing) null else pendingAttachmentDrafts
        )
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .heightIn(min = NoteEditorTopBarHeight)
            ) {
                NoteEditorModeTopBar(
                    fullScreen = isFullScreenEditor,
                    isEditing = isEditing,
                    isFavorite = editorState.isFavorite,
                    isMarkdownPreview = editorState.isMarkdownPreview,
                    canSave = canSave,
                    isSaving = editorState.isSaving,
                    alpha = modeEntranceAlpha.value,
                    scale = modeEntranceScale.value,
                    onNavigateBack = onNavigateBack,
                    onToggleFavorite = { editorViewModel.toggleFavorite() },
                    onDelete = { showConfirmDelete = true },
                    onEnterFullScreen = { animateEditorModeChange(true) },
                    onExitFullScreen = { animateEditorModeChange(false) },
                    onPreviewModeChange = { editorViewModel.updatePreviewMode(it) },
                    onSave = {
                        saveNote(shouldNavigateBack = false)
                        animateEditorModeChange(false)
                    }
                )
            }
        },
        floatingActionButton = {},
        bottomBar = {}
    ) { paddingValues ->
        val toolbarContent: @Composable () -> Unit = {
            MarkdownQuickToolbar(
                onAction = { action ->
                    when (action) {
                        MarkdownEditorAction.Image -> {
                            if (isBitwardenNoteTarget) {
                                Toast.makeText(
                                    context,
                                    screenStrings.get(R.string.note_bitwarden_inline_image_disabled_toast),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                pendingImageInsertionCursor = editorState.contentField.selection.start
                                    .coerceIn(0, editorState.contentField.text.length)
                                showAddImageDialog = true
                            }
                        }

                        else -> {
                            editorViewModel.updateContent(
                                applyMarkdownAction(editorState.contentField, action)
                            )
                        }
                    }
                }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            NoteEditorModeBody(
                fullScreen = isFullScreenEditor,
                alpha = modeEntranceAlpha.value,
                scale = modeEntranceScale.value,
                editorState = editorState,
                noteImageBitmaps = noteImageBitmaps,
                normalEditorScrollState = normalEditorScrollState,
                isEditing = isEditing,
                isBitwardenNoteTarget = isBitwardenNoteTarget,
                canSave = canSave,
                onNormalSave = { saveNote() },
                toolbarContent = toolbarContent,
                storageSelectorContent = storageSelectorContent,
                attachmentsContent = attachmentsContent,
                onTitleChange = { editorViewModel.updateTitle(it) },
                onContentChange = { editorViewModel.updateContent(it) },
                onPreviewModeChange = { editorViewModel.updatePreviewMode(it) },
                onTaskItemToggle = ::togglePreviewTask,
                onPreviewInlineImage = { fileName -> showNoteImageDialog = fileName },
                onTagsTextChange = { editorViewModel.updateTagsText(it) },
                customFields = editorState.customFields,
                onCustomFieldsChange = editorViewModel::updateCustomFields,
                onAddImageClick = {
                    if (isBitwardenNoteTarget) {
                        Toast.makeText(
                            context,
                            screenStrings.get(R.string.note_bitwarden_inline_image_disabled_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        pendingImageInsertionCursor = editorState.contentField.selection.start
                            .coerceIn(0, editorState.contentField.text.length)
                        showAddImageDialog = true
                    }
                },
                onRemoveImage = { fileName ->
                    if (isBitwardenNoteTarget) return@NoteEditorModeBody
                    editorViewModel.removeInlineImage(fileName)
                }
            )
        }
    }

    MultiStorageTargetPickerBottomSheet(
        visible = showStorageTargetSheet,
        selectedTargets = editorState.selectedStorageTargets,
        lockedTargetKeys = editorState.existingReplicaTargetKeys,
        categories = categories,
        keepassDatabases = keepassDatabases,
        bitwardenVaults = bitwardenVaults,
        getBitwardenFolders = { vaultId -> database.bitwardenFolderDao().getFoldersByVaultFlow(vaultId) },
        getKeePassGroups = localKeePassViewModel::getGroups,
        onDismiss = { showStorageTargetSheet = false },
        onSelectedTargetsChange = ::applySelectedStorageTargets
    )

    if (showRestoreNewNoteDraftDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreNewNoteDraftDialog = false },
            title = { Text(stringResource(R.string.note_draft_restore_title)) },
            text = { Text(stringResource(R.string.note_draft_restore_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreNewNoteDraftDialog = false
                        verifyLegacy = true
                    }
                ) {
                    Text(stringResource(R.string.note_draft_restore_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRestoreNewNoteDraftDialog = false
                        editorViewModel.clearDraft(noteId)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.note_draft_discard_action),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        )
    }

    // Image Detail Dialog
    if (showNoteImageDialog != null) {
        val bitmap = noteImageBitmaps[showNoteImageDialog!!]
        if (bitmap != null) {
            ImageDialog(
                bitmap = bitmap,
                onDismiss = { showNoteImageDialog = null }
            )
        } else {
            showNoteImageDialog = null
        }
    }

    pendingNoteImageImport?.let { importRequest ->
        ImageImportConfirmDialog(
            imageManager = imageManager,
            bitmap = importRequest.bitmap,
            originalSizeBytes = importRequest.originalSizeBytes,
            isSaving = isSavingPendingNoteImage,
            onDismiss = {
                clearPendingNoteImageImport(resetInsertionCursor = true)
            },
            onConfirm = { quality ->
                scope.launch {
                    confirmPendingNoteImageImport(quality)
                }
            }
        )
    }
    
    // Add Image Selection Dialog (Bottom Sheet or Dialog)
    if (showAddImageDialog) {
        AlertDialog(
            onDismissRequest = { showAddImageDialog = false },
            icon = { Icon(Icons.Default.Image, contentDescription = null) },
            title = { Text(stringResource(R.string.section_photos)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(stringResource(R.string.note_image_source_title), style = MaterialTheme.typography.bodyMedium)
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                showAddImageDialog = false
                                pendingImageInsertionCursor = editorState.contentField.selection.start
                                    .coerceIn(0, editorState.contentField.text.length)
                                Log.d(
                                    ADD_EDIT_NOTE_SCREEN_TAG,
                                    "Gallery button clicked insertionCursor=$pendingImageInsertionCursor"
                                )
                                runCatching {
                                    noteGalleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }.onFailure { error ->
                                    if (error is ActivityNotFoundException) {
                                        Log.w(ADD_EDIT_NOTE_SCREEN_TAG, "PickVisualMedia unavailable, falling back to GetContent", error)
                                        runCatching {
                                            noteGalleryFallbackLauncher.launch("image/*")
                                        }.onFailure { fallbackError ->
                                            Log.e(ADD_EDIT_NOTE_SCREEN_TAG, "Fallback gallery launch failed", fallbackError)
                                            pendingImageInsertionCursor = -1
                                            Toast.makeText(
                                                context,
                                                screenStrings.get(R.string.photo_process_failed, fallbackError.message ?: fallbackError.javaClass.simpleName),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    } else {
                                        Log.e(ADD_EDIT_NOTE_SCREEN_TAG, "Gallery launch failed", error)
                                        pendingImageInsertionCursor = -1
                                        Toast.makeText(
                                            context,
                                            screenStrings.get(R.string.photo_process_failed, error.message ?: error.javaClass.simpleName),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Image, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.gallery))
                        }
                        FilledTonalButton(
                            onClick = {
                                showAddImageDialog = false
                                pendingImageInsertionCursor = editorState.contentField.selection.start
                                    .coerceIn(0, editorState.contentField.text.length)
                                Log.d(
                                    ADD_EDIT_NOTE_SCREEN_TAG,
                                    "Camera button clicked insertionCursor=$pendingImageInsertionCursor permission=${ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)}"
                                )
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                    launchNoteCameraCapture()
                                } else {
                                    noteCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(imageVector = Icons.Default.CameraAlt, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.camera))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = {
                    showAddImageDialog = false
                    pendingImageInsertionCursor = -1
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(stringResource(R.string.delete_note_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    showConfirmDelete = false
                    showPasswordDialog = true
                }) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    fun performDelete() {
        val noteToDelete = editorState.currentNote
        scope.launch {
            noteToDelete?.let { note ->
                viewModel.deleteNote(note)
            }
            showPasswordDialog = false
            onNavigateBack()
        }
    }

    if (showPasswordDialog) {
        val deletionNoteId = remember { editorState.currentNote?.id }
        val fragmentActivity = context as? FragmentActivity
        val skipIdentityVerification = appSettings.disablePasswordVerification
        val biometricAction = if (
            !skipIdentityVerification &&
            fragmentActivity != null &&
            appSettings.biometricEnabled &&
            biometricHelper.isBiometricAvailable()
        ) {
            {
                biometricHelper.authenticate(
                    activity = fragmentActivity,
                    title = screenStrings.get(R.string.verify_identity),
                    subtitle = screenStrings.get(R.string.verify_to_delete),
                    onSuccess = { performDelete() },
                    onError = { error ->
                        android.widget.Toast.makeText(
                            context,
                            error,
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    },
                    onFailed = {}
                )
            }
        } else {
            null
        }
        if (skipIdentityVerification) {
            M3IdentityVerifyDialog(
                title = stringResource(R.string.verify_identity),
                message = stringResource(R.string.verify_to_delete),
                passwordValue = "",
                onPasswordChange = {},
                onDismiss = { showPasswordDialog = false },
                onConfirm = { performDelete() },
                confirmText = stringResource(R.string.delete),
                destructiveConfirm = true,
                requireIdentityVerification = false,
            )
        } else {
            SecondaryPasswordVerificationDialog(
                manager = securityManager,
                title = stringResource(R.string.verify_identity),
                message = stringResource(R.string.verify_to_delete),
                onDismiss = { showPasswordDialog = false },
                onSuccess = { performDelete() },
                isRequestCurrent = { showPasswordDialog && deletionNoteId != null && editorState.currentNote?.id == deletionNoteId },
                confirmText = stringResource(R.string.delete),
                icon = Icons.Default.Warning,
                destructiveConfirm = true,
                onBiometricClick = biometricAction,
                biometricHintText = if (biometricAction == null) {
                    stringResource(R.string.biometric_not_available)
                } else null,
            )
        }
    }
}

@Composable
private fun NoteEditorModeTopBar(
    fullScreen: Boolean,
    isEditing: Boolean,
    isFavorite: Boolean,
    isMarkdownPreview: Boolean,
    canSave: Boolean,
    isSaving: Boolean,
    alpha: Float,
    scale: Float,
    onNavigateBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onEnterFullScreen: () -> Unit,
    onExitFullScreen: () -> Unit,
    onPreviewModeChange: (Boolean) -> Unit,
    onSave: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            }
    ) {
        if (fullScreen) {
            NoteExpressiveFullScreenTopBar(
                isMarkdownPreview = isMarkdownPreview,
                onModeChange = onPreviewModeChange,
                canSave = canSave,
                isSaving = isSaving,
                onExit = onExitFullScreen,
                onSave = onSave
            )
        } else {
            NoteExpressiveNormalTopBar(
                isEditing = isEditing,
                isFavorite = isFavorite,
                onNavigateBack = onNavigateBack,
                onToggleFavorite = onToggleFavorite,
                onDelete = onDelete,
                onEnterFullScreen = onEnterFullScreen
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun NoteEditorModeBody(
    fullScreen: Boolean,
    alpha: Float,
    scale: Float,
    editorState: takagi.ru.monica.viewmodel.NoteEditorUiState,
    noteImageBitmaps: Map<String, Bitmap>,
    normalEditorScrollState: androidx.compose.foundation.ScrollState,
    isEditing: Boolean,
    isBitwardenNoteTarget: Boolean,
    canSave: Boolean,
    onNormalSave: () -> Unit,
    toolbarContent: @Composable () -> Unit,
    storageSelectorContent: @Composable () -> Unit,
    attachmentsContent: @Composable () -> Unit,
    onTitleChange: (String) -> Unit,
    onContentChange: (androidx.compose.ui.text.input.TextFieldValue) -> Unit,
    onPreviewModeChange: (Boolean) -> Unit,
    onTaskItemToggle: (lineIndex: Int, checked: Boolean) -> Unit,
    onPreviewInlineImage: (String) -> Unit,
    onTagsTextChange: (String) -> Unit,
    customFields: List<CustomFieldDraft> = emptyList(),
    onCustomFieldsChange: (List<CustomFieldDraft>) -> Unit = {},
    onAddImageClick: () -> Unit,
    onRemoveImage: (String) -> Unit
) {
    val density = LocalDensity.current
    val showToolbar = !editorState.isMarkdownPreview
    val showSaveButton = !fullScreen
    val showBottomDock = showToolbar || showSaveButton
    var dockHeight by remember { mutableStateOf(80.dp) }
    val dockClearance = if (showBottomDock) dockHeight + 12.dp else 0.dp
    val defaultBringIntoViewSpec = LocalBringIntoViewSpec.current
    val dockClearancePx = with(density) { dockClearance.toPx() }
    val editorBringIntoViewSpec = remember(defaultBringIntoViewSpec, dockClearancePx) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                defaultBringIntoViewSpec.calculateScrollDistance(
                    offset, size, (containerSize - dockClearancePx).coerceAtLeast(1f)
                )
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            }
            .imePadding()
            .navigationBarsPadding()
    ) {
        if (fullScreen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                NoteEditorSection(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = if (showToolbar) dockClearance else 0.dp),
                    title = editorState.title,
                    onTitleChange = onTitleChange,
                    content = editorState.contentField,
                    onContentChange = onContentChange,
                    isMarkdownPreview = editorState.isMarkdownPreview,
                    onMarkdownPreviewModeChange = onPreviewModeChange,
                    showModeSwitcher = false,
                    codeBlockCollapseMode = NoteCodeBlockCollapseMode.COMPACT,
                    inlineImageBitmaps = noteImageBitmaps,
                    onPreviewInlineImage = onPreviewInlineImage,
                    onTaskItemToggle = onTaskItemToggle,
                    tagsText = editorState.tagsText,
                    onTagsTextChange = onTagsTextChange,
                    borderless = true,
                    showTags = false,
                    editorTakesRemainingSpace = true
                )
            }
        } else {
            // Keep the viewport behind the floating dock. Only the scrollable content gets
            // trailing space; focus requests use the unobscured portion of the viewport.
            CompositionLocalProvider(LocalBringIntoViewSpec provides editorBringIntoViewSpec) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                        .verticalScroll(normalEditorScrollState)
                        .padding(top = 8.dp, bottom = dockClearance + 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Nested text fields keep their own normal scrolling behavior.
                    CompositionLocalProvider(LocalBringIntoViewSpec provides defaultBringIntoViewSpec) {
                        storageSelectorContent()

                        NoteEditorSection(
                            modifier = Modifier.fillMaxWidth(),
                            title = editorState.title,
                            onTitleChange = onTitleChange,
                            content = editorState.contentField,
                            onContentChange = onContentChange,
                            isMarkdownPreview = editorState.isMarkdownPreview,
                            onMarkdownPreviewModeChange = onPreviewModeChange,
                            showModeSwitcher = true,
                            codeBlockCollapseMode = NoteCodeBlockCollapseMode.COMPACT,
                            inlineImageBitmaps = noteImageBitmaps,
                            onPreviewInlineImage = onPreviewInlineImage,
                            onTaskItemToggle = onTaskItemToggle,
                            tagsText = editorState.tagsText,
                            onTagsTextChange = onTagsTextChange,
                            borderless = false,
                            showTags = true,
                            editorTakesRemainingSpace = false
                        )

                        CustomFieldEditorSection(
                            fields = customFields,
                            onFieldsChange = onCustomFieldsChange,
                            modifier = Modifier.fillMaxWidth(),
                            tonalExpressiveStyle = true
                        )

                        if (isEditing) {
                            NoteImagesSection(
                                noteImagePaths = editorState.noteImagePaths,
                                noteImageBitmaps = noteImageBitmaps,
                                imageActionsEnabled = !isBitwardenNoteTarget,
                                disabledReason = if (isBitwardenNoteTarget) {
                                    stringResource(R.string.note_bitwarden_inline_image_disabled_reason)
                                } else {
                                    null
                                },
                                onAddImageClick = onAddImageClick,
                                onPreviewImage = onPreviewInlineImage,
                                onRemoveImage = onRemoveImage
                            )
                        }

                        attachmentsContent()
                    }
                }
            }
        }
        if (showBottomDock) {
            NoteExpressiveBottomDock(
                showToolbar = showToolbar,
                showSaveButton = showSaveButton,
                canSave = canSave,
                isSaving = editorState.isSaving,
                onSaveClick = onNormalSave,
                toolbarContent = toolbarContent,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { dockHeight = with(density) { it.height.toDp() } }
            )
        }
    }
}

private val NoteEditorTopBarHeight = 64.dp

private fun toggleTaskLine(content: String, lineIndex: Int, checked: Boolean): String? {
    if (lineIndex < 0) return null
    val lines = content.lines().toMutableList()
    if (lineIndex >= lines.size) return null

    val pattern = Regex("^(\\s*(?:[-*+]\\s+)?)\\[([ xX])]((?:\\s.*)?)$")
    val target = lines[lineIndex]
    val match = pattern.find(target) ?: return null

    val prefix = match.groupValues[1]
    val suffix = match.groupValues[3]
    val marker = if (checked) "[x]" else "[ ]"
    lines[lineIndex] = prefix + marker + suffix
    return lines.joinToString("\n")
}
