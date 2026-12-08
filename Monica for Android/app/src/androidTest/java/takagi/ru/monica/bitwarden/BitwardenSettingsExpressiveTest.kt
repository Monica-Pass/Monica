package takagi.ru.monica.bitwarden

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.ui.BitwardenSettingsScreen
import takagi.ru.monica.bitwarden.ui.VaultCard
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel
import takagi.ru.monica.data.Language
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.LocaleHelper
import java.io.File
import java.util.UUID

class BitwardenSettingsExpressiveTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val same = BitwardenVault(8831, "same@example.invalid", displayName = "same@example.invalid")

    @Test fun collapsedHeaderShowsDuplicateIdentityOnlyOnce() {
        compose.setContent { MonicaTheme { Surface { VaultCard(same, true,
            BitwardenViewModel.UnlockState.Locked, null, {}, {}, {}, {}, {}) } } }
        compose.onAllNodesWithText(same.email, useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithTag("bitwarden_vault_${same.id}").assertIsDisplayed()
    }

    @Test fun expansionHasIntermediateFramesAndCanReverse() {
        compose.setContent { MonicaTheme { Surface {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                VaultCard(same, false, BitwardenViewModel.UnlockState.Locked, null, {}, {}, {}, {}, {})
            }
        } } }
        fun height() = compose.onNodeWithTag("bitwarden_vault_${same.id}").fetchSemanticsNode().boundsInRoot.height
        compose.waitForIdle()
        val collapsed = height()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(same.email).performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(80)
        val middle = height()
        compose.mainClock.advanceTimeBy(1200)
        val expanded = height()
        assertTrue("Expansion must show an intermediate height: $collapsed/$middle/$expanded", middle > collapsed + 1 && middle < expanded - 1)
        compose.onNodeWithText(same.email).performClick()
        compose.mainClock.advanceTimeBy(80)
        val closing = height()
        assertTrue("Collapse should have an intermediate frame", closing > collapsed + 1 && closing < expanded)
        compose.onNodeWithText(same.email).performClick()
        compose.mainClock.advanceTimeBy(1200)
        assertTrue(height() > collapsed)
        compose.mainClock.autoAdvance = true
    }

    @Test fun reducedMotionOpensImmediatelyAndUnlockingPreventsAnotherRequest() {
        var unlocks = 0
        compose.setContent { CompositionLocalProvider(LocalReduceAnimations provides true, LocalExpansionAnimationsEnabled provides false) {
            MonicaTheme { Surface { Column(Modifier.verticalScroll(rememberScrollState())) {
                VaultCard(same, false, BitwardenViewModel.UnlockState.Unlocking, null, {}, {}, { unlocks++ }, {}, {})
            } } }
        } }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(same.email).performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithContentDescription(context.getString(R.string.unlock)).assertIsNotEnabled()
        val height = compose.onNodeWithTag("bitwarden_vault_${same.id}").fetchSemanticsNode().boundsInRoot.height
        compose.mainClock.advanceTimeBy(700)
        assertEquals(height, compose.onNodeWithTag("bitwarden_vault_${same.id}").fetchSemanticsNode().boundsInRoot.height, 1f)
        assertEquals(0, unlocks)
        compose.mainClock.autoAdvance = true
    }

    @Test fun primaryAndAccountActionsStayConnectedWithAccessibleNames() {
        val local = LocaleHelper.setLocale(context, Language.CHINESE)
        val actions = mutableListOf<String>()
        val vault = same.copy(displayName = "个人账号", email = "personal@example.invalid")
        compose.setContent { CompositionLocalProvider(LocalContext provides local,
            LocalConfiguration provides local.resources.configuration) {
            MonicaTheme { Surface { Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
                VaultCard(vault, true, BitwardenViewModel.UnlockState.Unlocked, null,
                    {}, { actions += "lock" }, {}, { actions += "sync" }, {})
            } } }
        } }
        compose.onNodeWithText(vault.displayName!!).performClick()
        val syncName = local.getString(R.string.legacy_ui_sync)
        val lockName = local.getString(R.string.legacy_ui_lock)
        val sync = compose.onNodeWithContentDescription(syncName).performScrollTo().assertIsDisplayed()
        val lock = compose.onNodeWithContentDescription(lockName).assertIsDisplayed()
        compose.onNodeWithText(syncName).assertIsDisplayed()
        compose.onAllNodesWithText(lockName).assertCountEquals(0)
        val syncBounds = sync.fetchSemanticsNode().boundsInRoot
        val lockBounds = lock.fetchSemanticsNode().boundsInRoot
        assertEquals(syncBounds.center.y, lockBounds.center.y, 1f)
        assertTrue(syncBounds.right <= lockBounds.left)
        assertTrue("Connected actions must not contain a spacer gap", lockBounds.left - syncBounds.right < 20f)
        val editBounds = compose.onNodeWithTag("bitwarden_remark_edit_${vault.id}").fetchSemanticsNode().boundsInRoot
        val logoutBounds = compose.onNodeWithTag("bitwarden_logout_${vault.id}").fetchSemanticsNode().boundsInRoot
        assertEquals(lockBounds.center.y, editBounds.center.y, 1f)
        assertEquals(editBounds.center.y, logoutBounds.center.y, 1f)
        assertTrue("Remark and logout must remain adjacent", logoutBounds.left - editBounds.right < 20f)
        sync.performClick(); lock.performClick()
        assertEquals(listOf("sync", "lock"), actions)
        compose.onNodeWithText(vault.displayName!!).performScrollTo()
        capture("normal-chinese-actions")
    }

    @Test fun fullPageNormalLight() = page(false, 1f, false, "normal-light")
    @Test fun fullPageLargeDark() = page(true, 1.5f, false, "large-dark")
    @Test fun fullPageWideRtl() = page(true, 1.3f, true, "wide-rtl")

    @Test fun fullPageExpansionFollowsLocalPreferenceInSharedTransitionSafeMode() =
        page(false, 1f, false, "motion", verifyMotion = true)

    private fun page(dark: Boolean, scale: Float, rtl: Boolean, name: String, verifyMotion: Boolean = false) {
        check(context.packageName.startsWith("takagi.ru.monica.bwsettings"))
        val repository = BitwardenRepository.getInstance(context)
        val dao = PasswordDatabase.getDatabase(context).bitwardenVaultDao()
        val store = ViewModelStore()
        val previousAuto = repository.isAutoSyncEnabled
        val previousNever = repository.isNeverLockEnabled
        val owned = mutableListOf<BitwardenVault>()
        val language = when {
            rtl -> Language.ARABIC
            name == "normal-light" -> Language.CHINESE
            else -> Language.ENGLISH
        }
        val personalName = if (language == Language.CHINESE) "个人账号" else "Personal"
        val workName = if (language == Language.CHINESE) "工作账号" else "Work"
        var accounts = 0; var adds = 0; var queues = 0; var selected: Long? = null
        var localMotion by mutableStateOf(true)
        try {
            repository.isAutoSyncEnabled = false
            repository.isNeverLockEnabled = false
            runBlocking {
                listOf(
                    BitwardenVault(email = "personal@example.invalid", displayName = personalName, serverUrl = "https://vault.bitwarden.com"),
                    BitwardenVault(email = "work@example.invalid", displayName = workName, serverUrl = "https://vault.example.invalid/team/passwords")
                ).forEach { item ->
                    val uuid = UUID.randomUUID().toString()
                    val v = item.copy(accountKey = "expressive-$uuid", userId = uuid, isLocked = true, syncEnabled = false)
                    owned += v.copy(id = dao.insert(v))
                }
            }
            val model = BitwardenViewModel(compose.activity.application)
            store.put("expressive", model)
            compose.waitUntil(10_000) { model.vaults.value.size == owned.size }
            compose.runOnIdle { model.setActiveVault(owned[0]) }
            val local = LocaleHelper.setLocale(context, language)
            val config = Configuration(local.resources.configuration).apply { fontScale = scale }
            compose.setContent {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalContext provides local, LocalConfiguration provides config,
                    LocalDensity provides Density(density, scale),
                    // Match MainActivity: shared transitions are disabled, local motion remains enabled.
                    LocalReduceAnimations provides true,
                    LocalExpansionAnimationsEnabled provides localMotion,
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    MonicaTheme(darkTheme = dark) { Surface(Modifier.fillMaxSize()) {
                        BitwardenSettingsScreen(model, {}, { adds++ }, { selected = it }, { accounts++ }, { queues++ })
                    } }
                }
            }
            compose.onNodeWithText(personalName).assertIsDisplayed()
            compose.onNodeWithText(workName).assertIsDisplayed()
            val fab = compose.onNodeWithTag("bitwarden_add_vault").assertIsDisplayed()
            fun assertFabPosition() {
                val bounds = fab.fetchSemanticsNode().boundsInRoot
                val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
                assertTrue("Add belongs at the bottom", bounds.center.y > screen.height * 0.75f)
                assertTrue("Add belongs at the trailing edge", if (rtl) bounds.center.x < screen.width * 0.25f else bounds.center.x > screen.width * 0.75f)
            }
            assertFabPosition()
            if (verifyMotion) {
                val visibleOrder = model.vaults.value
                val firstVault = visibleOrder[0]
                val nextVault = visibleOrder[1]
                val firstLabel = requireNotNull(firstVault.displayName)
                assertTrue(compose.onNodeWithTag("bitwarden_vault_${firstVault.id}").fetchSemanticsNode().boundsInRoot.top <
                    compose.onNodeWithTag("bitwarden_vault_${nextVault.id}").fetchSemanticsNode().boundsInRoot.top)
                fun firstHeight() = compose.onNodeWithTag("bitwarden_vault_${firstVault.id}").fetchSemanticsNode().boundsInRoot.height
                fun nextTop() = compose.onNodeWithTag("bitwarden_vault_${nextVault.id}").fetchSemanticsNode().boundsInRoot.top
                fun titleBounds() = compose.onNodeWithTag("bitwarden_vault_title_${firstVault.id}", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                val collapsed = firstHeight()
                val nextCollapsed = nextTop()
                val collapsedTitle = titleBounds()
                val titleFrames = mutableListOf<androidx.compose.ui.geometry.Rect>()
                val frames = mutableListOf<Pair<Float, Float>>()
                fun captureFrame(index: Int) {
                    val dir = File(context.filesDir, "bitwarden-card-morph").apply { mkdirs() }
                    File(dir, "frame-%02d.png".format(index)).outputStream().use {
                        compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
                compose.mainClock.autoAdvance = false
                try {
                    compose.onNodeWithText(firstLabel).performClick()
                    repeat(40) { index ->
                        compose.mainClock.advanceTimeByFrame()
                        frames += firstHeight() to nextTop()
                        titleFrames += titleBounds()
                        captureFrame(index)
                    }
                    compose.mainClock.advanceTimeBy(1200)
                    val expanded = firstHeight()
                    val expandedTitle = titleBounds()
                    captureFrame(40)
                    assertTrue("The persistent title must scale to its expanded size", expandedTitle.width > collapsedTitle.width + 2f)
                    assertTrue("Title must glide upward into place", expandedTitle.top < collapsedTitle.top - 1f)
                    assertTrue("Title scale needs intermediate values", titleFrames.any { it.width > collapsedTitle.width + 1f && it.width < expandedTitle.width - 1f })
                    compose.onAllNodesWithText(firstLabel, useUnmergedTree = true).assertCountEquals(1)
                    assertTrue("Real page must grow", expanded > collapsed + 20)
                    assertTrue("Real page needs multiple intermediate sizes: $frames", frames.map { it.first.toInt() }.distinct().count { it > collapsed + 1 && it < expanded - 1 } >= 3)
                    frames.forEach { (height, top) ->
                        assertEquals("Following card must move with the expanding surface", height - collapsed, top - nextCollapsed, 2f)
                    }
                    compose.onNodeWithText(firstLabel).performClick()
                    compose.mainClock.advanceTimeBy(80)
                    val closing = firstHeight()
                    assertTrue("Collapse must remain continuous", closing > collapsed + 1 && closing < expanded - 1)
                    compose.onNodeWithText(firstLabel).performClick()
                    compose.mainClock.advanceTimeByFrame()
                    val reversed = firstHeight()
                    assertTrue("Reversal must not jump to either endpoint", reversed > collapsed + 1 && reversed < expanded - 1)
                    // Changing the actual user preference during motion must finish immediately.
                    compose.runOnUiThread { localMotion = false }
                    compose.mainClock.advanceTimeByFrame()
                    compose.mainClock.advanceTimeByFrame()
                    assertEquals(expanded, firstHeight(), 1f)
                    compose.onNodeWithText(firstLabel).performClick()
                    compose.mainClock.advanceTimeByFrame()
                    compose.mainClock.advanceTimeByFrame()
                    assertEquals(collapsed, firstHeight(), 1f)
                    compose.runOnUiThread { localMotion = true }
                    compose.mainClock.advanceTimeByFrame()
                    compose.onNodeWithText(firstLabel).performClick()
                    compose.mainClock.advanceTimeBy(80)
                    val opening = firstHeight()
                    assertTrue(opening > collapsed + 1 && opening < expanded - 1)
                    compose.onNodeWithText(firstLabel).performClick()
                    compose.mainClock.advanceTimeByFrame()
                    assertTrue("Reversing before fully open must retain the closing body", firstHeight() > collapsed + 1)
                    compose.mainClock.advanceTimeBy(1200)
                    assertEquals(collapsed, firstHeight(), 1f)
                    compose.onNodeWithTag("bitwarden_remark_edit_${firstVault.id}").assertDoesNotExist()
                    File(context.filesDir, "bitwarden-card-motion.txt").writeText(
                        "collapsed=$collapsed expanded=$expanded closing=$closing reversed=$reversed\n" +
                            frames.joinToString("\n") { "height=${it.first} nextTop=${it.second}" } +
                            "\ntitleCollapsed=$collapsedTitle titleExpanded=$expandedTitle\n" + titleFrames.joinToString("\n"))
                } finally {
                    compose.mainClock.autoAdvance = true
                    compose.runOnIdle { localMotion = true }
                }
            }
            capture(name + "-collapsed")
            compose.onNodeWithText(workName).performClick()
            compose.onNodeWithTag("bitwarden_remark_edit_${owned[1].id}").performScrollTo().assertIsDisplayed()
            capture(name + "-expanded")
            compose.onNodeWithText(local.getString(R.string.bitwarden_settings_select_account)).performScrollTo().performClick()
            compose.runOnIdle { assertEquals(owned[1].id, selected) }
            compose.onNodeWithText(local.getString(R.string.bitwarden_account_security)).performScrollTo().performClick()
            assertEquals(1, accounts)
            scrollToTag("bitwarden_never_lock").assertIsDisplayed()
            scrollToTag("bitwarden_sync_queue_entry").performClick()
            assertEquals(1, queues)
            capture(name + "-settings")
            assertFabPosition()
            compose.onNodeWithText(local.getString(R.string.legacy_ui_never_lock_warning)).assertDoesNotExist()
            compose.onNodeWithText(local.getString(R.string.legacy_ui_bitwarden_integration_hint)).assertDoesNotExist()
            compose.onNodeWithContentDescription(local.getString(R.string.legacy_ui_add_vault)).performClick()
            assertEquals(1, adds)
        } finally {
            compose.runOnIdle { compose.activity.setContentView(android.widget.FrameLayout(compose.activity)); store.clear() }
            runBlocking { owned.forEach { repository.lock(it.id); check(dao.getVaultById(it.id)?.accountKey == it.accountKey); dao.deleteById(it.id) } }
            repository.isAutoSyncEnabled = previousAuto
            repository.isNeverLockEnabled = previousNever
        }
    }

    private fun scrollToTag(tag: String): SemanticsNodeInteraction {
        if (compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) {
            // Phone settings share a lazy list with expanded accounts. Compose the target
            // before asking its scroll parent to reveal it; wide settings use a Column.
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(tag))
        }
        return compose.onNodeWithTag(tag).performScrollTo()
    }

    private fun capture(name: String) {
        // Inspect the resting appearance after touch feedback, not a transient pressed surface.
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        val dir = File(context.filesDir, "bitwarden-settings-m3e").apply { mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
