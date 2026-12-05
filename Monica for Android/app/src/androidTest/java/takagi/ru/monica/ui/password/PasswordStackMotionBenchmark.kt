package takagi.ru.monica.ui.password

import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Collections
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

/** Real frames from the production stack in a lazy list; entirely in-memory synthetic entries. */
class PasswordStackMotionBenchmark {
    @Test fun measureExpandCollapseAndInterruptedMotion() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        check(context.packageName.contains(".cxfperf328") && android.os.Process.myUid() / 100000 > 0)
        val phase = InstrumentationRegistry.getArguments().getString("stackPhase") ?: "current"
        check(phase.matches(Regex("[a-z0-9-]+")))
        val output = JSONObject().put("phase", phase).put("kind", "MuMu Debug synthetic; not a hardware FPS claim")
        val samples = JSONArray()
        val thread = HandlerThread("stack-frame-metrics").apply { start() }
        val frames = Collections.synchronizedList(mutableListOf<LongArray>())
        val sizes = Collections.synchronizedList(mutableListOf<LongArray>())
        val listener = Window.OnFrameMetricsAvailableListener { _, m, dropped ->
            frames.add(longArrayOf(m.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP),
                m.getMetric(FrameMetrics.TOTAL_DURATION), m.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION),
                m.getMetric(FrameMetrics.DRAW_DURATION), m.getMetric(FrameMetrics.ANIMATION_DURATION), dropped.toLong()))
        }
        try {
            for (count in listOf(8, 24)) {
                var expanded by mutableStateOf(false)
                val ready = CountDownLatch(1)
                val entries = List(count) { i -> PasswordEntry(id = i + 1L, title = "Synthetic project $i",
                    username = "account-$i", password = "synthetic-only", website = "example.invalid/$i") }
                ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                    scenario.onActivity { activity ->
                        output.put("displayHz", activity.window.decorView.display.refreshRate)
                        activity.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
                        activity.setContent {
                            CompositionLocalProvider(
                                LocalReduceAnimations provides true,
                                LocalExpansionAnimationsEnabled provides true,
                            ) {
                                MaterialTheme {
                                    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        item("stack") {
                                            Box(Modifier.fillMaxWidth().onSizeChanged {
                                                sizes.add(longArrayOf(System.nanoTime(), it.height.toLong()))
                                                ready.countDown()
                                            }) {
                                                StackedPasswordGroup(entries, expanded, StackCardMode.AUTO,
                                                    onToggleExpand = { expanded = !expanded }, onPasswordClick = {},
                                                    onSwipeLeft = {}, onSwipeRight = {}, onGroupSwipeRight = {},
                                                    onToggleFavorite = {}, onToggleGroupCover = {}, isSelectionMode = false,
                                                    selectedPasswords = emptySet(), onToggleSelection = {},
                                                    onOpenMultiPasswordDialog = {}, onLongClick = {}, enableSharedBounds = false)
                                            }
                                        }
                                        items(20) { Text("Following row $it", Modifier.fillMaxWidth().padding(16.dp)) }
                                    }
                                }
                            }
                        }
                    }
                    assertTrue(ready.await(15, TimeUnit.SECONDS))
                    Thread.sleep(300)
                    fun sample(label: String, target: Boolean, reverse: Boolean = false) {
                        var start = 0L
                        val reversedAt = AtomicLong(0)
                        scenario.onActivity { activity ->
                            start = System.nanoTime()
                            expanded = target
                            if (reverse) activity.window.decorView.postDelayed({
                                reversedAt.set(System.nanoTime())
                                expanded = !target
                            }, 83)
                        }
                        // ActivityScenario.onActivity waits for idle: do not use it
                        // to deliver a reversal that must interrupt a running animation.
                        Thread.sleep(800)
                        val end = System.nanoTime()
                        if (reverse) assertTrue("Reversal must run", reversedAt.get() > start)
                        val observed = synchronized(frames) { frames.filter { it[0] in start..end } }
                        val heights = synchronized(sizes) { sizes.filter { it[0] in start..end } }
                        assertTrue("$label must produce real rendered frames", observed.size >= 3)
                        samples.put(JSONObject().put("label", "$count-$label").put("count", count)
                            .put("requestedAtNanos", start).put("reversedAtNanos", reversedAt.get())
                            .put("frames", JSONArray(observed.map { JSONArray(it.toList()) }))
                            .put("heights", JSONArray(heights.map { JSONArray(it.toList()) })))
                    }
                    sample("cold-expand", true)
                    sample("cold-collapse", false)
                    repeat(4) { sample("expand-$it", true); sample("collapse-$it", false) }
                    sample("reverse-open", true, reverse = true)
                    scenario.onActivity { activity -> activity.window.removeOnFrameMetricsAvailableListener(listener) }
                }
            }
        } finally {
            thread.quitSafely()
            thread.join(2_000)
            output.put("samples", samples)
            context.cacheDir.resolve("password-stack-evidence").apply { mkdirs() }
                .resolve("$phase.json").writeText(output.toString(2))
        }
    }
}
