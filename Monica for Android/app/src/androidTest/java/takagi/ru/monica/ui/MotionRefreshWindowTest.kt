package takagi.ru.monica.ui

import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.ui.animation.MotionRefreshRequests
import takagi.ru.monica.ui.cardwallet.*
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.WalletStack
import takagi.ru.monica.ui.components.animateMonicaContentSize
import takagi.ru.monica.ui.scale.ProvideMonicaInterfaceScale
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class MotionRefreshWindowTest {
    @Test fun concurrentAnimationsReleaseTheirWindowPreferenceIndependently() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val window = activity.window
                val original = window.attributes.preferredRefreshRate
                try {
                    fun rate() = window.attributes.preferredRefreshRate
                    window.attributes = window.attributes.apply { preferredRefreshRate = 0f }
                    assertNull(MotionRefreshRequests.acquire(window, 60f))
                    val first = requireNotNull(MotionRefreshRequests.acquire(window, 120f))
                    val second = requireNotNull(MotionRefreshRequests.acquire(window, 120f))
                    first()
                    assertEquals(120f, rate(), 0f)
                    second()
                    assertEquals(0f, rate(), 0f)
                    window.attributes = window.attributes.apply { preferredRefreshRate = 90f }
                    assertNull(MotionRefreshRequests.acquire(window, 120f))
                    assertEquals(90f, rate(), 0f)
                } finally {
                    window.attributes = window.attributes.apply { preferredRefreshRate = original }
                }
            }
        }
    }

    @Test fun sampleRenderedStackAndScaleFrames() {
        val initial = CountDownLatch(1)
        val thread = HandlerThread("motion-frame-metrics").apply { start() }
        val frames = Collections.synchronizedList(mutableListOf<Pair<Long, Long>>())
        val listener = Window.OnFrameMetricsAvailableListener { _, frame, _ ->
            frames.add(frame.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP) to frame.getMetric(FrameMetrics.TOTAL_DURATION))
        }
        var percent by mutableIntStateOf(100)
        var collapsed by mutableStateOf(true)
        val cards = (1L..2L).map { id -> WalletListItem(id, WalletListItemType.BANK_CARD,
            SecureItem(id = id, itemType = ItemType.BANK_CARD, title = "Demo $id", itemData = "{}")) }
        val stack = WalletStack("frames", cards.map { it.id }, 1)
        val densities = mutableSetOf<Float>()
        val output = StringBuilder()
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    output.appendLine("displayHz=${activity.window.decorView.display.refreshRate}")
                    activity.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
                    activity.setContent {
                        ProvideMonicaInterfaceScale(percent) {
                            val density = LocalDensity.current.density
                            SideEffect { densities.add(density); initial.countDown() }
                            MaterialTheme {
                                Column {
                                    WalletSelectionSectionHeader(WalletStackListEntry.SelectionHeader(stack, cards, collapsed),
                                        emptySet(), {}, {}, onToggleExpanded = { collapsed = !collapsed })
                                    repeat(6) { Text("Setting $it  ·  Display scale", Modifier.animateMonicaContentSize().padding(12.dp)) }
                                }
                            }
                        }
                    }
                }
                assertTrue(initial.await(15, TimeUnit.SECONDS))
                fun sample(label: String, action: () -> Unit) {
                    var start = 0L
                    scenario.onActivity { start = System.nanoTime(); action() }
                    // Let the production animation and the frame-metrics listener finish.
                    Thread.sleep(650)
                    val observed = synchronized(frames) { frames.filter { it.first in start..(start + 500_000_000L) } }
                    assertTrue("$label: ${observed.size} frames", observed.size >= 3)
                    output.appendLine("$label intervalsUs="+observed.zipWithNext { a,b -> (b.first-a.first)/1000 }.joinToString(",")
                        +" drawUs="+observed.joinToString(",") { (it.second/1000).toString() })
                }
                // Warm each path before recording the return and repeat transitions.
                sample("warmStack") { collapsed = false }
                sample("warmScale") { percent = 110 }
                repeat(3) { index ->
                    sample("stack$index") { collapsed = !collapsed }
                    sample("dpi$index") { percent = if (percent == 110) 90 else 110 }
                }
                scenario.onActivity { it.window.removeOnFrameMetricsAvailableListener(listener)
                    output.appendLine("compositionDensities=${densities.size}") }
            }
            InstrumentationRegistry.getInstrumentation().targetContext.filesDir.resolve("motion-frames.txt").writeText(output.toString())
        } finally {
            thread.quitSafely()
        }
    }
}
