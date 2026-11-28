package takagi.ru.monica.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.BackupFile
import takagi.ru.monica.utils.WebDavHelper
import java.util.Date

class BackupRestoreFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val requests = mutableListOf<Triple<String?, Boolean, Boolean?>>()
    private var visible by mutableStateOf(true)
    @Before fun unlock() = runBlocking {
        check(context.packageName.contains("folderbackup"))
        withContext(Dispatchers.IO) {
            val security = SecurityManager(context)
            if (!security.isMasterPasswordSet()) assertTrue(security.setMasterPassword("Synthetic local master 332!"))
            assertTrue(security.unlockVaultWithPassword("Synthetic local master 332!"))
            SessionManager.markUnlocked()
        }
    }
    private fun show() {
        val db = PasswordDatabase.getDatabase(context)
        compose.setContent { MonicaTheme {
            if (visible) BackupRestoreDialogs(BackupFile("synthetic.enc.zip", "synthetic", 100, Date(0)),
                readBackup = { password, overwrite, config ->
                    requests += Triple(password, overwrite, config)
                    Result.failure(WebDavHelper.PasswordRequiredException("Synthetic password required"))
                },
                passwordRepository = PasswordRepository(db.passwordEntryDao()),
                secureItemRepository = SecureItemRepository(db.secureItemDao()),
                onRestoreSuccess = {}, onDismiss = { visible = false }, onBusyChanged = {})
        } }
    }
    @Test fun replacementChoiceSurvivesPasswordPromptAndCancelDoesNotReadAgain() {
        show()
        compose.onNodeWithTag("cloud_backup_restore_mode_1").performScrollTo().performClick()
        compose.onNodeWithTag("cloud_backup_primary").performClick()
        compose.waitUntil { requests.size == 1 }
        assertEquals(Triple<String?, Boolean, Boolean?>(null, true, null), requests.single())
        compose.onNode(hasSetTextAction()).performTextInput("Synthetic archive password")
        compose.onNodeWithText(context.getString(R.string.confirm)).performClick()
        compose.waitUntil { requests.size == 2 }
        assertEquals(Triple<String?, Boolean, Boolean?>("Synthetic archive password", true, null), requests.last())
        compose.onNodeWithText(context.getString(R.string.cancel)).performClick()
        compose.waitUntil { !visible }
        assertEquals(2, requests.size)
    }
    @Test fun lockRemovesPasswordPromptAndNoFurtherReadOccurs() {
        show()
        compose.onNodeWithTag("cloud_backup_primary").performClick()
        compose.waitUntil { requests.size == 1 }
        compose.onNode(hasSetTextAction()).performTextInput("Synthetic secret")
        compose.runOnIdle { SessionManager.markLocked() }
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithTag("cloud_backup_restore_mode_0").assertDoesNotExist()
        assertEquals(1, requests.size)
    }
}
