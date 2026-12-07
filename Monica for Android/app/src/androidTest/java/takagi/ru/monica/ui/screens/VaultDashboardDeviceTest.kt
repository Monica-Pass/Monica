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

    @Composable private fun Theme(content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalDensity provides Density(LocalDensity.current.density, if (large.value) 1.5f else 1f),
            LocalLayoutDirection provides if (large.value) LayoutDirection.Rtl else LayoutDirection.Ltr,
        ) { MonicaTheme(darkTheme = large.value, content = content) }
    }

    @Test fun keepassDashboardFiltersLegacyMetadataAndRoutesExpandedActions() {
        val source = mutableStateOf<KeePassManagementSource?>(null)
        val local = LocalKeePassDatabase(id = 1, name = "Personal vault", filePath = "/synthetic/local.kdbx", isDefault = true)
        val remote = local.copy(id = 2, name = "WebDAV vault", isDefault = false,
            sourceType = KeePassDatabaseSourceType.REMOTE_WEBDAV, lastSyncStatus = KeePassSyncStatus.CONFLICT)
        val unsupported = local.copy(id = 3, name = "Unsupported legacy vault", sourceType = KeePassDatabaseSourceType.REMOTE_GOOGLE_DRIVE)
        compose.setContent { Theme {
            KeePassExpressiveManagementDashboard(
                allDatabases = listOf(local, remote, unsupported), selectedSource = source.value,
                onSelectSource = { source.value = it }, verificationStates = emptyMap(), uriPermissionStates = emptyMap(),
                permissionResolver = { KeePassUriPermissionState.READ_WRITE }, onReorder = {},
                onOpenNativeManager = { events += "browse:${it.id}" }, onOpenDatabaseDetail = { events += "details:${it.id}" },
                onSyncRemote = { events += "sync:${it.id}" }, onResolveConflict = { events += "conflict:${it.id}" },
                onRepairPermission = {}, onSetDefault = { events += "default:${it.id}" },
                onRequestDelete = { events += "remove:${it.id}" }, onCreateForSource = {}, onOpenForSource = {}, onOpenAddSheet = {},
            )
        } }
        compose.onNodeWithText(unsupported.name).assertDoesNotExist()
        compose.onNodeWithText("Google Drive").assertDoesNotExist()
        capture("keepass-collapsed")
        compose.onNode(hasText(local.name) and hasClickAction()).performClick()
        compose.onNodeWithTag("keepass_card_browse_1").performScrollTo().performClick()
        compose.onNodeWithTag("keepass_card_details_1").performScrollTo().performClick()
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
        capture("mdbx-expanded")
        compose.runOnIdle { large.value = true }
        compose.onNodeWithContentDescription(label(R.string.mdbx_delete)).performScrollTo().assertIsDisplayed()
        capture("mdbx-dark-rtl-large")
    }
}
