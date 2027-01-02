package takagi.ru.monica.autofill_ng

import android.graphics.Color
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 29)
class PickerSystemBarsTest {
    @get:Rule val compose = createAndroidComposeRule<AutofillPickerActivity>()

    @Test fun emptyPickerUsesTransparentBarsAndKeepsListInsideSafeArea() {
        compose.waitUntil(10_000) { compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty() }
        val bounds = compose.onNode(hasScrollAction()).fetchSemanticsNode().boundsInWindow
        compose.runOnIdle {
            val window = compose.activity.window
            val decor = window.decorView
            val insets = requireNotNull(ViewCompat.getRootWindowInsets(decor)).getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            assertFalse(window.isStatusBarContrastEnforced)
            assertFalse(window.isNavigationBarContrastEnforced)
            assertEquals(Color.TRANSPARENT, window.statusBarColor)
            assertEquals(Color.TRANSPARENT, window.navigationBarColor)
            assertTrue(bounds.width > 0 && bounds.height > 0)
            assertTrue(bounds.top >= insets.top && bounds.bottom <= decor.height - insets.bottom)
            assertTrue(bounds.left >= insets.left && bounds.right <= decor.width - insets.right)
        }
    }
}
