package takagi.ru.monica.keepass

import takagi.ru.monica.R
import takagi.ru.monica.ui.password.KeePassListRead
import takagi.ru.monica.ui.password.KeePassListSource
import takagi.ru.monica.ui.password.KeePassListTransition
import takagi.ru.monica.ui.password.withListTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.ui.PasswordQuickFolderBreadcrumb
import takagi.ru.monica.ui.PasswordQuickFolderBreadcrumbBanner
import takagi.ru.monica.ui.components.UnifiedMoveAction
import takagi.ru.monica.ui.password.PasswordBatchDeleteGlobalProgressState
import takagi.ru.monica.ui.password.PasswordBatchTransferGlobalProgressState
import takagi.ru.monica.ui.password.KeePassFileActions
import takagi.ru.monica.ui.password.KeePassFileMenuItems
import takagi.ru.monica.ui.password.rememberKeePassFileActions
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.ui.vaultv2.VaultV2QuickStatusBar
import takagi.ru.monica.viewmodel.CategoryFilter

class KeePassPathStatusUiTest {
    @get:Rule val compose = createComposeRule()
    private val filter = CategoryFilter.KeePassDatabase(42)
    private val breadcrumbs = listOf(PasswordQuickFolderBreadcrumb("fixture", "Synthetic path", filter, true))

    @Test fun deepPathNavigatesByIdentityAndRemoteSyncRevealsWithoutMovingList() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = CategoryFilter.KeePassGroupFilter(42, "Work", java.util.UUID.randomUUID().toString())
        val child = CategoryFilter.KeePassGroupFilter(42, "Work/Team")
        val leaf = CategoryFilter.KeePassGroupFilter(42, "Work/Team/Project")
        val path = listOf(breadcrumbs.single().copy(isCurrent = false),
            PasswordQuickFolderBreadcrumb("a", "Work", first, false),
            PasswordQuickFolderBreadcrumb("b", "Team", child, false),
            PasswordQuickFolderBreadcrumb("c", "Long project name", leaf, true))
        val letter = mutableStateOf("A")
        var clicked: CategoryFilter? = null
        var synced = 0
        compose.setContent { MonicaTheme { Column(Modifier.width(340.dp)) {
            val sync = takagi.ru.monica.ui.QuickStatusKeePassSyncState(42, "Synthetic path",
                takagi.ru.monica.data.KeePassSyncStatus.PENDING_UPLOAD, null) { synced++ }
            VaultV2QuickStatusBar(false, "Fallback", letter.value, path, leaf,
                null, null, null, { clicked = it }, null, groupSync = sync, sectionIndex = letter.value.first() - 'A')
            Text("List", Modifier.testTag("following-list"))
        } } }
        compose.onNodeWithContentDescription(context.getString(R.string.password_picker_all_folders)).performClick()
        compose.onNodeWithText("Work").performClick()
        compose.runOnIdle { assertEquals(first, clicked) }
        val button = compose.onNodeWithContentDescription(context.getString(R.string.legacy_ui_sync_keepass))
        fun listY() = compose.onNodeWithTag("following-list").fetchSemanticsNode().boundsInRoot.top
        val top = listY()
        val width = button.fetchSemanticsNode().boundsInRoot.width
        compose.mainClock.autoAdvance = false
        try {
            button.performTouchInput { longClick() }
            compose.runOnUiThread { letter.value = "J" }
            compose.mainClock.advanceTimeBy(500)
            compose.onNodeWithText("J").assertIsDisplayed()
            assertTrue(button.fetchSemanticsNode().boundsInRoot.width > width)
            assertEquals(top, listY(), 1f)
            compose.runOnUiThread { letter.value = "B" }
            compose.mainClock.advanceTimeBy(3600)
            compose.onNodeWithText("B").assertIsDisplayed()
            assertEquals(width, button.fetchSemanticsNode().boundsInRoot.width, 1f)
            assertEquals(top, listY(), 1f)
            assertEquals(0, synced)
            button.performTouchInput { click() }
            compose.mainClock.advanceTimeBy(100)
            compose.runOnIdle { assertEquals(1, synced) }
        } finally { compose.mainClock.autoAdvance = true }
    }

    @Test fun statusReplacesPathAndLockRemovesBothImmediately() {
        val state = mutableStateOf(KeePassFileState.READY)
        val available = mutableStateOf(true)
        compose.setContent { MonicaTheme { Column {
            PasswordQuickFolderBreadcrumbBanner(breadcrumbs, filter, {}, keePassFileActions =
                KeePassFileActions(state.value, true, available.value, {}, {}, {}))
            Text("Synthetic list", Modifier.testTag("following-list"))
        } } }
        compose.onNodeWithText("Synthetic path").assertExists()
        compose.onAllNodesWithTag("keepass-file-status").assertCountEquals(0)
        compose.runOnIdle { state.value = KeePassFileState.BUSY }
        compose.onNodeWithTag("keepass-file-status").assertExists()
        compose.onAllNodesWithText("Synthetic path").assertCountEquals(0)
        compose.runOnIdle { state.value = KeePassFileState.RELOADED }
        compose.onNodeWithTag("keepass-file-status").assertExists()
        compose.runOnIdle { state.value = KeePassFileState.READY }
        compose.onNodeWithText("Synthetic path").assertExists()
        compose.onAllNodesWithTag("keepass-file-status").assertCountEquals(0)
        compose.runOnIdle { available.value = false }
        compose.onAllNodesWithText("Synthetic path").assertCountEquals(0)
        compose.onAllNodesWithTag("keepass-file-status").assertCountEquals(0)
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureKeePassPath") != "true") return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        java.io.File(context.filesDir, "keepass-path-$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun narrowBatchStatusRoutesOnlyTheVisibleAction() {
        val source = "Source/" + "Long folder/".repeat(12)
        val target = "Destination/Archive"
        val path = listOf(breadcrumbs.single().copy(title = source))
        val move = PasswordBatchTransferGlobalProgressState(1L, UnifiedMoveAction.MOVE, target, 2, 10)
        val transfer = mutableStateOf<PasswordBatchTransferGlobalProgressState?>(move)
        val deletion = mutableStateOf<PasswordBatchDeleteGlobalProgressState?>(null)
        val available = mutableStateOf(true)
        val clicks = mutableListOf<Long>()
        compose.setContent { MonicaTheme {
            Column(Modifier.width(320.dp)) {
                PasswordQuickFolderBreadcrumbBanner(
                    breadcrumbs = path,
                    currentFilter = filter,
                    onNavigate = {},
                    transferState = transfer.value,
                    onTransferStatusClick = { clicks.add(requireNotNull(transfer.value).operationId) },
                    deleteState = deletion.value,
                    onDeleteStatusClick = { clicks.add(requireNotNull(deletion.value).operationId) },
                    keePassFileActions = KeePassFileActions(KeePassFileState.READY, true, available.value, {}, {}, {}),
                )
            }
        } }
        compose.onNodeWithText(target, substring = true, useUnmergedTree = true)
            .assertIsDisplayed()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { action ->
                val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                assertTrue(action(results))
                val layout = results.single()
                assertEquals(1, layout.lineCount)
                assertTrue(layout.isLineEllipsized(0))
                assertEquals(androidx.compose.ui.text.style.TextOverflow.MiddleEllipsis, layout.layoutInput.overflow)
            }
        capture("transfer")
        compose.onNodeWithText("2 / 10").assertHasClickAction().performClick()
        compose.runOnIdle { transfer.value = move.copy(operationId = 2L, action = UnifiedMoveAction.COPY, processed = 3) }
        compose.onNodeWithText("3 / 10").assertHasClickAction().performClick()
        compose.runOnIdle {
            transfer.value = null
            deletion.value = PasswordBatchDeleteGlobalProgressState(3L, 4, 10)
        }
        compose.onNodeWithText(target, substring = true).assertDoesNotExist()
        compose.onNodeWithText("4 / 10").assertHasClickAction().performClick()
        compose.runOnIdle {
            assertEquals(listOf(1L, 2L, 3L), clicks)
            available.value = false
        }
        compose.onNodeWithText("4 / 10").assertDoesNotExist()
    }

    @Test fun passwordPathKeepsOnlyAuthorizedSameVaultTrail() = exerciseTrail(false)

    @Test fun vaultPathKeepsOnlyAuthorizedSameVaultTrail() = exerciseTrail(true)

    private fun exerciseTrail(vault: Boolean) {
        val child = CategoryFilter.KeePassGroupFilter(42L, "Child")
        val nested = listOf(breadcrumbs.single().copy(isCurrent = false),
            PasswordQuickFolderBreadcrumb("child", "Child", child, true))
        val destination = mutableStateOf<CategoryFilter>(filter)
        val source = KeePassListSource(42L, "Fixture", 0L)
        val loading = KeePassListTransition("Fixture", source, false, false, true, {}, {})
        val transition = mutableStateOf<KeePassListTransition?>(null)
        val read = mutableStateOf(KeePassListRead(42L, null, emptyMap(), 1L, true, false, false, {}, {}))
        val loadingLabel = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.kp_list_loading)
        var clicked: CategoryFilter? = null
        compose.setContent { MonicaTheme {
            val path = if (destination.value == child) nested else breadcrumbs
            val actions = KeePassFileActions(KeePassFileState.READY, true, true, {}, {}, {})
                .withListTransition(transition.value, read.value)
            if (vault) VaultV2QuickStatusBar(false, "Fallback", "S", path, destination.value,
                null, null, null, { clicked = it }, actions)
            else PasswordQuickFolderBreadcrumbBanner(path, destination.value, { clicked = it }, keePassFileActions = actions)
        } }
        compose.onNodeWithText("Synthetic path").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { destination.value = child; transition.value = loading }
            compose.mainClock.advanceTimeBy(112)
            compose.onNodeWithText("Synthetic path").assertIsDisplayed()
            compose.onNodeWithContentDescription(loadingLabel).assertDoesNotExist()
            compose.onNodeWithTag("keepass-list-status").assertDoesNotExist()
            compose.runOnIdle { transition.value = null }
            compose.mainClock.advanceTimeBy(800)
            compose.onNodeWithText("Child").assertIsDisplayed()
            compose.onNodeWithContentDescription(loadingLabel).assertDoesNotExist()
            compose.onNodeWithText("Synthetic path").performClick()
            compose.runOnIdle { assertEquals(filter, clicked); destination.value = filter; transition.value = loading }
            compose.mainClock.advanceTimeBy(500)
            compose.onNodeWithContentDescription(loadingLabel).assertIsDisplayed()
            compose.onNodeWithText("Child").assertIsDisplayed()
            compose.runOnIdle { transition.value = null }
            compose.mainClock.advanceTimeBy(48)
            compose.onNodeWithText("Child").assertDoesNotExist()
            compose.runOnIdle { transition.value = loading.copy(locked = true); read.value = read.value.copy(locked = true) }
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithText("Synthetic path").assertDoesNotExist()
            compose.onNodeWithTag("keepass-list-unlock").assertExists()
            compose.runOnIdle { transition.value = loading; read.value = read.value.copy(databaseId = 43L, locked = false) }
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithTag("keepass-list-status", useUnmergedTree = true).assertExists()
            compose.onNodeWithText("Synthetic path").assertDoesNotExist()
            compose.runOnIdle { read.value = read.value.copy(visible = false) }
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithTag("keepass-list-status", useUnmergedTree = true).assertDoesNotExist()
        } finally { compose.mainClock.autoAdvance = true }
    }

    @Test fun realMergeMenuNeedsNoSourcePickerAndSuccessRestoresPath() = runBlocking {
        KeePassDeleteInvestigationTest().scenario { model, _, id, _, _ ->
            val store = requireNotNull(model.monicaKeePassStore)
            store.refresh(id)
            compose.setContent { MonicaTheme { Column {
                val actions = rememberKeePassFileActions(id, model) {}
                PasswordQuickFolderBreadcrumbBanner(breadcrumbs, filter, {}, keePassFileActions = actions)
                actions?.let { KeePassFileMenuItems(it) {} }
            } } }
            compose.onNodeWithTag("keepass-file-merge").performClick()
            compose.waitUntil(30000) { store.fileStates.value[id]?.state == KeePassFileState.MERGED }
            compose.onAllNodesWithTag("keepass-merge-source").assertCountEquals(0)
            compose.onAllNodesWithTag("keepass-merge-password").assertCountEquals(0)
            compose.onNodeWithTag("keepass-file-status").assertExists()
            compose.waitUntil(6000) { store.fileStates.value[id]?.state == KeePassFileState.READY }
            compose.onNodeWithText("Synthetic path").assertExists()
            compose.onAllNodesWithTag("keepass-file-status").assertCountEquals(0)
        }
    }

    @Test fun expiredNoticeCannotDismissANewerOperationResult() = runBlocking {
        KeePassDeleteInvestigationTest().scenario { _, service, id, _, _ ->
            val store = KeePassMonicaPasswordStore(service)
            store.refresh(id)
            store.reload(id)
            val first = requireNotNull(store.fileStates.value[id])
            store.reload(id)
            val second = requireNotNull(store.fileStates.value[id])
            store.dismissFileNotice(id, first)
            assertSame(second, store.fileStates.value[id])
            store.dismissFileNotice(id, second)
            assertEquals(KeePassFileState.READY, store.fileStates.value[id]?.state)
        }
    }

    @Test fun vaultStatusSharesPathSpaceAndLargeTextHeightMovesListSmoothly() {
        val path = listOf(breadcrumbs.single().copy(title = "Work"))
        val state = mutableStateOf(KeePassFileState.READY)
        compose.setContent { MonicaTheme {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                // Force wrapping even with short localized errors so the height animation is exercised.
                Column(Modifier.width(212.dp)) {
                    VaultV2QuickStatusBar(false, "Work", "W", path, filter,
                        null, null, null, {}, KeePassFileActions(state.value, true, true, {}, {}, {}))
                    Text("Synthetic list", Modifier.testTag("following-list"))
                }
            }
        } }
        fun listY() = compose.onNodeWithTag("following-list").fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithText("Work").assertExists()
        compose.onAllNodesWithTag("keepass-file-status").assertCountEquals(0)
        val pathY = listY()
        compose.onNodeWithText("Work").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { action ->
            val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            assertTrue(action(results))
            assertFalse("Large breadcrumb text must not be vertically clipped", results.single().didOverflowHeight)
        }
        capture("path")
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { state.value = KeePassFileState.WRITE_FAILED }
        compose.mainClock.advanceTimeBy(32)
        val startY = listY()
        compose.mainClock.advanceTimeBy(96)
        val middleY = listY()
        compose.mainClock.advanceTimeBy(500)
        val errorY = listY()
        assertTrue("Error actions should expand the path container", errorY > pathY)
        assertTrue("List must move through an intermediate height", middleY > startY && middleY < errorY)
        compose.onAllNodesWithText("Work").assertCountEquals(0)
        compose.onNodeWithTag("keepass-file-status").assertExists()
        capture("error-large-text")
        compose.runOnIdle { state.value = KeePassFileState.READY }
        compose.mainClock.advanceTimeBy(128)
        val shrinkingY = listY()
        compose.mainClock.advanceTimeBy(500)
        assertTrue(shrinkingY > pathY && shrinkingY < errorY)
        assertEquals(pathY, listY(), 1f)
        compose.mainClock.autoAdvance = true
    }
}
