package takagi.ru.monica.utils

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.security.SecurityManager

internal fun matchesAdvancedDriveRevision(
    previous: String?, current: String?, baseHash: String?, currentHash: String?,
): Boolean {
    if (baseHash?.length != 64 || baseHash != currentHash) return false
    val original = previous?.toLongOrNull() ?: return false
    val latest = current?.toLongOrNull() ?: return false
    return original >= 0 && latest > original
}

internal class DriveOpenSession {
    private val foreground = Mdbx2NativeReadSessions.foregroundSession.value
    private val generation = SessionManager.lockGeneration.value
    private val dataGeneration = SecurityManager.dataReadGeneration.value

    fun current() = foreground != null && foreground == Mdbx2NativeReadSessions.foregroundSession.value &&
        generation == SessionManager.lockGeneration.value && dataGeneration == SecurityManager.dataReadGeneration.value &&
        SessionManager.isUnlocked.value && !SessionManager.isSessionExpiredForForegroundWork()
}

/** The picker owns one bounded ciphertext transfer until the user submits the form. */
internal class DriveSelectionDownload(private val context: Context, private val scope: CoroutineScope) {
    private class Selection(val account: String, val id: String, val transfer: Deferred<DriveCiphertext?>)
    private var selected: Selection? = null

    @Synchronized
    fun start(account: String, entry: FileSourceEntry, syncFolderHint: String? = null): AutoCloseable {
        selected?.transfer?.cancel()
        selected = null
        val id = entry.id
        val size = entry.sizeBytes
        val version = entry.versionToken
        val session = DriveOpenSession()
        if (!session.current() || entry.isDirectory || id.isNullOrBlank() ||
            version.isNullOrBlank() || size == null || size !in 1L..8_388_608L) return AutoCloseable {}
        val transfer = scope.async(Dispatchers.IO) {
            try {
                val bytes = GoogleDriveFiles(context, account).selectedBytes(id, size.toInt()) ?: return@async null
                DriveCiphertext(id, version, bytes, entry.sha256Checksum, syncFolderHint, session::current)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A picker can outlive an authorization. The normal open checks it again.
                null
            }
        }
        val current = Selection(account, id, transfer)
        selected = current
        return AutoCloseable {
            synchronized(this) {
                if (selected === current) {
                    selected = null
                    transfer.cancel()
                }
            }
        }
    }

    @Synchronized
    fun claim(account: String, id: String): Deferred<DriveCiphertext?>? {
        val current = selected ?: return null
        if (current.account != account || current.id != id) return null
        selected = null
        return current.transfer
    }
}

/** Always compare against a fresh post-download observation, never just the picker row. */
internal class DriveCiphertext(
    private val id: String,
    private val version: String,
    private val bytes: ByteArray,
    private val listedHash: String? = null,
    val syncFolderHint: String? = null,
    private val sessionCurrent: () -> Boolean,
) {
    // Only speculative parsing may use this. Registration still requires a fresh Drive stat.
    fun listedBytes(currentId: String): ByteArray? = verifiedBytes(currentId, version, bytes.size.toLong(), listedHash)

    // A new Drive version may change only metadata. Bind to the fresh version and its
    // conditional-write validator only when both observations identify these exact bytes.
    fun verifiedKdbxBytes(current: FileSourceStat): ByteArray? {
        if (current.isDirectory || current.remoteId != id || current.sizeBytes != bytes.size.toLong()) return null
        if (current.versionToken != version &&
            !matchesAdvancedDriveRevision(version, current.versionToken, listedHash, current.sha256Checksum)) return null
        return verifiedBytes(current.remoteId, version, current.sizeBytes, current.sha256Checksum)
    }

    fun verifiedBytes(currentId: String?, currentVersion: String?, size: Long?, sha256: String?): ByteArray? {
        check(sessionCurrent()) { "Drive selection expired" }
        return bytes.takeIf { id == currentId && version == currentVersion && size == it.size.toLong() &&
            sha256 != null && GoogleDriveKeePassSupport.sha256Hex(it) == sha256 }
    }
}
