package takagi.ru.monica.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import takagi.ru.monica.R
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.LocalKeePassDatabase
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.MdbxTigaMode
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.theme.MonicaTheme

class VaultManagementMotionDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun stableWindow() { compose.awaitVaultPortraitHost() }

    private val animations = mutableStateOf(true)

    private fun showExpandable() {
        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(LocalExpansionAnimationsEnabled provides animations.value) {
                    Column {
                        DatabaseManagementExpandableSection(
                            title = "Advanced",
                            modifier = Modifier.testTag("section"),
                        ) {
                            Box(Modifier.fillMaxWidth().height(160.dp).testTag("body"))
                        }
                        Text("Following", Modifier.testTag("following"))
                    }
                }
            }
        }
    }

    private fun bottom() = compose.onNodeWithTag("section").fetchSemanticsNode().boundsInRoot.bottom
    private fun followingTop() = compose.onNodeWithTag("following").fetchSemanticsNode().boundsInRoot.top

    @Test fun expansionAndReversalMoveFollowingContentThroughIntermediateFrames() {
        showExpandable()
        val collapsed = bottom()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Advanced").performClick()
        compose.mainClock.advanceTimeBy(80)
        val expanding = bottom()
        assertTrue(expanding > collapsed + 1f)
        assertEquals(expanding, followingTop(), 1f)
        compose.mainClock.advanceTimeBy(1_500)
        val expanded = bottom()
        assertTrue(expanded > expanding + 1f)
        compose.onNodeWithText("Advanced").performClick()
        compose.mainClock.advanceTimeBy(80)
        val shrinking = bottom()
        assertTrue(shrinking > collapsed + 1f && shrinking < expanded - 1f)
        assertEquals(shrinking, followingTop(), 1f)
        compose.onNodeWithText("Advanced").performClick()
        compose.mainClock.advanceTimeBy(32)
        val reversing = bottom()
        assertTrue(reversing > collapsed + 1f && reversing < expanded - 1f)
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals(expanded, bottom(), 1f)
    }

    @Test fun disablingMotionDuringExpansionSettlesWithoutLeavingHiddenControls() {
        showExpandable()
        val collapsed = bottom()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Advanced").performClick()
        compose.mainClock.advanceTimeBy(80)
        compose.runOnIdle { animations.value = false }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        val expanded = bottom()
        compose.mainClock.advanceTimeBy(500)
        assertEquals(expanded, bottom(), 1f)
        compose.onNodeWithText("Advanced").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(collapsed, bottom(), 1f)
        compose.onNodeWithTag("body").assertDoesNotExist()
    }

    @Test fun tigaSelectedModeRetainsOriginalLightAndDarkPalette() {
        val dark = mutableStateOf(false)
        val mode = mutableStateOf(MdbxTigaMode.MULTI)
        compose.setContent {
            MonicaTheme(darkTheme = dark.value) {
                CompositionLocalProvider(
                    LocalReduceAnimations provides true,
                    LocalExpansionAnimationsEnabled provides false,
                ) {
                    MdbxTigaModeSelector(mode.value, { mode.value = it })
                }
            }
        }
        for (night in listOf(false, true)) {
            compose.runOnIdle { dark.value = night }
            for (value in listOf(MdbxTigaMode.SKY, MdbxTigaMode.MULTI, MdbxTigaMode.POWER)) {
                compose.onNodeWithTag("tiga_mode_${value.name}").performClick()
                compose.onNodeWithTag("tiga_selected_mode").assertTextEquals(value.label)
                val layouts = mutableListOf<TextLayoutResult>()
                compose.onNodeWithTag("tiga_selected_mode").performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
                    it(layouts)
                }
                val expected = when {
                    value == MdbxTigaMode.POWER && night -> 0xFFFF8690
                    value == MdbxTigaMode.POWER -> 0xFFAD2343
                    night -> 0xFFBE9AFF
                    else -> 0xFF7140C5
                }.toInt()
                assertEquals("$value, dark=$night", expected, layouts.single().layoutInput.style.color.toArgb())
            }
        }
        compose.onNodeWithTag("tiga_mode_GLITTER").assertDoesNotExist()
    }
    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    @Test fun landscapeRtlLargeTextKeepsBothSourceListsAndActionsReachable() {
        compose.runOnUiThread { compose.activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(5_000) {
            compose.activity.hasWindowFocus() && !compose.activity.isChangingConfigurations &&
                compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        }
        val page = mutableStateOf(0)
        val events = mutableListOf<String>()
        val mdbx = (1L..20L).map { LocalMdbxDatabase(id = it, name = "Database $it", filePath = "/synthetic/$it.mdbx") }
        val kdbx = (1L..20L).map { LocalKeePassDatabase(id = it, name = "Database $it", filePath = "/synthetic/$it.kdbx") }
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(LocalDensity.current.density, 1.35f)) {
                MonicaTheme {
                    androidx.compose.material3.Scaffold(topBar = {
                        DatabaseManagementTopAppBar(title = { Text("Databases") }, navigationIcon = {})
                    }) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                            if (page.value == 0) MdbxSourceManagementPage(
                                MdbxManagerSource.LOCAL, mdbx, emptyMap(), emptyMap(),
                                onCreateClick = { events += "mdbx-create" }, onOpenClick = { events += "mdbx-open" },
                                onOpenDatabase = { events += "mdbx-${it.id}" })
                            else KeePassSourceManagementPage(
                                KeePassManagementSource.LOCAL, kdbx, emptyMap(),
                                onCreateClick = { events += "keepass-create" }, onOpenClick = { events += "keepass-open" },
                                onOpenDatabase = { events += "keepass-${it.id}" }, onResolveConflict = {})
                        }
                    }
                }
            }
        }
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        for ((index, kind) in listOf("mdbx", "keepass").withIndex()) {
            compose.runOnIdle { page.value = index }
            compose.onNodeWithText(context.getString(R.string.create_new)).assertIsDisplayed().performClick()
            compose.onNodeWithText(context.getString(R.string.attachment_open)).assertIsDisplayed().performClick()
            compose.onNodeWithTag("${kind}_database_grid").performScrollToNode(hasTestTag("${kind}_database_20"))
            compose.onNodeWithTag("${kind}_database_20").assertIsDisplayed().performClick()
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            java.io.File(context.getExternalFilesDir(null), "$kind-landscape-rtl-large.png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        }
        assertEquals(listOf("mdbx-create", "mdbx-open", "mdbx-20", "keepass-create", "keepass-open", "keepass-20"), events)
    }

}
