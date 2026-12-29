package takagi.ru.monica.utils

import android.content.Context
import android.provider.Settings
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** A short-lived capability check, never a file validator or permission to write a particular vault. */
internal class DriveWriteProbeCache(private val file: File, private val scope: String) {
    // Bind the original monotonic timestamp to the scope. A partial write or corrupt timestamp is a miss.
    private fun record(verifiedAt: Long): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$scope:$verifiedAt".toByteArray())
        return "$verifiedAt:" + digest.joinToString("") { "%02x".format(it) }
    }

    fun read(): Long? = runCatching {
        if (file.length() !in 66L..85L) return null
        val text = file.readText()
        val timestamp = text.substringBefore(':').toLongOrNull() ?: return null
        timestamp.takeIf { text == record(it) }
    }.getOrNull()

    fun remember(verifiedAt: Long) {
        // The probe has already succeeded. Cache eviction or a failed cache write only costs a future probe.
        runCatching { writeBackupAtomically(file) { it.write(record(verifiedAt).toByteArray()) } }
    }

    companion object {
        private val lifetime = TimeUnit.HOURS.toMillis(1)

        fun fresh(verifiedAt: Long, now: Long) = verifiedAt >= 0 && now - verifiedAt in 0L until lifetime

        fun forDrive(context: Context, account: String): DriveWriteProbeCache? = runCatching {
            val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
            val updated = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
            if (boot < 0 || updated <= 0) return null
            DriveWriteProbeCache(File(context.cacheDir, "drive-v2-write-check"), "drive-v2-media:$boot:$updated:$account")
        }.getOrNull()
    }
}
