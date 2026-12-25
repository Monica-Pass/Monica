package takagi.ru.monica.ui.cardwallet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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

internal data class CardFaceSession(
    val appGeneration: Long,
    val vaultId: Long?,
    val vaultGeneration: Long,
) {
    fun isCurrent(repository: BitwardenRepository?): Boolean =
        SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == appGeneration &&
            (vaultId == null || (repository != null && repository.isVaultUnlocked(vaultId) &&
                repository.getVaultSessionGeneration(vaultId) == vaultGeneration))
}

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
    private val downloadLocks = Array(64) { Mutex() }
    private val cache = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount / 1024
    }

    fun clear() = cache.evictAll()

    internal fun cached(attachment: Attachment, maxDimension: Int, session: CardFaceSession): Bitmap? {
        if (attachment.localPath.isNullOrBlank() || attachment.wrappedCek.isNullOrBlank()) return null
        return cache.get("$session|" + cardFaceCacheKey(attachment, maxDimension))?.takeUnless(Bitmap::isRecycled)
    }

    internal suspend fun load(
        context: Context,
        item: SecureItem,
        attachment: Attachment,
        maxDimension: Int,
        session: CardFaceSession,
        repository: BitwardenRepository?,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val boundedDimension = maxDimension.coerceIn(160, 1600)
        val identity = cardFaceLoadIdentity(item, attachment.fileName, attachment, boundedDimension)
        val facade = AttachmentContainer.facade(context)
        suspend fun currentAttachment(): Attachment? {
            val current = facade.getById(attachment.id) ?: return null
            if (current.isDeleted || current.parentSecureItemId != item.id || !session.isCurrent(repository)) return null
            return current.takeIf {
                cardFaceLoadIdentity(item, attachment.fileName, it, boundedDimension) == identity
            }
        }

        // Bound the lock table even in a long-lived process browsing many different vaults.
        downloadLocks[Math.floorMod(attachment.id.hashCode(), downloadLocks.size)].withLock {
            decodeSlots.withPermit {
                val current = currentAttachment() ?: return@withPermit null
                cached(current, boundedDimension, session)?.let { return@withPermit it }
                val keepassContext = item.keepassDatabaseId?.let { databaseId ->
                    item.keepassEntryUuid?.takeIf(String::isNotBlank)?.let { entryUuid ->
                        AttachmentFacade.KeePassContext(databaseId, entryUuid)
                    }
                }
                val bitwardenContext = if (current.sourceEnum == AttachmentSource.BITWARDEN) {
                    val vaultId = item.bitwardenVaultId ?: return@withPermit null
                    val vault = PasswordDatabase.getDatabase(context)
                        .bitwardenVaultDao().getVaultById(vaultId) ?: return@withPermit null
                    if (vault.isLocked || !session.isCurrent(repository)) return@withPermit null
                    repository?.getAttachmentBitwardenContext(vault, item.bitwardenCipherId) ?: return@withPermit null
                } else null
                val bytes = try {
                    facade.readAttachmentBytes(current.id, MAX_ENCODED_BYTES, bitwardenContext, keepassContext)
                } finally {
                    bitwardenContext?.wrappingKey?.clear()
                }
                try {
                    val decoded = decodeSampled(bytes, boundedDimension) ?: return@withPermit null
                    val latest = currentAttachment() ?: return@withPermit null
                    val caller = currentCoroutineContext()
                    SessionManager.publishAtGeneration(session.appGeneration) {
                        caller.ensureActive()
                        if (!session.isCurrent(repository)) return@publishAtGeneration null
                        val cacheKey = "$session|" + cardFaceCacheKey(latest, boundedDimension)
                        cache.put(cacheKey, decoded)
                        if (session.isCurrent(repository)) decoded else {
                            cache.remove(cacheKey)
                            null
                        }
                    }
                } finally {
                    bytes.fill(0)
                }
            }
        }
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
    val appUnlocked by SessionManager.isUnlocked.collectAsState()
    if (!appUnlocked || !SessionManager.isUnlocked.value) return null
    val appGeneration by SessionManager.lockGeneration.collectAsState()
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val vaultId = item?.bitwardenVaultId
    val bitwardenRepository = remember(appContext, vaultId) {
        vaultId?.let { BitwardenRepository.getInstance(appContext) }
    }
    val vaultGeneration = if (vaultId != null && bitwardenRepository != null) {
        bitwardenRepository.getVaultSessionGenerationFlow(vaultId).collectAsState().value
    } else 0L
    val session = CardFaceSession(appGeneration, vaultId, vaultGeneration)
    if (!session.isCurrent(bitwardenRepository)) return null
    if (overrideBitmap != null) return overrideBitmap
    if (item == null || item.id <= 0L || imageAttachmentName.isNullOrBlank()) return null
    return key(session, item.id, item.bitwardenCipherId, imageAttachmentName) {
        rememberStoredCardFace(appContext, item, imageAttachmentName, maxDimension, session, bitwardenRepository)
    }
}

@Composable
private fun rememberStoredCardFace(
    appContext: Context,
    item: SecureItem,
    imageAttachmentName: String,
    maxDimension: Int,
    session: CardFaceSession,
    bitwardenRepository: BitwardenRepository?,
): Bitmap? {
    val facade = remember(appContext) { AttachmentContainer.facade(appContext) }
    val attachmentFlow = remember(facade, item.id) { facade.observe(AttachmentOwner.secureItem(item.id)) }
    // A pending Room query must not trigger reconciliation against a fabricated empty list.
    val attachments = attachmentFlow.collectAsState(initial = null).value ?: return null
    val bitwardenVault = if (bitwardenRepository != null && item.bitwardenVaultId != null) {
        val flow = remember(bitwardenRepository, item.bitwardenVaultId) {
            bitwardenRepository.observeVault(item.bitwardenVaultId)
        }
        flow.collectAsState(initial = null).value?.takeUnless { it.isLocked } ?: return null
    } else null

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

    val hasMatch = attachments.any { it.fileName == imageAttachmentName }
    LaunchedEffect(hasMatch, bitwardenVault?.transportRevision) {
        if (hasMatch) return@LaunchedEffect
        val repository = bitwardenRepository ?: return@LaunchedEffect
        val vault = bitwardenVault ?: return@LaunchedEffect
        val cipherId = item.bitwardenCipherId?.takeIf(String::isNotBlank) ?: return@LaunchedEffect
        if (!session.isCurrent(repository)) return@LaunchedEffect
        val snapshot = try {
            repository.fetchAttachmentCipherSnapshot(vault, cipherId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } ?: return@LaunchedEffect
        try {
            if (!session.isCurrent(repository)) return@LaunchedEffect
            facade.importMissingCardFace(
                owner = AttachmentOwner.secureItem(item.id),
                fileName = imageAttachmentName,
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

    val attachment = selectCardFaceAttachment(attachments, imageAttachmentName) ?: return null
    val loadIdentity = cardFaceLoadIdentity(item, imageAttachmentName, attachment, maxDimension)
    var loaded by remember(loadIdentity) {
        mutableStateOf(CardFaceImageLoader.cached(attachment, maxDimension, session))
    }
    val downloaded = attachment.downloadStateEnum == AttachmentDownloadState.DOWNLOADED &&
        !attachment.localPath.isNullOrBlank() && !attachment.wrappedCek.isNullOrBlank()
    LaunchedEffect(loadIdentity, downloaded, bitwardenVault?.transportRevision) {
        if (loaded != null) return@LaunchedEffect
        val decoded = try {
            CardFaceImageLoader.load(appContext, item, attachment, maxDimension, session, bitwardenRepository)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A revoked session, missing attachment or failed download leaves the default card visible.
            null
        }
        if (session.isCurrent(bitwardenRepository)) loaded = decoded
    }
    if (!session.isCurrent(bitwardenRepository)) return null
    // Reuse the visible stack thumbnail while the larger detail bitmap decodes.
    return loaded ?: if (maxDimension > 640 && LocalWalletDetailMotion.current != null) {
        CardFaceImageLoader.cached(attachment, 640, session)
    } else null
}
