package design.monica.details.sheetlab

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

private class PullMotion(val threshold: Float, val scope: CoroutineScope, val motion: Boolean) : NestedScrollConnection {
    var y by mutableFloatStateOf(0f)
        private set
    private val limit = threshold * 1.85f
    private var springJob: Job? = null
    private var touching = false
    private var pulled = false
    private var eatFling = false

    fun down() {
        springJob?.cancel()
        touching = true
        pulled = false
        eatFling = false
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (!touching || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
        // Integrate dy/dDrag = (1 - y/limit)^2 independently of event frequency.
        val room = limit - y
        y += available.y * room * room / (limit * limit + available.y * room)
        pulled = true
        return Offset(0f, available.y)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!touching || source != NestedScrollSource.UserInput || available.y >= 0f) return Offset.Zero
        val used = maxOf(-y, available.y)
        y += used
        return Offset(0f, used)
    }

    override suspend fun onPreFling(available: Velocity): Velocity =
        if (eatFling || y > 0f) Velocity(0f, available.y) else Velocity.Zero

    fun release(speed: Float, cancelled: Boolean, onSearch: () -> Unit) {
        touching = false
        eatFling = y > 0f
        val trigger = !cancelled && pulled && y >= threshold
        if (!motion || y < 0.5f) {
            y = 0f
            if (trigger) onSearch()
            return
        }
        val room = 1f - y / limit
        // Limit release speed so a quick flick cannot skip the visible return.
        val velocity = (if (speed > 0f) speed * room * room else speed)
            .coerceIn(-5f * y, minOf(y * 3f, (limit - y) * 8f))
        springJob = scope.launch {
            var searchPending = trigger
            animate(y, 0f, initialVelocity = velocity,
                animationSpec = spring(dampingRatio = 1f, stiffness = 169f, visibilityThreshold = 0.45f)) { value, _ ->
                y = value.coerceAtLeast(0f)
                // Let search take focus during the last 8 dp of the settling motion.
                if (searchPending && y <= threshold / 8f) {
                    searchPending = false
                    onSearch()
                }
            }
            // Cancellation deliberately leaves the displayed position intact.
            y = 0f
        }
    }

    fun dispose() { springJob?.cancel() }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ElasticPullList(
    modifier: Modifier, listState: LazyListState, enabled: Boolean, onSearch: () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    val threshold = with(LocalDensity.current) { 64.dp.toPx() }
    val motion = LocalExpansionAnimationsEnabled.current
    val scope = rememberCoroutineScope()
    val state = remember(threshold, motion) { PullMotion(threshold, scope, motion) }
    DisposableEffect(state) { onDispose { state.dispose() } }
    val search by rememberUpdatedState(onSearch)
    val moving by remember(state) { derivedStateOf { state.y > 0f } }
    HighRefreshDuringMotion(moving, motion)
    Box(modifier.clipToBounds().nestedScroll(state).pointerInput(state, enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            state.down()
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var finished = false
            var multi = false
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    if (event.changes.size > 1) multi = true
                    event.changes.firstOrNull { it.id == down.id }?.let { tracker.addPosition(it.uptimeMillis, it.position) }
                } while (event.changes.any { it.pressed })
                finished = true
            } finally {
                state.release(if (finished && !multi) tracker.calculateVelocity().y else 0f, !finished || multi) { search() }
            }
        }
    }) {
        val armed by remember(state) { derivedStateOf { state.y >= threshold } }
        val colors = MaterialTheme.colorScheme
        Box(Modifier.align(Alignment.TopCenter).size(40.dp).graphicsLayer {
            val p = (state.y / threshold).coerceIn(0f, 1f)
            translationY = (state.y - size.height) / 2f
            scaleX = p
            scaleY = p
            alpha = (p * 3f).coerceAtMost(1f)
            rotationZ = if (motion) (p - 1f) * 70f else 0f
        }.background(if (armed) colors.primary else colors.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Search, null, Modifier.size(22.dp).graphicsLayer {
                rotationZ = if (motion) (1f - (state.y / threshold).coerceIn(0f, 1f)) * 70f else 0f
            }, tint = if (armed) colors.onPrimary else colors.onSecondaryContainer)
        }
        LazyColumn(Modifier.fillMaxSize().graphicsLayer { translationY = state.y },
            state = listState, overscrollEffect = null, contentPadding = PaddingValues(12.dp, 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}
