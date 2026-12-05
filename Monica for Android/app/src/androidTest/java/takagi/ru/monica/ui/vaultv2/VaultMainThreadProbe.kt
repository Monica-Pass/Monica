package takagi.ru.monica.ui.vaultv2

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray
import org.json.JSONObject

/** Measures UI dispatch delays and samples method names only; never records entry content. */
internal class VaultMainThreadProbe : AutoCloseable {
    private val running = AtomicBoolean(true)
    private val main = Handler(Looper.getMainLooper())
    private val delays = mutableListOf<Long>()
    private val samples = linkedMapOf<String, Int>()
    private val detailed = androidx.test.platform.app.InstrumentationRegistry.getArguments()
        .getString("vaultPerfDetails") == "true"
    private val timedStacks = mutableListOf<Pair<Long, String>>()
    private val longDispatches = mutableListOf<Triple<Long, Long, Long>>()
    private val startedAt = SystemClock.uptimeMillis()
    private var expectedAt = startedAt
    private val pulse = object : Runnable {
        override fun run() {
            if (!running.get()) return
            val now = SystemClock.uptimeMillis()
            synchronized(delays) { delays += (now - expectedAt).coerceAtLeast(0) }
            if (detailed && now - expectedAt > 32) synchronized(longDispatches) {
                longDispatches += Triple(expectedAt - startedAt, now - startedAt, now - expectedAt)
            }
            expectedAt = now + 16
            main.postDelayed(this, 16)
        }
    }
    private val sampler = Thread({
        while (running.get()) {
            val stack = Looper.getMainLooper().thread.stackTrace
            if (detailed && timedStacks.size < 4000) synchronized(timedStacks) {
                timedStacks += (SystemClock.uptimeMillis() - startedAt) to
                    (stack.take(12) + stack.filter { it.className.startsWith("takagi.ru.monica.") }.take(4))
                        .distinct().joinToString(" <- ") { "${it.className}.${it.methodName}:${it.lineNumber}" }
            }
            val relevant = stack.filter {
                it.className.startsWith("takagi.ru.monica.") ||
                    it.className.startsWith("android.icu.") ||
                    it.className.startsWith("kotlin.SynchronizedLazyImpl")
            }.take(8).joinToString(" <- ") { it.className + "." + it.methodName }
            if (relevant.isNotBlank()) synchronized(samples) {
                samples[relevant] = (samples[relevant] ?: 0) + 1
            }
            SystemClock.sleep(4)
        }
    }, "vault-main-thread-probe")

    init { main.post(pulse); sampler.start() }

    fun result(): JSONObject {
        val sorted = synchronized(delays) { delays.sorted() }
        val stacks = JSONArray()
        synchronized(samples) {
            samples.entries.sortedByDescending { it.value }.take(40).forEach {
                stacks.put(JSONObject().put("methods", it.key).put("samples", it.value))
            }
        }
        val stalls = JSONArray()
        synchronized(longDispatches) {
            longDispatches.forEach { (from, until, delay) ->
                val traces = JSONArray()
                timedStacks.filter { it.first in from..until }.groupingBy { it.second }.eachCount()
                    .entries.sortedByDescending { it.value }.take(30).forEach {
                        traces.put(JSONObject().put("methods", it.key).put("samples", it.value))
                    }
                stalls.put(JSONObject().put("fromMs", from).put("untilMs", until).put("delayMs", delay).put("stacks", traces))
            }
        }
        return JSONObject().put("elapsedMs", SystemClock.uptimeMillis() - startedAt)
            .put("pulseCount", sorted.size)
            .put("maxDispatchDelayMs", sorted.lastOrNull() ?: 0)
            .put("p95DispatchDelayMs", sorted.getOrNull((sorted.size * .95).toInt()) ?: 0)
            .put("delaysOver32Ms", sorted.count { it > 32 })
            .put("samples", stacks)
            .put("longDispatches", stalls)
    }

    override fun close() {
        running.set(false)
        main.removeCallbacks(pulse)
        sampler.join(2000)
    }
}
