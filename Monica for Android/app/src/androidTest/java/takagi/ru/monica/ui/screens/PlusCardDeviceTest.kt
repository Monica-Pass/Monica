package takagi.ru.monica.ui.screens

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.MonicaPlusCard
import takagi.ru.monica.ui.theme.MonicaTheme

/** Checks readable status and a single navigation action at narrow/large-text sizes. */
class PlusCardDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun stableWindow() { compose.awaitVaultPortraitHost() }
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun activeCardRemainsReadableAndClickable() = verifyCard(true)
    @Test fun inactiveCardRemainsReadableAndClickable() = verifyCard(false)

    private fun verifyCard(active: Boolean) {
        val mode = mutableStateOf(0)
        var clicks = 0
        val locales = listOf(Locale.SIMPLIFIED_CHINESE, Locale.SIMPLIFIED_CHINESE, Locale("ar"), Locale("ar"))
        compose.setContent {
            val current = mode.value
            val configuration = Configuration(context.resources.configuration).apply { setLocale(locales[current]) }
            CompositionLocalProvider(
                LocalContext provides context.createConfigurationContext(configuration),
                LocalConfiguration provides configuration,
                LocalDensity provides Density(LocalDensity.current.density, if (current >= 2) 1.5f else 1f),
                LocalLayoutDirection provides if (current >= 2) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                MonicaTheme(darkTheme = current % 2 == 1) {
                    Surface(Modifier.width(320.dp).testTag("plus-preview")) {
                        Box { MonicaPlusCard(isPlusActivated = active, onClick = { clicks++ }) }
                    }
                }
            }
        }
        for (current in 0..3) {
            compose.runOnIdle { mode.value = current }
            compose.waitForIdle()
            val configuration = Configuration(context.resources.configuration).apply { setLocale(locales[current]) }
            val localized = context.createConfigurationContext(configuration)
            val title = localized.getString(R.string.plus_title)
            val status = localized.getString(if (active) R.string.plus_subtitle_active else R.string.plus_subtitle_inactive)
            for (text in listOf(title, status)) {
                val layouts = mutableListOf<TextLayoutResult>()
                compose.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
                    .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                assertTrue("Text layout must be available", layouts.isNotEmpty())
                assertTrue("Plus title/status must be complete at 320dp", layouts.all { layout ->
                    !layout.didOverflowHeight && layout.lineCount > 0 &&
                        layout.getLineEnd(layout.lineCount - 1, visibleEnd = true) == text.length &&
                        (0 until layout.lineCount).all { line ->
                            !layout.isLineEllipsized(line) &&
                                layout.getLineRight(line) - layout.getLineLeft(line) <= layout.size.width + 1f
                        }
                })
            }
            compose.onNode(hasText(title) and hasClickAction()).performClick()
            compose.runOnIdle { assertEquals(current + 1, clicks) }
            val bitmap = compose.onNodeWithTag("plus-preview").captureToImage().asAndroidBitmap()
            File(context.getExternalFilesDir(null), "plus-${if (active) "active" else "inactive"}-$current.png")
                .outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
}
