package takagi.ru.monica.attachments.ui

import android.util.LruCache
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import takagi.ru.monica.attachments.model.Attachment
import takagi.ru.monica.attachments.model.AttachmentDownloadState
import takagi.ru.monica.attachments.model.AttachmentSource
import takagi.ru.monica.security.SessionManager

/** Read and written on the UI thread. Only decoded thumbnails of local password attachments qualify. */
internal class RecentAttachmentThumbnails(private val authorized: () -> Boolean) {
    private data class Key(val passwordId: Long, val id: Long, val path: String, val digest: String, val updatedAt: Long)
    private val images = object : LruCache<Key, ImageBitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
    }
    private var closed = false
    val isCurrent: Boolean get() = !closed && authorized()

    private fun Attachment.key(): Key? {
        if (isDeleted || source != AttachmentSource.LOCAL.name || downloadState != AttachmentDownloadState.DOWNLOADED.name ||
            !mimeType.startsWith("image/") || parentSecureItemId != null) return null
        return Key(parentPasswordId ?: return null, id, localPath ?: return null, sha256Hex ?: return null, updatedAt)
    }

    fun get(row: Attachment): ImageBitmap? = if (isCurrent) row.key()?.let(images::get) else null
    fun put(row: Attachment, image: ImageBitmap) {
        if (isCurrent) row.key()?.let { images.put(it, image) }
    }
    fun close() { closed = true; images.evictAll() }
}

internal val LocalRecentAttachmentThumbnails = staticCompositionLocalOf<RecentAttachmentThumbnails?> { null }
private val inactive = RecentAttachmentThumbnails { false }

/** Each foreground, unlocked session gets its own memory. Late decodes cannot refill a closed session. */
@Composable
internal fun rememberRecentAttachmentThumbnails(): RecentAttachmentThumbnails {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val generation by SessionManager.lockGeneration.collectAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    return key(lifecycle, generation, unlocked) {
        val epoch = generation
        fun newSession() = RecentAttachmentThumbnails {
            SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == epoch &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        var session by remember { mutableStateOf(
            if (unlocked && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) newSession() else inactive
        ) }
        DisposableEffect(Unit) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) {
                    session.close()
                    session = inactive
                } else if (event == Lifecycle.Event.ON_START && unlocked && session === inactive) {
                    session = newSession()
                }
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer); session.close() }
        }
        session
    }
}
