package takagi.ru.monica.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

@RunWith(AndroidJUnit4::class)
class FilterMenuMotionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun awake() { compose.runOnUiThread {
        compose.activity.setTurnScreenOn(true); compose.activity.setShowWhenLocked(true)
        compose.activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } }
    @Test fun restoringExpansionPreferencesDoesNotRemountVisibleChips() {
        var loaded by mutableStateOf(false)
        var mounts = 0
        var disposals = 0
        compose.setContent { MaterialTheme {
            PasswordMenuSection("Folders", true, {}, animate = loaded) {
                DisposableEffect(Unit) { mounts++; onDispose { disposals++ } }
                Text("Synthetic folder")
            }
        } }
        compose.onNodeWithText("Synthetic folder").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, mounts); loaded = true }
        compose.onNodeWithText("Synthetic folder").assertIsDisplayed()
        compose.runOnIdle { assertEquals("Loading preferences must retain visible chip content", 1, mounts); assertEquals(0, disposals) }
    }
    @Test fun disabledExpansionAnimationsReachTheirEndpointWithoutIntermediateHeight() {
        var expanded by mutableStateOf(true)
        compose.setContent { MaterialTheme {
            CompositionLocalProvider(LocalExpansionAnimationsEnabled provides false) {
                Box(Modifier.width(300.dp)) {
                    PasswordMenuSection("Folders", expanded, { expanded = it }) {
                        Box(Modifier.height(180.dp).testTag("folder-content"))
                    }
                }
            }
        } }
        compose.onNodeWithTag("folder-content").assertExists()
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { expanded = false }
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithTag("folder-content").assertDoesNotExist()
        } finally { compose.mainClock.autoAdvance = true }
    }
    @Test fun folderActionRowsKeepCallbacksAtLargeFont() {
        var visible by mutableStateOf(true)
        var large by mutableStateOf(false)
        val received = mutableListOf<String>()
        val name = "Synthetic folder with a longer descriptive name"
        fun action(value: String) { received += value; visible = false }
        compose.setContent {
            val base = androidx.compose.ui.platform.LocalDensity.current
            CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
                androidx.compose.ui.unit.Density(base.density, if (large) 1.5f else 1f)) {
                takagi.ru.monica.ui.theme.MonicaTheme(darkTheme = large) {
                    if (visible) FolderActionsDialog(name, { action("cancel") },
                        { action("rename") }, { action("delete") }, { action("move") }, { action("copy") })
                }
            }
        }
        val context = compose.activity
        val labels = listOf(takagi.ru.monica.R.string.rename_category to "rename",
            takagi.ru.monica.R.string.move to "move", takagi.ru.monica.R.string.copy to "copy",
            takagi.ru.monica.R.string.delete to "delete")
        for (big in listOf(false, true)) {
            compose.runOnIdle { large = big; visible = true }
            compose.onNodeWithText(name).performSemanticsAction(
                androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult
            ) { getLayout ->
                val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                getLayout(layouts)
                assertEquals("Dialog must retain the requested font scale", if (big) 1.5f else 1f,
                    layouts.single().layoutInput.density.fontScale, 0.001f)
            }
            val bitmap = compose.onNode(isDialog()).captureToImage()
            val target = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
            val file = java.io.File(target.filesDir, "filter-motion/folder-actions-${if (big) "large-dark" else "normal"}.png")
            file.parentFile!!.mkdirs()
            file.outputStream().use { bitmap.asAndroidBitmap()
                .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            for ((label, key) in labels) {
                compose.onNodeWithText(context.getString(label)).performScrollTo().assertIsDisplayed().performClick()
                compose.runOnIdle { assertEquals(key, received.last()); visible = true }
            }
            compose.onNodeWithText(context.getString(takagi.ru.monica.R.string.cancel)).performClick()
            compose.runOnIdle { assertEquals("cancel", received.last()); visible = true }
        }
        compose.onNode(isDialog()).assertIsDisplayed()
        // A dialog owns focus; send a system Back without selecting the underlying activity root.
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        compose.runOnIdle { assertEquals("cancel", received.last()) }
    }

}
