package takagi.ru.monica.ui

import android.os.SystemClock
import android.view.Choreographer
import android.view.accessibility.AccessibilityNodeInfo
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.*
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.viewmodel.CategoryFilter

/** Uses Android's real Choreographer clock, not Compose's auto-advanced test clock.
 * Main-thread intervals are diagnostic data, not physical-device/display FPS claims. */
@RunWith(AndroidJUnit4::class)
class FilterMenuMotionBenchmark {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val open = mutableStateOf(false)
    private val filter = mutableStateOf<CategoryFilter>(CategoryFilter.Local)
    private val favorite = mutableStateOf(false)
    private val selectedTypes = mutableStateOf(emptySet<PasswordPageContentType>())
    private val order = mutableStateOf(listOf(PasswordListQuickFilterItem.FAVORITE,
        PasswordListQuickFilterItem.TWO_FA, PasswordListQuickFilterItem.NOTES,
        PasswordListQuickFilterItem.UNCATEGORIZED, PasswordListQuickFilterItem.LOCAL_ONLY))
    private val categories = (1..5).map { Category(id = it.toLong(), name = "Folder %02d".format(it)) }
    private val folders = categories.map { PasswordQuickFolderShortcut("local-${it.id}", it.name, "", false,
        CategoryFilter.Custom(it.id), null, it) }
    private val databases = (1..8).map { LocalKeePassDatabase(it.toLong(), "Vault $it", "synthetic-$it") }
    private val intrinsicCalls = AtomicInteger()
    private val measureCalls = AtomicInteger()
    private val probe = object : LayoutModifier {
        override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
            measureCalls.incrementAndGet()
            val p = measurable.measure(constraints)
            return layout(p.width, p.height) { p.placeRelative(0, 0) }
        }
        override fun IntrinsicMeasureScope.minIntrinsicWidth(m: IntrinsicMeasurable, h: Int): Int {
            intrinsicCalls.incrementAndGet(); return m.minIntrinsicWidth(h)
        }
        override fun IntrinsicMeasureScope.maxIntrinsicWidth(m: IntrinsicMeasurable, h: Int): Int {
            intrinsicCalls.incrementAndGet(); return m.maxIntrinsicWidth(h)
        }
        override fun IntrinsicMeasureScope.minIntrinsicHeight(m: IntrinsicMeasurable, w: Int): Int {
            intrinsicCalls.incrementAndGet(); return m.minIntrinsicHeight(w)
        }
        override fun IntrinsicMeasureScope.maxIntrinsicHeight(m: IntrinsicMeasurable, w: Int): Int {
            intrinsicCalls.incrementAndGet(); return m.maxIntrinsicHeight(w)
        }
    }
    @Composable private fun Fixture() {
        MonicaTheme(darkTheme = false) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                Box(Modifier.size(48.dp)) {
                    PasswordFilterPanel(open.value, { open.value = false }) {
                        Box(Modifier.then(probe)) {
                PasswordListCategoryChipMenu(
                    currentFilter = filter.value,
                    keepassDatabases = databases,
                    mdbxDatabases = emptyList(),
                    bitwardenVaults = emptyList(),
                    configuredQuickFilterItems = order.value,
                    quickFilterFavorite = favorite.value,
                    onQuickFilterFavoriteChange = { favorite.value = it },
                    quickFilter2fa = false,
                    onQuickFilter2faChange = {},
                    quickFilterNotes = false,
                    onQuickFilterNotesChange = {},
                    quickFilterPasskey = false,
                    onQuickFilterPasskeyChange = {},
                    quickFilterBoundNote = false,
                    onQuickFilterBoundNoteChange = {},
                    quickFilterAttachments = false,
                    onQuickFilterAttachmentsChange = {},
                    quickFilterUncategorized = false,
                    onQuickFilterUncategorizedChange = {},
                    quickFilterLocalOnly = false,
                    onQuickFilterLocalOnlyChange = {},
                    quickFilterManualStackOnly = false,
                    onQuickFilterManualStackOnlyChange = {},
                    quickFilterNeverStack = false,
                    onQuickFilterNeverStackChange = {},
                    quickFilterUnstacked = false,
                    onQuickFilterUnstackedChange = {},
                    aggregateSelectedTypes = selectedTypes.value,
                    aggregateVisibleTypes = emptyList(),
                    onToggleAggregateType = { type -> selectedTypes.value = if (type in selectedTypes.value) selectedTypes.value - type else selectedTypes.value + type },
                    quickFolderShortcuts = folders,
                    topModulesOrder = listOf(PasswordListTopModule.QUICK_FOLDERS, PasswordListTopModule.QUICK_FILTERS),
                    onTopModulesOrderChange = {},
                    onQuickFilterItemsOrderChange = { order.value = it },
                    launchAnchorBounds = null,
                    onDismiss = { open.value = false },
                    onSelectFilter = { filter.value = it },
                    categories = categories,
                    onRenameCategory = { _, _ -> },
                    onDeleteCategory = {},
                    onCreateCategory = {},
                )
                        }
                    }
                }
            }
        }
    }
    private fun click(text: String) {
        val deadline = SystemClock.uptimeMillis() + 5000
        fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null) return null
            if (node.text?.toString() == text || node.contentDescription?.toString() == text) return node
            for (i in 0 until node.childCount) find(node.getChild(i))?.let { return it }
            return null
        }
        while (SystemClock.uptimeMillis() < deadline) {
            var node = find(instrumentation.uiAutomation.rootInActiveWindow)
            while (node != null && !node.isClickable) node = node.parent
            if (node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return
            Thread.sleep(30)
        }
        error("Missing clickable fixture action: $text")
    }
    private fun capture(name: String) {
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        try { File(context.filesDir, "filter-motion").apply { mkdirs() }.resolve("$name.png")
            .outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        } finally { bitmap.recycle() }
    }
    @Test fun measureRealClockPopupSectionsAndFolderActions() {
        val settings = SettingsManager(context)
        runBlocking {
            settings.updateCategoryMenuQuickFiltersExpanded(true)
            settings.updateCategoryMenuFoldersExpanded(true)
        }
        val rows = JSONArray()
        val intervals = mutableListOf<Double>()
        var running = false
        var previous = 0L
        val frames = object : Choreographer.FrameCallback {
            override fun doFrame(time: Long) {
                if (!running) return
                if (previous != 0L) intervals += (time - previous) / 1e6
                previous = time
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
        fun measure(name: String, action: () -> Unit) {
            instrumentation.runOnMainSync {
                intervals.clear(); previous = 0; intrinsicCalls.set(0); measureCalls.set(0)
                running = true; Choreographer.getInstance().postFrameCallback(frames)
            }
            action()
            Thread.sleep(460)
            instrumentation.runOnMainSync {
                running = false; Choreographer.getInstance().removeFrameCallback(frames)
                rows.put(JSONObject().put("scenario", name).put("frameIntervalsMs", JSONArray(intervals))
                    .put("intrinsicQueries", intrinsicCalls.get()).put("measurePasses", measureCalls.get()))
            }
        }
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { a ->
                a.setTurnScreenOn(true); a.setShowWhenLocked(true)
                a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                a.setContent { Fixture() }
            }
            try {
                repeat(6) { i ->
                    measure(if (i == 0) "open-cold" else "open-warm") { instrumentation.runOnMainSync { open.value = true } }
                    if (i == 0) capture("filter-open")
                    measure("close") { instrumentation.runOnMainSync { open.value = false } }
                }
                instrumentation.runOnMainSync { open.value = true }; Thread.sleep(500)
                repeat(4) {
                    measure("database-expand") { click(context.getString(R.string.category_selection_menu_databases)) }
                    measure("database-collapse") { click(context.getString(R.string.category_selection_menu_databases)) }
                }
                repeat(4) {
                    measure("folders-collapse") { click(context.getString(R.string.category_selection_menu_folders)) }
                    measure("folders-expand") { click(context.getString(R.string.category_selection_menu_folders)) }
                }
                click(context.getString(R.string.edit)); Thread.sleep(250)
                repeat(4) {
                    measure("folder-actions-open") { click("Folder 01") }
                    if (it == 0) capture("folder-actions")
                    measure("folder-actions-close") { click(context.getString(R.string.cancel)) }
                }
                instrumentation.runOnMainSync { assertEquals(CategoryFilter.Local, filter.value) }
                capture("filter-open-stable")
            } finally {
                instrumentation.runOnMainSync { running = false; Choreographer.getInstance().removeFrameCallback(frames) }
                val report = JSONObject().put("samples", rows).put("clock", "Android Choreographer")
                    .put("frameInterpretation", "Main-thread frame callback intervals; includes idle tail, not presentation FPS")
                    .put("density", context.resources.displayMetrics.density)
                File(context.filesDir, "filter-motion").apply { mkdirs() }.resolve("benchmark.json").writeText(report.toString(2))
            }
        }
        assertEquals(36, rows.length())
        if (InstrumentationRegistry.getArguments().getString("expectNoFilterIntrinsics") == "true") {
            assertEquals("Known-width filter popup must not perform intrinsic measurement of its entire content", 0,
                (0 until rows.length()).sumOf { rows.getJSONObject(it).getInt("intrinsicQueries") })
        }
    }
}
