package takagi.ru.monica.ui.vaultv2

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.MainActivity
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.SettingsManager

/** Opt-in only: requires an explicitly named test package and a disposable secondary user. */
@RunWith(AndroidJUnit4::class)
class VaultLoginPerformanceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun recordsActualPasswordLoginToOverview() {
        val args = InstrumentationRegistry.getArguments()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(args.getString("vaultLoginPerf") == "true")
        check(context.packageName == args.getString("vaultPerfPackage"))
        check(context.packageName.contains(".cxfperf328"))
        val user = android.os.Process.myUid() / 100000
        check(user > 0 && user.toString() == args.getString("vaultPerfUser"))
        val count = 3000
        val password = "Synthetic-VaultPerf-Dec04-Only!"
        val marker = File(context.filesDir, "vault-login-perf-fixture-v1")
        runBlocking {
            check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
            val security = SecurityManager(context)
            val dao = PasswordDatabase.getDatabase(context).passwordEntryDao()
            if (!marker.exists()) {
                check(!security.isMasterPasswordSet() && dao.getPasswordEntriesCount() == 0)
                check(security.setMasterPassword(password))
                dao.insertPasswordEntries(List(count) { index ->
                    PasswordEntry(title = "测试账户 ${index.toString().padStart(5, '0')}",
                        username = "synthetic-$index", website = "", password = "", isFavorite = index < 8)
                })
                marker.writeText("3000 synthetic entries; disposable secondary user only")
            }
            check(security.isMasterPasswordSet() && dao.getPasswordEntriesCount() == count)
            val settings = SettingsManager(context)
            settings.updateQuickSetupCompleted(true)
            settings.updateLanguage(Language.ENGLISH)
            settings.updateBiometricEnabled(false)
            settings.updateScreenshotProtectionEnabled(false)
            settings.updateVaultOverviewEnabled(true)
            settings.updateBottomNavVisibility(BottomNavContentTab.VAULT_V2, true)
            BottomNavContentTab.entries.filter { it != BottomNavContentTab.VAULT_V2 }.forEach {
                settings.updateBottomNavVisibility(it, false)
            }
            SessionManager.markLocked()
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(20_000) {
                compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onAllNodes(hasSetTextAction())[0].performTextInput(password)
            compose.waitForIdle()
            assertFalse(SessionManager.isUnlocked.value)
            val phase = args.getString("vaultPerfPhase") ?: "login"
            val result = JSONObject().put("phase", phase).put("entries", count)
            val probe = VaultMainThreadProbe()
            try {
                compose.onAllNodes(hasSetTextAction())[0].performImeAction()
                compose.waitUntil(30_000) {
                    compose.onAllNodesWithTag("overview_modules").fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithTag("overview_modules").assertIsDisplayed()
                compose.waitForIdle()
                assertTrue(SessionManager.isUnlocked.value)
            } finally {
                probe.close()
                result.put("loginToOverview", probe.result())
                File(context.cacheDir, "startup-$phase.json").writeText(result.toString(2))
            }
            // The real Activity supplied all records, not just an empty shell.
            compose.onNodeWithTag("overview_modules").performScrollToNode(hasTestTag("overview_type_PASSWORD"))
            compose.onNodeWithTag("overview_type_PASSWORD").assertTextContains(count.toString())
        }
    }
}
