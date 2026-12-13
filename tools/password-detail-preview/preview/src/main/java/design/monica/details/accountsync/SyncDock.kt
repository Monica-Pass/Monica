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
import androidx.compose.material.icons.rounded.*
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    path = listOf(PreviewSettingCategory.DATA_MANAGEMENT.title), route = "account_sync",
    icon = Icons.Rounded.CloudSync, keywords = "account sync Bitwarden Google Drive OneDrive WebDAV",
)

@Composable
internal fun BoxScope.SyncDock(
    accounts: List<SyncAccount>, notice: LoginNotice?, searching: Boolean, searchProgress: Float,
    bottom: Dp, search: @Composable (Modifier) -> Unit,
    onManage: (String?) -> Unit, onReview: () -> Unit, onSyncAll: () -> Unit,
) {
    val enabled = LocalApprovalMotionEnabled.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    fun settle(open: Boolean, velocity: Float = 0f) {
        settling?.cancel()
        expanded = open
        dragging = false
        val target = if (open) 1f else 0f
        if (!enabled) progress = target else settling = scope.launch {
            animate(progress, target, initialVelocity = velocity.coerceIn(-5f, 5f),
                animationSpec = spring(dampingRatio = .82f, stiffness = 410f)) { value, _ -> progress = value }
            progress = target
        }
    }
    val p = progress.coerceIn(0f, 1f)
    val active = expanded || dragging || p > 0f
    BackHandler(active) { settle(false) }
    var previousCount by remember { mutableIntStateOf(notice?.count ?: 0) }
    var showEvent by remember { mutableStateOf(false) }
    val searchActive = searching || searchProgress > .001f
    LaunchedEffect(notice?.count, searchActive, active) {
        val count = notice?.count ?: 0
        showEvent = false
        if (searchActive) return@LaunchedEffect
        val arrived = count > previousCount
        previousCount = count
        if (arrived && !active) {
            showEvent = true
            delay(4000)
            showEvent = false
        }
    }
    val reveal by animateFloatAsState(if (showEvent) 1f else 0f,
        if (enabled) spring(.72f, 340f) else snap(), label = "incomingRequest")
    val badgeScale by animateFloatAsState(if (notice != null) 1f else 0f,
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
        transformOrigin = TransformOrigin(.88f, .5f)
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
        val limit = maxHeight * .56f
        val font = density.fontScale.coerceIn(1f, 1.6f)
        val gap = 66.dp
        val compact = (66.dp + 76.dp * font + if (notice != null) 26.dp else 0.dp).coerceAtMost(maxPanelWidth - gap)
        val extended = (compact + 78.dp * font).coerceAtMost(maxPanelWidth - gap)
        val restingWidth by animateDpAsState(if (showEvent) extended else compact,
            if (enabled) spring(.72f, 340f) else snap(), label = "dockWidth")
        var contentHeight by remember { mutableStateOf(214.dp) }
        val targetHeight by animateDpAsState(contentHeight, if (enabled) spring(.9f, 500f) else snap(), label = "overviewHeight")
        val width = lerp(restingWidth, maxPanelWidth, p)
        val height = lerp(56.dp, targetHeight.coerceAtMost(limit), progress.coerceIn(0f, 1.025f))
        val distance = with(density) { (contentHeight - 56.dp).coerceIn(100.dp, 210.dp).toPx() }
        val travel by rememberUpdatedState(distance)
        val settleNow by rememberUpdatedState(::settle)
        val gesture = Modifier.pointerInput(searching, enabled) {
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
                    val speed = -(if (axis == 1) v.x else v.y) / span
                    settleNow(if (abs(speed) > 2.8f) speed > 0 else progress > .45f, speed)
                },
            ) { change, delta ->
                if (axis == 0) axis = if (abs(delta.x) > abs(delta.y)) 1 else 2
                displacement += delta
                tracker.addPosition(change.uptimeMillis, displacement)
                change.consume()
                progress = (progress - (if (axis == 1) delta.x else delta.y) / span).coerceIn(0f, 1f)
            }
        }
        Box(Modifier.padding(end = gap * (1f - p)).size(width, height)
            .graphicsLayer {
                transformOrigin = TransformOrigin(1f, .5f)
                scaleX = visible * squeeze
                scaleY = (.7f + .3f * visible) * squeeze
                alpha = visible
                shadowElevation = (4.dp + 6.dp * p).toPx()
                shape = RoundedCornerShape(lerp(28.dp, 32.dp, p))
                clip = true
            }.background(lerp(colors.secondaryContainer, colors.surfaceContainerHigh, p))
            .then(gesture).testTag("sync_dock")) {
            if (p > 0f) {
                // Measure at the final width throughout the gesture. The shell reveals the rows
                // without reflowing text or scaling its glyphs at every pointer event.
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                    .width(maxPanelWidth).heightIn(max = limit).onSizeChanged {
                        contentHeight = with(density) { it.height.toDp() }
                    }.verticalScroll(scroll, enabled = expanded && scroll.maxValue > 0)
                    .testTag("sync_overview")) {
                    SyncOverviewContent(accounts, notice, p, onManage, onReview, onSyncAll) { settle(false) }
                }
            }
            if (p < .25f) {
                Row(Modifier.fillMaxWidth().height(56.dp).graphicsLayer { alpha = ((.25f - p) / .13f).coerceIn(0f, 1f) }
                    .semantics { expand(expandLabel) { settle(true); true } }
                    .clickable(interactions, ripple(), enabled = !searching, role = Role.Button,
                        onClick = { if (showEvent && notice != null) onReview() else onManage(null) })
                    .padding(start = 10.dp, end = 13.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    DockEmblem(reveal, p, accounts.any { it.busy })
                    val requestLabel = reveal > .6f
                    val labelAlpha = if (requestLabel) (reveal - .6f) / .4f else 1f - reveal / .6f
                    Text(stringResource(if (requestLabel) R.string.sync_dock_request else R.string.sync_dock_title),
                        Modifier.weight(1f).graphicsLayer { alpha = labelAlpha.coerceIn(0f, 1f) },
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                        color = colors.onSecondaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (notice != null) {
                        val description = stringResource(R.string.sync_dock_count, notice.count)
                        Badge(Modifier.graphicsLayer { scaleX = badgeScale; scaleY = badgeScale }
                            .clearAndSetSemantics { contentDescription = description },
                            containerColor = colors.primary, contentColor = colors.onPrimary) { Text(notice.count.toString()) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DockEmblem(reveal: Float, progress: Float, syncing: Boolean) {
    val colors = MaterialTheme.colorScheme
    if (syncing) ApprovalExpressiveSpinner(colors.primary, Modifier.size(35.dp))
    else ApprovalProgressMorphBadge(
        icon = if (reveal > .45f) Icons.Rounded.Shield else Icons.Rounded.Person,
        fromPolygon = MaterialShapes.Cookie7Sided, toPolygon = MaterialShapes.Sunny,
        progress = (reveal + progress * 3f).coerceIn(0f, 1f),
        containerColor = colors.primary, contentColor = colors.onPrimary,
        size = 35.dp, iconSize = 20.dp, maxRotationDeg = if (LocalApprovalMotionEnabled.current) 48f else 0f,
    )
}
