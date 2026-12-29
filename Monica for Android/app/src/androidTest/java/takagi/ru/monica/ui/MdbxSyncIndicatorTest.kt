package takagi.ru.monica.ui

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import androidx.compose.ui.semantics.SemanticsProperties
import kotlinx.coroutines.*
import takagi.ru.monica.sync.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.MdbxSyncStatus
import takagi.ru.monica.ui.vaultv2.VaultV2QuickStatusBar
import takagi.ru.monica.viewmodel.CategoryFilter

class MdbxSyncIndicatorTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun breadcrumbSyncButtonStaysAtTrailingEdgeDuringStatusChanges() = checkPathAndSync(vault = false)

    @Test fun vaultPathAndSyncStayAlignedDuringStatusChanges() = checkPathAndSync(vault = true)

    private fun checkPathAndSync(vault: Boolean) {
        val pending = mutableStateOf(0)
        val status = mutableStateOf(MdbxSyncStatus.IN_SYNC)
        val direction = mutableStateOf(androidx.compose.ui.unit.LayoutDirection.Ltr)
        val scale = mutableStateOf(1f)
        val label = compose.activity.getString(R.string.legacy_ui_sync_mdbx)
        var clicks = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides direction.value,
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, scale.value)
            ) {
                MaterialTheme {
                    androidx.compose.foundation.layout.Box(Modifier.width(320.dp)) {
                        val path = listOf(PasswordQuickFolderBreadcrumb("fixture", "Synthetic MDBX", CategoryFilter.All, true))
                        val sync = MdbxPathSyncState(-100, pending.value, false, status.value.name) { clicks++ }
                        if (vault) {
                            VaultV2QuickStatusBar(
                                false, "Synthetic MDBX", "S", path, CategoryFilter.All,
                                sync, null, null, {}, null,
                            )
                        } else {
                            PasswordQuickFolderBreadcrumbBanner(path, CategoryFilter.All, {}, sync)
                        }
                    }
                }
            }
        }
        try {
            for (layout in androidx.compose.ui.unit.LayoutDirection.entries) for (fontScale in listOf(1f, 1.5f)) {
                compose.runOnUiThread { direction.value = layout; scale.value = fontScale }
                compose.mainClock.advanceTimeBy(400)
                val emblem = compose.onNodeWithTag("mdbx-sync-emblem", useUnmergedTree = true)
                val original = emblem.fetchSemanticsNode().boundsInRoot
                val button = compose.onNodeWithContentDescription(label)
                val idleWidth = button.fetchSemanticsNode().boundsInRoot.width
                val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
                assertTrue("Button belongs on the trailing side", if (layout == androidx.compose.ui.unit.LayoutDirection.Ltr)
                    original.center.x > root.center.x else original.center.x < root.center.x)
                for (next in listOf(MdbxSyncStatus.PENDING_UPLOAD, MdbxSyncStatus.FAILED, MdbxSyncStatus.IN_SYNC)) {
                    compose.runOnUiThread { status.value = next; pending.value = if (next == MdbxSyncStatus.PENDING_UPLOAD) 2 else 0 }
                    repeat(20) {
                        compose.mainClock.advanceTimeBy(16)
                        val current = emblem.fetchSemanticsNode().boundsInRoot
                        assertEquals("Status animation must not move the action", original.center.x, current.center.x, 1f)
                    }
                    compose.mainClock.advanceTimeBy(700)
                    val bounds = button.fetchSemanticsNode().boundsInRoot
                    val path = compose.onNodeWithTag("quick-folder-path").fetchSemanticsNode().boundsInRoot
                    assertEquals("Path and sync center at $next ($layout, $fontScale)", path.center.y, bounds.center.y, 1f)
                    assertTrue("Path must remain visible", path.width > 0f)
                    val width = bounds.width
                    if (next == MdbxSyncStatus.IN_SYNC) assertEquals(idleWidth, width, 1f)
                    else if (width <= idleWidth + 1f) {
                        button.performTouchInput { longClick() }
                        compose.mainClock.advanceTimeBy(500)
                        assertTrue("Long press should reveal the status", button.fetchSemanticsNode().boundsInRoot.width > width)
                        compose.mainClock.advanceTimeBy(3600)
                        assertEquals(width, button.fetchSemanticsNode().boundsInRoot.width, 1f)
                    }
                    if (layout == androidx.compose.ui.unit.LayoutDirection.Ltr && fontScale == 1f) {
                        val prefix = if (vault) "mdbx-vault-anchor" else "mdbx-anchor"
                        File(compose.activity.cacheDir, "$prefix-${next.name}.png").outputStream().use {
                            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                    }
                }
                compose.onNodeWithContentDescription(label).assertIsDisplayed().performClick()
            }
            assertEquals(4, clicks)
        } finally { compose.mainClock.autoAdvance = true }
    }

    @Test fun cloudProgressFollowsTheRunningVaultAndShowsOnlyConfirmedResults() {
        val target = SyncTarget.MdbxVault(-System.nanoTime())
        val selected = mutableStateOf(target.databaseId)
        val release = CompletableDeferred<Unit>()
        val ready = CompletableDeferred<Unit>()
        val activity = compose.activity
        val provider = R.string.keepass_gdrive_database_badge
        val action = activity.getString(R.string.legacy_ui_sync_mdbx)
        val step = activity.getString(R.string.vault_stage_receive, 3, 8)
        val detail = activity.getString(R.string.vault_stage_segments, 3, 8)
        val summary = activity.getString(R.string.vault_stage_summary, 2, 8, 4)
        var clicks = 0
        compose.setContent {
            MaterialTheme {
                val path = listOf(PasswordQuickFolderBreadcrumb("fixture", "Personal", CategoryFilter.All, true))
                val sync = MdbxPathSyncState(selected.value, 0, false, MdbxSyncStatus.IN_SYNC.name, provider) { clicks++ }
                PasswordQuickFolderBreadcrumbBanner(path, CategoryFilter.All, {}, sync)
            }
        }
        fun capture(node: SemanticsNodeInteraction, name: String) {
            File(activity.cacheDir, "$name.png").outputStream().use {
                node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        val button = compose.onNodeWithContentDescription(action)
        val popup = compose.onNodeWithTag("cloud-sync-details")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val job = scope.launch {
            SyncTaskRunner.requestAndAwait(SyncRequest("cloud-$target", target, SyncTrigger.MANUAL, 1L)) {
                val reporter = requireNotNull(VaultSyncReporter.forTarget(target))
                reporter.report(VaultSyncStep.SCAN)
                reporter.report(VaultSyncStep.RECEIVE_SEGMENTS, 3, 8)
                ready.complete(Unit)
                release.await()
                reporter.recordPass(2, 8, 4)
            }
        }
        try {
            runBlocking { withTimeout(10_000) { ready.await() } }
            val running = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
                listOf(activity.getString(provider), step, detail).joinToString(" · "))
            compose.waitUntil(10_000) { compose.onAllNodes(running).fetchSemanticsNodes().isNotEmpty() }
            capture(compose.onRoot(), "cloud-stage")
            button.performTouchInput { longClick() }
            compose.onNodeWithText(detail).assertIsDisplayed()
            capture(popup, "cloud-details")
            compose.runOnIdle { selected.value-- }
            popup.assertDoesNotExist()
            compose.onNode(running).assertDoesNotExist()
            compose.runOnIdle { selected.value = target.databaseId }
            compose.waitUntil(10_000) { compose.onAllNodes(running).fetchSemanticsNodes().isNotEmpty() }
            button.performClick()
            popup.assertIsDisplayed()
            assertEquals(0, clicks)
            release.complete(Unit)
            runBlocking { withTimeout(10_000) { job.join() } }
            compose.waitUntil(10_000) { compose.onAllNodesWithText(summary).fetchSemanticsNodes().isNotEmpty() }
            capture(popup, "cloud-complete")
            compose.onNodeWithContentDescription(activity.getString(R.string.close)).performClick()
            button.performClick()
            compose.runOnIdle { assertEquals(1, clicks) }
        } finally {
            release.complete(Unit)
            scope.cancel()
        }
    }

    @Test fun compactCloudSyncRetainsTheFolderAndReportsKeePassErrors() {
        val activity = compose.activity
        val path = listOf("Vault", "Work", "Project").mapIndexed { index, name ->
            PasswordQuickFolderBreadcrumb(index.toString(), name, CategoryFilter.All, index == 2)
        }
        val progress = kotlinx.coroutines.flow.MutableStateFlow(VaultSyncProgress(VaultSyncStep.VERIFY))
        val failed = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                androidx.compose.foundation.layout.Box(Modifier.width(270.dp)) {
                    val state = QuickStatusKeePassSyncState(42, "Vault", takagi.ru.monica.data.KeePassSyncStatus.IN_SYNC,
                        phase = null, provider = R.string.keepass_onedrive_database_badge,
                        coordinatorPhase = if (failed.value) SyncPhase.FAILED else SyncPhase.RUNNING,
                        coordinatorErrorKind = if (failed.value) SyncErrorKind.AUTH_REQUIRED else null,
                        progress = if (failed.value) null else progress) {}
                    takagi.ru.monica.ui.password.design.PasswordLocation(path, false, {}, null, state)
                }
            }
        }
        val button = compose.onNodeWithContentDescription(activity.getString(R.string.legacy_ui_sync_keepass))
        button.assertWidthIsEqualTo(48.dp)
        compose.onNodeWithText("Project").assertIsDisplayed()
        File(activity.cacheDir, "cloud-compact.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        button.performTouchInput { longClick() }
        compose.onNodeWithText(activity.getString(R.string.vault_stage_verify)).assertIsDisplayed()
        compose.runOnIdle { failed.value = true }
        compose.onNodeWithText(activity.getString(R.string.legacy_ui_login_expired)).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.vault_stage_verify)).assertDoesNotExist()
    }

    @Test fun silentBackgroundTaskAnimatesOnlyItsVaultAndStopsOnEveryOutcome() {
        val databaseId = -System.nanoTime()
        val selected = mutableStateOf(databaseId)
        val visible = mutableStateOf(true)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val syncLabel = compose.activity.getString(R.string.legacy_ui_sync_mdbx)
        val runningLabel = compose.activity.getString(R.string.keepass_remote_sync_status_syncing)
        // Compose's auto-advance policy cancels infinite animations. Control the
        // clock before composition so bitmap checks exercise real animation frames.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme {
                if (visible.value) MdbxPathSyncActions(MdbxPathSyncState(
                    databaseId = selected.value, pendingCount = 0, isSyncing = false, onSync = {}
                ))
            }
        }
        fun waitForState(description: String) {
            compose.waitUntil(10_000) {
                compose.mainClock.advanceTimeByFrame()
                compose.onAllNodes(hasContentDescription(syncLabel) and
                    SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, description))
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
        try {
            for (outcome in listOf("success", "failure", "cancellation")) {
                val release = CompletableDeferred<Unit>()
                val started = CompletableDeferred<Unit>()
                val job = scope.launch {
                    SyncTaskRunner.requestAndAwait(SyncRequest(
                        requestId = "indicator-$databaseId-$outcome", target = SyncTarget.MdbxVault(databaseId),
                        trigger = SyncTrigger.WORKER_RECOVERY, createdAtMillis = System.currentTimeMillis(),
                        priority = SyncPriority.BACKGROUND, mode = SyncMode.SILENT
                    )) {
                        started.complete(Unit)
                        release.await()
                        when (outcome) {
                            "failure" -> throw java.io.IOException("synthetic sync failure")
                            "cancellation" -> throw CancellationException("synthetic cancellation")
                            else -> Unit
                        }
                    }
                }
                try {
                    runBlocking { withTimeout(10_000) { started.await() } }
                    waitForState(runningLabel)
                    compose.onNodeWithContentDescription(syncLabel).assertIsNotEnabled()
                    compose.mainClock.advanceTimeBy(900)
                    val first = compose.onNodeWithContentDescription(syncLabel).captureToImage().asAndroidBitmap()
                    compose.mainClock.advanceTimeBy(144)
                    val second = compose.onNodeWithContentDescription(syncLabel).captureToImage().asAndroidBitmap()
                    assertFalse("Background execution must visibly rotate the icon", first.sameAs(second))
                    compose.runOnUiThread { selected.value = databaseId - 1 }
                    waitForState("")
                    compose.runOnUiThread { selected.value = databaseId }
                    waitForState(runningLabel)
                    // Re-enter the breadcrumb while the independent worker is still running.
                    compose.runOnUiThread { visible.value = false }
                    compose.mainClock.advanceTimeByFrame()
                    compose.runOnUiThread { visible.value = true }
                    waitForState(runningLabel)
                } finally {
                    release.complete(Unit)
                    runBlocking { withTimeout(10_000) { job.join() } }
                }
                waitForState("")
                compose.onNodeWithContentDescription(syncLabel).assertIsEnabled()
                compose.mainClock.advanceTimeBy(1000)
                val first = compose.onNodeWithContentDescription(syncLabel).captureToImage().asAndroidBitmap()
                compose.mainClock.advanceTimeBy(144)
                val second = compose.onNodeWithContentDescription(syncLabel).captureToImage().asAndroidBitmap()
                assertTrue("Icon must stop after $outcome", first.sameAs(second))
            }
        } finally {
            compose.mainClock.autoAdvance = true
            scope.cancel()
        }
    }

    @Test fun failedChecksStayVisibleWithoutClaimingUnsyncedItemsAndRetryStillWorks() {
        val status = mutableStateOf(MdbxSyncStatus.IN_SYNC)
        val count = mutableStateOf(0)
        val locale = mutableStateOf(Locale.SIMPLIFIED_CHINESE)
        var retries = 0
        fun context() = compose.activity.createConfigurationContext(
            Configuration(compose.activity.resources.configuration).apply { setLocale(locale.value) })
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context()) {
                MaterialTheme {
                    Row(Modifier.width(320.dp)) {
                        MdbxPathSyncActions(MdbxPathSyncState(-1L, count.value, false, status.value.name) { retries++ })
                    }
                }
            }
        }
        fun statusLabel(label: String) = compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, label)
        )
        for (language in listOf(Locale.SIMPLIFIED_CHINESE, Locale.ENGLISH)) {
            compose.runOnIdle { locale.value = language; count.value = 3; status.value = MdbxSyncStatus.PENDING_UPLOAD }
            statusLabel(context().getString(R.string.legacy_ui_unsynced_count, 3)).assertIsDisplayed()
            for ((state, textId) in listOf(
                MdbxSyncStatus.FAILED to R.string.keepass_remote_sync_status_failed,
                MdbxSyncStatus.REMOTE_CHANGED to R.string.keepass_remote_sync_status_remote_changed,
                MdbxSyncStatus.CONFLICT to R.string.keepass_remote_sync_status_conflict,
            )) {
                compose.runOnIdle { count.value = 0; status.value = state }
                statusLabel(context().getString(textId)).assertIsDisplayed()
                statusLabel(context().getString(R.string.legacy_ui_unsynced_count, 0)).assertDoesNotExist()
                if (state == MdbxSyncStatus.FAILED) {
                    val image = compose.onRoot().captureToImage().asAndroidBitmap()
                    File(compose.activity.cacheDir, "mdbx-sync-status-${language.language}.png").outputStream().use {
                        image.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
            }
            compose.onNodeWithContentDescription(context().getString(R.string.legacy_ui_sync_mdbx)).performClick()
            compose.runOnIdle { status.value = MdbxSyncStatus.IN_SYNC }
            statusLabel(context().getString(R.string.keepass_remote_sync_status_conflict)).assertDoesNotExist()
        }
        compose.runOnIdle { assertEquals(2, retries) }
    }
}
