package takagi.ru.monica.data

import androidx.room.withTransaction
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager

internal const val LOGIN_TIMELINE = "LOGIN_TIMELINE_V2"

/** Only metadata is observed. Open the encrypted change for the selected event on demand. */
data class LoginTimelineRow(
    val id: Long,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val bitwardenId: Long?,
    val loginType: String = "PASSWORD",
)

data class LoginTimelineChange(val id: Long, val itemId: Long, val operation: String, val timestamp: Long)

internal class NoteRevision(
    val log: OperationLog,
    val before: String,
    val after: String,
    val current: String,
    val updatedAt: Long,
    val title: String,
    val deleted: Boolean,
)

internal class TimelineAccess {
    private val session = SessionManager.lockGeneration.value
    private val keys = SecurityManager.dataReadGeneration.value

    fun verify() {
        check(SessionManager.isUnlocked.value && session == SessionManager.lockGeneration.value &&
            keys == SecurityManager.dataReadGeneration.value)
    }
}

internal fun PasswordEntry.isTimelineLogin() = isLocalOnlyEntry() && (loginType == "PASSWORD" || loginType == "SSO") &&
    keepassEntryUuid == null && mdbxNativeRef == null && bitwardenCipherId == null

internal class LoginTimeline(private val database: PasswordDatabase, private val security: () -> SecurityManager) {
    private val logs get() = database.operationLogDao()
    private val entries get() = database.rawPasswordEntryDao()

    // Called inside the same Room transaction as the edit. Never journal a projection or a key rotation.
    suspend fun record(old: PasswordEntry, new: PasswordEntry) {
        if (!old.isTimelineLogin() || !new.isTimelineLogin() || old.createdAt != new.createdAt) return
        if (old.isDeleted != new.isDeleted) {
            append(new, if (new.isDeleted) "DELETE" else "UNDELETE")
        }
        if (old.isDeleted || new.isDeleted) return
        when {
            old.notes != new.notes -> append(new, "NOTE", old.notes)
            old.title != new.title || old.username != new.username || old.website != new.website ||
                old.email != new.email || old.phone != new.phone -> append(new, "EDIT")
        }
    }

    private suspend fun append(entry: PasswordEntry, operation: String, before: String? = null) {
        val log = OperationLog(itemType = LOGIN_TIMELINE, itemId = entry.id, itemTitle = "", operationType = operation)
        val encrypted = if (before == null) "" else {
            val payload = JSONObject()
                .put("owner", entry.id).put("created", entry.createdAt.time)
                .put("operation", operation).put("time", log.timestamp)
                .put("before", before).put("after", entry.notes)
            security().encryptData(payload.toString())
        }
        logs.insert(log.copy(changesJson = encrypted))
    }

    suspend fun read(logId: Long, entryId: Long, access: TimelineAccess): NoteRevision = withContext(Dispatchers.IO) {
        database.withTransaction {
            access.verify()
            val entry = checkNotNull(entries.getPasswordEntryById(entryId))
            revision(logId, entry).also { access.verify() }
        }
    }

    private suspend fun revision(logId: Long, entry: PasswordEntry): NoteRevision {
        val log = checkNotNull(logs.getLogById(logId))
        check(entry.isTimelineLogin() && log.itemType == LOGIN_TIMELINE && log.itemId == entry.id)
        check(log.operationType == "NOTE" || log.operationType == "RESTORE")
        val manager = security()
        check(manager.looksLikeMonicaCiphertext(log.changesJson))
        val body = JSONObject(manager.decryptData(log.changesJson))
        check(body.getLong("owner") == entry.id && body.getLong("created") == entry.createdAt.time)
        check(body.getString("operation") == log.operationType && body.getLong("time") == log.timestamp)
        return NoteRevision(log, body.getString("before"), body.getString("after"), entry.notes,
            entry.updatedAt.time, entry.title, entry.isDeleted)
    }

    suspend fun restore(expected: NoteRevision, access: TimelineAccess) = withContext(Dispatchers.IO) {
        database.withTransaction {
            access.verify()
            val entry = checkNotNull(entries.getPasswordEntryById(expected.log.itemId))
            check(!entry.isDeleted && !expected.deleted && entry.title == expected.title)
            check(entry.updatedAt.time == expected.updatedAt && entry.notes == expected.current)
            val verified = revision(expected.log.id, entry)
            check(verified.log == expected.log && verified.before == expected.before && verified.before != entry.notes)
            val restored = entry.copy(notes = verified.before, updatedAt = Date())
            entries.updatePasswordEntry(restored)
            append(restored, "RESTORE", entry.notes)
            currentCoroutineContext().ensureActive()
            access.verify()
        }
    }
}
