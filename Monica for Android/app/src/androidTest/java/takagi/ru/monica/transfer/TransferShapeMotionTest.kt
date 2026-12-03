package takagi.ru.monica.transfer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.theme.MonicaTheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class TransferShapeMotionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun changingFormatHasIntermediateGeometryAndReducedMotionFinishesImmediately() {
        var selected by mutableStateOf(false)
        var reduced by mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalReduceAnimations provides reduced) {
                MonicaTheme {
                    val target = if (selected) MaterialShapes.Gem else MaterialShapes.Cookie9Sided
                    Column(Modifier.background(Color.White)) {
                        Box(Modifier.size(88.dp).testTag("actual").clip(rememberDynamicPolygonShape(target)).background(Color.Black))
                        Box(Modifier.size(88.dp).testTag("expected").clip(target.toShape()).background(Color.Black))
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        val start = compose.onNodeWithTag("actual").captureToImage().asAndroidBitmap()
        compose.runOnUiThread { selected = true }
        compose.mainClock.advanceTimeBy(96)
        val middle = compose.onNodeWithTag("actual").captureToImage().asAndroidBitmap()
        assertFalse("Format selection must produce an intermediate silhouette", start.sameAs(middle))
        assertFalse("Morph must not jump directly to the destination", middle.sameAs(compose.onNodeWithTag("expected").captureToImage().asAndroidBitmap()))
        compose.runOnUiThread { reduced = true }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        assertTrue("Reduced motion must finish an interrupted morph", compose.onNodeWithTag("actual").captureToImage().asAndroidBitmap()
            .sameAs(compose.onNodeWithTag("expected").captureToImage().asAndroidBitmap()))
        compose.mainClock.autoAdvance = true
    }
}
