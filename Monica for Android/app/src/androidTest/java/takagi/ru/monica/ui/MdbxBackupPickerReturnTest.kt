package takagi.ru.monica.ui

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.screens.MdbxBackupPickerRequest

class MdbxBackupPickerReturnTest {
    private class Owner : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private fun verify(mode: String) = runBlocking {
        withContext(Dispatchers.Main) {
            val wasUnlocked = SessionManager.isUnlocked.value
            val wasForeground = Mdbx2NativeReadSessions.isForeground
            val owner = Owner()
            val file = File.createTempFile("backup-picker-", ".mdbx",
                InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)
            try {
                SessionManager.markUnlocked()
                Mdbx2NativeReadSessions.updateForeground(true)
                owner.registry.currentState = Lifecycle.State.RESUMED
                val request = MdbxBackupPickerRequest(LocalMdbxDatabase(name = "Synthetic", filePath = file.path))
                owner.registry.currentState = Lifecycle.State.CREATED
                Mdbx2NativeReadSessions.updateForeground(false)
                // ActivityResultRegistry delivers inside super.onStart, before MainActivity restores foreground.
                val result = async(start = CoroutineStart.UNDISPATCHED) { runCatching { request.resume(owner.lifecycle).invoke() } }
                assertFalse(result.isCompleted)
                owner.registry.currentState = Lifecycle.State.STARTED
                yield()
                assertFalse(result.isCompleted)
                if (mode == "destroy") {
                    owner.registry.currentState = Lifecycle.State.DESTROYED
                } else {
                    if (mode == "relock") { SessionManager.markLocked(); SessionManager.markUnlocked() }
                    Mdbx2NativeReadSessions.updateForeground(true)
                    owner.registry.currentState = Lifecycle.State.RESUMED
                }
                val completed = result.await()
                assertEquals(mode == "resume", completed.isSuccess)
            } finally {
                owner.registry.currentState = Lifecycle.State.DESTROYED
                if (wasUnlocked) SessionManager.markUnlocked() else SessionManager.markLocked()
                Mdbx2NativeReadSessions.updateForeground(wasForeground)
                file.delete()
            }
        }
    }

    @Test fun pickerResultWaitsForForegroundBeforeBackup() = verify("resume")
    @Test fun lockAndUnlockWhilePickerIsOpenRejectsOldRequest() = verify("relock")
    @Test fun destroyedActivityCannotResumeBackup() = verify("destroy")
}
