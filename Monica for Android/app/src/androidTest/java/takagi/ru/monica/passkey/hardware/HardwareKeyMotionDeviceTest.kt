package takagi.ru.monica.passkey.hardware

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.theme.MonicaTheme

/** Checks rendered card frames and moving text on the real page, not a separate animation model. */
class HardwareKeyMotionDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var preference: HardwarePasskeyPreferenceFixture
    private val motionEnabled = mutableStateOf(true)

    @Before fun prepare() {
        preference = HardwarePasskeyPreferenceFixture(context)
        HardwarePasskeyPreferences.setEnabled(context, true)
    }
    @After fun restore() { preference.restore() }

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalExpansionAnimationsEnabled provides motionEnabled.value) {
                MonicaTheme {
                    HardwareKeyScreen(HardwareKeyUiState(info = DeviceInfo(
                        versions = listOf("FIDO_2_0", "FIDO_2_1"), aaguid = Aaguid(ByteArray(16)),
                        options = mapOf("clientPin" to false, "rk" to true), pinUvAuthProtocols = listOf(2)),
                        transport = "usb"), {}, {}, {}, {}, {}, { _, _, _ -> }, {}, {}, {}, {})
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private data class Frame(val height: Int, val followingTop: Float, val titleWidth: Float)
    private fun frame(): Frame {
        val card = compose.onNodeWithTag("hardware-info-card").fetchSemanticsNode()
        val following = compose.onNodeWithTag("hardware-pin-card").fetchSemanticsNode()
        val title = compose.onNodeWithText(context.getString(R.string.hardware_key_connected), useUnmergedTree = true)
            .fetchSemanticsNode()
        return Frame(card.layoutInfo.height, following.layoutInfo.coordinates.positionInRoot().y,
            title.boundsInRoot.width)
    }
    private fun toggle(expanded: Boolean) {
        compose.onNode(hasContentDescription(context.getString(if (expanded) R.string.collapse else R.string.expand))
            and hasAnyAncestor(hasTestTag("hardware-info-card")), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick) { assertTrue(it()) }
    }
    private fun advance(ms: Long) { compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }

    @Test fun cardTitleAndFollowingSectionMoveThroughIntermediateFramesAndCanReverse() {
        show()
        val expanded = frame()
        toggle(expanded = true)
        advance(64)
        val middle = frame()
        advance(1500)
        val collapsed = frame()
        assertTrue("Card must shrink through an intermediate height", middle.height in (collapsed.height + 1) until expanded.height)
        assertTrue("Following content must move with the card", middle.followingTop > collapsed.followingTop && middle.followingTop < expanded.followingTop)
        assertTrue("Title scaling must have an intermediate frame", middle.titleWidth > collapsed.titleWidth && middle.titleWidth < expanded.titleWidth)
        toggle(expanded = false)
        advance(64)
        val reopening = frame()
        assertTrue(reopening.height in (collapsed.height + 1) until expanded.height)
        toggle(expanded = true)
        advance(1500)
        assertEquals("Reversing expansion must settle at the original collapsed size", collapsed.height, frame().height)
        InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
            putString("stream", "HARDWARE_MOTION expanded=$expanded middle=$middle collapsed=$collapsed reopening=$reopening\n")
        })
    }

    @Test fun reducedMotionReachesTheCollapsedStateWithoutAHeightAnimation() {
        motionEnabled.value = false
        show()
        val expanded = frame()
        toggle(expanded = true)
        advance(16)
        val collapsed = frame()
        advance(800)
        assertTrue(collapsed.height < expanded.height)
        assertEquals(collapsed.height, frame().height)
        compose.onNodeWithText(Aaguid(ByteArray(16)).toString(), useUnmergedTree = true).assertDoesNotExist()
    }
}
