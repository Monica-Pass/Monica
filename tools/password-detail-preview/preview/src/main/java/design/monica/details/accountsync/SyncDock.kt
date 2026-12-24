package design.monica.details.accountsync

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import design.monica.details.R
import design.monica.details.approvaldesign.*
import design.monica.details.settings.PreviewSettingCategory
import design.monica.details.settings.PreviewSettingDefinition
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun syncDockEntry() = PreviewSettingDefinition(
    id = "account_sync", category = PreviewSettingCategory.DATA_MANAGEMENT,
    title = stringResource(R.string.sync_dock_title), summary = stringResource(R.string.sync_dock_search),
    path = listOf(stringResource(PreviewSettingCategory.DATA_MANAGEMENT.titleId)), route = "account_sync",
    icon = Icons.Rounded.CloudSync, keywords = "account sync Bitwarden Steam Google Drive OneDrive WebDAV",
)

@Composable
internal fun BoxScope.SyncDock(
    accounts: List<SyncAccount>, notices: List<LoginNotice>, searching: Boolean, searchProgress: Float,
    bottom: Dp, search: @Composable (Modifier) -> Unit,
    onManage: (String?) -> Unit, onReview: (ApprovalService) -> Unit, onSyncAll: () -> Unit,
) {
    val enabled = LocalApprovalMotionEnabled.current
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val horizontalSign = if (rtl) -1f else 1f
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    fun settle(open: Boolean, velocity: Float = 0f) {
        settling?.cancel()
        if (!open && scroll.value != 0) scope.launch { scroll.scrollTo(0) }
        expanded = open
        dragging = false
        val target = if (open) 1f else 0f
        // A fling against an open or closed edge has no remaining travel.
        if (!enabled || progress == target) {
            progress = target
            return
        }
        settling = scope.launch {
            animate(progress, target, initialVelocity = velocity.coerceIn(-5f, 5f),
                animationSpec = spring(dampingRatio = .82f, stiffness = 410f)) { value, _ ->
                progress = value.coerceIn(0f, 1f)
            }
            progress = target
        }
    }
    val p = progress.coerceIn(0f, 1f)
    val active = expanded || dragging || p > 0f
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
    search(Modifier.align(Alignment.BottomCenter).padding(bottom = bottom).graphicsLayer {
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
    BoxWithConstraints(Modifier.align(Alignment.BottomEnd).padding(bottom = bottom).fillMaxWidth()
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
        val settleNow by rememberUpdatedState(::settle)
        val gesture = Modifier.pointerInput(searching, enabled, rtl) {
            if (searching) return@pointerInput
            val tracker = VelocityTracker()
            var displacement = Offset.Zero
            var axis = 0
            var span = 1f
            detectDragGestures(
                onDragStart = {
                    settling?.cancel()
                    span = travel
                    axis = 0
                    dragging = true
                    tracker.resetTracking()
                    displacement = Offset.Zero
                },
                onDragCancel = { settleNow(expanded, 0f) },
                onDragEnd = {
                    val v = tracker.calculateVelocity()
                    val speed = -(if (axis == 1) v.x * horizontalSign else v.y) / span
                    settleNow(if (abs(speed) > 2.8f) speed > 0 else progress > .45f, speed)
                },
            ) { change, delta ->
                if (axis == 0) axis = if (abs(delta.x) > abs(delta.y)) 1 else 2
                displacement += delta
                tracker.addPosition(change.uptimeMillis, displacement)
                change.consume()
                progress = (progress - (if (axis == 1) delta.x * horizontalSign else delta.y) / span).coerceIn(0f, 1f)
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
            .then(gesture).testTag("sync_dock")) {
            // Keep one header mounted at the panel's final measure width. The shell clips the
            // body while the title and emblem move with its top edge, even when reversing.
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                .width(maxPanelWidth).heightIn(max = limit).onSizeChanged {
                    contentHeight = with(density) { it.height.toDp() }
                }.verticalScroll(scroll, enabled = expanded && scroll.maxValue > 0)
                .then(if (p > 0f) Modifier.testTag("sync_overview") else Modifier.clearAndSetSemantics {})) {
                val titleSpace = restingWidth - 52.dp - (if (count > 0) 42.dp else 15.dp)
                SyncOverviewContent(accounts, notices, p, event, titleSpace, onManage, onReview, onSyncAll) { settle(false) }
            }
            if (p < .4f) {
                val label = event?.title() ?: stringResource(R.string.sync_dock_title)
                val description = stringResource(R.string.sync_dock_count, count)
                Box(Modifier.fillMaxWidth().height(56.dp)
                    .semantics {
                        contentDescription = label
                        if (count > 0) stateDescription = description
                        expand(expandLabel) { settle(true); true }
                    }
                    .clickable(interactions, ripple(), enabled = !searching, role = Role.Button,
                        onClick = { event?.let { onReview(it.service) } ?: onManage(null) })
                    .padding(end = 13.dp), contentAlignment = Alignment.CenterEnd) {
                    if (count > 0) {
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
