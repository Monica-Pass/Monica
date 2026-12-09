package takagi.ru.monica.update

import android.content.Context
import android.content.SharedPreferences
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import takagi.ru.monica.BuildConfig

/** Non-sensitive update preferences; no account, vault or credential state is stored here. */
class UpdatePreferences(
    context: Context,
    private val installedBuild: String = "${BuildConfig.VERSION_NAME}:${BuildConfig.VERSION_CODE}",
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val appContext = context.applicationContext

    // Lazy access keeps disk-backed preference initialization off the composition thread.
    private fun preferences(): SharedPreferences = appContext.getSharedPreferences("app_updates", Context.MODE_PRIVATE)

    suspend fun read(): UpdatePreferencesState = mutex.withLock {
        withContext(Dispatchers.IO) {
            val preferences = preferences()
            val lastAttempt = preferences.getLong(LAST_ATTEMPT, 0L)
            UpdatePreferencesState(
                autoCheckEnabled = preferences.getBoolean(AUTO_CHECK, true),
                lastAttemptAtMillis = lastAttempt,
                skippedReleaseIdentity = preferences.getString(SKIPPED_RELEASE, null),
                lastCheck = readSummary(preferences, lastAttempt),
            )
        }
    }

    suspend fun setAutoCheckEnabled(enabled: Boolean) = edit { putBoolean(AUTO_CHECK, enabled) }
    suspend fun recordAttempt(nowMillis: Long) = edit { putLong(LAST_ATTEMPT, nowMillis) }

    private fun readSummary(prefs: SharedPreferences, lastAttempt: Long): UpdateCheckSummary {
        if (lastAttempt <= 0 || now() - lastAttempt !in 0L until AppUpdatePolicy.CHECK_INTERVAL_MILLIS ||
            prefs.getLong(SUMMARY_AT, 0L) != lastAttempt || prefs.getString(SUMMARY_BUILD, null) != installedBuild
        ) return UpdateCheckSummary.Unchecked
        return when (val value = prefs.getString(SUMMARY_VALUE, null)) {
            "current" -> UpdateCheckSummary.Current
            "failed" -> UpdateCheckSummary.Failed
            null -> UpdateCheckSummary.Unchecked
            else -> if (value.length in 1..128 && value.first() in '0'..'9') UpdateCheckSummary.Available(value)
                    else UpdateCheckSummary.Unchecked
        }
    }

    suspend fun recordSummary(attempt: Long, summary: UpdateCheckSummary) {
        val value = when (summary) {
            UpdateCheckSummary.Unchecked -> return
            UpdateCheckSummary.Current -> "current"
            UpdateCheckSummary.Failed -> "failed"
            is UpdateCheckSummary.Available -> summary.version
        }
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val prefs = preferences()
                if (prefs.getLong(LAST_ATTEMPT, 0L) == attempt) {
                    prefs.edit().putLong(SUMMARY_AT, attempt).putString(SUMMARY_BUILD, installedBuild)
                        .putString(SUMMARY_VALUE, value).apply()
                }
            }
        }
    }
    suspend fun skipRelease(identity: String) {
        require(identity.isNotBlank() && identity.length <= 256) { "Invalid release identity" }
        edit { putString(SKIPPED_RELEASE, identity) }
    }
    suspend fun clearSkippedRelease() = edit { remove(SKIPPED_RELEASE) }

    private suspend fun edit(change: SharedPreferences.Editor.() -> Unit): Unit = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!preferences().edit().apply(change).commit()) throw IOException("Unable to save update preferences")
        }
    }

    private companion object {
        val mutex = Mutex()
        const val AUTO_CHECK = "auto_check_enabled"
        const val LAST_ATTEMPT = "last_attempt_at_millis"
        const val SKIPPED_RELEASE = "skipped_release_identity"
        const val SUMMARY_AT = "summary_attempt"
        const val SUMMARY_BUILD = "summary_build"
        const val SUMMARY_VALUE = "summary_value"
    }
}
