package takagi.ru.monica.autofill_ng

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.ui.theme.MonicaTheme

/** Production review component: scrolling and actions remain reachable at large font sizes. */
class AutofillSaveReviewLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun lightReviewKeepsAllActionsReachable() = verify(false, 1f)
    @Test fun darkLargeTextReviewKeepsAllActionsReachable() = verify(true, 1.5f)

    @Test fun lightProgressKeepsNewAndCancelReachable() = verifyProgress(false, 1f)
    @Test fun darkLargeProgressKeepsNewAndCancelReachable() = verifyProgress(true, 1.5f)

    private fun verifyProgress(dark: Boolean, scale: Float) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var created = false
        var cancelled = false
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                MonicaTheme(darkTheme = dark) {
                    Box(Modifier.width(360.dp).fillMaxHeight()) {
                        AutofillSaveReview(emptyList(), "https://synthetic.example", { created = it == null },
                            { cancelled = true }, loading = true, checkedSources = 1, totalSources = 5)
                    }
                }
            }
        }
        compose.onNodeWithTag("autofill_save_scan_progress").assertIsDisplayed()
        File(context.filesDir, "candidate-progress-${if (dark) "dark-large" else "light"}.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText(context.getString(R.string.autofill_save_as_new)).assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.cancel)).assertIsDisplayed().performClick()
        assertTrue(created)
        assertTrue(cancelled)
    }

    private fun verify(dark: Boolean, scale: Float) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var retries = 0
        var cancelled = 0
        val selected = mutableListOf<Long?>()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                MonicaTheme(darkTheme = dark) {
                    Box(Modifier.width(360.dp).fillMaxHeight()) {
                    AutofillSaveReview(
                        candidates = listOf(AutofillSaveCandidate(42, "Synthetic existing account", "synthetic-user", "Available vault")),
                        target = "https://native.example · synthetic-user", onSelect = { selected += it },
                        onCancel = { cancelled++ }, incomplete = true,
                        unavailableSources = listOf("Synthetic temporarily unavailable vault"), onRetry = { retries++ },
                    )
                    }
                }
            }
        }
        compose.onNodeWithTag("autofill_save_scan_incomplete").assertIsDisplayed()
        compose.onNodeWithTag("autofill_save_scan_retry").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, retries)
        File(context.filesDir, "candidate-review-${if (dark) "dark-large" else "light"}.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        // A lazy item outside the viewport is not composed yet; scroll its parent
        // to the matching node before asserting and clicking the candidate.
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Synthetic existing account"))
        compose.onNodeWithText("Synthetic existing account").assertIsDisplayed().performClick()
        compose.onNodeWithText(context.getString(R.string.autofill_save_as_new)).assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.cancel)).assertIsDisplayed().performClick()
        assertEquals(listOf(42L, null), selected)
        assertEquals(1, cancelled)
    }
}
