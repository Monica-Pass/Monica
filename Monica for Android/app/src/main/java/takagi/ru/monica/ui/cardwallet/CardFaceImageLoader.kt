package takagi.ru.monica.ui.cardwallet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.attachments.facade.AttachmentFacade
import takagi.ru.monica.attachments.model.Attachment
import takagi.ru.monica.attachments.model.AttachmentDownloadState
import takagi.ru.monica.attachments.model.AttachmentOwner
import takagi.ru.monica.attachments.model.AttachmentSource
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.keepass.KeePassSecureItemPhotoAttachments
import takagi.ru.monica.security.SessionManager

internal data class CardFaceLoadIdentity(
    val itemId: Long,
    val imageAttachmentName: String,
    val maxDimension: Int,
    val attachmentId: Long?,
    val source: String?,
    val fileName: String?,
    val bitwardenCipherId: String?,
    val bitwardenAttachmentId: String?,
    val bitwardenFileKeyEnc: String?,
    val keepassBinaryRef: String?,
    val mdbxAttachmentId: String?,
    val localContentKey: String?,
)

internal data class CardFaceRetryTrigger(
    val isLocallyCached: Boolean,
    val appUnlocked: Boolean,
    val appGeneration: Long,
    val vaultGeneration: Long,
    val vaultUnlocked: Boolean,
    val vaultUpdatedAt: Long,
)

internal fun selectCardFaceAttachment(
    attachments: List<Attachment>,
    imageAttachmentName: String?
): Attachment? {
    val name = imageAttachmentName?.takeIf(String::isNotBlank) ?: return null
    return attachments.singleOrNull { it.fileName == name }
}

internal fun cardFaceLoadIdentity(
    item: SecureItem,
    imageAttachmentName: String,
    attachment: Attachment?,
    maxDimension: Int
): CardFaceLoadIdentity = CardFaceLoadIdentity(
    itemId = item.id,
    imageAttachmentName = imageAttachmentName,
    maxDimension = maxDimension.coerceIn(160, 1600),
    attachmentId = attachment?.id,
    source = attachment?.source,
    fileName = attachment?.fileName,
    bitwardenCipherId = item.bitwardenCipherId,
    bitwardenAttachmentId = attachment?.bitwardenAttachmentId,
    bitwardenFileKeyEnc = attachment?.bitwardenFileKeyEnc,
    keepassBinaryRef = attachment?.keepassBinaryRef,
    mdbxAttachmentId = attachment?.mdbxAttachmentId,
    // LOCAL attachments are already cached on disk and never transition through DOWNLOADING.
    // Excluding updatedAt/downloadState for remote attachments prevents Room emissions during
    // PENDING -> DOWNLOADING from cancelling the in-flight download coroutine.
    localContentKey = attachment
        ?.takeIf { it.sourceEnum == AttachmentSource.LOCAL }
        ?.let { "${it.localPath.orEmpty()}|${it.sha256Hex.orEmpty()}|${it.updatedAt}" }
)

internal fun cardFaceCacheKey(attachment: Attachment, maxDimension: Int): String {
    val boundedDimension = maxDimension.coerceIn(160, 1600)
    val contentTag = listOf(
        attachment.source,
        attachment.fileName,
        attachment.localPath.orEmpty(),
        attachment.sha256Hex.orEmpty(),
        attachment.bitwardenAttachmentId.orEmpty(),
        attachment.bitwardenFileKeyEnc.orEmpty(),
        attachment.keepassBinaryRef.orEmpty(),
        attachment.mdbxAttachmentId.orEmpty(),
    ).joinToString("|")
    return "${attachment.id}:$boundedDimension:$contentTag"
}

internal fun preferredCardFaceBitmapConfig(outMimeType: String?): Bitmap.Config =
    if (outMimeType.equals("image/jpeg", ignoreCase = true)) {
        Bitmap.Config.RGB_565
    } else {
        Bitmap.Config.ARGB_8888
    }

/** Process-memory thumbnail cache; plaintext card faces are never written to a thumbnail file. */
object CardFaceImageLoader {
    private const val MAX_ENCODED_BYTES = 25 * 1024 * 1024
    private val decodeSlots = Semaphore(2)
    private val inFlightLocks = ConcurrentHashMap<Long, Mutex>()
    private val cache = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount / 1024
    }

    fun cached(attachment: Attachment, maxDimension: Int): Bitmap? {
        if (attachment.localPath.isNullOrBlank() || attachment.wrappedCek.isNullOrBlank()) return null
        return cache.get(cardFaceCacheKey(attachment, maxDimension))?.takeUnless(Bitmap::isRecycled)
    }

    suspend fun load(
        context: Context,
        item: SecureItem,
        attachment: Attachment,
        maxDimension: Int
    ): Bitmap? = withContext(Dispatchers.IO) {
        val boundedDimension = maxDimension.coerceIn(160, 1600)
        cached(attachment, boundedDimension)?.let { return@withContext it }

        val attachmentLock = inFlightLocks.computeIfAbsent(attachment.id) { Mutex() }
        attachmentLock.withLock {
            val appContext = context.applicationContext
            val attachmentRepository = AttachmentContainer.repository(appContext)
            val current = attachmentRepository.getById(attachment.id) ?: attachment
            cached(current, boundedDimension)?.let { return@withLock it }

            decodeSlots.withPermit {
                cached(current, boundedDimension)?.let { return@withPermit it }
                val facade = AttachmentContainer.facade(appContext)
                val keepassContext = item.keepassDatabaseId
                    ?.let { databaseId ->
                        item.keepassEntryUuid
                            ?.takeIf(String::isNotBlank)
                            ?.let { entryUuid -> AttachmentFacade.KeePassContext(databaseId, entryUuid) }
                    }
                val bitwardenContext = item.bitwardenVaultId?.let { vaultId ->
                    val database = PasswordDatabase.getDatabase(appContext)
                    val vault = database.bitwardenVaultDao().getVaultById(vaultId)
                    vault?.let { resolvedVault ->
                        val repository = BitwardenRepository.getInstance(appContext)
                        val needsRemoteBytes = current.sourceEnum == AttachmentSource.BITWARDEN &&
                            (current.localPath.isNullOrBlank() || current.wrappedCek.isNullOrBlank())
                        if (needsRemoteBytes) {
                            item.bitwardenCipherId
                                ?.takeIf(String::isNotBlank)
                                ?.let { cipherId ->
                                    repository.fetchAttachmentCipherSnapshot(resolvedVault, cipherId)?.context
                                }
                                ?: repository.getAttachmentBitwardenContext(resolvedVault, item.bitwardenCipherId)
                        } else {
                            repository.getAttachmentBitwardenContext(resolvedVault, item.bitwardenCipherId)
                        }
                    }
                }
                val bytes = try {
                    facade.readAttachmentBytes(
                        attachmentId = current.id,
                        maxBytes = MAX_ENCODED_BYTES,
                        bitwardenContext = bitwardenContext,
                        keepassContext = keepassContext
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    return@withPermit null
                } finally {
                    bitwardenContext?.wrappingKey?.clear()
                }
                try {
                    val decoded = decodeSampled(bytes, boundedDimension) ?: return@withPermit null
                    val latest = attachmentRepository.getById(current.id) ?: current
                    cache.put(cardFaceCacheKey(latest, boundedDimension), decoded)
                    decoded
                } finally {
                    bytes.fill(0)
                }
            }
        }
    }

    fun invalidate(attachmentId: Long) {
        val keys = cache.snapshot().keys.filter { it.startsWith("$attachmentId:") }
        keys.forEach(cache::remove)
    }

    private fun decodeSampled(bytes: ByteArray, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) {
            sample *= 2
        }
        return try {
            BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = preferredCardFaceBitmapConfig(bounds.outMimeType)
                }
            )
        } catch (_: OutOfMemoryError) {
            null
        }
    }
}

@Composable
fun rememberCardFaceBitmap(
    item: SecureItem?,
    imageAttachmentName: String?,
    overrideBitmap: Bitmap? = null,
    maxDimension: Int = 720
): Bitmap? {
    if (overrideBitmap != null) return overrideBitmap
    if (item == null || imageAttachmentName.isNullOrBlank()) return null
    val context = androidx.compose.ui.platform.LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val facade = remember(appContext) { AttachmentContainer.facade(appContext) }
    val bitwardenRepository = remember(appContext, item.bitwardenVaultId) {
        if (item.bitwardenVaultId != null) BitwardenRepository.getInstance(appContext) else null
    }
    val attachmentFlow: Flow<List<Attachment>> = remember(item.id, facade) {
        item.id
            .takeIf { it > 0L }
            ?.let { facade.observe(AttachmentOwner.secureItem(it)) }
            ?: flowOf(emptyList())
    }
    val attachments by attachmentFlow.collectAsState(initial = emptyList())
    val appUnlocked by SessionManager.isUnlocked.collectAsState()
    val appGeneration by SessionManager.lockGeneration.collectAsState()
    val vaultGenerationFlow = remember(bitwardenRepository, item.bitwardenVaultId) {
        val vaultId = item.bitwardenVaultId
        if (bitwardenRepository != null && vaultId != null) {
            bitwardenRepository.getVaultSessionGenerationFlow(vaultId)
        } else {
            flowOf(0L)
        }
    }
    val vaultGeneration by vaultGenerationFlow.collectAsState(initial = 0L)
    val bitwardenVaultFlow = remember(bitwardenRepository, item.bitwardenVaultId) {
        val vaultId = item.bitwardenVaultId
        if (bitwardenRepository != null && vaultId != null) {
            bitwardenRepository.getAllVaultsFlow().map { vaults -> vaults.firstOrNull { it.id == vaultId } }
        } else {
            flowOf(null)
        }
    }
    val bitwardenVault by bitwardenVaultFlow.collectAsState(initial = null)

    var attemptedKeePassReconcile by remember(item.id, imageAttachmentName) { mutableStateOf(false) }
    LaunchedEffect(item.id, imageAttachmentName, attachments.size) {
        if (attemptedKeePassReconcile) return@LaunchedEffect
        if (attachments.any { it.fileName == imageAttachmentName }) return@LaunchedEffect
        val databaseId = item.keepassDatabaseId ?: return@LaunchedEffect
        val entryUuid = item.keepassEntryUuid?.takeIf(String::isNotBlank) ?: return@LaunchedEffect
        attemptedKeePassReconcile = true
        runCatching {
            AttachmentContainer.keepassReconciler(appContext).reconcile(
                owner = AttachmentOwner.secureItem(item.id),
                databaseId = databaseId,
                entryUuid = entryUuid,
                excludedFileNames = KeePassSecureItemPhotoAttachments.managedFileNames(item.itemType)
            )
        }
    }

    val bitwardenVaultUnlocked = bitwardenVault?.isLocked == false
    val bitwardenVaultUpdatedAt = bitwardenVault?.updatedAt ?: 0L
    LaunchedEffect(
        item.id,
        imageAttachmentName,
        item.bitwardenVaultId,
        item.bitwardenCipherId,
        appUnlocked,
        appGeneration,
        vaultGeneration,
        bitwardenVaultUnlocked,
        bitwardenVaultUpdatedAt
    ) {
        if (attachments.any { it.fileName == imageAttachmentName }) return@LaunchedEffect
        val repository = bitwardenRepository ?: return@LaunchedEffect
        val vault = bitwardenVault ?: return@LaunchedEffect
        val cipherId = item.bitwardenCipherId?.takeIf(String::isNotBlank) ?: return@LaunchedEffect
        if (!appUnlocked || vault.isLocked) return@LaunchedEffect
        val snapshot = try {
            repository.fetchAttachmentCipherSnapshot(vault, cipherId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } ?: return@LaunchedEffect
        try {
            facade.reconcileBitwardenAttachments(
                owner = AttachmentOwner.secureItem(item.id),
                remoteAttachments = snapshot.attachments,
                bitwardenContext = snapshot.context
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Best-effort lazy reconciliation; UI retains fallback until next sync or unlock.
        } finally {
            snapshot.context.wrappingKey.clear()
        }
    }

    val attachment = remember(attachments, imageAttachmentName) {
        selectCardFaceAttachment(attachments, imageAttachmentName)
    }
    val loadIdentity = remember(
        item.id,
        imageAttachmentName,
        maxDimension,
        attachment?.id,
        attachment?.source,
        attachment?.fileName,
        item.bitwardenCipherId,
        attachment?.bitwardenAttachmentId,
        attachment?.bitwardenFileKeyEnc,
        attachment?.keepassBinaryRef,
        attachment?.mdbxAttachmentId,
        attachment?.localPath.takeIf { attachment?.sourceEnum == AttachmentSource.LOCAL },
        attachment?.sha256Hex.takeIf { attachment?.sourceEnum == AttachmentSource.LOCAL },
        attachment?.updatedAt.takeIf { attachment?.sourceEnum == AttachmentSource.LOCAL },
    ) {
        cardFaceLoadIdentity(item, imageAttachmentName, attachment, maxDimension)
    }

    var loaded by remember(loadIdentity) {
        mutableStateOf(attachment?.let { CardFaceImageLoader.cached(it, maxDimension) })
    }
    val isLocallyCached = attachment != null &&
        attachment.downloadStateEnum == AttachmentDownloadState.DOWNLOADED &&
        !attachment.localPath.isNullOrBlank() &&
        !attachment.wrappedCek.isNullOrBlank()
    val retryTrigger = if (loaded == null) {
        CardFaceRetryTrigger(
            isLocallyCached = isLocallyCached,
            appUnlocked = appUnlocked,
            appGeneration = appGeneration,
            vaultGeneration = vaultGeneration,
            vaultUnlocked = bitwardenVaultUnlocked,
            vaultUpdatedAt = bitwardenVaultUpdatedAt,
        )
    } else {
        null
    }

    LaunchedEffect(loadIdentity, retryTrigger) {
        if (loaded != null) return@LaunchedEffect
        val currentAttachment = attachment ?: return@LaunchedEffect
        val decoded = CardFaceImageLoader.load(appContext, item, currentAttachment, maxDimension)
        if (decoded != null) {
            loaded = decoded
        }
    }

    return loaded
}
