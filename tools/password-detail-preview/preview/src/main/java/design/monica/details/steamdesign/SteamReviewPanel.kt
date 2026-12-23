@file:OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)

package design.monica.details.steamdesign

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyOff
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import design.monica.details.R
import design.monica.details.approvaldesign.LocalApprovalMotionEnabled
import takagi.ru.monica.ui.components.animateMonicaContentSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ReviewConfirmationType(
    @StringRes val typeLabelRes: Int,
    @StringRes val filterLabelRes: Int,
    val icon: ImageVector,
) {
    TRADE(
        typeLabelRes = R.string.sr_type_trade,
        filterLabelRes = R.string.sr_filter_trade,
        icon = Icons.Rounded.SwapHoriz,
    ),
    MARKET(
        typeLabelRes = R.string.sr_type_market,
        filterLabelRes = R.string.sr_filter_market,
        icon = Icons.Rounded.Storefront,
    ),
    SECURITY(
        typeLabelRes = R.string.sr_type_security,
        filterLabelRes = R.string.sr_filter_security,
        icon = Icons.Rounded.Security,
    ),
}

private enum class ReviewFilter(@StringRes val labelRes: Int) {
    ALL(R.string.sr_filter_all),
    TRADE(R.string.sr_filter_trade),
    MARKET(R.string.sr_filter_market),
    SECURITY(R.string.sr_filter_security),
}

private data class ReviewConfirmationItem(
    val id: String,
    val type: ReviewConfirmationType,
    @StringRes val headlineRes: Int,
    @StringRes val summaryRes: Int,
    @StringRes val relativeTimeRes: Int,
)

private data class ReviewBatchRequest(
    val items: List<ReviewConfirmationItem>,
    val accept: Boolean,
)

private data class ReviewActionFeedback(
    val accepted: Boolean,
    val removedItems: List<ReviewConfirmationItem>,
)

private fun seedPrimaryConfirmations(): List<ReviewConfirmationItem> = listOf(
    ReviewConfirmationItem(
        id = "conf-94821",
        type = ReviewConfirmationType.TRADE,
        headlineRes = R.string.sr_item_1_headline,
        summaryRes = R.string.sr_item_1_summary,
        relativeTimeRes = R.string.sr_item_1_time,
    ),
    ReviewConfirmationItem(
        id = "conf-94819",
        type = ReviewConfirmationType.MARKET,
        headlineRes = R.string.sr_item_2_headline,
        summaryRes = R.string.sr_item_2_summary,
        relativeTimeRes = R.string.sr_item_2_time,
    ),
    ReviewConfirmationItem(
        id = "conf-94812",
        type = ReviewConfirmationType.MARKET,
        headlineRes = R.string.sr_item_3_headline,
        summaryRes = R.string.sr_item_3_summary,
        relativeTimeRes = R.string.sr_item_3_time,
    ),
    ReviewConfirmationItem(
        id = "conf-94805",
        type = ReviewConfirmationType.TRADE,
        headlineRes = R.string.sr_item_4_headline,
        summaryRes = R.string.sr_item_4_summary,
        relativeTimeRes = R.string.sr_item_4_time,
    ),
    ReviewConfirmationItem(
        id = "conf-94790",
        type = ReviewConfirmationType.SECURITY,
        headlineRes = R.string.sr_item_5_headline,
        summaryRes = R.string.sr_item_5_summary,
        relativeTimeRes = R.string.sr_item_5_time,
    ),
)

private fun initialAccountQueues(): Map<Int, List<ReviewConfirmationItem>> = mapOf(
    0 to seedPrimaryConfirmations(),
    1 to emptyList(),
    2 to emptyList(),
)

private fun ReviewConfirmationType.matchesFilter(filter: ReviewFilter): Boolean = when (filter) {
    ReviewFilter.ALL -> true
    ReviewFilter.TRADE -> this == ReviewConfirmationType.TRADE
    ReviewFilter.MARKET -> this == ReviewConfirmationType.MARKET
    ReviewFilter.SECURITY -> this == ReviewConfirmationType.SECURITY
}

private fun ReviewConfirmationType.restPolygon(): RoundedPolygon = when (this) {
    ReviewConfirmationType.TRADE -> MaterialShapes.Clover4Leaf
    ReviewConfirmationType.MARKET -> MaterialShapes.Cookie6Sided
    ReviewConfirmationType.SECURITY -> MaterialShapes.SoftBurst
}

/**
 * Expressive Material 3 Steam Guard confirmations review surface.
 *
 * Account switching and top navigation are owned by the hosting preview; this composable
 * renders the scrollable confirmation workspace and selection / review overlays for [account].
 *
 * Account slot fixtures:
 * - `0`: Active Steam Guard session with mixed pending trade, market, and account confirmations.
 * - `1`: Active Steam Guard session with an empty confirmation queue.
 * - `2`: Codes-only account without `identity_secret` or active web session (confirmations unavailable).
 */
@Composable
internal fun SteamReviewPanel(account: Int) {
    val slot = Math.floorMod(account, 3)
    val canUseConfirmations = slot != 2
    val motionEnabled = LocalApprovalMotionEnabled.current
    val motion = remember { MotionScheme.expressive() }
    val largeFont = LocalDensity.current.fontScale >= 1.45f
    val scope = rememberCoroutineScope()

    var queuesBySlot by remember { mutableStateOf(initialAccountQueues()) }
    var activeFilter by remember { mutableStateOf(ReviewFilter.ALL) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var singleReviewItem by remember { mutableStateOf<ReviewConfirmationItem?>(null) }
    var pendingBatch by remember { mutableStateOf<ReviewBatchRequest?>(null) }
    var feedback by remember { mutableStateOf<ReviewActionFeedback?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var checkedJustNow by remember { mutableStateOf(false) }

    LaunchedEffect(slot) {
        activeFilter = ReviewFilter.ALL
        selectedIds = emptySet()
        singleReviewItem = null
        pendingBatch = null
        feedback = null
        refreshing = false
        checkedJustNow = false
    }

    val allItems = queuesBySlot[slot].orEmpty()
    val visibleItems = remember(allItems, activeFilter) {
        allItems.filter { it.type.matchesFilter(activeFilter) }
    }
    val validSelectedIds = remember(selectedIds, allItems) {
        val present = allItems.mapTo(HashSet()) { it.id }
        selectedIds.filterTo(LinkedHashSet()) { it in present }
    }
    val selectionMode = canUseConfirmations && validSelectedIds.isNotEmpty()
    androidx.activity.compose.BackHandler(selectionMode && singleReviewItem == null && pendingBatch == null) { selectedIds = emptySet() }
    val selectedConfirmations = remember(allItems, validSelectedIds) {
        allItems.filter { it.id in validSelectedIds }
    }

    fun toggleSelection(id: String) {
        selectedIds = if (id in validSelectedIds) {
            validSelectedIds - id
        } else {
            validSelectedIds + id
        }
    }

    fun applyDecision(targets: List<ReviewConfirmationItem>, accept: Boolean) {
        if (targets.isEmpty()) return
        val targetIdSet = targets.mapTo(HashSet()) { it.id }
        val remaining = allItems.filterNot { it.id in targetIdSet }
        queuesBySlot = queuesBySlot + (slot to remaining)
        selectedIds = validSelectedIds - targetIdSet
        feedback = ReviewActionFeedback(accepted = accept, removedItems = targets)
        if (activeFilter != ReviewFilter.ALL && remaining.none { it.type.matchesFilter(activeFilter) }) {
            activeFilter = ReviewFilter.ALL
        }
    }

    fun undoLastDecision() {
        val last = feedback ?: return
        val current = queuesBySlot[slot].orEmpty()
        val seedOrder = seedPrimaryConfirmations().mapIndexed { idx, item -> item.id to idx }.toMap()
        val restored = (current + last.removedItems)
            .distinctBy { it.id }
            .sortedBy { seedOrder[it.id] ?: Int.MAX_VALUE }
        queuesBySlot = queuesBySlot + (slot to restored)
        feedback = null
    }

    fun restoreDemoQueue() {
        queuesBySlot = queuesBySlot + (0 to seedPrimaryConfirmations())
        activeFilter = ReviewFilter.ALL
        selectedIds = emptySet()
        feedback = null
        checkedJustNow = false
    }

    fun triggerRefresh() {
        if (refreshing) return
        scope.launch {
            refreshing = true
            delay(if (motionEnabled) 680L else 180L)
            refreshing = false
            checkedJustNow = true
        }
    }

    val bottomPadding by animateDpAsState(
        targetValue = if (selectionMode) {
            if (largeFont) 156.dp else 112.dp
        } else {
            28.dp
        },
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "srBottomPadding",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("sr_panel_root"),
    ) {
        AnimatedContent(
            targetState = slot,
            transitionSpec = {
                if (!motionEnabled) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.97f))
                        .togetherWith(fadeOut(motion.fastEffectsSpec()))
                }
            },
            label = "srAccountStage",
            modifier = Modifier.fillMaxSize(),
        ) { activeSlot ->
            if (activeSlot == 2) {
                UnavailableConfirmationsList(
                    largeFont = largeFont,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val slotItems = queuesBySlot[activeSlot].orEmpty()
                val slotVisibleItems = if (activeSlot == slot) {
                    visibleItems
                } else {
                    slotItems
                }
                val slotSelectionMode = activeSlot == slot && selectionMode
                val slotSelectedIds = if (activeSlot == slot) validSelectedIds else emptySet()

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("sr_list"),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        top = 4.dp,
                        end = 12.dp,
                        bottom = bottomPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item(key = "hero") {
                        ReviewQueueHeroCard(
                            pendingCount = slotItems.size,
                            selectionMode = slotSelectionMode,
                            refreshing = activeSlot == slot && refreshing,
                            checkedJustNow = activeSlot == slot && checkedJustNow,
                            feedback = if (activeSlot == slot) feedback else null,
                            largeFont = largeFont,
                            motionEnabled = motionEnabled,
                            motion = motion,
                            onRefresh = ::triggerRefresh,
                            onEnterSelect = {
                                val first = slotVisibleItems.firstOrNull() ?: slotItems.firstOrNull()
                                if (first != null) {
                                    selectedIds = setOf(first.id)
                                }
                            },
                            onUndoFeedback = ::undoLastDecision,
                            onDismissFeedback = { feedback = null },
                        )
                    }

                    if (slotItems.isNotEmpty()) {
                        item(key = "filters") {
                            ReviewFilterStrip(
                                allItems = slotItems,
                                activeFilter = if (activeSlot == slot) activeFilter else ReviewFilter.ALL,
                                motionEnabled = motionEnabled,
                                motion = motion,
                                onSelectFilter = { activeFilter = it; selectedIds = emptySet() },
                            )
                        }
                    }

                    if (slotItems.isEmpty()) {
                        item(key = "empty_queue") {
                            ReviewEmptyStateCard(
                                canRestoreDemo = activeSlot == 0,
                                refreshing = activeSlot == slot && refreshing,
                                motionEnabled = motionEnabled,
                                onRefresh = ::triggerRefresh,
                                onRestoreDemo = ::restoreDemoQueue,
                            )
                        }
                    } else if (slotVisibleItems.isEmpty()) {
                        item(key = "empty_filter") {
                            ReviewFilterEmptyCard(
                                onShowAll = { activeFilter = ReviewFilter.ALL },
                            )
                        }
                    } else {
                        item(key = "confirmations_group") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                slotVisibleItems.forEachIndexed { index, item ->
                                    val isSelected = item.id in slotSelectedIds
                                    SwipeToSelectConfirmationRow(
                                        item = item,
                                        index = index,
                                        count = slotVisibleItems.size,
                                        selected = isSelected,
                                        selectionMode = slotSelectionMode,
                                        largeFont = largeFont,
                                        motionEnabled = motionEnabled,
                                        motion = motion,
                                        onToggleSelect = { toggleSelection(item.id) },
                                        onOpenReview = { singleReviewItem = item },
                                    )
                                }
                            }
                        }

                        item(key = "safety_footer") {
                            ReviewSafetyFooter()
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = selectionMode,
            enter = if (motionEnabled) {
                slideInVertically(motion.defaultSpatialSpec()) { it / 2 } + fadeIn(motion.fastEffectsSpec())
            } else {
                EnterTransition.None
            },
            exit = if (motionEnabled) {
                slideOutVertically(motion.fastSpatialSpec()) { it / 2 } + fadeOut(motion.fastEffectsSpec())
            } else {
                ExitTransition.None
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            val visibleIds = visibleItems.mapTo(HashSet()) { it.id }
            val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in validSelectedIds }
            ReviewSelectionDock(
                selectedCount = selectedConfirmations.size,
                allSelected = allVisibleSelected,
                largeFont = largeFont,
                motionEnabled = motionEnabled,
                onExit = { selectedIds = emptySet() },
                onToggleSelectAll = {
                    selectedIds = if (allVisibleSelected) {
                        emptySet()
                    } else {
                        validSelectedIds + visibleIds
                    }
                },
                onRejectSelected = {
                    pendingBatch = ReviewBatchRequest(
                        items = selectedConfirmations,
                        accept = false,
                    )
                },
                onApproveSelected = {
                    pendingBatch = ReviewBatchRequest(
                        items = selectedConfirmations,
                        accept = true,
                    )
                },
            )
        }
    }

    singleReviewItem?.let { item ->
        SingleConfirmationReviewDialog(
            accountLabel = steamPreviewAccounts[slot],
            item = item,
            largeFont = largeFont,
            onDismiss = { singleReviewItem = null },
            onApprove = {
                applyDecision(listOf(item), accept = true)
                singleReviewItem = null
            },
            onReject = {
                applyDecision(listOf(item), accept = false)
                singleReviewItem = null
            },
        )
    }

    pendingBatch?.let { request ->
        BatchConfirmationDialog(
            request = request,
            largeFont = largeFont,
            onDismiss = { pendingBatch = null },
            onConfirm = {
                applyDecision(request.items, accept = request.accept)
                pendingBatch = null
            },
        )
    }
}

@Composable
private fun ReviewQueueHeroCard(
    pendingCount: Int,
    selectionMode: Boolean,
    refreshing: Boolean,
    checkedJustNow: Boolean,
    feedback: ReviewActionFeedback?,
    largeFont: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onRefresh: () -> Unit,
    onEnterSelect: () -> Unit,
    onUndoFeedback: () -> Unit,
    onDismissFeedback: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val hasPending = pendingCount > 0

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("sr_hero_card").animateContentSize(
            animationSpec = if (motionEnabled) motion.defaultSpatialSpec<IntSize>() else snap<IntSize>(),
        ),
        color = Color.Transparent,
    ) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (hasPending) R.string.sr_queue_title_pending else R.string.sr_queue_title_clear) +
                        if (hasPending) "  ·  $pendingCount" else "",
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = onRefresh, enabled = !refreshing) {
                    if (refreshing) ReviewExpressiveSpinner(colors.primary, motionEnabled, Modifier.size(26.dp))
                    else Icon(if (checkedJustNow) Icons.Rounded.Check else Icons.Rounded.Refresh, stringResource(R.string.sr_action_refresh))
                }
                if (hasPending && !selectionMode) {
                    IconButton(onClick = onEnterSelect, modifier = Modifier.testTag("sr_select_mode_button")) {
                        Icon(Icons.Rounded.Checklist, stringResource(R.string.sr_action_select))
                    }
                }
            }
            if (feedback != null) {
                ReviewFeedbackBanner(
                    feedback = feedback,
                    largeFont = largeFont,
                    onUndo = onUndoFeedback,
                    onDismiss = onDismissFeedback,
                )
            }
        }
    }
}

@Composable
private fun ReviewFeedbackBanner(
    feedback: ReviewActionFeedback,
    largeFont: Boolean,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container = if (feedback.accepted) colors.primaryContainer else colors.errorContainer
    val content = if (feedback.accepted) colors.onPrimaryContainer else colors.onErrorContainer
    val message = stringResource(
        if (feedback.accepted) R.string.sr_feedback_approved else R.string.sr_feedback_rejected,
        feedback.removedItems.size,
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = container,
        contentColor = content,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sr_feedback_banner"),
    ) {
        if (largeFont) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (feedback.accepted) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = onUndo,
                        shape = RoundedCornerShape(14.dp),
                        color = content.copy(alpha = 0.14f),
                        contentColor = content,
                        modifier = Modifier.testTag("sr_undo_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(
                                text = stringResource(R.string.sr_action_undo),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.sr_dismiss_cd),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (feedback.accepted) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = onUndo,
                    shape = RoundedCornerShape(14.dp),
                    color = content.copy(alpha = 0.14f),
                    contentColor = content,
                    modifier = Modifier.testTag("sr_undo_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(
                            text = stringResource(R.string.sr_action_undo),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.sr_dismiss_cd),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewFilterStrip(
    allItems: List<ReviewConfirmationItem>,
    activeFilter: ReviewFilter,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onSelectFilter: (ReviewFilter) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val counts = remember(allItems) {
        mapOf(
            ReviewFilter.ALL to allItems.size,
            ReviewFilter.TRADE to allItems.count { it.type == ReviewConfirmationType.TRADE },
            ReviewFilter.MARKET to allItems.count { it.type == ReviewConfirmationType.MARKET },
            ReviewFilter.SECURITY to allItems.count { it.type == ReviewConfirmationType.SECURITY },
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("sr_filter_strip"),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        ReviewFilter.entries.forEach { filter ->
            val count = counts[filter] ?: 0
            if (filter != ReviewFilter.ALL && count == 0 && filter != activeFilter) return@forEach

            val selected = filter == activeFilter
            val corner by animateDpAsState(
                targetValue = if (selected) 14.dp else 22.dp,
                animationSpec = if (motionEnabled) motion.fastSpatialSpec() else snap(),
                label = "srFilterCorner",
            )
            val container by animateColorAsState(
                targetValue = if (selected) colors.primary else colors.surfaceContainerLow,
                animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
                label = "srFilterBg",
            )
            val content by animateColorAsState(
                targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
                label = "srFilterFg",
            )
            val badgeBg by animateColorAsState(
                targetValue = if (selected) {
                    colors.onPrimary.copy(alpha = 0.20f)
                } else {
                    colors.surfaceContainerHighest
                },
                animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
                label = "srFilterBadgeBg",
            )

            Surface(
                onClick = { onSelectFilter(filter) },
                shape = RoundedCornerShape(corner),
                color = container,
                contentColor = content,
                modifier = Modifier.testTag("sr_filter_${filter.name.lowercase()}"),
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(filter.labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeToSelectConfirmationRow(
    item: ReviewConfirmationItem,
    index: Int,
    count: Int,
    selected: Boolean,
    selectionMode: Boolean,
    largeFont: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onToggleSelect: () -> Unit,
    onOpenReview: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val directionSign = if (isRtl) -1f else 1f
    val maxDragPx = with(density) { 88.dp.toPx() }
    val triggerPx = with(density) { 54.dp.toPx() }

    val dragOffset = remember(item.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val cardShape = rememberGroupedCardShape(
        index = index,
        count = count,
        pressed = pressed,
        motionEnabled = motionEnabled,
    )

    val swipeProgress = (abs(dragOffset.value) / triggerPx).coerceIn(0f, 1f)
    val reachedTrigger = abs(dragOffset.value) >= triggerPx

    val cardContainer by animateColorAsState(
        targetValue = when {
            selected -> colors.primaryContainer
            colors.surface.luminance() > 0.5f -> colors.surfaceContainerLowest
            else -> colors.surfaceContainer
        },
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "srCardBg",
    )

    val revealBg by animateColorAsState(
        targetValue = if (reachedTrigger || selected) {
            colors.primary
        } else {
            colors.secondaryContainer
        },
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "srSwipeTrayBg",
    )
    val revealFg by animateColorAsState(
        targetValue = if (reachedTrigger || selected) {
            colors.onPrimary
        } else {
            colors.onSecondaryContainer
        },
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "srSwipeTrayFg",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape),
    ) {
        if (swipeProgress > 0.02f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(revealBg.copy(alpha = 0.22f + 0.78f * swipeProgress))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .graphicsLayer {
                            val s = 0.7f + 0.3f * swipeProgress
                            scaleX = s
                            scaleY = s
                            alpha = swipeProgress
                        }
                        .clip(MaterialShapes.Cookie6Sided.toShape())
                        .background(revealFg.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (selected) Icons.Rounded.Close else Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.sr_swipe_select_cd),
                        tint = revealFg,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        val signedDelta = delta * directionSign
                        val currentSigned = dragOffset.value * directionSign
                        val nextSigned = (currentSigned + signedDelta).coerceIn(0f, maxDragPx)
                        scope.launch {
                            dragOffset.snapTo(nextSigned * directionSign)
                        }
                    },
                    onDragStopped = {
                        val shouldToggle = abs(dragOffset.value) >= triggerPx
                        if (shouldToggle) {
                            onToggleSelect()
                        }
                        scope.launch {
                            if (motionEnabled) {
                                dragOffset.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            } else {
                                dragOffset.snapTo(0f)
                            }
                        }
                    },
                )
                .clip(cardShape)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = {
                        if (selectionMode) onToggleSelect() else onOpenReview()
                    },
                    onLongClick = onToggleSelect,
                )
                .testTag("sr_row_${item.id}"),
            shape = cardShape,
            color = cardContainer,
        ) {
            ConfirmationCardContent(
                item = item,
                selected = selected,
                selectionMode = selectionMode,
                largeFont = largeFont,
                motionEnabled = motionEnabled,
                motion = motion,
            )
        }
    }
}

@Composable
private fun ConfirmationCardContent(
    item: ReviewConfirmationItem,
    selected: Boolean,
    selectionMode: Boolean,
    largeFont: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
) {
    val colors = MaterialTheme.colorScheme
    val (typeBg, typeFg) = when (item.type) {
        ReviewConfirmationType.TRADE -> colors.secondaryContainer to colors.onSecondaryContainer
        ReviewConfirmationType.MARKET -> colors.primaryContainer to colors.onPrimaryContainer
        ReviewConfirmationType.SECURITY -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    val titleColor = if (selected) colors.onPrimaryContainer else colors.onSurface
    val bodyColor = if (selected) {
        colors.onPrimaryContainer.copy(alpha = 0.82f)
    } else {
        colors.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReviewMorphBadge(
            icon = if (selected) Icons.Rounded.Check else item.type.icon,
            active = selected,
            inactivePolygon = item.type.restPolygon(),
            activePolygon = MaterialShapes.Cookie7Sided,
            activeContainer = colors.primary,
            activeContent = colors.onPrimary,
            inactiveContainer = typeBg,
            inactiveContent = typeFg,
            size = 46.dp,
            iconSize = 22.dp,
            motionEnabled = motionEnabled,
            motion = motion,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) {
                        colors.onPrimaryContainer.copy(alpha = 0.12f)
                    } else {
                        typeBg.copy(alpha = 0.65f)
                    },
                    contentColor = if (selected) colors.onPrimaryContainer else typeFg,
                ) {
                    Text(
                        text = stringResource(item.type.typeLabelRes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 1.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = bodyColor,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = stringResource(item.relativeTimeRes),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = bodyColor,
                    )
                }
            }

            Text(
                text = stringResource(item.headlineRes),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = if (largeFont) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = stringResource(item.summaryRes),
                style = MaterialTheme.typography.bodySmall,
                color = bodyColor,
                maxLines = if (largeFont) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        AnimatedContent(
            targetState = selectionMode to selected,
            transitionSpec = {
                if (!motionEnabled) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (scaleIn(motion.fastSpatialSpec(), initialScale = 0.72f) + fadeIn(motion.fastEffectsSpec()))
                        .togetherWith(scaleOut(motion.fastSpatialSpec(), targetScale = 0.72f) + fadeOut(motion.fastEffectsSpec()))
                }
            },
            label = "srRowTrailing",
        ) { (inSelection, isSelected) ->
            when {
                inSelection && isSelected -> {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = colors.onPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                inSelection -> {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .border(
                                width = 2.dp,
                                color = colors.outline,
                                shape = CircleShape,
                            ),
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewSelectionDock(
    selectedCount: Int,
    allSelected: Boolean,
    largeFont: Boolean,
    motionEnabled: Boolean,
    onExit: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onRejectSelected: () -> Unit,
    onApproveSelected: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val rejectShape = RoundedCornerShape(
        topStart = 20.dp,
        bottomStart = 20.dp,
        topEnd = 6.dp,
        bottomEnd = 6.dp,
    )
    val approveShape = RoundedCornerShape(
        topStart = 6.dp,
        bottomStart = 6.dp,
        topEnd = 20.dp,
        bottomEnd = 20.dp,
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .testTag("sr_selection_dock"),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerHighest,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        if (largeFont) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(
                        onClick = onExit,
                        modifier = Modifier.testTag("sr_selection_exit"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.sr_action_exit_select),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.sr_selected_count, selectedCount),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    FilledTonalIconButton(
                        onClick = onToggleSelectAll,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (allSelected) colors.secondaryContainer else colors.surfaceContainerHigh,
                            contentColor = if (allSelected) colors.onSecondaryContainer else colors.onSurface,
                        ),
                        modifier = Modifier.testTag("sr_selection_select_all"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SelectAll,
                            contentDescription = stringResource(
                                if (allSelected) R.string.sr_action_deselect_all else R.string.sr_action_select_all,
                            ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    FilledTonalButton(
                        onClick = onRejectSelected,
                        shape = rejectShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colors.errorContainer,
                            contentColor = colors.onErrorContainer,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sr_batch_reject"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sr_action_reject),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = onApproveSelected,
                        shape = approveShape,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sr_batch_approve"),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sr_action_approve),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = onExit,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("sr_selection_exit"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.sr_action_exit_select),
                    )
                }

                AnimatedContent(
                    targetState = selectedCount,
                    transitionSpec = {
                        if (!motionEnabled) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn() togetherWith fadeOut()
                        }
                    },
                    label = "srSelectedBadge",
                ) { count ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer,
                    ) {
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }

                FilledTonalIconButton(
                    onClick = onToggleSelectAll,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (allSelected) colors.secondaryContainer else colors.surfaceContainerHigh,
                        contentColor = if (allSelected) colors.onSecondaryContainer else colors.onSurface,
                    ),
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("sr_selection_select_all"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SelectAll,
                        contentDescription = stringResource(
                            if (allSelected) R.string.sr_action_deselect_all else R.string.sr_action_select_all,
                        ),
                        modifier = Modifier.size(20.dp),
                    )
                }

                Spacer(Modifier.weight(1f))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = onRejectSelected,
                        shape = rejectShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colors.errorContainer,
                            contentColor = colors.onErrorContainer,
                        ),
                        modifier = Modifier.testTag("sr_batch_reject"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.sr_action_reject),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = onApproveSelected,
                        shape = approveShape,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("sr_batch_approve"),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.sr_action_approve),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleConfirmationReviewDialog(
    accountLabel: String,
    item: ReviewConfirmationItem,
    largeFont: Boolean,
    onDismiss: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    var loading by remember(item.id) { mutableStateOf(true) }
    LaunchedEffect(item.id) { delay(480); loading = false }
    val colors = MaterialTheme.colorScheme
    val (typeBg, typeFg) = when (item.type) {
        ReviewConfirmationType.TRADE -> colors.secondaryContainer to colors.onSecondaryContainer
        ReviewConfirmationType.MARKET -> colors.primaryContainer to colors.onPrimaryContainer
        ReviewConfirmationType.SECURITY -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    val rejectShape = RoundedCornerShape(
        topStart = 20.dp,
        bottomStart = 20.dp,
        topEnd = 6.dp,
        bottomEnd = 6.dp,
    )
    val approveShape = RoundedCornerShape(
        topStart = 6.dp,
        bottomStart = 6.dp,
        topEnd = 20.dp,
        bottomEnd = 20.dp,
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .testTag("sr_single_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateMonicaContentSize()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(48.dp),
                        shape = item.type.restPolygon().toShape(),
                        color = typeBg,
                        contentColor = typeFg,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = item.type.icon,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "$accountLabel · " + stringResource(item.type.typeLabelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(item.headlineRes),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (loading) {
                            if (LocalApprovalMotionEnabled.current) LoadingIndicator(Modifier.size(32.dp).align(Alignment.CenterHorizontally))
                            else Text(stringResource(item.summaryRes))
                        } else {
                            val rows = when (item.headlineRes) {
                                R.string.sr_item_1_headline -> listOf(R.string.sm_give to R.string.sm_sent, R.string.sm_get to R.string.sm_got)
                                R.string.sr_item_4_headline -> listOf(R.string.sm_give to R.string.sm_cards, R.string.sm_get to R.string.sm_bundle)
                                R.string.sr_item_5_headline -> listOf(R.string.sm_operation to item.summaryRes, R.string.sm_domain to R.string.sm_example)
                                else -> emptyList()
                            }
                            if (rows.isEmpty()) Text(stringResource(item.summaryRes), style = MaterialTheme.typography.bodyMedium)
                            for ((label, value) in rows) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = colors.primary)
                                    Text(stringResource(value), style = MaterialTheme.typography.titleSmall)
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tag,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "${stringResource(R.string.sr_dialog_ref_label)}: ${item.id}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(item.relativeTimeRes),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.sr_dialog_safety_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }

                if (largeFont) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onApprove, enabled = !loading,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sr_single_approve"),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.sr_action_approve))
                        }
                        FilledTonalButton(
                            onClick = onReject,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colors.errorContainer,
                                contentColor = colors.onErrorContainer,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sr_single_reject"),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.sr_action_reject))
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sr_single_cancel"),
                        ) {
                            Text(stringResource(R.string.sm_close))
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                        ) {
                            FilledTonalButton(
                                onClick = onReject,
                                shape = rejectShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colors.errorContainer,
                                    contentColor = colors.onErrorContainer,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sr_single_reject"),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.sr_action_reject))
                            }
                            Button(
                                onClick = onApprove, enabled = !loading,
                                shape = approveShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sr_single_approve"),
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.sr_action_approve))
                            }
                        }

                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("sr_single_cancel"),
                        ) {
                            Text(stringResource(R.string.sm_close))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchConfirmationDialog(
    request: ReviewBatchRequest,
    largeFont: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isApprove = request.accept
    val badgeBg = if (isApprove) colors.primaryContainer else colors.errorContainer
    val badgeFg = if (isApprove) colors.onPrimaryContainer else colors.onErrorContainer

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .testTag("sr_batch_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(46.dp),
                        shape = (if (isApprove) MaterialShapes.Clover4Leaf else MaterialShapes.Cookie7Sided).toShape(),
                        color = badgeBg,
                        contentColor = badgeFg,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isApprove) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                                contentDescription = null,
                                modifier = Modifier.size(23.dp),
                            )
                        }
                    }

                    Text(
                        text = stringResource(
                            if (isApprove) R.string.sr_dialog_approve_title else R.string.sr_dialog_reject_title,
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }

                Text(
                    text = stringResource(R.string.sr_dialog_count, request.items.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        request.items.take(8).forEach { confirmation ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = confirmation.type.icon,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(confirmation.headlineRes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        if (request.items.size > 8) {
                            Text(
                                text = stringResource(R.string.sr_dialog_more_items, request.items.size - 8),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }

                val confirmLabel = stringResource(
                    if (isApprove) R.string.sr_dialog_approve_count else R.string.sr_dialog_reject_count,
                    request.items.size,
                )

                if (largeFont) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onConfirm,
                            shape = RoundedCornerShape(18.dp),
                            colors = if (isApprove) {
                                ButtonDefaults.buttonColors()
                            } else {
                                ButtonDefaults.buttonColors(
                                    containerColor = colors.error,
                                    contentColor = colors.onError,
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sr_batch_confirm"),
                        ) {
                            Text(confirmLabel)
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sr_batch_cancel"),
                        ) {
                            Text(stringResource(R.string.sr_action_cancel))
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("sr_batch_cancel"),
                        ) {
                            Text(stringResource(R.string.sr_action_cancel))
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onConfirm,
                            shape = RoundedCornerShape(18.dp),
                            colors = if (isApprove) {
                                ButtonDefaults.buttonColors()
                            } else {
                                ButtonDefaults.buttonColors(
                                    containerColor = colors.error,
                                    contentColor = colors.onError,
                                )
                            },
                            modifier = Modifier.testTag("sr_batch_confirm"),
                        ) {
                            Text(confirmLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewEmptyStateCard(
    canRestoreDemo: Boolean,
    refreshing: Boolean,
    motionEnabled: Boolean,
    onRefresh: () -> Unit,
    onRestoreDemo: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sr_empty_state"),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(68.dp),
                shape = MaterialShapes.Clover4Leaf.toShape(),
                color = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (refreshing) {
                        ReviewExpressiveSpinner(
                            color = colors.onSecondaryContainer,
                            motionEnabled = motionEnabled,
                            modifier = Modifier.size(28.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = null,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.sr_empty_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
            )

            Text(
                text = stringResource(R.string.sr_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 6.dp),
            ) {
                if (canRestoreDemo) {
                    FilledTonalButton(
                        onClick = onRestoreDemo,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("sr_restore_demo_button"),
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.sr_action_restore_demo))
                    }
                } else {
                    FilledTonalButton(
                        onClick = onRefresh,
                        enabled = !refreshing,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("sr_empty_refresh_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.sr_action_refresh))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewFilterEmptyCard(
    onShowAll: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sr_filter_empty"),
        shape = RoundedCornerShape(26.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = MaterialShapes.Cookie6Sided.toShape(),
                color = colors.surfaceContainerHighest,
                contentColor = colors.onSurfaceVariant,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.FilterList,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.sr_filter_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.sr_filter_empty_body),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            FilledTonalButton(
                onClick = onShowAll,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(stringResource(R.string.sr_action_show_all))
            }
        }
    }
}

@Composable
private fun UnavailableConfirmationsList(
    largeFont: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val capabilities = listOf(
        Triple(
            Icons.Rounded.Pin,
            MaterialShapes.Clover4Leaf to (colors.secondaryContainer to colors.onSecondaryContainer),
            R.string.sr_unavailable_cap_codes_title to R.string.sr_unavailable_cap_codes_body,
        ),
        Triple(
            Icons.Rounded.SwapHoriz,
            MaterialShapes.Cookie6Sided to (colors.errorContainer to colors.onErrorContainer),
            R.string.sr_unavailable_cap_conf_title to R.string.sr_unavailable_cap_conf_body,
        ),
        Triple(
            Icons.Rounded.VerifiedUser,
            MaterialShapes.Circle to (colors.primaryContainer to colors.onPrimaryContainer),
            R.string.sr_unavailable_cap_keep_title to R.string.sr_unavailable_cap_keep_body,
        ),
    )

    LazyColumn(
        modifier = modifier.testTag("sr_unavailable_state"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "unavailable_hero") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = colors.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier = Modifier.size(56.dp),
                            shape = MaterialShapes.Cookie7Sided.toShape(),
                            color = colors.tertiaryContainer,
                            contentColor = colors.onTertiaryContainer,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.sr_unavailable_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { heading() },
                        )
                    }

                    Text(
                        text = stringResource(R.string.sr_unavailable_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "unavailable_caps") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                capabilities.forEachIndexed { index, (icon, visual, copy) ->
                    val (polygon, palette) = visual
                    val (titleRes, bodyRes) = copy
                    val cardColor = if (colors.surface.luminance() > 0.5f) {
                        colors.surfaceContainerLowest
                    } else {
                        colors.surfaceContainer
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = staticGroupedCardShape(index = index, count = capabilities.size),
                        color = cardColor,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                modifier = Modifier.size(42.dp),
                                shape = polygon.toShape(),
                                color = palette.first,
                                contentColor = palette.second,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(titleRes),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                    maxLines = if (largeFont) 3 else 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(bodyRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewSafetyFooter() {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.sr_footer_safety),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun rememberGroupedCardShape(
    index: Int,
    count: Int,
    pressed: Boolean,
    motionEnabled: Boolean,
    outer: Dp = 22.dp,
    inner: Dp = 6.dp,
    pressedRadius: Dp = 13.dp,
): Shape {
    val baseTop = if (count <= 1 || index == 0) outer else inner
    val baseBottom = if (count <= 1 || index == count - 1) outer else inner
    val spec = if (motionEnabled) {
        spring<Dp>(dampingRatio = 0.80f, stiffness = 620f)
    } else {
        snap()
    }
    val top by animateDpAsState(
        targetValue = if (pressed) pressedRadius else baseTop,
        animationSpec = spec,
        label = "srCardTop",
    )
    val bottom by animateDpAsState(
        targetValue = if (pressed) pressedRadius else baseBottom,
        animationSpec = spec,
        label = "srCardBottom",
    )
    return RoundedCornerShape(
        topStart = top,
        topEnd = top,
        bottomStart = bottom,
        bottomEnd = bottom,
    )
}

private fun staticGroupedCardShape(
    index: Int,
    count: Int,
    outer: Dp = 22.dp,
    inner: Dp = 6.dp,
): RoundedCornerShape = when {
    count <= 1 -> RoundedCornerShape(outer)
    index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
    index == count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
    else -> RoundedCornerShape(inner)
}

private class ReviewMorphPolygonShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        val scale = minOf(size.width, size.height)
        path.transform(Matrix().apply { scale(scale, scale) })
        val bounds = path.getBounds()
        path.translate(size.center - bounds.center)
        return Outline.Generic(path)
    }
}

@Composable
private fun ReviewMorphBadge(
    icon: ImageVector,
    active: Boolean,
    inactivePolygon: RoundedPolygon,
    activePolygon: RoundedPolygon,
    activeContainer: Color,
    activeContent: Color,
    inactiveContainer: Color,
    inactiveContent: Color,
    size: Dp,
    iconSize: Dp,
    motionEnabled: Boolean,
    motion: MotionScheme,
    modifier: Modifier = Modifier,
) {
    val progress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "srMorphProgress",
    )
    val rotation by animateFloatAsState(
        targetValue = if (active && motionEnabled) 16f else 0f,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "srMorphRotation",
    )
    val container by animateColorAsState(
        targetValue = if (active) activeContainer else inactiveContainer,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "srMorphBg",
    )
    val content by animateColorAsState(
        targetValue = if (active) activeContent else inactiveContent,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "srMorphFg",
    )
    val morph = remember(inactivePolygon, activePolygon) {
        Morph(inactivePolygon, activePolygon)
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                rotationZ = rotation
                shape = ReviewMorphPolygonShape(morph, progress)
                clip = true
            }
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = icon,
            transitionSpec = {
                if (!motionEnabled) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (scaleIn(motion.fastSpatialSpec(), initialScale = 0.70f) + fadeIn(motion.fastEffectsSpec()))
                        .togetherWith(
                            scaleOut(motion.fastSpatialSpec(), targetScale = 0.72f) + fadeOut(motion.fastEffectsSpec()),
                        )
                }
            },
            label = "srMorphIcon",
        ) { targetIcon ->
            Icon(
                imageVector = targetIcon,
                contentDescription = null,
                tint = content,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer { rotationZ = -rotation },
            )
        }
    }
}

@Composable
private fun ReviewExpressiveSpinner(
    color: Color,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val clean = modifier.clearAndSetSemantics {}
    if (motionEnabled) {
        LoadingIndicator(modifier = clean, color = color)
    } else {
        LoadingIndicator(
            progress = { 0.35f },
            modifier = clean,
            color = color,
            polygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons,
        )
    }
}
