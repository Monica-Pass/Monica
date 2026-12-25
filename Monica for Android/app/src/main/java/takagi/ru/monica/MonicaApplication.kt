package takagi.ru.monica

import takagi.ru.monica.webdav.WebDavGateway
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import android.app.Application
import android.content.Context
import android.os.PowerManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.data.AppLauncherIcon
import takagi.ru.monica.data.AppLauncherLabel
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.mdbx.MdbxDiagLogger
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import takagi.ru.monica.workers.MdbxAutoSyncWorker
import takagi.ru.monica.workers.MdbxExternalPublishWorker
import takagi.ru.monica.perf.MainThreadStallMonitor
import takagi.ru.monica.security.AppUpdateSecurityGuard
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.sync.AndroidSyncNetworkGate
import takagi.ru.monica.sync.SyncTaskRunner
import takagi.ru.monica.utils.AppLauncherIconManager
import takagi.ru.monica.utils.ChangeTriggeredBackupScheduler
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.webdav.WebDavBackoffState
import takagi.ru.monica.webdav.WebDavCertificateTrustStore
import takagi.ru.monica.workers.KeePassRemoteUploadWorker

/**
 * Monica 应用程序入口
 *
 * 安全关键的锁状态检查仍然在首帧前同步完成；与首帧无关的恢复、清理和诊断则延迟到启动安静期执行。
 */
class MonicaApplication : Application() {

    companion object {
        private const val TAG = "MonicaApplication"
        private const val POST_LAUNCH_DELAY_MS = 1_200L
        private const val HOUSEKEEPING_DELAY_MS = 2_500L
    }

    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        takagi.ru.monica.security.RuntimeDiagnostics.install()

        // Temporary backup plaintext must be cleaned even when secure startup cannot open the vault.
        startupScope.launch(Dispatchers.IO) {
            try {
                takagi.ru.monica.utils.BackupTemporaryFiles.cleanOrphans(cacheDir)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "Backup temporary cleanup failed: ${error.javaClass.simpleName}")
            }
        }

        // Historical exit lookup is independent of vault locks and never runs on the UI thread.
        startupScope.launch(Dispatchers.IO) {
            delay(POST_LAUNCH_DELAY_MS)
            takagi.ru.monica.security.RuntimeDiagnostics.reportPreviousExits(this@MonicaApplication)
        }

        SessionManager.attachAppContext(this)
        takagi.ru.monica.autofill_ng.auth.AutofillSessionGrants.initialize(this)

        // Security invariant: an app update must invalidate the previous runtime
        // session before any activity is allowed to restore it. Keep this sync.
        AppUpdateSecurityGuard.enforceLockIfAppUpdated(
            context = this,
            reason = "application_on_create"
        )

        SyncTaskRunner.installNetworkGate(AndroidSyncNetworkGate(this))
        takagi.ru.monica.lansync.DeviceSyncService.install(this)

        // Logger initialization no longer performs file writes on this thread.
        MdbxDiagLogger.initialize(this)
        WebDavBackoffState.attachPersistence(this)
        WebDavCertificateTrustStore.attach(this)
        WebDavGateway.attach(this)

        startMdbxAutoSyncRecovery()
        schedulePostLaunchMaintenance()
        takagi.ru.monica.security.RuntimeDiagnostics.applicationReady()
    }

    /**
     * Work that is important for eventual consistency or diagnostics but is not
     * required to draw or authenticate the first screen. Delaying it avoids
     * competing with class loading, Compose startup and database initialization.
     */
    private fun schedulePostLaunchMaintenance() {
        startupScope.launch {
            delay(POST_LAUNCH_DELAY_MS)
            MainThreadStallMonitor.start()
            takagi.ru.monica.security.SecureStorageStartup.awaitReadyForMaintenance(this@MonicaApplication)
            takagi.ru.monica.security.ServerTransport.migrate(this@MonicaApplication)
            scheduleKeePassRemoteUploadRecovery()
            syncLauncherEntryPointsWithSettings()
            startChangeTriggeredBackupObserver()
            takagi.ru.monica.backup.FolderBackupScheduler.start(this@MonicaApplication)
        }

        startupScope.launch(Dispatchers.IO) {
            delay(HOUSEKEEPING_DELAY_MS)
            takagi.ru.monica.security.SecureStorageStartup.awaitReadyForMaintenance(this@MonicaApplication)
            runAttachmentHousekeeping()
        }
    }

    /**
     * 注册「改动后自动同步」的表失效监听。
     *
     * 放在启动安静期而不是 [onCreate]：注册会触碰数据库实例，且首帧不依赖它。
     * 观察者常驻，开关状态在回调里读取，用户改设置后无需重启。
     */
    private fun startChangeTriggeredBackupObserver() {
        if (!takagi.ru.monica.security.SecureStorageStartup.readyForMaintenance) return
        runCatching {
            ChangeTriggeredBackupScheduler(this).start()
        }.onFailure { error ->
            Log.w(TAG, "Failed to start change-triggered backup observer", error)
        }
    }

    private fun startMdbxAutoSyncRecovery() {
        startupScope.launch(Dispatchers.Main) {
            androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                // Process STARTED may precede MainActivity.onStart, or stay active across
                // a short stop. Replay pending edits once both the UI and unlock are ready.
                combine(
                    SessionManager.isUnlocked, SessionManager.lockGeneration, Mdbx2NativeReadSessions.foregroundSession
                ) { unlocked, lock, foreground ->
                    if (unlocked && foreground != null) lock to foreground else null
                }.distinctUntilChanged().collectLatest { session ->
                    if (session == null) return@collectLatest
                    takagi.ru.monica.security.SecureStorageStartup.awaitReadyForMaintenance(this@MonicaApplication)
                    var firstPass = true
                    while (true) {
                        try {
                            withContext(Dispatchers.IO) {
                                val dao = PasswordDatabase.getDatabase(this@MonicaApplication).localMdbxDatabaseDao()
                                for (row in dao.getAvailableDatabasesSnapshot()) {
                                    if (!SessionManager.isUnlocked.value ||
                                        SessionManager.lockGeneration.value != session.first ||
                                        Mdbx2NativeReadSessions.foregroundSession.value != session.second
                                    ) break
                                    if (MdbxAutoSyncWorker.eligible(row)) {
                                        MdbxAutoSyncWorker.recover(this@MonicaApplication, row, visible = firstPass)
                                    } else if (MdbxExternalPublishWorker.eligible(row)) {
                                        MdbxExternalPublishWorker.enqueue(this@MonicaApplication, row.id)
                                    }
                                }
                            }
                            firstPass = false
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            Log.w(TAG, "MDBX recovery deferred: " + error.javaClass.simpleName)
                        }
                        delay(60_000L)
                    }
                }
            }
        }
    }

    private fun scheduleKeePassRemoteUploadRecovery() {
        if (!takagi.ru.monica.security.SecureStorageStartup.readyForMaintenance) return
        startupScope.launch(Dispatchers.IO) {
            combine(SessionManager.isUnlocked, SessionManager.lockGeneration) { unlocked, generation ->
                generation.takeIf { unlocked }
            }.distinctUntilChanged().collectLatest { generation ->
                if (generation == null) return@collectLatest
                try {
                    KeePassRemoteUploadWorker.enqueueIfPending(this@MonicaApplication)
                } catch (error: Exception) {
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    Log.w(TAG, "Failed to schedule KeePass remote upload recovery", error)
                }
            }
        }
    }

    /**
     * 附件子系统维护：扫描并删除 Room 已不再引用的密文孤儿文件。
     */
    private suspend fun runAttachmentHousekeeping() = withContext(Dispatchers.IO) {
        if (!takagi.ru.monica.security.SecureStorageStartup.readyForMaintenance) return@withContext
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (powerManager.isPowerSaveMode) {
            Log.d(TAG, "Attachment housekeeping deferred while battery saver is active")
            return@withContext
        }
        runCatching {
            val facade = AttachmentContainer.facade(this@MonicaApplication)
            facade.purgeOrphanedLocalBlobs()
        }.onFailure { Log.w(TAG, "Attachment housekeeping failed", it) }
    }

    private suspend fun syncLauncherEntryPointsWithSettings() = withContext(Dispatchers.IO) {
        runCatching {
            val settings = SettingsManager(this@MonicaApplication).settingsFlow.first()
            AppLauncherIconManager.repairLaunchEntryPointsAfterUpgrade(
                this@MonicaApplication,
                settings.appLauncherIcon,
                settings.appLauncherLabel
            )
        }.onFailure { error ->
            Log.w(TAG, "Failed to sync launcher entry points with settings", error)
            runCatching {
                AppLauncherIconManager.repairLaunchEntryPointsAfterUpgrade(
                    this@MonicaApplication,
                    AppLauncherIcon.MODERN,
                    AppLauncherLabel.MONICA_PASS
                )
            }.onFailure { fallbackError ->
                Log.w(TAG, "Failed to apply fallback launcher entry points", fallbackError)
            }
        }
    }
}
