package takagi.ru.monica.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

enum class VaultSyncStep {
    CONNECT, SCAN, CHECK_ATTACHMENTS, UPLOAD_ATTACHMENT, DOWNLOAD_ATTACHMENT, SAVE_ATTACHMENT,
    SEND_SEGMENTS, RECEIVE_SEGMENTS, APPLY, REFRESH, COMPARE, DOWNLOAD, MERGE, SAVE, UPLOAD, VERIFY
}

data class VaultSyncProgress(
    val step: VaultSyncStep,
    val completed: Int = 0,
    val total: Int? = null,
    val previous: VaultSyncProgress? = null,
)

data class VaultSyncSummary(val uploaded: Int, val downloaded: Int, val restoredAttachments: Int)

// A new element belongs to one execution, including its IO children. No paths, identifiers
// from files, exception text or credentials enter the UI progress stream.
internal class VaultSyncReporter(private val target: SyncTarget) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<VaultSyncReporter> {
        suspend fun forTarget(target: SyncTarget) = coroutineContext[Key]?.takeIf { it.target == target }
    }

    private val current = MutableStateFlow(VaultSyncProgress(VaultSyncStep.CONNECT))
    val progress = current.asStateFlow()
    var summary: VaultSyncSummary? = null
        private set

    fun report(step: VaultSyncStep, completed: Int = 0, total: Int? = null) {
        val last = current.value
        val previous = when {
            step == VaultSyncStep.CONNECT -> null
            last.step == step -> last.previous
            else -> last.copy(previous = null)
        }
        current.value = VaultSyncProgress(step, completed, total, previous)
    }

    fun recordPass(uploaded: Int, downloaded: Int, restored: Int) {
        val prior = summary
        summary = VaultSyncSummary(
            uploaded + (prior?.uploaded ?: 0),
            downloaded + (prior?.downloaded ?: 0),
            restored + (prior?.restoredAttachments ?: 0),
        )
    }
}
