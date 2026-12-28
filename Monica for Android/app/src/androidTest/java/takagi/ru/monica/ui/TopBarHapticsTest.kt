package takagi.ru.monica.ui

import android.view.HapticFeedbackConstants
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.R
import takagi.ru.monica.steam.ui.SteamRootTopBar
import takagi.ru.monica.ui.password.TopActionsMenuItem

@RunWith(AndroidJUnit4::class)
class TopBarHapticsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun acceptedTapsUseCurrentSettingsAndDispatchOnlyOnce() {
        var enabled by mutableStateOf(true)
        var strength by mutableIntStateOf(1)
        val requests = mutableListOf<Int>()
        val actions = mutableListOf<String>()
        compose.setContent {
            // Record View requests without depending on the emulator's vibrator hardware.
            val recorder = remember {
                object : FrameLayout(compose.activity) {
                    override fun performHapticFeedback(constant: Int, flags: Int): Boolean {
                        requests.add(constant)
                        return true
                    }
                }
            }
            AndroidView(factory = { recorder }, modifier = Modifier.size(1.dp))
            CompositionLocalProvider(
                LocalView provides recorder,
                LocalHapticFeedbackEnabled provides enabled,
                LocalHapticFeedbackStrength provides strength,
            ) {
                MaterialTheme {
                    Column {
                        SteamRootTopBar(
                            title = "Steam", searchQuery = "", onSearchQueryChange = {},
                            isSearchExpanded = false, onSearchExpandedChange = {}, searchHint = "Search",
                            pendingConfirmationCount = 2, onOpenSearch = { actions.add("search") },
                            onOpenStorageSourceMenu = { actions.add("sources") }, storageSourceMenu = {},
                            onOpenTopActionsMenu = { actions.add("more") }, topActionsMenu = {},
                        )
                        TopActionsMenuItem(
                            text = { Text("Action") }, onClick = { actions.add("item") },
                            modifier = Modifier.testTag("item"),
                        )
                        TopActionsMenuItem(
                            text = { Text("Disabled") }, onClick = { actions.add("disabled") },
                            modifier = Modifier.testTag("disabled"), enabled = false,
                        )
                    }
                }
            }
        }
        fun tap(id: Int) {
            compose.onNodeWithContentDescription(compose.activity.getString(id)).performTouchInput { click() }
        }
        tap(R.string.database_source_label)
        tap(R.string.topbar_search_hint)
        tap(R.string.more_options)
        compose.runOnIdle {
            assertEquals(listOf("sources", "search", "more"), actions)
            assertEquals(List(3) { HapticFeedbackConstants.CONTEXT_CLICK }, requests)
            requests.clear()
            actions.clear()
            strength = 2
        }
        compose.onNodeWithTag("item").performTouchInput { click() }
        compose.onNodeWithTag("disabled").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(listOf("item"), actions)
            assertEquals(listOf(HapticFeedbackConstants.LONG_PRESS), requests)
            enabled = false
        }
        tap(R.string.topbar_search_hint)
        compose.runOnIdle {
            assertEquals(listOf("item", "search"), actions)
            assertEquals(1, requests.size)
        }
    }
}
