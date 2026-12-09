package takagi.ru.monica.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class SettingsSearchListMotionTest {
    @get:Rule val compose = createComposeRule()

    private val query = mutableStateOf("backup")
    private val picked = mutableListOf<String>()

    @Test fun retainedResultMovesThroughAnIntermediatePositionAndKeepsItsIdentity() {
        show(motion = true)
        val row = compose.onNodeWithTag("settings_search_result_webdav")
        val original = row.fetchSemanticsNode()
        val from = original.boundsInRoot.top
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { query.value = "webdav" }
            compose.mainClock.advanceTimeBy(48)
            val middleNode = row.fetchSemanticsNode()
            val mid = middleNode.boundsInRoot.top
            compose.onAllNodesWithTag("settings_search_result_schedule").assertCountEquals(0)
            compose.mainClock.advanceTimeBy(800)
            val finalNode = row.fetchSemanticsNode()
            val to = finalNode.boundsInRoot.top
            assertTrue("Expected a real move: $from -> $to", from - to > 24f)
            assertTrue("Expected visible intermediate placement, got $from -> $mid -> $to", mid in (to + 2f)..(from - 2f))
            assertEquals(original.id, middleNode.id)
            assertEquals(original.id, finalNode.id)
            row.performClick()
            compose.runOnIdle { assertEquals(listOf("webdav"), picked) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun reducedMotionPlacesTheSurvivingResultImmediately() {
        show(motion = false)
        val row = compose.onNodeWithTag("settings_search_result_webdav")
        val from = row.fetchSemanticsNode().boundsInRoot.top
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { query.value = "webdav" }
            compose.mainClock.advanceTimeBy(48)
            val now = row.fetchSemanticsNode().boundsInRoot.top
            compose.mainClock.advanceTimeBy(800)
            val to = row.fetchSemanticsNode().boundsInRoot.top
            assertTrue(from - to > 24f)
            assertTrue("Reduced motion must not keep a row in flight: $now -> $to", abs(now - to) <= 2f)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun rapidTypingUsesTheLatestResultsInsteadOfQueuingOldQueries() {
        show(motion = true)
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { query.value = "n0-match-fixture" }
            compose.mainClock.advanceTimeBy(48)
            compose.onNodeWithTag("settings_search_results_empty").assertIsDisplayed()
            compose.onAllNodesWithTag("settings_search_result_webdav").assertCountEquals(0)
            compose.runOnIdle { query.value = "local" }
            compose.mainClock.advanceTimeBy(48)
            compose.onAllNodesWithTag("settings_search_results_empty").assertCountEquals(0)
            compose.onAllNodesWithTag("settings_search_result_webdav").assertCountEquals(0)
            compose.mainClock.advanceTimeBy(800)
            compose.onNodeWithTag("settings_search_result_local").assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals(listOf("local"), picked) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun firstQueryMovesThePanelInAndClearingItImmediatelyRetiresItsControls() {
        query.value = ""
        show(motion = true)
        val row = compose.onNodeWithTag("settings_search_result_webdav")
        row.assertDoesNotExist()
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { query.value = "webdav" }
            compose.mainClock.advanceTimeBy(32)
            val entering = row.fetchSemanticsNode().boundsInRoot.top
            compose.mainClock.advanceTimeBy(800)
            val settled = row.fetchSemanticsNode().boundsInRoot.top
            assertTrue("The result panel should travel into its resting position: $entering -> $settled", entering > settled + 2f)

            compose.runOnIdle { query.value = "" }
            compose.mainClock.advanceTimeByFrame()
            row.assertDoesNotExist()
            compose.runOnIdle { query.value = "local" }
            compose.mainClock.advanceTimeBy(48)
            row.assertDoesNotExist()
            compose.mainClock.advanceTimeBy(800)
            compose.onNodeWithTag("settings_search_result_local").assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals(listOf("local"), picked) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun show(motion: Boolean) {
        compose.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.size(340.dp, 480.dp)) {
                    SearchMotionFixture(query.value, motion) { picked += it.id }
                }
            }
        }
    }
}

@Composable
internal fun SearchMotionFixture(query: String, motion: Boolean, onSelect: (SettingsSearchEntry) -> Unit) {
    val entries = remember {
        listOf(
            settingsMotionEntry("schedule", "Backup schedule"),
            settingsMotionEntry("webdav", "WebDAV backup"),
            settingsMotionEntry("local", "Local backup"),
        )
    }
    val list = rememberLazyListState()
    val groups = remember(query, entries) { groupSettingsSearchResults(searchSettings(entries, query)) }
    SettingsSearchResultsPanel(
        searchOpen = true,
        query = query,
        groupedSections = groups,
        listState = list,
        topContentPadding = 0.dp,
        dockPadding = PaddingValues(0.dp),
        onSelectResult = onSelect,
        motionEnabled = motion,
    )
}

private fun settingsMotionEntry(id: String, label: String) = SettingsSearchEntry(
    id = id,
    title = label,
    summary = "$label settings",
    path = "Settings › Data management",
    shortLocation = "Data management",
    route = id,
    category = SettingsSearchCategory.DATA_MANAGEMENT,
)
