package takagi.ru.monica.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.keepass.KeePassFileState
import takagi.ru.monica.ui.password.*
import takagi.ru.monica.ui.scale.ProvideMonicaInterfaceScale
import takagi.ru.monica.ui.theme.MonicaTheme
import java.io.File

/** Real shared popup: physical scale, scrolling, accessibility and exact action dispatch. */
class TopActionsMenuUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var expanded by mutableStateOf(true)
    private var percent by mutableIntStateOf(100)
    private var fontScale by mutableFloatStateOf(1f)
    private var dark by mutableStateOf(false)
    private var variant by mutableStateOf("local")
    private var writable by mutableStateOf(true)
    private var available by mutableStateOf(true)
    private var busy by mutableStateOf(false)
    private var syncing by mutableStateOf(false)
    private var quickActionCount by mutableIntStateOf(3)
    private val hits = mutableListOf<String>()

    private fun hit(action: String) {
        assertFalse("Dismiss before invoking $action", expanded)
        hits += action
    }
    private fun invoke(action: String) { expanded = false; hit(action) }

    private fun mount() {
        compose.setContent {
            val system = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(system.density, fontScale)) {
                ProvideMonicaInterfaceScale(90, animationsEnabled = false, displayPercent = percent) {
                    MonicaTheme(darkTheme = dark) {
                        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopEnd) {
                            Box {
                                IconButton({ expanded = true }, Modifier.testTag("menu-anchor")) {
                                    Icon(Icons.Default.MoreVert, "Open menu")
                                }
                                PasswordTopActionsDropdownMenu(expanded, { expanded = false },
                                    modifier = Modifier.testTag("tested-top-menu"), showNearbySync = false,
                                    quickActions = passwordTopQuickActions(
                                        onScan = { hit("scan") }, onTrash = { hit("trash") },
                                        onArchive = { hit("archive") }).take(quickActionCount)) {
                                    when (variant) {
                                        "keepass" -> KeePassFileMenuItems(KeePassFileActions(
                                            if (busy) KeePassFileState.BUSY else KeePassFileState.READY,
                                            writable, available, { hit("save") }, { hit("merge") }, { hit("reload") }),
                                            dismiss = { expanded = false })
                                        "mdbx" -> {
                                            MdbxSyncTopActionsMenuItem { invoke("mdbx-sync") }
                                            MdbxCreateSnapshotTopActionsMenuItem { invoke("snapshot") }
                                            MdbxCommitHistoryTopActionsMenuItem { invoke("history") }
                                        }
                                        "bitwarden" -> {
                                            BitwardenSyncTopActionsMenuItem(syncing, !syncing) { invoke("bw-sync") }
                                            BitwardenReunlockTopActionsMenuItem { invoke("reunlock") }
                                            BitwardenLockTopActionsMenuItem { invoke("lock") }
                                            BitwardenClearCacheTopActionsMenuItem(!syncing) { invoke("cache-confirmation") }
                                        }
                                    }
                                    if (variant != "bitwarden") KeepassNativeManagerTopActionsMenuItem { invoke("manager") }
                                    CommonPasswordTopActionsMenuItems({ expanded = false }, { hit("display") },
                                        { hit("account") }, { hit("trash") }, { hit("archive") },
                                        showDisplayOptionsEntry = true, showArchiveEntry = false, showTrashEntry = false)
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("tested-top-menu").assertExists()
    }

    private fun action(resource: Int) = compose.onNode(
        hasText(compose.activity.getString(resource)) or hasContentDescription(compose.activity.getString(resource)))

    private fun assertTextFits(layout: TextLayoutResult) {
        val metrics = "text=${layout.layoutInput.text.text}; size=${layout.size}; " +
            "paragraph=${layout.multiParagraph.width}x${layout.multiParagraph.height}; " +
            "constraints=${layout.layoutInput.constraints}; style=${layout.layoutInput.style}"
        assertFalse(metrics, layout.didOverflowHeight)
        // Compose may shrink a short label to its intrinsic width while retaining a wider
        // paragraph. Check the actual lines, not the paragraph's unused horizontal space.
        assertTrue(metrics, layout.lineCount > 0)
        for (line in 0 until layout.lineCount) {
            assertFalse(metrics, layout.isLineEllipsized(line))
            assertTrue(metrics, layout.getLineLeft(line) >= -0.5f)
            assertTrue(metrics, layout.getLineRight(line) <= layout.size.width + 0.5f)
        }
    }

    private fun managerTextHeight(): Int {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(compose.activity.getString(R.string.keepass_native_open_manager), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        assertTextFits(layouts.single())
        return layouts.single().size.height
    }

    private fun capture(name: String) {
        val dir = File(compose.activity.filesDir, "top-menu").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            compose.onNode(isPopup()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun liveScaleChangesWholePopupAndPreservesSystemFont() {
        mount()
        capture("local-initial")
        val baseMenu = compose.onNodeWithTag("tested-top-menu").fetchSemanticsNode().size
        val baseTextHeight = managerTextHeight()
        for (value in listOf(90, 130, 100)) {
            compose.runOnIdle { percent = value }
            val size = compose.onNodeWithTag("tested-top-menu").fetchSemanticsNode().size
            assertEquals("Popup width at $value", baseMenu.width * value / 100f, size.width.toFloat(), 4f)
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(compose.activity.getString(R.string.keepass_native_open_manager), useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
            assertTextFits(layouts.single())
            val menu = compose.onNodeWithTag("tested-top-menu").fetchSemanticsNode().boundsInRoot
            var previousRight = menu.left
            listOf(R.string.passkey_scan_qr_menu_title, R.string.archive_page_title,
                R.string.timeline_trash_title).forEach { label ->
                val node = action(label).assertIsDisplayed().fetchSemanticsNode()
                val bounds = node.boundsInRoot
                assertTrue("Quick action has usable width", bounds.width > menu.width / 5f)
                assertTrue("Quick actions do not overlap", bounds.left >= previousRight)
                assertTrue("Quick action fits in menu", bounds.right <= menu.right)
                previousRight = bounds.right
            }
            capture("local-$value")
        }
        compose.runOnIdle { fontScale = 1.5f; dark = true }
        assertTrue("System font remains effective", managerTextHeight() > baseTextHeight)
        capture("local-large-dark")
        androidx.test.espresso.Espresso.pressBack()
        compose.onNodeWithTag("tested-top-menu").assertDoesNotExist()
        compose.runOnIdle { assertTrue(hits.isEmpty()) }
    }

    @Test fun keepassBusyAndReadOnlyStatesPreserveEveryActionGate() {
        variant = "keepass"; percent = 130; fontScale = 1.5f; dark = true
        mount()
        capture("keepass-large")
        compose.runOnIdle { busy = true }
        listOf("save", "merge", "reload").forEach { compose.onNodeWithTag("keepass-file-$it").assertIsNotEnabled() }
        compose.runOnIdle { busy = false; writable = false }
        compose.onNodeWithTag("keepass-file-save").assertIsNotEnabled()
        compose.onNodeWithTag("keepass-file-merge").assertIsNotEnabled()
        compose.onNodeWithTag("keepass-file-reload").assertIsEnabled()
        compose.runOnIdle { available = false }
        compose.onNodeWithTag("keepass-file-reload").assertIsNotEnabled()
        compose.runOnIdle { available = true; writable = true }
        for (name in listOf("save", "merge", "reload")) {
            compose.onNodeWithTag("keepass-file-$name").performScrollTo().performClick()
            compose.runOnIdle { assertEquals(name, hits.last()); expanded = true }
        }
        compose.runOnIdle { assertEquals(listOf("save", "merge", "reload"), hits) }
    }

    @Test fun oneOrTwoQuickActionsUseLabelsAndThreeUseTheTopStrip() {
        quickActionCount = 1
        mount()
        val scan = compose.activity.getString(R.string.passkey_scan_qr_menu_title)
        val archive = compose.activity.getString(R.string.archive_page_title)
        val trash = compose.activity.getString(R.string.timeline_trash_title)
        compose.onNodeWithText(scan).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("scan"), hits); quickActionCount = 2; expanded = true }
        compose.onNodeWithText(scan).assertIsDisplayed()
        compose.onNodeWithText(archive).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("scan", "archive"), hits); quickActionCount = 3; expanded = true }
        listOf(scan, archive, trash).forEach { label ->
            compose.onNodeWithText(label).assertDoesNotExist()
            compose.onNodeWithContentDescription(label).assertIsDisplayed()
        }
        compose.onNodeWithText(compose.activity.getString(R.string.display_options_menu_title)).assertIsDisplayed()
        compose.onNodeWithContentDescription(trash).performClick()
        compose.runOnIdle { assertEquals(listOf("scan", "archive", "trash"), hits) }
    }

    @Test fun mdbxAndCommonActionsRemainReachableAtLargeScale() {
        variant = "mdbx"; percent = 130; fontScale = 1.5f
        mount(); capture("mdbx-large")
        val actions = listOf(R.string.legacy_ui_sync_mdbx to "mdbx-sync",
            R.string.mdbx_create_snapshot_menu to "snapshot", R.string.mdbx_commit_history_menu to "history",
            R.string.keepass_native_open_manager to "manager", R.string.display_options_menu_title to "display",
            R.string.passkey_scan_qr_menu_title to "scan", R.string.common_account_title to "account",
            R.string.timeline_trash_title to "trash", R.string.archive_page_title to "archive")
        actions.forEach { (label, expected) ->
            action(label).performScrollTo().assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals(expected, hits.last()); expanded = true }
        }
        compose.runOnIdle { assertEquals(actions.map { it.second }, hits) }
    }

    @Test fun bitwardenSyncStatusAndCacheConfirmationCallbackArePreserved() {
        variant = "bitwarden"; percent = 130; fontScale = 1.5f; dark = true
        mount(); capture("bitwarden-large")
        compose.runOnIdle { syncing = true }
        action(R.string.clear_bitwarden_cache_menu).assertIsNotEnabled()
        compose.onNodeWithText("${compose.activity.getString(R.string.sync_status_syncing_short)}...").assertIsNotEnabled()
        compose.runOnIdle { syncing = false }
        val actions = listOf(R.string.sync_bitwarden_database_menu to "bw-sync",
            R.string.reunlock_current_database_menu to "reunlock", R.string.lock_current_database_menu to "lock",
            R.string.clear_bitwarden_cache_menu to "cache-confirmation")
        actions.forEach { (label, expected) ->
            action(label).performScrollTo().performClick()
            compose.runOnIdle { assertEquals(expected, hits.last()); expanded = true }
        }
        compose.runOnIdle { assertEquals(actions.map { it.second }, hits) }
    }
}
