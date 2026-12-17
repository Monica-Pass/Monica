package takagi.ru.monica.backup

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.ChangeTriggeredBackupScheduler
import takagi.ru.monica.utils.IncompleteBackupException

/** Only an opaque plan ID and scheduling state leave protected storage. */
internal object GoogleBackupScheduler {
    private const val WORK = "google_drive_backup_pending"
    private val lock = Any()
    private var observedPlan: String? = null
    private var observedTables = emptySet<String>()
    private val updates = MutableStateFlow(0L)
    val published = updates.asStateFlow()
    private val attention = MutableStateFlow<String?>(null)
    val needsAttention = attention.asStateFlow()
    private fun prefs(context: Context) = context.getSharedPreferences("google_drive_schedule", Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).contains("plan")
    fun revision(context: Context) = prefs(context).getLong("revision", 0)

    fun refreshAttention(context: Context) = synchronized(lock) {
        val p = prefs(context)
        attention.value = p.getString("plan", null)?.takeIf { p.contains("incompleteAt") }
    }

    private fun track(plan: GoogleBackupPlan) {
        observedPlan = plan.id
        val options = plan.options
        observedTables = buildSet {
            if (options.includePasswords) addAll(listOf("custom_fields", "password_history_entries"))
            if (options.includePasswords || options.shouldIncludeTrash()) add("password_entries")
            if (options.driveItemTypes().isNotEmpty() || options.shouldIncludeTrash()) add("secure_items")
            if ("password_entries" in this || "secure_items" in this) add("attachments")
            if (options.includePasskeys) add("passkeys")
            if (options.includeAuthenticators) add("steam_accounts")
            if (options.includeLocalKeePass) add("local_keepass_databases")
            add("categories")
        }
    }

    fun configure(context: Context, plan: GoogleBackupPlan) {
        val app = context.applicationContext
        synchronized(lock) {
            val p = prefs(app)
            val edit = p.edit().clear()
            if (plan.automatic) {
                track(plan)
                edit.putString("plan", plan.id).putBoolean("changes", plan.afterChanges)
                    .putLong("last", p.getLong("last", 0)).putLong("revision", 1)
                    .putLong("changed", System.currentTimeMillis())
            }
            check(edit.commit())
            attention.value = null
        }
        if (plan.automatic) {
            FolderBackupScheduler.observe(app)
            enqueue(app, ExistingWorkPolicy.REPLACE)
        } else WorkManager.getInstance(app).cancelUniqueWork(WORK)
    }

    fun changed(context: Context, tables: Set<String>) {
        if (!enabled(context) || ChangeTriggeredBackupScheduler.isSuppressed()) return
        synchronized(lock) {
            val p = prefs(context)
            if (!p.getBoolean("changes", false) || tables.isEmpty()) return
            if (observedPlan == p.getString("plan", null) && tables.none { it in observedTables }) return
            p.edit().putLong("revision", revision(context) + 1)
                .putLong("changed", System.currentTimeMillis()).apply()
        }
        // The shared foreground observer checks pending work every minute, coalescing bulk writes.
    }

    fun completed(context: Context, planId: String, revision: Long, automatic: Boolean = true) = synchronized(lock) {
        val p = prefs(context)
        if (p.getString("plan", null) == planId) {
            check(p.edit().putLong("last", System.currentTimeMillis()).putLong("completed", revision)
                .remove("incompleteAt").remove("incompleteRevision").commit())
            attention.value = null
            if (automatic) updates.value++
        }
    }

    internal fun dueDelay(context: Context, now: Long = System.currentTimeMillis()): Long? = synchronized(lock) {
        val p = prefs(context)
        if (!enabled(context)) return@synchronized null
        // The foreground observer rechecks every minute. Don't hold a delayed KEEP job
        // that would also delay a new edit, or repeatedly rebuild a known incomplete ZIP.
        if (p.getLong("incompleteRevision", -1) == revision(context) &&
            now - p.getLong("incompleteAt", 0) in 0L until FolderBackupPolicy.PERIOD_MS) return@synchronized null
        val last = p.getLong("last", 0).coerceAtMost(now)
        val pending = revision(context) > p.getLong("completed", 0)
        if (!pending && now - last < FolderBackupPolicy.PERIOD_MS) return@synchronized null
        FolderBackupPolicy.delayMillis(now, p.getLong("changed", 0).coerceAtMost(now), last)
    }

    // Called on unlock, foreground entry and each foreground minute. Never wake a locked vault to export it.
    fun enqueue(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP) = synchronized(lock) {
        val id = prefs(context).getString("plan", null) ?: return@synchronized
        if (observedPlan != id && SecureStorageStartup.readyForMaintenance && SessionManager.isUnlocked.value) {
            val settings = GoogleBackupSettings(context)
            val location = settings.read() ?: return@synchronized
            val plan = settings.plan(location.account)
            if (!plan.automatic || plan.id != id) return@synchronized
            track(plan)
        }
        val delay = dueDelay(context) ?: return@synchronized
        val request = OneTimeWorkRequestBuilder<GoogleBackupWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf("plan" to id))
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, policy, request)
    }

    suspend fun runIfDue(context: Context, id: String, create: suspend (GoogleBackupLocation, GoogleBackupPlan) -> Unit) {
        if (id != prefs(context).getString("plan", null) || dueDelay(context) != 0L ||
            ChangeTriggeredBackupScheduler.isSuppressed() || !SecureStorageStartup.readyForMaintenance) return
        val generation = SessionManager.lockGeneration.value
        val epoch = FolderBackupRunner.foregroundEpoch.get()
        if (!FolderBackupRunner.authorized(generation)) return
        val settings = GoogleBackupSettings(context)
        val location = settings.read() ?: return
        val plan = settings.plan(location.account)
        if (!plan.automatic || plan.id != id || !plan.options.hasAnyEnabled() ||
            !FolderBackupRunner.authorized(generation) || epoch != FolderBackupRunner.foregroundEpoch.get()) return
        val attemptedRevision = revision(context)
        try {
            create(location, plan)
        } catch (error: IncompleteBackupException) {
            synchronized(lock) {
                val p = prefs(context)
                if (p.getString("plan", null) == id) {
                    p.edit().putLong("incompleteAt", System.currentTimeMillis())
                        .putLong("incompleteRevision", attemptedRevision).apply()
                    attention.value = id
                }
            }
            throw error
        }
    }
}

internal class GoogleBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val id = inputData.getString("plan") ?: return@withContext Result.failure()
        try {
            GoogleBackupScheduler.runIfDue(applicationContext, id) { location, plan ->
                val db = PasswordDatabase.getDatabase(applicationContext)
                GoogleDriveBackup(applicationContext, location).create(
                    PasswordRepository(db.passwordEntryDao()), SecureItemRepository(db.secureItemDao()),
                    plan.options, automaticPlan = plan)
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            currentCoroutineContext().ensureActive()
            Result.success() // A session change defers this revision until the next unlock.
        } catch (error: IncompleteBackupException) {
            android.util.Log.w("GoogleBackup", "Incomplete archive: failed=${error.report.failedItems.size}, " +
                "passkeys=${error.report.successItems.passkeys}/${error.report.totalItems.passkeys}, dataComplete=${error.report.dataComplete}")
            Result.failure()
        } catch (error: Exception) {
            android.util.Log.w("GoogleBackup", "Backup deferred: ${error.javaClass.simpleName}")
            Result.retry()
        }
    }
}
