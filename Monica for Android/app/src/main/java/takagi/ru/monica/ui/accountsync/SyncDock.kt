package takagi.ru.monica.ui.accountsync

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import takagi.ru.monica.R
import takagi.ru.monica.ui.haptic.rememberHapticFeedback
import takagi.ru.monica.notifications.LoginRequestNotifications
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun BoxScope.SyncDock(
    searching: Boolean, searchProgress: Float, bottom: PaddingValues,
    settingsScroll: ScrollState,
    search: @Composable (Modifier) -> Unit,
) {
    val host = LocalAccounts.current
    if (host == null) {
        search(Modifier.align(Alignment.BottomCenter).padding(bottom))
        return
    }
    val accounts = host.accounts()
    val notices = host.notices()
    val onReview = LoginRequestNotifications::open
    val onManage = { id: String? -> host.manage(id, accounts.isEmpty()) }
    val onSyncAll = { accounts.filterNot { it.needsLogin }.flatMap { it.vaults }.forEach { it.sync?.invoke() } }
    val enabled by rememberUpdatedState(takagi.ru.monica.ui.components.localExpressiveMotionEnabled())
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val horizontalSign = if (rtl) -1f else 1f
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val feedback by rememberUpdatedState(rememberHapticFeedback())
    fun settle(open: Boolean, velocity: Float = 0f, userAction: Boolean = true) {
        if (userAction && open != expanded) feedback.performLightClick()
        settling?.cancel()
        if (!open && scroll.value != 0) scope.launch { scroll.scrollTo(0) }
        expanded = open
        dragging = false
        val target = if (open) 1f else 0f
        if (!enabled || progress == target) {
            progress = target
            return
        }
        settling = scope.launch {
            animate(progress, target, initialVelocity = velocity.coerceIn(-5f, 5f),
                animationSpec = spring(dampingRatio = .9f, stiffness = 360f)) { value, _ -> progress = value.coerceIn(0f, 1f) }
            progress = target
        }
    }
    val p = progress.coerceIn(0f, 1f)
    val active = expanded || dragging || p > 0f
    val reviewingLogin = LoginRequestNotifications.review != null
    LaunchedEffect(reviewingLogin) {
        if (reviewingLogin && active) settle(false, userAction = false)
    }
    BackHandler(active) { settle(false) }
    val count = notices.sumOf { it.count }
    var previous by remember { mutableStateOf(notices) }
    var event by remember { mutableStateOf<LoginNotice?>(null) }
    val searchActive = searching || searchProgress > .001f
    LaunchedEffect(notices, searchActive, active) {
        event = null
        if (searchActive) return@LaunchedEffect
        val incoming = notices.lastOrNull { item ->
            item.count > (previous.find { it.service == item.service }?.count ?: 0)
        }
        previous = notices
        if (incoming != null && !active) {
            event = incoming
            delay(4000)
            event = null
        }
    }
    val badgeScale by animateFloatAsState(if (count > 0) 1f else 0f,
        if (enabled) spring(.72f, 340f) else snap(), label = "dockBadge")
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val squeeze by animateFloatAsState(if (pressed && !active) .96f else 1f,
        if (enabled) spring(.68f, 720f) else snap(), label = "syncPress")
    val colors = MaterialTheme.colorScheme
    val expandLabel = stringResource(R.string.sync_dock_show)
    val dismissLabel = stringResource(R.string.collapse)
    val searchScale = (1f - p * 2.5f).coerceIn(0f, 1f)
    search(Modifier.align(Alignment.BottomCenter).padding(bottom).graphicsLayer {
        transformOrigin = TransformOrigin(if (rtl) .12f else .88f, .5f)
        alpha = searchScale
        scaleX = searchScale.coerceAtLeast(.01f)
        scaleY = scaleX
    }.then(if (active) Modifier.clearAndSetSemantics {} else Modifier))
    if (active) {
        Box(Modifier.fillMaxSize().background(colors.scrim.copy(alpha = .22f * p))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = dismissLabel) { settle(false) })
    }
    val visible = (1f - searchProgress * 2.4f).coerceIn(0f, 1f)
    if (visible == 0f) return
    BoxWithConstraints(Modifier.align(Alignment.BottomEnd).padding(bottom).fillMaxWidth()
        .padding(horizontal = 16.dp), contentAlignment = Alignment.BottomEnd) {
        val maxPanelWidth = maxWidth.coerceAtMost(440.dp)
        val limit = maxHeight * if (density.fontScale > 1.2f) .7f else .56f
        val font = density.fontScale.coerceIn(1f, 1.6f)
        val gap = 66.dp
        val titleWidth = if (rtl) 104.dp else 76.dp
        val compact = (66.dp + titleWidth * font + if (count > 0) 26.dp else 0.dp).coerceAtMost(maxPanelWidth - gap)
        val extended = (compact + 78.dp * font).coerceAtMost(maxPanelWidth - gap)
        val restingWidth by animateDpAsState(if (event != null) extended else compact,
            if (enabled) spring(.72f, 340f) else snap(), label = "dockWidth")
        var contentHeight by remember { mutableStateOf(214.dp) }
        val targetHeight by animateDpAsState(contentHeight, if (enabled) spring(.9f, 500f) else snap(), label = "overviewHeight")
        val width = lerp(restingWidth, maxPanelWidth, p)
        val height = lerp(56.dp, targetHeight.coerceAtMost(limit), p)
        val distance = with(density) { (contentHeight - 56.dp).coerceIn(100.dp, 210.dp).toPx() }
        val travel by rememberUpdatedState(distance)
        // A swipe starting on the floating pill should scroll and fling the underlying list.
        val pageScroll = Modifier.scrollable(
            state = settingsScroll,
            orientation = Orientation.Vertical,
            reverseDirection = true,
            enabled = !active && !searchActive && !reviewingLogin,
        )
        val gesture = Modifier.pointerInput(searchActive, reviewingLogin, settingsScroll, rtl) {
            if (searchActive || reviewingLogin) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // Decide once, before the pill moves. A slow swipe is still a list scroll.
                val slop = viewConfiguration.touchSlop
                var held = true
                var start = down
                var delta = Offset.Zero
                do {
                    start = awaitPointerEvent().changes.singleOrNull() ?: return@awaitEachGesture
                    if (start.id != down.id || start.isConsumed || !start.pressed) return@awaitEachGesture
                    delta = start.position - down.position
                    if (start.uptimeMillis - down.uptimeMillis < 180L && delta.getDistance() > slop / 2f) {
                        held = false
                    }
                } while (delta.getDistance() <= slop)
                val horizontal = abs(delta.x) > abs(delta.y) * 1.25f
                if (!expanded && !horizontal && !(held && delta.y < 0f)) return@awaitEachGesture
                start.consume()
                var displacement = delta * (1f - slop / delta.getDistance())
                settling?.cancel()
                dragging = true
                val origin = progress
                val span = travel * 1.12f
                val tracker = VelocityTracker()
                fun update(time: Long) {
                    tracker.addPosition(time, displacement)
                    val distance = if (horizontal) displacement.x * horizontalSign else displacement.y
                    progress = (origin - distance / span).coerceIn(0f, 1f)
                }
                update(start.uptimeMillis)
                var released = false
                try {
                    released = drag(start.id) { change ->
                        displacement += change.positionChange()
                        change.consume()
                        update(change.uptimeMillis)
                    }
                } finally {
                    val v = tracker.calculateVelocity()
                    val speed = -(if (horizontal) v.x * horizontalSign else v.y) / span
                    // A fast flick still needs meaningful travel. Cancellation returns quietly.
                    val fling = abs(speed) > 2.8f && abs(progress - origin) >= .2f
                    val open = when {
                        !released -> expanded
                        fling -> speed > 0f
                        expanded -> progress >= .45f
                        else -> progress > .55f
                    }
                    settle(open, if (released) speed else 0f, released)
                }
            }
        }
        Box(Modifier.padding(end = gap * (1f - p)).size(width, height)
            .graphicsLayer {
                transformOrigin = TransformOrigin(if (rtl) 0f else 1f, .5f)
                scaleX = visible * squeeze
                scaleY = (.7f + .3f * visible) * squeeze
                alpha = visible
                shadowElevation = (4.dp + 6.dp * p).toPx()
                shape = RoundedCornerShape(lerp(28.dp, 32.dp, p))
                clip = true
            }.background(lerp(colors.secondaryContainer, colors.surfaceContainerHigh, p))
            .then(pageScroll).then(gesture).testTag("sync_dock")) {


            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                .width(maxPanelWidth).heightIn(max = limit).onSizeChanged {
                    contentHeight = with(density) { it.height.toDp() }
                }.verticalScroll(scroll, enabled = expanded && scroll.maxValue > 0)
                .then(if (p > 0f) Modifier.testTag("sync_overview") else Modifier.clearAndSetSemantics {})) {
                val titleSpace = (restingWidth - 52.dp - (if (count > 0) 42.dp else 15.dp))
                SyncOverviewContent(accounts, notices, p, event, titleSpace, onManage, onReview, onSyncAll) { settle(false) }
            }
            if (p < .4f) {
                val label = event?.title() ?: stringResource(R.string.sync_dock_title)
                val description = stringResource(R.string.sync_dock_count, count)
                Box(Modifier.fillMaxWidth().height(56.dp)
                    .testTag("sync_manage")
                    .semantics {
                        contentDescription = label
                        if (count > 0) stateDescription = description
                        if (!searching) expand(expandLabel) { settle(true); true }
                    }
                    .clickable(interactions, ripple(), enabled = !searching, role = Role.Button,
                        onClick = {
                            feedback.performLightClick()
                            event?.let { onReview(it.service) } ?: onManage(null)
                        })
                    .padding(end = 13.dp), contentAlignment = Alignment.CenterEnd) {
                    if (count > 0 && !searchActive) {
                        Badge(Modifier.graphicsLayer {
                            scaleX = badgeScale * (1f - p * 2.5f)
                            scaleY = scaleX
                        }.clearAndSetSemantics {}, containerColor = colors.primary,
                            contentColor = colors.onPrimary) { Text(count.toString()) }
                    }
                }
            }
        }
    }
}
