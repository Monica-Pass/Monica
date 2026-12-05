package takagi.ru.monica.bitwarden

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.bitwarden.ui.VaultCard
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.ui.components.*
import takagi.ru.monica.ui.theme.MonicaTheme

class BitwardenVaultRemarkTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val first = BitwardenVault(901, "same@example.invalid", serverUrl = "https://one.example.invalid", userId = "remark-fixture", displayName = "Shared name")
    private val second = first.copy(id = 902, serverUrl = "https://two.example.invalid")
    private fun save(vault: BitwardenVault, value: String) = runBlocking { BitwardenVaultLabels.save(context, vault, value) }
    @After fun cleanup() { save(first, ""); save(second, "") }
    private fun awaitText(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try { java.io.File(context.cacheDir, "vault-remark-$name.png").outputStream().use {
            check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        } } finally { bitmap.recycle() }
    }

    @Test fun accountCardEditsCancelsAndClearsRemarkAtLargeFont() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                MonicaTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
                    VaultCard(first, true, BitwardenViewModel.UnlockState.Locked, null, {}, {}, {}, {}, {})
                } }
            }
        }
        compose.onNodeWithText("Shared name").performClick()
        compose.onNodeWithTag("bitwarden_remark_edit_901").performScrollTo().performClick()
        compose.onNodeWithTag("bitwarden_remark_input").performTextReplacement("  Personal  ")
        compose.onNodeWithTag("bitwarden_remark_save").performClick()
        awaitText("Personal")
        capture("account-large")
        assertEquals("Personal", runBlocking { BitwardenVaultLabels.label(context, first) })
        compose.onNodeWithTag("bitwarden_remark_edit_901").performScrollTo().performClick()
        compose.onNodeWithTag("bitwarden_remark_input").assertTextContains("Personal").performTextReplacement("Discarded")
        compose.onNodeWithTag("bitwarden_remark_cancel").performClick()
        assertEquals("Personal", runBlocking { BitwardenVaultLabels.label(context, first) })
        compose.onNodeWithTag("bitwarden_remark_edit_901").performScrollTo().performClick()
        compose.onNodeWithTag("bitwarden_remark_input").performTextReplacement("  ")
        compose.onNodeWithTag("bitwarden_remark_save").performClick()
        awaitText("Shared name")
        assertEquals("Shared name", runBlocking { BitwardenVaultLabels.label(context, first) })
    }

    @Test fun createStoragePickerUsesRemarksAndKeepsVaultIds() {
        save(first, "Personal"); save(second, "Work")
        var targets by mutableStateOf<List<StorageTarget>>(emptyList())
        compose.setContent { MonicaTheme {
            MultiStorageTargetPickerBottomSheet(visible = true, selectedTargets = targets, lockedTargetKeys = emptySet(),
                categories = emptyList(), keepassDatabases = emptyList(), bitwardenVaults = listOf(first, second),
                getBitwardenFolders = { flowOf(emptyList()) }, getKeePassGroups = { flowOf(emptyList()) },
                onDismiss = {}, onSelectedTargetsChange = { targets = it }, showMonicaLocal = false)
        } }
        compose.onNodeWithTag("storage_picker_sources").performClick()
        awaitText("Work")
        capture("storage-picker")
        compose.onNode(hasText("Work") and hasClickAction()).performClick()
        compose.runOnIdle { assertEquals(listOf(StorageTarget.Bitwarden(902, null)), targets) }
    }

    @Test fun moveCopyPickerUsesRemarkForSelectionAndConfirmation() {
        save(first, "Personal"); save(second, "Work")
        var target: UnifiedMoveCategoryTarget? = null
        var action: UnifiedMoveAction? = null
        compose.setContent { MonicaTheme {
            UnifiedMoveToCategoryBottomSheet(visible = true, onDismiss = {}, categories = emptyList(),
                keepassDatabases = emptyList(), bitwardenVaults = listOf(first, second),
                getBitwardenFolders = { flowOf(emptyList()) }, getKeePassGroups = { flowOf(emptyList()) },
                allowMove = false, allowCopy = true, onTargetSelected = { t, a -> target = t; action = a })
        } }
        compose.onNodeWithTag("storage_picker_sources").performClick()
        awaitText("Work")
        capture("move-copy-picker")
        compose.onNode(hasText("Work") and hasClickAction()).performClick()
        compose.onNodeWithTag("transfer_confirm").performClick()
        compose.runOnIdle {
            assertEquals(UnifiedMoveCategoryTarget.BitwardenVaultTarget(902), target)
            assertEquals(UnifiedMoveAction.COPY, action)
        }
    }

    @Test fun databaseFilterUpdatesLiveWithoutChangingSelectedId() {
        save(first, "Personal"); save(second, "Work")
        var selected: UnifiedCategoryFilterSelection by mutableStateOf(UnifiedCategoryFilterSelection.BitwardenVaultFilter(902))
        compose.setContent { MonicaTheme { Column {
            UnifiedDatabaseFilterChipMenu(selected = selected, onSelect = { selected = it },
                keepassDatabases = emptyList(), bitwardenVaults = listOf(first, second))
        } } }
        awaitText("Work")
        save(second, "Office")
        awaitText("Office")
        capture("filter-live-update")
        compose.onNodeWithText("Work").assertDoesNotExist()
        compose.runOnIdle { assertEquals(UnifiedCategoryFilterSelection.BitwardenVaultFilter(902), selected) }
        compose.onNode(hasText("Personal") and hasClickAction()).performClick()
        compose.runOnIdle { assertEquals(UnifiedCategoryFilterSelection.BitwardenVaultFilter(901), selected) }
    }
}

class BitwardenVaultRemarkProcessTest {
    @Test fun imeProcessObservesSaveAndClearFromMain() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val vault = BitwardenVault(905, "process@example.invalid", userId = "remark-process-fixture")
        val replies = java.util.concurrent.LinkedBlockingQueue<android.os.Bundle>()
        val connected = java.util.concurrent.CountDownLatch(1)
        var service: android.os.Messenger? = null
        val receiver = android.os.Messenger(android.os.Handler(android.os.Looper.getMainLooper()) {
            replies.offer(it.data); true
        })
        val connection = object : android.content.ServiceConnection {
            override fun onServiceConnected(name: android.content.ComponentName?, binder: android.os.IBinder?) {
                service = android.os.Messenger(binder); connected.countDown()
            }
            override fun onServiceDisconnected(name: android.content.ComponentName?) { }
        }
        runBlocking { BitwardenVaultLabels.save(context, vault, "") }
        assertTrue(context.bindService(android.content.Intent(context, BitwardenRemarkProcessService::class.java), connection, android.content.Context.BIND_AUTO_CREATE))
        try {
            assertTrue(connected.await(5, java.util.concurrent.TimeUnit.SECONDS))
            service!!.send(android.os.Message.obtain().apply { replyTo = receiver })
            fun awaitLabel(expected: String) {
                val reply = replies.poll(5, java.util.concurrent.TimeUnit.SECONDS)
                assertNotNull("Cross-process store update", reply)
                assertNotEquals(android.os.Process.myPid(), reply!!.getInt("pid"))
                assertEquals(expected, reply.getString("label"))
            }
            awaitLabel(vault.email)
            runBlocking { BitwardenVaultLabels.save(context, vault, "IME shared name") }
            awaitLabel("IME shared name")
            runBlocking { BitwardenVaultLabels.save(context, vault, "") }
            awaitLabel(vault.email)
        } finally {
            context.unbindService(connection)
            runBlocking { BitwardenVaultLabels.save(context, vault, "") }
        }
    }
}

/** Run these methods in separate instrumentation processes to verify cold persistence. */
class BitwardenVaultRemarkPersistenceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val vault = BitwardenVault(903, "cold@example.invalid", userId = "remark-cold-fixture")
    @Test fun writeRemark() = runBlocking {
        BitwardenVaultLabels.save(context, vault, "Persistent 名称")
        assertEquals("Persistent 名称", BitwardenVaultLabels.label(context, vault))
    }
    @Test fun readAfterRestartAndClear() = runBlocking {
        assertEquals("Persistent 名称", BitwardenVaultLabels.label(context, vault.copy(id = 904, displayName = "Remote changed")))
        BitwardenVaultLabels.save(context, vault, "")
        assertEquals(vault.email, BitwardenVaultLabels.label(context, vault))
    }
}
