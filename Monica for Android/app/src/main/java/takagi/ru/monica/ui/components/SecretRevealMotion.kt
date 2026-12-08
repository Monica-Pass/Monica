package takagi.ru.monica.ui.components

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import kotlin.math.roundToInt

private const val SecretSpatialStiffness = 410f
private const val SecretVisibilityThreshold = 0.001f

internal const val FIXED_SINGLE_LINE_MASK = "••••••••"

@Stable
internal class SecretRevealMotion(
    private val enabled: Boolean,
    private val targetExpanded: Boolean,
    private val spatialState: State<Float>,
    private val visibility: MutableTransitionState<Boolean>,
) {
    fun spatialProgress(): Float =
        if (enabled) spatialState.value.coerceIn(0f, 1f) else if (targetExpanded) 1f else 0f

    val isAnimating: Boolean
        get() = enabled && !visibility.isIdle
}

@Composable
internal fun rememberSecretRevealMotion(
    expanded: Boolean,
    stateKey: Any = Unit,
    motionEnabled: Boolean = localExpressiveMotionEnabled(),
): SecretRevealMotion {
    val visibility = remember(motionEnabled, stateKey) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    HighRefreshDuringMotion(active = motionEnabled && !visibility.isIdle, enabled = motionEnabled)
    val transition = updateTransition(visibility, label = "secretRevealMotion")

    val spatial = transition.animateFloat(
        transitionSpec = {
            if (!motionEnabled) {
                snap()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = SecretSpatialStiffness,
                    visibilityThreshold = SecretVisibilityThreshold,
                )
            }
        },
        label = "secretRevealSpatialProgress",
    ) { open -> if (open) 1f else 0f }

    return remember(motionEnabled, expanded, spatial, visibility) {
        SecretRevealMotion(
            enabled = motionEnabled,
            targetExpanded = expanded,
            spatialState = spatial,
            visibility = visibility,
        )
    }
}

/**
 * Single measured height transition for sensitive secret values.
 *
 * - Expands smoothly on the critically damped spatial spring (damping=1, stiffness=410) while
 *   translating plaintext by -12dp*(1-p) and scaling 0.97+0.03*p from top-start (RTL-aware).
 * - On hide, unmounts [expandedContent] IMMEDIATELY on frame 0 (zero plaintext residue) while
 *   the slot height smoothly finishes shrinking back to the exact 1-line mask height.
 * - Never nest another height animation (such as animateContentSize) around this composable.
 */
@Composable
internal fun ExpandableSecretSlot(
    revealed: Boolean,
    motion: SecretRevealMotion,
    stateKey: Any,
    modifier: Modifier = Modifier,
    collapsedContent: @Composable () -> Unit,
    expandedContent: @Composable () -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val fontScale = LocalDensity.current.fontScale
    val collapsedHeightRef = remember(stateKey, fontScale) { IntArray(1) }
    val expandedHeightRef = remember(stateKey, fontScale) { IntArray(1) }

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
        content = {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (revealed) {
                    expandedContent()
                } else {
                    collapsedContent()
                }
            }
        },
    ) { measurables, constraints ->
        val placeable = measurables.single().measure(
            constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
        )
        val p = motion.spatialProgress()
        if (revealed) {
            expandedHeightRef[0] = placeable.height
        } else {
            collapsedHeightRef[0] = placeable.height
        }
        val collapsedH = if (collapsedHeightRef[0] > 0) collapsedHeightRef[0] else placeable.height
        val expandedH = if (expandedHeightRef[0] > 0) expandedHeightRef[0] else placeable.height

        val rawHeight = if (revealed) {
            lerpFloat(collapsedH.toFloat(), expandedH.toFloat(), p).roundToInt()
        } else {
            val fromH = maxOf(collapsedH, expandedH)
            lerpFloat(collapsedH.toFloat(), fromH.toFloat(), p).roundToInt()
        }
        val height = constraints.constrainHeight(rawHeight.coerceAtLeast(collapsedH))
        val width = constraints.constrainWidth(placeable.width)

        layout(width, height) {
            if (revealed) {
                placeable.placeRelativeWithLayer(
                    x = 0,
                    y = (-12.dp.toPx() * (1f - p)).roundToInt(),
                ) {
                    val scale = 0.97f + 0.03f * p
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
                }
            } else {
                placeable.placeRelative(0, 0)
            }
        }
    }
}

@Composable
internal fun SingleLineSecretMaskText(
    color: Color,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    text: String = FIXED_SINGLE_LINE_MASK,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = style.copy(
            fontFamily = FontFamily.Monospace,
            letterSpacing = 2.4.sp,
            textDirection = TextDirection.Ltr,
        ),
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Clears ephemeral sensitive UI state (revealed plaintext, open menus, modal sheets) whenever
 * the host leaves foreground ([Lifecycle.Event.ON_PAUSE]) or the vault locks.
 */
@Composable
internal fun SecretLifecycleLockGuard(
    active: Boolean,
    sessionKey: Any = Unit,
    clearOnPause: Boolean = true,
    onClear: () -> Unit,
) {
    val latestClear by rememberUpdatedState(onClear)
    if (clearOnPause) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle, active) {
            if (!active) return@DisposableEffect onDispose {}
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE) {
                    latestClear()
                }
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }
    }

    val latestActive by rememberUpdatedState(active)
    var lastSeenLockGen by remember(sessionKey) { mutableLongStateOf(SessionManager.lockGeneration.value) }
    val currentLockGen by SessionManager.lockGeneration.collectAsState()
    val isUnlocked by SessionManager.isUnlocked.collectAsState()
    var wasUnlocked by remember(sessionKey) { mutableStateOf(isUnlocked) }

    LaunchedEffect(currentLockGen, isUnlocked) {
        val lockIncremented = currentLockGen != lastSeenLockGen
        val lockedFromUnlocked = wasUnlocked && !isUnlocked
        lastSeenLockGen = currentLockGen
        wasUnlocked = isUnlocked
        if (latestActive && (lockIncremented || lockedFromUnlocked)) {
            latestClear()
        }
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
