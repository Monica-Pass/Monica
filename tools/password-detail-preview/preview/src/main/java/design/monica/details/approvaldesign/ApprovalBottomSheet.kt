package design.monica.details.approvaldesign

import androidx.compose.ui.res.stringResource
import design.monica.details.R
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Reusable pure-UI Bitwarden login approval bottom sheet.
 *
 * Keeps the Dialog window mounted through its full spatial hide transition whenever
 * closed by button, scrim, back press, swipe-down drag, or external `visible = false`,
 * and invokes `onDismiss` at most once per open session.
 */
@Composable
fun BitwardenLoginApprovalBottomSheet(
    visible: Boolean,
    sessionKey: Any,
    state: BitwardenApprovalUiState,
    step: ApprovalSheetStep,
    onStepChange: (ApprovalSheetStep) -> Unit,
    onRefresh: () -> Unit,
    onRespond: (request: BitwardenLoginRequestUi, approve: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var nowMs by remember(sessionKey) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(visible, sessionKey, state.requests) {
        if (!visible) return@LaunchedEffect
        nowMs = System.currentTimeMillis()
        while (state.requests.any { it.expiresAtMs > nowMs }) {
            val nextDelay = state.requests
                .asSequence()
                .filter { it.expiresAtMs > nowMs }
                .minOfOrNull { item ->
                    val left = item.expiresAtMs - nowMs
                    val mod = left % 1_000L
                    if (mod in 1L..999L) mod else 1_000L
                } ?: break
            delay(nextDelay.coerceIn(250L, 1_000L))
            nowMs = System.currentTimeMillis()
        }
    }

    val activeReview = (step as? ApprovalSheetStep.BitwardenReview)
        ?.let { target -> state.requests.firstOrNull { it.id == target.requestId } }

    LaunchedEffect(step, state.requests) {
        if (step is ApprovalSheetStep.BitwardenReview && activeReview == null) {
            onStepChange(ApprovalSheetStep.ListStep)
        }
    }

    // Never retain phrase confirmation across request switches, content changes, or list refreshes.
    var phraseConfirmed by remember(sessionKey, activeReview, state.requests) { mutableStateOf(false) }
    val reviewExpired = activeReview != null && nowMs >= activeReview.expiresAtMs
    LaunchedEffect(reviewExpired) {
        if (reviewExpired) {
            phraseConfirmed = false
        }
    }

    val effectiveStep = if (step is ApprovalSheetStep.BitwardenReview && activeReview == null) {
        ApprovalSheetStep.ListStep
    } else {
        step
    }

    UnifiedApprovalSheetShell(
        visible = visible,
        sessionKey = sessionKey,
        service = ApprovalService.BITWARDEN,
        step = effectiveStep,
        stageSubKey = "bw",
        busy = state.busy,
        canRefresh = state.unavailableMessage.isNullOrBlank() && effectiveStep !is ApprovalSheetStep.Outcome,
        onBackStep = {
            phraseConfirmed = false
            onStepChange(ApprovalSheetStep.ListStep)
        },
        onRefresh = {
            phraseConfirmed = false
            onRefresh()
        },
        onDismiss = onDismiss,
    ) { targetStep, requestAnimatedClose ->
        when (targetStep) {
            is ApprovalSheetStep.BitwardenReview -> {
                val request = state.requests.firstOrNull { it.id == targetStep.requestId }
                if (request != null) {
                    BitwardenReviewStage(
                        request = request,
                        account = state.account,
                        nowMs = nowMs,
                        busy = state.busy,
                        error = state.error,
                        phraseConfirmed = phraseConfirmed,
                        onPhraseConfirmedChange = { checked ->
                            if (!state.busy && nowMs < request.expiresAtMs) {
                                phraseConfirmed = checked
                            }
                        },
                        onRefresh = {
                            phraseConfirmed = false
                            onRefresh()
                        },
                        onApprove = {
                            if (!state.busy && nowMs < request.expiresAtMs && phraseConfirmed) {
                                onRespond(request, true)
                            }
                        },
                        onDeny = {
                            if (!state.busy && nowMs < request.expiresAtMs) {
                                phraseConfirmed = false
                                onRespond(request, false)
                            }
                        },
                    )
                }
            }

            is ApprovalSheetStep.Outcome -> {
                ApprovalOutcomeStage(
                    outcome = targetStep.outcome,
                    onBackToList = {
                        phraseConfirmed = false
                        onStepChange(ApprovalSheetStep.ListStep)
                    },
                    onDone = requestAnimatedClose,
                )
            }

            else -> {
                BitwardenListStage(
                    state = state,
                    nowMs = nowMs,
                    onRefresh = onRefresh,
                    onSelectRequest = { item ->
                        if (!state.busy && nowMs < item.expiresAtMs) {
                            phraseConfirmed = false
                            onStepChange(ApprovalSheetStep.BitwardenReview(item.id))
                        }
                    },
                )
            }
        }
    }
}

/**
 * Reusable pure-UI Steam login approval bottom sheet.
 * Supports pending login review, QR link entry + explicit confirmation, and unavailable states.
 */
@Composable
fun SteamLoginApprovalBottomSheet(
    visible: Boolean,
    sessionKey: Any,
    state: SteamApprovalUiState,
    step: ApprovalSheetStep,
    activeTab: SteamListTab,
    qrInput: String,
    onStepChange: (ApprovalSheetStep) -> Unit,
    onSelectTab: (SteamListTab) -> Unit,
    onQrInputChange: (String) -> Unit,
    onFillSampleQr: () -> Unit,
    onRefresh: () -> Unit,
    onRespondPending: (login: SteamPendingLoginUi, approve: Boolean) -> Unit,
    onRespondQr: (rawQrUrl: String, approve: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val activeReview = (step as? ApprovalSheetStep.SteamReview)
        ?.let { target -> state.pendingLogins.firstOrNull { it.id == target.loginId } }

    LaunchedEffect(step, state.pendingLogins) {
        if (step is ApprovalSheetStep.SteamReview && activeReview == null) {
            onStepChange(ApprovalSheetStep.ListStep)
        }
    }

    val effectiveStep = if (step is ApprovalSheetStep.SteamReview && activeReview == null) {
        ApprovalSheetStep.ListStep
    } else {
        step
    }

    UnifiedApprovalSheetShell(
        visible = visible,
        sessionKey = sessionKey,
        service = ApprovalService.STEAM,
        step = effectiveStep,
        stageSubKey = if (effectiveStep is ApprovalSheetStep.ListStep) activeTab.name else "steam",
        busy = state.busy,
        canRefresh = state.account.canApproveLogins && effectiveStep !is ApprovalSheetStep.Outcome,
        onBackStep = { onStepChange(ApprovalSheetStep.ListStep) },
        onRefresh = onRefresh,
        onDismiss = onDismiss,
    ) { targetStep, requestAnimatedClose ->
        when (targetStep) {
            is ApprovalSheetStep.SteamReview -> {
                val login = state.pendingLogins.firstOrNull { it.id == targetStep.loginId }
                if (login != null) {
                    SteamReviewStage(
                        login = login,
                        account = state.account,
                        busy = state.busy,
                        error = state.error,
                        onRefresh = onRefresh,
                        onApprove = {
                            if (!state.busy && state.account.canApproveLogins) {
                                onRespondPending(login, true)
                            }
                        },
                        onDeny = {
                            if (!state.busy && state.account.canApproveLogins) {
                                onRespondPending(login, false)
                            }
                        },
                    )
                }
            }

            is ApprovalSheetStep.SteamQrConfirm -> {
                SteamQrConfirmStage(
                    rawQrUrl = targetStep.rawQrUrl,
                    approve = targetStep.approve,
                    account = state.account,
                    busy = state.busy,
                    onConfirm = {
                        if (!state.busy && state.account.canApproveLogins) {
                            onRespondQr(targetStep.rawQrUrl, targetStep.approve)
                        }
                    },
                    onCancel = { onStepChange(ApprovalSheetStep.ListStep) },
                )
            }

            is ApprovalSheetStep.Outcome -> {
                ApprovalOutcomeStage(
                    outcome = targetStep.outcome,
                    onBackToList = { onStepChange(ApprovalSheetStep.ListStep) },
                    onDone = requestAnimatedClose,
                )
            }

            else -> {
                SteamListStage(
                    state = state,
                    activeTab = activeTab,
                    qrInput = qrInput,
                    onSelectTab = onSelectTab,
                    onQrInputChange = onQrInputChange,
                    onFillSampleQr = onFillSampleQr,
                    onRefresh = onRefresh,
                    onSelectLogin = { login ->
                        if (!state.busy && state.account.canApproveLogins) {
                            onStepChange(ApprovalSheetStep.SteamReview(login.id))
                        }
                    },
                    onRequestQrConfirm = { rawQr, approve ->
                        if (!state.busy && state.account.canApproveLogins) {
                            onStepChange(ApprovalSheetStep.SteamQrConfirm(rawQr, approve))
                        }
                    },
                )
            }
        }
    }
}

private data class SheetStageKey(
    val step: ApprovalSheetStep,
    val subKey: String,
)

/**
 * Bottom-anchored Material 3 Expressive modal sheet shell:
 * - Retains the modal Dialog window throughout smooth full-height spatial enter and exit transitions.
 * - Uses ONE authoritative size controller (`AnimatedContent`'s `SizeTransform`) with zero ancestor
 *   `animateContentSize` so stage height expansion/contraction stays single-driver and jitter-free.
 * - Guarantees at-most-once `onDismiss` per open session across scrim, close, back, and swipe-down.
 * - Snaps immediately with zero size/exit animation when `reduceMotion` or system animator scale is 0.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UnifiedApprovalSheetShell(
    visible: Boolean,
    sessionKey: Any,
    service: ApprovalService,
    step: ApprovalSheetStep,
    stageSubKey: String,
    busy: Boolean,
    canRefresh: Boolean,
    onBackStep: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable (step: ApprovalSheetStep, requestAnimatedClose: () -> Unit) -> Unit,
) {
    val motionEnabled = LocalApprovalMotionEnabled.current
    val motion = LocalApprovalMotion.current
    val capturedContext = LocalContext.current
    val capturedResources = LocalResources.current
    val capturedConfig = LocalConfiguration.current
    val capturedDensity = LocalDensity.current
    val capturedDirection = LocalLayoutDirection.current
    val hostContainerSize = LocalWindowInfo.current.containerSize
    val safeDrawing = WindowInsets.safeDrawing.asPaddingValues()

    val hostHeightDp = if (hostContainerSize.height > 0) {
        with(capturedDensity) { hostContainerSize.height.toDp() }
    } else {
        capturedConfig.screenHeightDp.dp
    }
    val topSafeDp = safeDrawing.calculateTopPadding().coerceAtLeast(20.dp)
    val sheetMaxHeightDp = (hostHeightDp - topSafeDp - 12.dp).coerceAtLeast(300.dp)
    val fallbackTravelPx = with(capturedDensity) { (hostHeightDp * 0.58f).coerceAtLeast(320.dp).toPx() }

    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnBackStep by rememberUpdatedState(onBackStep)
    val scope = rememberCoroutineScope()

    var keepDialogMounted by remember { mutableStateOf(visible) }
    var closingInFlight by remember { mutableStateOf(false) }
    var dismissNotified by remember { mutableStateOf(false) }
    var sheetHeightPx by remember { mutableIntStateOf(0) }

    // Single normalized presentation progress: 0f = hidden off bottom, 1f = resting open.
    val presentation = remember { Animatable(if (visible && !motionEnabled) 1f else 0f) }
    val dragOffsetPx = remember { Animatable(0f) }

    val enterSpatialSpec = remember(motion) { motion.defaultSpatialSpec<Float>() }
    val exitSpatialSpec = remember {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 520f)
    }

    suspend fun runExitAnimation(notifyHost: Boolean) {
        if (closingInFlight) return
        closingInFlight = true
        try {
            val travel = if (sheetHeightPx > 0) sheetHeightPx.toFloat() else fallbackTravelPx
            if (motionEnabled) {
                val currentVisibleFraction =
                    (presentation.value - dragOffsetPx.value / travel.coerceAtLeast(1f))
                        .coerceIn(0f, 1f)
                dragOffsetPx.snapTo(0f)
                presentation.snapTo(currentVisibleFraction)
                presentation.animateTo(0f, animationSpec = exitSpatialSpec)
            } else {
                dragOffsetPx.snapTo(0f)
                presentation.snapTo(0f)
            }
            keepDialogMounted = false
            if (notifyHost && !dismissNotified) {
                dismissNotified = true
                latestOnDismiss()
            }
        } finally {
            closingInFlight = false
        }
    }

    fun requestAnimatedClose() {
        if (closingInFlight || dismissNotified) return
        scope.launch { runExitAnimation(notifyHost = true) }
    }

    // Drive enter & external `visible = false` smoothly while retaining Dialog until hidden.
    LaunchedEffect(visible, sessionKey, motionEnabled) {
        if (visible) {
            dismissNotified = false
            closingInFlight = false
            keepDialogMounted = true
            dragOffsetPx.snapTo(0f)
            if (motionEnabled) {
                if (presentation.value < 0.99f) {
                    presentation.animateTo(1f, animationSpec = enterSpatialSpec)
                }
            } else {
                presentation.snapTo(1f)
            }
        } else if (keepDialogMounted) {
            runExitAnimation(notifyHost = false)
        }
    }

    if (!keepDialogMounted) return

    val dismissDistancePx = with(capturedDensity) { 104.dp.toPx() }
    val dismissVelocityPx = with(capturedDensity) { 640.dp.toPx() }

    fun settleDrag(velocityY: Float) {
        if (closingInFlight) return
        val threshold = if (sheetHeightPx > 0) {
            minOf(dismissDistancePx, (sheetHeightPx * 0.25f).coerceAtLeast(dismissDistancePx * 0.6f))
        } else {
            dismissDistancePx
        }
        if (dragOffsetPx.value > threshold || velocityY > dismissVelocityPx) {
            requestAnimatedClose()
        } else {
            scope.launch {
                if (motionEnabled) {
                    dragOffsetPx.animateTo(0f, animationSpec = enterSpatialSpec)
                } else {
                    dragOffsetPx.snapTo(0f)
                }
            }
        }
    }

    val sheetNestedScroll = remember(sessionKey, motionEnabled, sheetHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (closingInFlight) return Offset.Zero
                val dy = available.y
                if (dy < 0f && dragOffsetPx.value > 0f && source == NestedScrollSource.UserInput) {
                    val consumedY = maxOf(dy, -dragOffsetPx.value)
                    scope.launch { dragOffsetPx.snapTo((dragOffsetPx.value + consumedY).coerceAtLeast(0f)) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (closingInFlight) return Offset.Zero
                val dy = available.y
                if (dy > 0f && source == NestedScrollSource.UserInput) {
                    scope.launch { dragOffsetPx.snapTo((dragOffsetPx.value + dy).coerceAtLeast(0f)) }
                    return Offset(0f, dy)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetPx.value > 0f) {
                    settleDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragOffsetPx.value > 0f) {
                    settleDrag(available.y)
                }
                return Velocity.Zero
            }
        }
    }

    val scrimBase = BottomSheetDefaults.ScrimColor

    Dialog(
        onDismissRequest = {
            if (!closingInFlight) {
                if (step !is ApprovalSheetStep.ListStep) {
                    latestOnBackStep()
                } else {
                    requestAnimatedClose()
                }
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.apply {
                setDimAmount(0f)
                setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                )
                @Suppress("DEPRECATION")
                statusBarColor = AndroidColor.TRANSPARENT
                @Suppress("DEPRECATION")
                navigationBarColor = AndroidColor.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    isNavigationBarContrastEnforced = false
                }
            }
        }

        CompositionLocalProvider(
            LocalContext provides capturedContext,
            LocalResources provides capturedResources,
            LocalConfiguration provides capturedConfig,
            LocalDensity provides capturedDensity,
            LocalLayoutDirection provides capturedDirection,
        ) {
            BackHandler(enabled = !closingInFlight) {
                if (step !is ApprovalSheetStep.ListStep) {
                    latestOnBackStep()
                } else {
                    requestAnimatedClose()
                }
            }

            val travelPx = if (sheetHeightPx > 0) sheetHeightPx.toFloat() else fallbackTravelPx
            val dragFraction = (dragOffsetPx.value / travelPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
            val effectiveVisibleFraction = (presentation.value.coerceIn(0f, 1f) * (1f - dragFraction))
                .coerceIn(0f, 1f)
            val sheetTranslationY = ((1f - presentation.value.coerceAtMost(1f)) * travelPx + dragOffsetPx.value)
                .coerceAtLeast(0f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { testTagsAsResourceId = true },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(ApprovalTestTags.SHEET_SCRIM)
                        .background(scrimBase.copy(alpha = scrimBase.alpha * effectiveVisibleFraction))
                        .clickable(
                            enabled = !closingInFlight,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = ::requestAnimatedClose,
                        ),
                )

                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = BottomSheetDefaults.SheetMaxWidth)
                        .fillMaxWidth()
                        .heightIn(max = sheetMaxHeightDp)
                        .imePadding()
                        .onSizeChanged { sheetHeightPx = it.height }
                        .graphicsLayer { translationY = sheetTranslationY }
                        .pointerInput(Unit) { detectTapGestures {} }
                        .testTag(ApprovalTestTags.SHEET),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = approvalSheetContainerColor(),
                    shadowElevation = 6.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .nestedScroll(sheetNestedScroll),
                    ) {
                        // Compact drag handle zone (saves vertical space vs default 48dp handle padding)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .draggable(
                                    orientation = Orientation.Vertical,
                                    enabled = !closingInFlight,
                                    state = rememberDraggableState { delta ->
                                        scope.launch {
                                            dragOffsetPx.snapTo((dragOffsetPx.value + delta).coerceAtLeast(0f))
                                        }
                                    },
                                    onDragStopped = { velocity ->
                                        scope.launch { settleDrag(velocity) }
                                    },
                                )
                                .padding(top = 10.dp, bottom = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f)),
                            )
                        }

                        val scrollState = rememberScrollState()
                        val collapseDistance = with(capturedDensity) { 48.dp.toPx() }
                        val collapse by remember(scrollState, collapseDistance, motionEnabled) {
                            derivedStateOf {
                                if (motionEnabled) (scrollState.value / collapseDistance).coerceIn(0f, 1f) else 0f
                            }
                        }
                        val stageKey = SheetStageKey(step = step, subKey = stageSubKey)
                        LaunchedEffect(stageKey) {
                            scrollState.scrollTo(0)
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(scrollState)
                                .testTag(ApprovalTestTags.SHEET_SCROLL)
                                .navigationBarsPadding()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                        ) {
                            ApprovalSheetHeader(
                                service = service,
                                step = step,
                                collapse = collapse,
                                busy = busy,
                                canRefresh = canRefresh,
                                onBackStep = { if (!closingInFlight) latestOnBackStep() },
                                onRefresh = onRefresh,
                                onDismiss = ::requestAnimatedClose,
                            )
                            val layoutDirection = LocalLayoutDirection.current
                            // Single authoritative height/size controller for bottom-anchored stage changes.
                            AnimatedContent(
                                targetState = stageKey,
                                contentKey = { key ->
                                    when (val s = key.step) {
                                        ApprovalSheetStep.ListStep -> "list_${key.subKey}"
                                        is ApprovalSheetStep.BitwardenReview -> "bw_review_${s.requestId}"
                                        is ApprovalSheetStep.SteamReview -> "steam_review_${s.loginId}"
                                        is ApprovalSheetStep.SteamQrConfirm -> "steam_qr_${s.approve}"
                                        is ApprovalSheetStep.Outcome -> "outcome_${s.outcome.approved}"
                                    }
                                },
                                transitionSpec = {
                                    if (!motionEnabled) {
                                        (EnterTransition.None togetherWith ExitTransition.None) using
                                            SizeTransform(
                                                clip = true,
                                                sizeAnimationSpec = { _, _ -> snap() },
                                            )
                                    } else {
                                        val forward = stepRank(targetState.step) >= stepRank(initialState.step)
                                        val dir = (if (forward) 1 else -1) *
                                            (if (layoutDirection == LayoutDirection.Rtl) -1 else 1)
                                        val enter = slideInHorizontally(
                                            animationSpec = motion.defaultSpatialSpec<IntOffset>(),
                                            initialOffsetX = { (it * 0.16f * dir).toInt() },
                                        ) + fadeIn(motion.fastEffectsSpec())
                                        val exit = slideOutHorizontally(
                                            animationSpec = motion.fastSpatialSpec<IntOffset>(),
                                            targetOffsetX = { (-it * 0.12f * dir).toInt() },
                                        ) + fadeOut(motion.fastEffectsSpec())
                                        (enter togetherWith exit) using SizeTransform(
                                            clip = true,
                                            sizeAnimationSpec = { _, _ ->
                                                spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = 460f,
                                                )
                                            },
                                        )
                                    }
                                },
                                label = "approvalSheetStage",
                            ) { target ->
                                content(target.step, ::requestAnimatedClose)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ApprovalSheetHeader(
    service: ApprovalService,
    step: ApprovalSheetStep,
    collapse: Float,
    busy: Boolean,
    canRefresh: Boolean,
    onBackStep: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val inSubStep = step !is ApprovalSheetStep.ListStep
    val backLabel = stringResource(R.string.preview_return_list)
    val title = when (step) {
        ApprovalSheetStep.ListStep -> when (service) {
            ApprovalService.BITWARDEN -> stringResource(R.string.preview_requests)
            ApprovalService.STEAM -> stringResource(R.string.preview_approval)
        }
        is ApprovalSheetStep.BitwardenReview -> stringResource(R.string.preview_check_request)
        is ApprovalSheetStep.SteamReview -> stringResource(R.string.preview_check_login)
        is ApprovalSheetStep.SteamQrConfirm -> stringResource(R.string.preview_confirm_qr)
        is ApprovalSheetStep.Outcome -> if (step.outcome.approved) stringResource(R.string.preview_mock_ok) else stringResource(R.string.preview_mock_no)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .graphicsLayer {
                scaleX = 1f - collapse * 0.045f
                scaleY = scaleX
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val backModifier = if (inSubStep) {
            Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onBackStep)
                .semantics { contentDescription = backLabel }
                .testTag(ApprovalTestTags.SHEET_BACK)
        } else Modifier
        Box(Modifier.size(48.dp).then(backModifier), contentAlignment = Alignment.Center) {
            ApprovalProgressMorphBadge(
                icon = when {
                    inSubStep -> Icons.AutoMirrored.Rounded.ArrowBack
                    service == ApprovalService.BITWARDEN -> Icons.Rounded.VerifiedUser
                    else -> ApprovalSteamIcon
                },
                fromPolygon = if (inSubStep) MaterialShapes.Circle else MaterialShapes.Clover4Leaf,
                toPolygon = MaterialShapes.Cookie7Sided,
                progress = collapse,
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                size = 36.dp,
                iconSize = 18.dp,
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Text(
                text = service.labelZh,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                modifier = Modifier
                    .semantics { heading() }
                    .testTag(ApprovalTestTags.SHEET_TITLE),
            )
        }

        if (canRefresh) {
            FilledTonalIconButton(
                onClick = onRefresh,
                enabled = !busy,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = approvalInsetTileColor(),
                    contentColor = colors.onSurface,
                ),
                modifier = Modifier
                    .size(36.dp)
                    .testTag(ApprovalTestTags.SHEET_REFRESH),
            ) {
                if (busy) {
                    ApprovalExpressiveSpinner(
                        color = colors.primary,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.preview_refresh),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        FilledTonalIconButton(
            onClick = onDismiss,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = approvalInsetTileColor(),
                contentColor = colors.onSurfaceVariant,
            ),
            modifier = Modifier
                .size(36.dp)
                .testTag(ApprovalTestTags.SHEET_CLOSE),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.preview_close_sheet),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalOutcomeStage(
    outcome: ApprovalOutcomeUi,
    onBackToList: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val approved = outcome.approved

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ApprovalTestTags.OUTCOME_STAGE),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = if (approved) colors.primaryContainer else colors.errorContainer,
            contentColor = if (approved) colors.onPrimaryContainer else colors.onErrorContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ApprovalShapedBadge(
                    icon = if (approved) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                    polygon = if (approved) MaterialShapes.Sunny else MaterialShapes.SoftBurst,
                    containerColor = if (approved) colors.primary else colors.error,
                    contentColor = if (approved) colors.onPrimary else colors.onError,
                    size = 58.dp,
                    iconSize = 28.dp,
                )
                Text(
                    text = outcome.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = outcome.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = approvalRaisedCardColor(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = outcome.service.labelZh,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                    )
                    Text(
                        text = outcome.timestampLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                    )
                }
                Text(
                    text = outcome.accountLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                )
                Text(
                    text = outcome.detailSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = onBackToList,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag(ApprovalTestTags.OUTCOME_BACK_TO_LIST),
            ) {
                Text(stringResource(R.string.preview_return_list), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onDone,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag(ApprovalTestTags.OUTCOME_DONE),
            ) {
                Text(stringResource(R.string.preview_done), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun stepRank(step: ApprovalSheetStep): Int = when (step) {
    ApprovalSheetStep.ListStep -> 0
    is ApprovalSheetStep.BitwardenReview,
    is ApprovalSheetStep.SteamReview,
    is ApprovalSheetStep.SteamQrConfirm,
    -> 1
    is ApprovalSheetStep.Outcome -> 2
}
