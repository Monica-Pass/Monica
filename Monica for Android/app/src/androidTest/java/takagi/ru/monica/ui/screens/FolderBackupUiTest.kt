package takagi.ru.monica.ui.screens

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.ui.platform.testTag
import takagi.ru.monica.backup.FolderBackupStore
import takagi.ru.monica.backup.SafBackupDestination
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.backup.FolderBackupRunner
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.MdbxSourceType
import takagi.ru.monica.data.MdbxEngineType
import takagi.ru.monica.data.MdbxSyncStatus
import takagi.ru.monica.localization.LocaleTestActivity
import takagi.ru.monica.repository.MdbxVaultDiagnostics
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.theme.MonicaTheme
import java.io.File
import java.util.Locale

class FolderBackupUiTest {
    @get:Rule val compose = createAndroidComposeRule<LocaleTestActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var backCalls = 0
    private var originalConfiguration: Configuration? = null

    @Before fun unlock() = runBlocking {
        check(context.packageName.contains("folderbackup"))
        withContext(Dispatchers.IO) {
            val security = SecurityManager(context)
            if (!security.isMasterPasswordSet()) assertTrue(security.setMasterPassword("Synthetic local master 332!"))
            assertTrue(security.unlockVaultWithPassword("Synthetic local master 332!"))
            SessionManager.markUnlocked()
            security.removeProtectedString("folder_backup_v1")
            FolderBackupRunner.foreground = true
        }
    }


    private fun show(tag: String, dark: Boolean, large: Boolean, picker: ActivityResultRegistryOwner? = null) {
        val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        compose.activityRule.scenario.onActivity { activity ->
            originalConfiguration = Configuration(activity.resources.configuration)
            @Suppress("DEPRECATION")
            activity.resources.updateConfiguration(config, activity.resources.displayMetrics)
        }
        val localized = context.createConfigurationContext(config)
        compose.setContent {
            val registryOwner = picker ?: checkNotNull(androidx.activity.compose.LocalActivityResultRegistryOwner.current)
            CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides registryOwner,
                LocalContext provides localized, LocalConfiguration provides config,
                LocalLayoutDirection provides if (tag == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(LocalDensity.current.density, if (large) 1.5f else 1f)) {
                MonicaTheme(darkTheme = dark) {
                    Box(Modifier.width(if (large) 320.dp else 390.dp).fillMaxHeight().testTag("folder_page_capture")) {
                        FolderBackupScreen({ backCalls++ },
                            takagi.ru.monica.repository.PasswordRepository(takagi.ru.monica.data.PasswordDatabase.getDatabase(context).passwordEntryDao()),
                            takagi.ru.monica.repository.SecureItemRepository(takagi.ru.monica.data.PasswordDatabase.getDatabase(context).secureItemDao()))
                    }
                }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("folder_backup_password").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun chineseSetupRequiresFolderAndConfirmationAndBackWorks() {
        show("zh-CN", false, false)
        capture("folder-setup-light.png")
        compose.onNodeWithContentDescription("帮助").performClick()
        compose.onNodeWithText("云端上传由文件提供器负责，读回校验不代表已上传云端。").assertExists()
        compose.onNodeWithText("关闭").performClick()
        compose.onAllNodesWithTag("cloud_backup_location").assertCountEquals(1)
        compose.onNodeWithTag("folder_backup_password").performScrollTo().performTextInput("Synthetic archive!")
        compose.onNodeWithTag("folder_backup_password_confirm").performScrollTo().performTextInput("wrong")
        compose.onNodeWithTag("cloud_backup_primary").assertIsNotEnabled()
        compose.onNodeWithText("两次输入的密码不一致。").assertExists()
        compose.onNodeWithTag("folder_backup_password_confirm").performTextReplacement("Synthetic archive!")
        compose.onNodeWithTag("cloud_backup_primary").assertIsNotEnabled() // No directory grant yet.
        compose.onNodeWithText("两次输入的密码不一致。").assertDoesNotExist()
        compose.onNodeWithTag("cloud_backup_back").performClick()
        assertEquals(1, backCalls)
    }

    @Test fun arabicLargeDarkSetupScrollsAndImmediatelyHidesOnLock() {
        show("ar", true, true)
        compose.onNodeWithTag("folder_backup_password_confirm").performScrollTo().assertIsDisplayed()
        capture("folder-backup-ar-large-dark.png")
        compose.runOnIdle { SessionManager.markLocked() }
        compose.onNodeWithTag("folder_backup_password").assertDoesNotExist()
        compose.onNodeWithTag("folder_backup_password_confirm").assertDoesNotExist()
    }

    @Test fun selectedDirectorySaveHistoryAndCancelledEditUseOneDestination() {
        val authority = InstrumentationRegistry.getInstrumentation().context.packageName + ".folder-backups"
        val tree = DocumentsContract.buildTreeDocumentUri(authority, "folder332")
        context.contentResolver.call(Uri.parse("content://$authority"), "fixture", null, Bundle().apply {
            putBoolean("reset", true); putString("target", context.packageName)
        })
        val registry = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                    check(contract is ActivityResultContracts.OpenDocumentTree)
                    dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(tree))
                }
            }
        }
        try {
            show("zh-CN", true, false, registry)
            compose.onNodeWithTag("cloud_backup_location").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Monica Folder Tests").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("文件提供器已写入并校验").assertDoesNotExist()
            compose.onNodeWithTag("folder_backup_password").performTextInput("Synthetic archive!")
            compose.onNodeWithTag("folder_backup_password_confirm").performTextInput("Synthetic archive!")
            compose.onNodeWithTag("folder_backup_password_confirm").performImeAction()
            compose.onNodeWithTag("cloud_backup_primary").assertIsEnabled()
            capture("folder-setup-selected-dark.png")
            compose.onNodeWithTag("cloud_backup_primary").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("cloud_backup_tab_0").fetchSemanticsNodes().isNotEmpty() }
            compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("cloud_backup_primary") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("cloud_backup_primary").performClick()
            compose.waitUntil(40_000) { FolderBackupStore(context).records().any { it.complete } }
            compose.waitForIdle()
            val saved = FolderBackupStore(context).records().single()
            assertTrue(saved.complete)
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("cloud_backup_file_${saved.uri}").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(saved.name).assertExists()
            capture("folder-history-dark.png")
            compose.onNodeWithTag("cloud_backup_file_${saved.uri}").performClick()
            compose.onNodeWithTag("cloud_backup_restore_mode_0").assertIsSelected()
            compose.onNodeWithTag("cloud_backup_global_dedup").assertIsOff().performClick().assertIsOn()
            compose.onNodeWithTag("cloud_backup_restore_mode_1").performScrollTo().performClick().assertIsSelected()
            compose.onNodeWithTag("cloud_backup_replace_warning").performScrollTo().assertIsDisplayed()
            capture("folder-restore-dark.png")
            compose.onNodeWithText("取消").performClick()
            compose.onNodeWithTag("cloud_backup_file_${saved.uri}").performClick()
            compose.onNodeWithTag("cloud_backup_restore_mode_0").assertIsSelected()
            compose.onNodeWithTag("cloud_backup_global_dedup").assertIsOff()
            compose.onNodeWithText("恢复", useUnmergedTree = true).performClick()
            compose.onAllNodes(isDialog()).assertCountEquals(1)
            compose.onNodeWithText("取消").performClick()
            compose.onNodeWithTag("cloud_backup_restore_mode_0").assertDoesNotExist()
            compose.onNodeWithTag("cloud_backup_tab_1").performClick()
            capture("folder-settings-dark.png")
            compose.onNodeWithText("保留份数").performScrollTo().performClick()
            compose.onNodeWithTag("folder_backup_keep").performTextReplacement("0")
            compose.onNodeWithText("保存").assertIsNotEnabled()
            compose.onNodeWithTag("folder_backup_keep").performTextReplacement("3")
            compose.onNodeWithText("保存").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("folder_backup_keep").fetchSemanticsNodes().isEmpty() }
            assertEquals(3, FolderBackupStore(context).config().keep)
            compose.onNodeWithText("备份密码").performScrollTo().performClick()
            compose.onNodeWithTag("folder_backup_password").performTextInput("Discard this edit")
            compose.onNodeWithTag("cloud_backup_back").performClick()
            compose.onNodeWithTag("folder_backup_password").assertDoesNotExist()
            assertEquals("Synthetic archive!", FolderBackupStore(context).config().password)
            compose.onNodeWithTag("cloud_backup_tab_1").assertIsSelected()
        } finally {
            runCatching { context.contentResolver.releasePersistableUriPermission(tree, SafBackupDestination.GRANTS) }
            context.contentResolver.call(Uri.parse("content://$authority"), "fixture", null, Bundle().apply { putBoolean("reset", true) })
        }
    }

    @Test fun currentDatabaseFailureAndRecoveryOverrideStaleDiagnosticsTogether() {
        var row by mutableStateOf(LocalMdbxDatabase(id = 332_191, name = "Synthetic provider database", filePath = "content://synthetic/vault",
            sourceType = MdbxSourceType.LOCAL_EXTERNAL.name, engineType = MdbxEngineType.RUST_MDBX2.name,
            lastSyncStatus = MdbxSyncStatus.FAILED.name, lastSyncError = "Synthetic safe write lease unavailable"))
        var diagnostics by mutableStateOf(MdbxVaultDiagnostics(row.id, null, true, 1024, true,
            integrityOk = true, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name))
        compose.setContent { MonicaTheme {
            MdbxVaultDetailPage(database = row, isDefault = false, conflictCount = 0, diagnostics = diagnostics,
                onSync = {}, onShowConflicts = {}, onShowHealth = {}, onShowSnapshots = {}, onShowCommitHistory = {},
                onShowAttachments = {}, onShowMaintenance = {}, onMigrate = null, onSetDefault = {}, onDelete = {})
        } }
        compose.onNodeWithText(context.getString(mdbxSyncStatusLabel(MdbxSyncStatus.FAILED.name))).assertExists()
        compose.onNodeWithText(context.getString(mdbxSyncStatusLabel(MdbxSyncStatus.IN_SYNC.name))).assertDoesNotExist()
        compose.onNodeWithText("Synthetic safe write lease unavailable").assertExists()
        capture("folder-backup-mdbx-failure.png")
        compose.runOnIdle {
            diagnostics = diagnostics.copy(lastSyncStatus = MdbxSyncStatus.FAILED.name, lastSyncError = row.lastSyncError)
            row = row.copy(lastSyncStatus = MdbxSyncStatus.IN_SYNC.name, lastSyncError = null)
        }
        compose.onNodeWithText(context.getString(mdbxSyncStatusLabel(MdbxSyncStatus.IN_SYNC.name))).assertExists()
        compose.onNodeWithText("Synthetic safe write lease unavailable").assertDoesNotExist()
    }

    @After fun restoreLocale() {
        originalConfiguration?.let { config ->
            compose.activityRule.scenario.onActivity { activity ->
                @Suppress("DEPRECATION")
                activity.resources.updateConfiguration(config, activity.resources.displayMetrics)
            }
        }
    }

    private fun capture(name: String) {
        if (name == "folder-restore-dark.png") {
            compose.waitForIdle()
            val bitmap = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            File(context.filesDir, name).outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            return
        }
        (if (compose.onAllNodesWithTag("folder_page_capture").fetchSemanticsNodes().isEmpty()) compose.onRoot()
        else compose.onNodeWithTag("folder_page_capture")).captureToImage().asAndroidBitmap().let { bitmap ->
            File(context.filesDir, name).outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
