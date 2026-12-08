package takagi.ru.monica.bitwarden.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.MappingDegradation
import takagi.ru.monica.domain.entrymapping.VaultWriteTarget

enum class SyncIssueKind { CIPHER, FOLDER, SEND, ATTACHMENT, PASSKEY }
enum class SyncIssuePhase { DOWNLOAD, CREATE, UPDATE, DELETE, RESTORE }
enum class SyncIssueReason {
    AUTHENTICATION, NETWORK, CONFLICT, UNSUPPORTED, DECRYPTION, REJECTED, ATTACHMENT, PENDING_PARENT,
    PARTIAL_CUSTOM_FIELDS, UNREADABLE_CUSTOM_FIELDS;

    companion object {
        /** Error bodies and exception text may contain secrets. Only retain an allowlisted category. */
        fun from(message: String?): SyncIssueReason {
            val value = message.orEmpty().lowercase(java.util.Locale.ROOT)
            return when {
                value.contains("unreadable custom fields") -> UNREADABLE_CUSTOM_FIELDS
                value.contains("401") || value.contains("403") || value.contains("locked") ||
                    value.contains("authentication") || value.contains("session changed") -> AUTHENTICATION
                value.contains("conflict") || value.contains("revision") || value.contains("changed") ||
                    value.contains("409") || value.contains("412") -> CONFLICT
                value.contains("unsupported") || value.contains("incomplete") || value.contains("partial") -> UNSUPPORTED
                value.contains("decrypt") || value.contains("key") || value.contains("mac") ||
                    value.contains("cipherstring") -> DECRYPTION
                value.contains("timeout") || value.contains("connect") || value.contains("ioexception") ||
                    value.contains("unknownhost") || value.contains("network") -> NETWORK
                value.contains("attachment") -> ATTACHMENT
                else -> REJECTED
            }
        }
    }
}

data class BitwardenSyncIssue(
    val itemId: String,
    val kind: SyncIssueKind,
    val phase: SyncIssuePhase,
    val reason: SyncIssueReason,
    val title: String? = null,
    /** Mapping metadata only; never field values, ciphertext or key material. */
    val mappingRole: EntryFieldRole? = null,
    val mappingTarget: VaultWriteTarget? = null,
)

data class BitwardenSyncIssueReport(
    val startedAt: Long,
    val running: Boolean,
    val items: List<BitwardenSyncIssue> = emptyList(),
    val accountFailure: SyncIssueReason? = null,
)

/** Latest attempt only, in memory. Lock/logout revokes writers as well as removing visible titles. */
class BitwardenSyncIssues {
    private val state = MutableStateFlow<Map<Long, BitwardenSyncIssueReport>>(emptyMap())
    val reports: StateFlow<Map<Long, BitwardenSyncIssueReport>> = state.asStateFlow()
    private val sessions = mutableMapOf<Long, Session>()

    @Synchronized fun begin(vaultId: Long, now: Long = System.currentTimeMillis(),
        isCurrent: () -> Boolean = { true }): Session {
        val session = Session(this, vaultId, isCurrent)
        if (!isCurrent()) return session
        sessions[vaultId] = session
        state.value = state.value + (vaultId to BitwardenSyncIssueReport(now, running = true))
        return session
    }

    @Synchronized fun clear(vaultId: Long) {
        sessions.remove(vaultId)
        state.value = state.value - vaultId
    }

    @Synchronized fun clearAll() {
        sessions.clear()
        state.value = emptyMap()
    }

    /**
     * Safe consumer for write-mapping degradations. The current sync session owns the
     * report, so lock/logout and stale attempts revoke late records exactly like other
     * issues. Only the mapping record's id/title/role/target are retained.
     */
    @Synchronized fun recordDegradation(vaultId: Long, phase: SyncIssuePhase, record: MappingDegradation) {
        val session = sessions[vaultId] ?: return
        if (!session.isCurrent()) return
        session.record(
            itemId = "entry-mapping:${record.target}:${record.entryId}",
            kind = if (record.role == EntryFieldRole.ATTACHMENT) SyncIssueKind.ATTACHMENT else SyncIssueKind.CIPHER,
            phase = phase,
            reason = SyncIssueReason.UNSUPPORTED,
            title = record.entryTitle,
            mappingRole = record.role,
            mappingTarget = record.target,
        )
    }

    @Synchronized private fun record(session: Session, issue: BitwardenSyncIssue) {
        if (sessions[session.vaultId] !== session || !session.isCurrent()) return
        val previous = state.value[session.vaultId] ?: return
        if (!previous.running) return
        val items = previous.items.filterNot {
            it.itemId == issue.itemId && it.kind == issue.kind && it.phase == issue.phase &&
                it.mappingRole == issue.mappingRole && it.mappingTarget == issue.mappingTarget
        } + issue
        state.value = state.value + (session.vaultId to previous.copy(items = items))
    }

    @Synchronized private fun finish(session: Session, reason: SyncIssueReason?) {
        if (sessions[session.vaultId] !== session || !session.isCurrent()) return
        val previous = state.value[session.vaultId] ?: return
        state.value = state.value + (session.vaultId to previous.copy(running = false, accountFailure = reason))
        sessions.remove(session.vaultId)
    }

    class Session internal constructor(private val owner: BitwardenSyncIssues, internal val vaultId: Long,
        internal val isCurrent: () -> Boolean) {
        fun record(itemId: String, kind: SyncIssueKind, phase: SyncIssuePhase, reason: SyncIssueReason,
            title: String? = null, mappingRole: EntryFieldRole? = null, mappingTarget: VaultWriteTarget? = null) {
            // Plain identifiers/titles are only for the unlocked UI, never persisted or logged.
            owner.record(this, BitwardenSyncIssue(itemId.take(256), kind, phase, reason,
                title?.filterNot { it.isISOControl() }?.take(200)?.takeIf { it.isNotBlank() },
                mappingRole, mappingTarget))
        }
        fun finish(reason: SyncIssueReason? = null) = owner.finish(this, reason)
    }
}
