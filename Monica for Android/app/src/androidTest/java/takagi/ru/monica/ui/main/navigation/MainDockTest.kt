package takagi.ru.monica.ui.main.navigation

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.NavigationBar
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.ui.LocalHapticFeedbackEnabled
import takagi.ru.monica.ui.LocalHapticFeedbackStrength
import takagi.ru.monica.ui.theme.MonicaTheme

class MainDockTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val tabs = listOf(BottomNavItem.Passwords, BottomNavItem.Authenticator, BottomNavItem.Settings)
    private val requests = mutableListOf<Int>()
    private val clicks = mutableListOf<BottomNavItem>()
    private var enabled by mutableStateOf(true)

    private fun show(reduceAnimations: Boolean = false) {
        val host = object : View(context) {
            override fun performHapticFeedback(constant: Int, flags: Int): Boolean {
                requests += constant
                return true
            }
        }
        var selected by mutableStateOf<BottomNavItem>(tabs.first())
        compose.setContent {
            Column {
                AndroidView({ host }, Modifier.size(1.dp))
                CompositionLocalProvider(
                    LocalView provides host,
                    LocalHapticFeedbackEnabled provides enabled,
                    LocalHapticFeedbackStrength provides 1,
                ) {
                    MonicaTheme(darkTheme = false) {
                        NavigationBar(Modifier.width(300.dp)) {
                            tabs.forEach { item ->
                                MainDockItem(item, selected == item, reduceAnimations) {
                                    clicks += item
                                    selected = item
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun tab(index: Int) = compose.onNodeWithText(context.getString(tabs[index].shortLabelRes()))

    @Test fun touchSwitchesOnceWhileRepeatAndCancellationStayQuiet() {
        show()
        tab(0).assertIsSelected()
        tab(1).performTouchInput { down(center) }
        tab(0).assertIsSelected()
        tab(1).performTouchInput {
            moveTo(center.copy(x = -width.toFloat()))
            up()
        }
        tab(0).assertIsSelected()
        compose.runOnIdle {
            assertEquals(0, requests.size)
            assertEquals(0, clicks.size)
        }
        tab(1).performTouchInput { click() }
        tab(1).assertIsSelected().performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(listOf(tabs[1], tabs[1]), clicks)
            assertEquals(listOf(HapticFeedbackConstants.CONTEXT_CLICK), requests)
        }
    }

    @Test fun reducedMotionAndDisabledHapticsStillAllowNavigation() {
        show(reduceAnimations = true)
        compose.runOnIdle { enabled = false }
        tab(2).performClick()
        tab(2).assertIsSelected()
        compose.runOnIdle {
            assertEquals(listOf(tabs[2]), clicks)
            assertEquals(0, requests.size)
        }
    }
}
