package takagi.ru.monica.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.ui.theme.MonicaTheme
import java.io.File

/** Exercise the production cluster's spaced Column / weighted Row, including the popup anchor node. */
class WalletFieldMenuLayoutTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val labels = listOf("Card number", "Expiry", "Security code", "Next section")

    @Before fun isolated() = runBlocking {
        check(android.os.Process.myUid() / 100000 > 0)
        check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
    }

    private fun mount(width: Int = 380, fontScale: Float = 1f) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                MonicaTheme {
                    Column(Modifier.width(width.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        WalletHeroBentoCluster(
                            WalletDetailFieldEntry("number", labels[0], "4242 4242 4242 4242"),
                            listOf(
                                WalletDetailFieldEntry("expiry", labels[1], "02/33"),
                                WalletDetailFieldEntry("cvv", labels[2], "753", protected = true),
                            ),
                            LocalContext.current,
                        )
                        Text(labels[3])
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(): List<Rect> = labels.map {
        compose.onNodeWithText(it, useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
    }
    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("walletMenuCapture") != "true") return
        compose.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap().let { bitmap ->
            File(context.cacheDir, "wallet-menu-$name.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }
    private fun checkMenu(trigger: () -> Unit, name: String) {
        val before = bounds()
        capture("$name-before")
        trigger()
        compose.onNodeWithTag("password_field_action_popup").assertIsDisplayed()
        compose.waitForIdle()
        capture("$name-open")
        assertEquals("Opening a field popup must not move or resize any tile", before, bounds())
        Espresso.pressBack()
        compose.onNodeWithTag("password_field_action_popup").assertDoesNotExist()
        compose.waitForIdle()
        assertEquals("Dismissing a field popup must preserve layout", before, bounds())
    }

    @Test fun numberTouchKeepsTheClusterStationary() {
        mount()
        checkMenu({ compose.onNodeWithText("4242 4242 4242 4242").performTouchInput { click() } }, "number")
    }
    @Test fun metricTouchKeepsBothWeightedTilesStationary() {
        mount()
        checkMenu({ compose.onNodeWithText("02/33").performTouchInput { click() } }, "expiry")
    }
    @Test fun moreButtonKeepsProtectedTileStationaryAndHidden() {
        mount()
        val more = context.getString(R.string.field_action_more)
        checkMenu({ compose.onAllNodesWithContentDescription(more).onLast().performClick() }, "cvv")
        compose.onNodeWithText("753").assertDoesNotExist()
    }
    @Test fun narrowStackedTilesDoNotGainSpacingOnMenuOpen() {
        mount(width = 300)
        checkMenu({ compose.onNodeWithText("02/33").performTouchInput { click() } }, "narrow")
    }
    @Test fun largeFontStackedTilesDoNotGainSpacingOnMenuOpen() {
        mount(fontScale = 1.5f)
        checkMenu({ compose.onNodeWithText("02/33").performTouchInput { click() } }, "large")
    }
}
