package takagi.ru.monica.ui.components

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.ui.theme.MonicaTheme

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
class SheetHandleAppearanceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var open by mutableStateOf(true)
    private val handleMatcher = hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)

    @Before fun show() {
        compose.runOnUiThread { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(5_000) {
            compose.activity.hasWindowFocus() && !compose.activity.isChangingConfigurations &&
                compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        }
        compose.setContent {
            MonicaTheme(darkTheme = false) {
                if (open) MonicaModalBottomSheet(onDismissRequest = { open = false }) {
                    Box(Modifier.fillMaxWidth().height(240.dp)) { Text("Synthetic sheet") }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test fun hoveredHandleDoesNotPaintItsRectangularHitTarget() {
        val handle = compose.onNode(handleMatcher).assertIsDisplayed()
        handle.performMouseInput { enter(center); exit() }
        compose.waitForIdle()
        val idle = handle.captureToImage().asAndroidBitmap()
        handle.performMouseInput { enter(center) }
        compose.waitForIdle()
        val hovered = handle.captureToImage().asAndroidBitmap()
        try {
            assertEquals(idle.width, hovered.width)
            assertEquals(idle.height, hovered.height)
            fun difference(x: Int, y: Int): Int {
                val a = idle.getPixel(x, y); val b = hovered.getPixel(x, y)
                return listOf(0, 8, 16).maxOf { shift -> abs(((a shr shift) and 255) - ((b shr shift) and 255)) }
            }
            for ((x, y) in listOf(3 to 3, idle.width - 4 to 3,
                3 to idle.height - 4, idle.width - 4 to idle.height - 4)) {
                assertTrue("Handle feedback must not fill a square corner", difference(x, y) <= 2)
            }
            assertTrue("Keep visible hover feedback", difference(idle.width / 2, idle.height / 4) > 3)
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            File(context.getExternalFilesDir(null), "autofill-handle-hover.png").outputStream().use {
                hovered.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally {
            idle.recycle(); hovered.recycle()
            handle.performMouseInput { exit() }
        }
    }

    @Test fun officialHandleRetainsClickAndAccessibilityDismissActions() {
        compose.onNode(handleMatcher).performClick()
        compose.waitUntil(5_000) { !open }
        compose.runOnIdle { open = true }
        compose.onNode(handleMatcher).performSemanticsAction(SemanticsActions.Dismiss) { assertTrue(it()) }
        compose.waitUntil(5_000) { !open }
    }
}
