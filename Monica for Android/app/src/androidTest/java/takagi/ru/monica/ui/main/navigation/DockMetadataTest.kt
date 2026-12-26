package takagi.ru.monica.ui.main.navigation

import android.content.res.Configuration
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.MainActivity
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.data.bitwarden.BitwardenVaultDao
import takagi.ru.monica.data.model.PasskeyBinding
import takagi.ru.monica.data.model.PasskeyBindingCodec
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.utils.SavedCategoryFilterState

/** Opt in only on a disposable app installation. Run timing separately from DAO tracing. */
class DockMetadataTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val labels by lazy {
        context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        })
    }
    private val starts = ConcurrentHashMap<String, AtomicInteger>()
    private val active = AtomicInteger()
    private val titleStarts = AtomicInteger()
    private val titleActive = AtomicInteger()
    private val restore = mutableListOf<() -> Unit>()
    private val marker = "Dock reference"
    private val fixturePassword = "Synthetic-Dock-Metadata-Only-2026!"

    private suspend fun prepare(): PasswordDatabase {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("isolatedPackage") == context.packageName)
        check(context.packageName.matches(Regex("takagi[.]ru[.]monica[.]rustlab[0-9]+[.]pickertest")))
        val ready = SecureStorageStartup.prepareForEntry(context)
        check(ready is SecureStartupResult.Ready)
        val db = PasswordDatabase.getDatabase(context)
        val fixture = File(context.filesDir, "dock-metadata-synthetic-v1")
        val dao = db.passwordEntryDao()
        if (!fixture.exists()) {
            check(dao.getPasswordEntriesCount() == 0)
            if (ready.manager.isMasterPasswordSet()) {
                check(ready.manager.verifyMasterPassword(fixturePassword))
            } else {
                check(ready.manager.setMasterPassword(fixturePassword))
            }
            val binding = PasskeyBindingCodec.encodeList(listOf(PasskeyBinding(
                credentialId = "synthetic", rpId = "dock.invalid", rpName = marker, userName = "demo"
            )))
            dao.insertPasswordEntries(List(608) { index ->
                PasswordEntry(title = "Dock $index", username = "demo", website = "",
                    password = ready.manager.encryptData("Synthetic-$index"),
                    passkeyBindings = if (index == 0) binding else "")
            })
            repeat(24) { index ->
                db.categoryDao().insert(Category(name = "Group $index"))
                db.localKeePassDatabaseDao().insertDatabase(LocalKeePassDatabase(
                    name = "K $index", filePath = "dock-$index.kdbx"))
                db.localMdbxDatabaseDao().insertDatabase(LocalMdbxDatabase(
                    name = "M $index", filePath = "dock-$index.mdbx",
                    engineType = MdbxEngineType.RUST_MDBX2.name,
                    sourceType = MdbxSourceType.LOCAL_INTERNAL.name,
                    storageLocation = MdbxStorageLocation.INTERNAL.name))
            }
            val settings = SettingsManager(context)
            settings.updateQuickSetupCompleted(true)
            settings.updateLanguage(Language.ENGLISH)
            settings.updateBiometricEnabled(false)
            val tabs = listOf(BottomNavContentTab.NOTES, BottomNavContentTab.CARD_WALLET,
                BottomNavContentTab.PASSKEY, BottomNavContentTab.AUTHENTICATOR)
            settings.updateQuickSetupNavigation(tabs, tabs)
            fixture.writeText("Synthetic Dock benchmark")
        }
        check(dao.getPasswordEntriesCount() == 608)
        check(db.localMdbxDatabaseDao().getAvailableDatabasesSnapshot().size == 24)
        check(db.localKeePassDatabaseDao().getAllDatabasesSync().size == 24)
        SessionManager.markLocked()
        return db
    }

    private fun <T> track(name: String, flow: Flow<T>): Flow<T> {
        // Only count calls made directly by the page, not nested ViewModels or child components.
        val caller = Thread.currentThread().stackTrace.firstOrNull {
            it.className.startsWith("takagi.ru.monica.") && !it.className.startsWith(javaClass.name)
        } ?: return flow
        val screen = caller.methodName
        if (screen !in setOf("CardWalletScreen", "PasskeyListScreen", "TotpListContent")) return flow
        return flow.onStart {
            starts.getOrPut("$screen.$name") { AtomicInteger() }.incrementAndGet()
            active.incrementAndGet()
        }.onCompletion { active.decrementAndGet() }
    }

    private fun observe(db: PasswordDatabase) {
        fun replace(name: String, delegate: Any, owner: Any = db) {
            val field = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }
            val original = field.get(owner)
            restore += { field.set(owner, original) }
            field.set(owner, delegate)
        }
        val passwords = db.rawPasswordEntryDao()
        replace("raw", object : PasswordEntryDao by passwords {
            override fun getActivePasswordTitles() = passwords.getActivePasswordTitles()
                .onStart { titleStarts.incrementAndGet(); titleActive.incrementAndGet() }
                .onCompletion { titleActive.decrementAndGet() }
        }, db.passwordEntryDao())
        val categories = db.categoryDao()
        replace("_categoryDao", object : CategoryDao by categories {
            override fun getAllCategories() = track("category", categories.getAllCategories())
        })
        val keepass = db.localKeePassDatabaseDao()
        replace("_localKeePassDatabaseDao", object : LocalKeePassDatabaseDao by keepass {
            override fun getAllDatabases() = track("keepass", keepass.getAllDatabases())
        })
        val mdbx = db.localMdbxDatabaseDao()
        replace("_localMdbxDatabaseDao", object : LocalMdbxDatabaseDao by mdbx {
            override fun getAvailableDatabases() = track("mdbx", mdbx.getAvailableDatabases())
        })
        val vaults = db.bitwardenVaultDao()
        replace("_bitwardenVaultDao", object : BitwardenVaultDao by vaults {
            override fun getAllVaultsFlow() = track("vaults", vaults.getAllVaultsFlow())
        })
    }

    private fun tab(id: Int) = hasText(labels.getString(id)) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test fun subscriptions() = exercise(trace = true)
    @Test fun timings() = exercise(trace = false)

    private fun assertBoundWarning(db: PasswordDatabase) {
        val title = "Dock authenticator"
        val dao = db.secureItemDao()
        val itemId = runBlocking {
            val password = db.passwordEntryDao().getAllPasswordEntriesSync().single { it.title == "Dock 0" }
            val data = TotpData(secret = "JBSWY3DPEHPK3PXP", issuer = title, boundPasswordId = password.id)
            dao.insertItem(SecureItem(itemType = ItemType.TOTP, title = title, itemData = Json.encodeToString(data)))
        }
        try {
            compose.onNode(tab(R.string.nav_authenticator_short)).performClick().assertIsSelected()
            compose.waitUntil(10_000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(0, titleStarts.get())
            val cardMenu = hasContentDescription(labels.getString(R.string.more_options)) and
                hasAnyAncestor(hasAnyDescendant(hasText(title)) and hasClickAction())
            compose.onNode(cardMenu, useUnmergedTree = true).performClick()
            compose.onNodeWithText(labels.getString(R.string.delete)).performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Dock 0").fetchSemanticsNodes().isNotEmpty() }
            // The warning body scrolls on narrow screens and at large font scales.
            compose.onNodeWithText("Dock 0").performScrollTo().assertIsDisplayed()
            assertEquals(1, titleStarts.get())
            compose.onNodeWithText(labels.getString(R.string.cancel)).performClick()
            compose.waitUntil(5_000) { titleActive.get() == 0 }
            assertEquals(title, runBlocking { dao.getItemById(itemId)?.title })
        } finally {
            runBlocking { dao.deleteItemById(itemId) }
        }
    }

    private fun assertBindingRefresh(db: PasswordDatabase) {
        val dao = db.passwordEntryDao()
        val row = runBlocking { dao.getAllPasswordEntriesSync().single { it.title == "Dock 0" } }
        val original = PasskeyBindingCodec.decodeList(row.passkeyBindings).single()
        assertEquals(marker, original.rpName)
        val updated = original.copy(rpName = "Updated Dock reference")
        try {
            runBlocking { dao.updatePasskeyBindings(row.id, PasskeyBindingCodec.encodeList(listOf(updated))) }
            compose.waitUntil(10_000) { compose.onAllNodesWithText(updated.rpName).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(updated.rpName).assertIsDisplayed()
            compose.onNodeWithText(marker).assertDoesNotExist()
        } finally {
            runBlocking { dao.updatePasskeyBindings(row.id, row.passkeyBindings) }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(marker).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(marker).assertIsDisplayed()
        assertEquals(row.password, runBlocking { dao.getPasswordEntryById(row.id)?.password })
    }

    private fun exercise(trace: Boolean) {
        val db = runBlocking { prepare() }
        try {
            if (trace) {
                observe(db)
                runBlocking {
                    val settings = SettingsManager(context)
                    val scope = SettingsManager.CategoryFilterScope.CARD_WALLET
                    val previous = settings.categoryFilterStateFlow(scope).first()
                    restore += { runBlocking { settings.updateCategoryFilterState(scope, previous) } }
                    val group = db.categoryDao().getAllCategories().first().single { it.name == "Group 7" }
                    settings.updateCategoryFilterState(scope, SavedCategoryFilterState("custom", group.id))
                }
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                compose.waitUntil(20_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes(false).isNotEmpty() }
                compose.onAllNodes(hasSetTextAction())[0].performTextInput(fixturePassword)
                compose.onAllNodes(hasSetTextAction())[0].performImeAction()
                val notes = tab(R.string.nav_notes_short)
                compose.waitUntil(30_000) { compose.onAllNodes(notes).fetchSemanticsNodes(false).isNotEmpty() }
                compose.onNode(notes).assertIsSelected()
                check(SessionManager.isUnlocked.value)
                val times = mutableListOf<Long>()
                val frames = CopyOnWriteArrayList<Long>()
                val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
                    frames.add(metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000)
                }
                scenario.onActivity { it.window.addOnFrameMetricsAvailableListener(listener, it.window.decorView.handler) }
                repeat(2) {
                    for (label in listOf(R.string.nav_card_wallet_short, R.string.nav_passkey_short,
                        R.string.nav_authenticator_short, R.string.nav_notes_short)) {
                        val target = compose.onNode(tab(label))
                        val start = SystemClock.elapsedRealtime()
                        target.performClick().assertIsSelected()
                        if (trace && label == R.string.nav_card_wallet_short) {
                            compose.waitUntil(10_000) { compose.onAllNodesWithText("Group 7").fetchSemanticsNodes().isNotEmpty() }
                            compose.onNodeWithText("Group 7").assertIsDisplayed()
                        }
                        if (label == R.string.nav_passkey_short) {
                            compose.waitUntil(10_000) { compose.onAllNodesWithText(marker).fetchSemanticsNodes().isNotEmpty() }
                            compose.onNodeWithText(marker).assertIsDisplayed()
                        }
                        times += SystemClock.elapsedRealtime() - start
                    }
                    compose.waitForIdle()
                    assertEquals("Collectors after returning to Notes: $starts", 0, active.get())
                }
                scenario.onActivity { it.window.removeOnFrameMetricsAvailableListener(listener) }
                File(context.cacheDir, "dock-run.txt").writeText("times=$times starts=$starts frames=$frames")
                if (trace) {
                    assertEquals(starts.toString(), 11, starts.size)
                    starts.forEach { (query, count) -> assertEquals(query, 2, count.get()) }
                    assertBoundWarning(db)
                    compose.onNode(tab(R.string.nav_passkey_short)).performClick().assertIsSelected()
                    compose.waitUntil(10_000) { compose.onAllNodesWithText(marker).fetchSemanticsNodes().isNotEmpty() }
                    assertBindingRefresh(db)
                    assertEquals(4, active.get())
                    starts.filterKeys { it.startsWith("PasskeyListScreen.") }.forEach { (query, count) ->
                        assertEquals(query, 3, count.get())
                    }
                }
                instrumentation.runOnMainSync { SessionManager.markLocked() }
                compose.waitUntil(10_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes(false).isNotEmpty() }
                compose.onNode(notes).assertDoesNotExist()
                compose.onNodeWithText(marker).assertDoesNotExist()
                check(!SessionManager.isUnlocked.value)
                assertEquals(0, active.get())
            }
        } finally {
            restore.asReversed().forEach { it() }
        }
    }
}
