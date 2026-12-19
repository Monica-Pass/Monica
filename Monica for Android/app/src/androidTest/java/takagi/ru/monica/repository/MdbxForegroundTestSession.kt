package takagi.ru.monica.repository

import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import takagi.ru.monica.MainActivity
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SessionManager

internal fun runMdbxForegroundTest(block: suspend () -> Unit) = runBlocking {
    withMdbxForegroundTestSession(block)
}

/** Native editor operations in these tests have the same foreground/unlock requirements as the UI. */
internal suspend fun <T> withMdbxForegroundTestSession(block: suspend () -> T): T {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val wasUnlocked = SessionManager.isUnlocked.value
    val activity = ActivityScenario.launch(MainActivity::class.java)
    try {
        check(Mdbx2NativeReadSessions.isForeground)
        if (!SessionManager.isUnlocked.value) {
            val security = (SecureStorageStartup.prepareForEntry(context) as SecureStartupResult.Ready).manager
            if (security.isMasterPasswordSet()) {
                val password = requireNotNull(InstrumentationRegistry.getArguments().getString("syntheticMasterPassword")) {
                    "Supply the password of the isolated test profile"
                }
                check(security.unlockVaultWithPassword(password))
            }
            SessionManager.attachAppContext(context)
            SessionManager.markUnlocked()
        }
        return block()
    } finally {
        if (!wasUnlocked) SessionManager.markLocked()
        activity.close()
    }
}
