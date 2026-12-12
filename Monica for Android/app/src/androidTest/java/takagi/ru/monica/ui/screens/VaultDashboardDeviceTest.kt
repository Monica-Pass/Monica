package takagi.ru.monica.ui.screens

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.KeePassUriPermissionState

/** Exercises the actual redesigned dashboards, including their expanded actions. */
class VaultDashboardDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun stableWindow() { compose.awaitVaultPortraitHost() }
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val events = mutableListOf<String>()
    private val large = mutableStateOf(false)
    private fun label(id: Int) = context.getString(id)
    private fun capture(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(context.getExternalFilesDir(null), "dashboard-$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }

    private fun assertToolbarLayout(primaryMatcher: SemanticsMatcher, primaryLabel: String, secondaryLabels: List<String>) {
        val primary = compose.onNode(primaryMatcher).performScrollTo().assertIsDisplayed()
        compose.waitForIdle()
        val primaryBounds = primary.fetchSemanticsNode().boundsInRoot
        val secondaryBounds = secondaryLabels.map { description ->
            compose.onNode(hasContentDescription(description) and hasClickAction())
                .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        val first = secondaryBounds.first()
        secondaryBounds.forEach { bounds ->
            assertEquals("Companion buttons must have equal heights", first.height, bounds.height, 1f)
            assertEquals("Companion buttons must have equal widths", first.width, bounds.width, 1f)
            assertEquals("Companion buttons must align vertically", first.top, bounds.top, 1f)
        }
        if (kotlin.math.abs(primaryBounds.center.y - first.center.y) <= 1f) {
            assertEquals("Every button in the same toolbar row must have equal height", primaryBounds.height, first.height, 1f)
        } else {
            assertTrue("A stacked primary action must sit entirely above the icon row", primaryBounds.bottom <= first.top + 1f)
        }
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNode(hasText(primaryLabel) and hasAnyAncestor(primaryMatcher), useUnmergedTree = true)
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue("Primary action must have a text layout", layouts.isNotEmpty())
        // Centered Text can retain a wider paragraph than its measured node in Compose's
        // layout cache. Check visible glyph spans and character coverage, not paragraph width.
        fun complete(layout: androidx.compose.ui.text.TextLayoutResult): Boolean =
            !layout.didOverflowHeight &&
                layout.getLineEnd(layout.lineCount - 1, visibleEnd = true) == primaryLabel.length &&
                (0 until layout.lineCount).all { line ->
                    !layout.isLineEllipsized(line) &&
                        layout.getLineRight(line) - layout.getLineLeft(line) <= layout.size.width + 1f
                }
        if (layouts.any { !complete(it) }) {
            val name = "toolbar-overflow-${if (primaryLabel == label(R.string.keepass_native_open_manager)) "keepass" else "mdbx"}"
            capture(name)
            File(context.getExternalFilesDir(null), "$name.txt").writeText(
                "primary=$primaryBounds companions=$secondaryBounds\n" + layouts.joinToString("\n") {
                    "size=${it.size} constraints=${it.layoutInput.constraints} density=${it.layoutInput.density} style=${it.layoutInput.style} lines=${it.lineCount} widthOverflow=${it.didOverflowWidth} heightOverflow=${it.didOverflowHeight} line0=${it.getLineLeft(0)}..${it.getLineRight(0)} top=${it.getLineTop(0)} bottom=${it.getLineBottom(0)} ellipsis=${it.isLineEllipsized(0)}"
                })
        }
        assertTrue("Primary action must remain complete, without clipping or ellipsis", layouts.all(::complete))
    }

    @Composable private fun Theme(content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalDensity provides Density(LocalDensity.current.density, if (large.value) 1.5f else 1f),
            LocalLayoutDirection provides if (large.value) LayoutDirection.Rtl else LayoutDirection.Ltr,
        ) {
            MonicaTheme(darkTheme = large.value) {
                Surface(modifier = Modifier.fillMaxSize(), color = databaseManagementPageBackgroundColor()) {
                    content()
                }
            }
        }
    }

    @Test fun keepassDashboardFiltersDriveAndRoutesExpandedActions() {
        val source = mutableStateOf<KeePassManagementSource?>(null)
        val local = LocalKeePassDatabase(id = 1, name = "Personal vault", filePath = "/synthetic/local.kdbx", isDefault = true)
        val remote = local.copy(id = 2, name = "WebDAV vault", isDefault = false,
            sourceType = KeePassDatabaseSourceType.REMOTE_WEBDAV, lastSyncStatus = KeePassSyncStatus.CONFLICT)
        val google = local.copy(id = 3, name = "Shared Google vault", isDefault = false, sourceType = KeePassDatabaseSourceType.REMOTE_GOOGLE_DRIVE)
        compose.setContent { Theme {
            KeePassExpressiveManagementDashboard(
                allDatabases = listOf(local, remote, google), selectedSource = source.value,
                onSelectSource = { source.value = it }, verificationStates = emptyMap(), uriPermissionStates = emptyMap(),
                permissionResolver = { KeePassUriPermissionState.READ_WRITE }, onReorder = {},
                onOpenNativeManager = { events += "browse:${it.id}" }, onOpenDatabaseDetail = { events += "details:${it.id}" },
                onSyncRemote = { events += "sync:${it.id}" }, onResolveConflict = { events += "conflict:${it.id}" },
                onRepairPermission = {}, onSetDefault = { events += "default:${it.id}" },
                onRequestDelete = { events += "remove:${it.id}" }, onCreateForSource = {}, onOpenForSource = {}, onOpenAddSheet = {},
            )
        } }
        compose.onNodeWithTag("keepass_filter_googledrive").performScrollTo().performClick()
        compose.onNodeWithTag("keepass_database_3").assertIsDisplayed()
        compose.onNodeWithText(local.name).assertDoesNotExist()
        compose.onNodeWithText(remote.name).assertDoesNotExist()
        compose.onNodeWithTag("keepass_filter_all").performScrollTo().performClick()
        capture("keepass-collapsed")
        compose.onNode(hasText(local.name) and hasClickAction()).performClick()
        compose.onNodeWithTag("keepass_card_browse_1").performScrollTo().performClick()
        compose.onNodeWithTag("keepass_card_details_1").performScrollTo().performClick()
        assertToolbarLayout(hasTestTag("keepass_card_browse_1"), label(R.string.keepass_native_open_manager),
            listOf(label(R.string.remove_database)))
        capture("keepass-expanded")
        compose.onNodeWithTag("keepass_hub").performScrollToNode(hasTestTag("keepass_filter_webdav"))
        compose.onNodeWithTag("keepass_filter_webdav").performClick()
        compose.onNodeWithText(local.name).assertDoesNotExist()
        compose.onNode(hasText(remote.name) and hasClickAction()).performClick()
        compose.onNodeWithContentDescription(label(R.string.remove_database)).performScrollTo().performClick()
        compose.onNodeWithContentDescription(label(R.string.set_as_default)).performScrollTo().performClick()
        compose.onAllNodes(hasText(label(R.string.keepass_conflict_review)) and hasClickAction()).onLast().performScrollTo().performClick()
        assertEquals(listOf("browse:1", "details:1", "remove:2", "default:2", "conflict:2"), events)
        assertFalse(events.any { it.startsWith("sync:") })
        compose.runOnIdle { large.value = true }
        compose.onNodeWithTag("keepass_card_browse_2").performScrollTo().assertIsDisplayed()
        assertToolbarLayout(hasTestTag("keepass_card_browse_2"), label(R.string.keepass_native_open_manager),
            listOf(label(R.string.sync_now), label(R.string.set_as_default), label(R.string.remove_database)))
        capture("keepass-dark-rtl-large")
    }

    @Test fun mdbxDashboardExpansionPreservesNativeDetailsAndDeleteCallbacks() {
        val source = mutableStateOf<MdbxManagerSource?>(null)
        val row = LocalMdbxDatabase(id = 1, name = "Personal MDBX", filePath = "/synthetic/local.mdbx",
            engineType = MdbxEngineType.RUST_MDBX2.name, isDefault = true)
        compose.setContent { Theme {
            MdbxExpressiveManagementDashboard(
                allDatabases = listOf(row), localDatabases = listOf(row), webDavDatabases = emptyList(), oneDriveDatabases = emptyList(),
                selectedSource = source.value, onSelectSource = { source.value = it }, listState = rememberLazyListState(),
                conflictCounts = emptyMap(), diagnostics = emptyMap(), onReorder = {},
                onSync = { events += "sync" }, onSetDefault = { events += "default" }, onDelete = { events += "delete" },
                onMigrate = { events += "migrate" }, onOpenDetails = { events += "details" }, onOpenConflicts = {},
                onOpenHealth = {}, onOpenSnapshots = { events += "snapshots" }, onOpenCommitHistory = { events += "history" },
                onOpenNative = { events += "native" }, onCreateForSource = {}, onOpenForSource = {}, onOpenAddSheet = {},
            )
        } }
        capture("mdbx-collapsed")
        compose.onNode(hasText(row.name) and hasClickAction()).performClick()
        compose.onNodeWithContentDescription(label(R.string.mdbx_native_title)).performScrollTo().performClick()
        compose.onAllNodes(hasText(label(R.string.mdbx_ui_database_information)) and hasClickAction()).onLast().performScrollTo().performClick()
        compose.onNodeWithContentDescription(label(R.string.mdbx_delete)).performScrollTo().performClick()
        assertEquals(listOf("native", "details", "delete"), events)
        assertToolbarLayout(hasContentDescription(label(R.string.mdbx_sync_status_label)) and hasClickAction(),
            label(R.string.mdbx_sync_status_label), listOf(label(R.string.mdbx_native_title), label(R.string.mdbx_delete)))
        capture("mdbx-expanded")
        compose.runOnIdle { large.value = true }
        compose.onNodeWithContentDescription(label(R.string.mdbx_delete)).performScrollTo().assertIsDisplayed()
        assertToolbarLayout(hasContentDescription(label(R.string.mdbx_sync_status_label)) and hasClickAction(),
            label(R.string.mdbx_sync_status_label), listOf(label(R.string.mdbx_native_title), label(R.string.mdbx_delete)))
        capture("mdbx-dark-rtl-large")
    }
}
