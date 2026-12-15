package takagi.ru.monica.bitwarden.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import takagi.ru.monica.R
import takagi.ru.monica.notifications.LoginService
import takagi.ru.monica.ui.accountsync.ApprovalExpressiveSpinner
import takagi.ru.monica.ui.accountsync.ApprovalProgressMorphBadge
import takagi.ru.monica.ui.accountsync.ApprovalShapedBadge
import takagi.ru.monica.ui.accountsync.LocalApprovalMotion
import takagi.ru.monica.ui.accountsync.LocalApprovalMotionEnabled
import takagi.ru.monica.ui.accountsync.approvalInsetTileColor
import takagi.ru.monica.ui.accountsync.approvalRaisedCardColor

internal sealed class BitwardenStep(val rank: Int) {
    data object Requests : BitwardenStep(0)
    class Review(val requestId: String) : BitwardenStep(1)
    class Outcome(
        val approved: Boolean,
        val device: String,
        val ip: String,
        val timestamp: Long,
    ) : BitwardenStep(2)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenApprovalStages(
    state: BitwardenApprovalUiState,
    step: BitwardenStep,
    onStepChange: (BitwardenStep) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    onRespond: (LoginRequestItem, Boolean) -> Unit,
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.requests) {
        nowMs = System.currentTimeMillis()
        while (state.requests.any { it.expiresAt > nowMs }) {
            val nextDelay = state.requests
                .asSequence()
                .filter { it.expiresAt > nowMs }
                .minOfOrNull { item ->
                    val left = item.expiresAt - nowMs
                    val mod = left % 1_000L
                    if (mod in 1L..999L) mod else 1_000L
                } ?: break
            delay(nextDelay.coerceIn(250L, 1_000L))
            nowMs = System.currentTimeMillis()
        }
    }

    val activeReview = (step as? BitwardenStep.Review)
        ?.let { target -> state.requests.firstOrNull { it.id == target.requestId } }

    LaunchedEffect(step, state.requests) {
        if (step is BitwardenStep.Review && activeReview == null) {
            onStepChange(BitwardenStep.Requests)
        }
    }

    var phraseConfirmed by remember(activeReview, state.requests) { mutableStateOf(false) }
    val reviewExpired = activeReview != null && nowMs >= activeReview.expiresAt
    LaunchedEffect(reviewExpired) {
        if (reviewExpired) {
            phraseConfirmed = false
        }
    }

    val effectiveStep = if (step is BitwardenStep.Review && activeReview == null) {
        BitwardenStep.Requests
    } else {
        step
    }

    val motionEnabled = LocalApprovalMotionEnabled.current
    val motion = LocalApprovalMotion.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val collapseDistance = with(density) { 48.dp.toPx() }
    val collapse by remember(scrollState, collapseDistance, motionEnabled) {
        derivedStateOf {
            if (motionEnabled) (scrollState.value / collapseDistance).coerceIn(0f, 1f) else 0f
        }
    }
    LaunchedEffect(effectiveStep) { scrollState.scrollTo(0) }

    fun backToList() {
        phraseConfirmed = false
        onStepChange(BitwardenStep.Requests)
    }
    fun refresh() {
        phraseConfirmed = false
        onRefresh()
    }
    BackHandler(enabled = effectiveStep !is BitwardenStep.Requests) { backToList() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .testTag("approval_sheet_scroll")
            .padding(bottom = 14.dp),
    ) {
        ApprovalSheetHeader(
            step = effectiveStep,
            collapse = collapse,
            busy = state.busy,
            onBackStep = ::backToList,
            onRefresh = ::refresh,
            onDismiss = onDismiss,
        )
        val layoutDirection = LocalLayoutDirection.current
        AnimatedContent(
            targetState = effectiveStep,
            contentKey = { target ->
                when (target) {
                    BitwardenStep.Requests -> "list_bw"
                    is BitwardenStep.Review -> "bw_review_${target.requestId}"
                    is BitwardenStep.Outcome -> "outcome_${target.approved}"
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
                    val forward = targetState.rank >= initialState.rank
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
            when (target) {
                BitwardenStep.Requests -> BitwardenListStage(
                    state = state,
                    nowMs = nowMs,
                    onRefresh = ::refresh,
                    onSelectRequest = { item ->
                        if (effectiveStep === target && !state.busy && System.currentTimeMillis() < item.expiresAt) {
                            phraseConfirmed = false
                            onStepChange(BitwardenStep.Review(item.id))
                        }
                    },
                )
                is BitwardenStep.Review -> {
                    val request = state.requests.firstOrNull { it.id == target.requestId }
                    if (request != null) {
                        fun canRespond() = effectiveStep === target && !state.busy &&
                            System.currentTimeMillis() < request.expiresAt
                        BitwardenReviewStage(
                            request = request,
                            account = state.account,
                            nowMs = nowMs,
                            busy = state.busy,
                            error = state.error,
                            phraseConfirmed = phraseConfirmed,
                            onPhraseConfirmedChange = { checked ->
                                if (canRespond()) phraseConfirmed = checked
                            },
                            onRefresh = ::refresh,
                            onApprove = {
                                if (canRespond() && phraseConfirmed) onRespond(request, true)
                            },
                            onDeny = {
                                if (canRespond()) {
                                    phraseConfirmed = false
                                    onRespond(request, false)
                                }
                            },
                        )
                    }
                }
                is BitwardenStep.Outcome -> ApprovalOutcomeStage(
                    outcome = target,
                    account = state.account,
                    pending = state.requests.count { nowMs < it.expiresAt },
                    onBackToList = ::backToList,
                    onDone = onDismiss,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ApprovalSheetHeader(
    step: BitwardenStep,
    collapse: Float,
    busy: Boolean,
    onBackStep: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val inSubStep = step !is BitwardenStep.Requests
    val backLabel = stringResource(R.string.bw_approval_return_list)
    val title = stringResource(when (step) {
        BitwardenStep.Requests -> R.string.bw_login_requests_title
        is BitwardenStep.Review -> R.string.bw_login_requests_review_title
        is BitwardenStep.Outcome -> if (step.approved) R.string.bw_login_approved else R.string.bw_login_denied
    })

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
                .testTag("approval_sheet_back")
        } else Modifier
        Box(Modifier.size(48.dp).then(backModifier), contentAlignment = Alignment.Center) {
            ApprovalProgressMorphBadge(
                icon = if (inSubStep) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.VerifiedUser,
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
                text = stringResource(LoginService.Bitwarden.label),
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
                    .testTag("approval_sheet_title"),
            )
        }

        if (step !is BitwardenStep.Outcome) {
            FilledTonalIconButton(
                onClick = onRefresh,
                enabled = !busy,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = approvalInsetTileColor(),
                    contentColor = colors.onSurface,
                ),
                modifier = Modifier
                    .size(36.dp)
                    .testTag("approval_sheet_refresh"),
            ) {
                if (busy) {
                    ApprovalExpressiveSpinner(
                        color = colors.primary,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.bw_login_requests_refresh),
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
                .testTag("approval_sheet_close"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.close),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ApprovalOutcomeStage(
    outcome: BitwardenStep.Outcome,
    account: BitwardenApprovalAccount,
    pending: Int,
    onBackToList: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val approved = outcome.approved

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("approval_outcome_stage"),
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
                    text = stringResource(if (approved) R.string.bw_login_approved else R.string.bw_login_denied),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (pending == 0) stringResource(R.string.bw_login_requests_empty_title)
                    else stringResource(R.string.bw_login_requests_active_count, pending),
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
                        text = stringResource(LoginService.Bitwarden.label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                    )
                    Text(
                        text = formatShortClock(outcome.timestamp),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                    )
                }
                Text(
                    text = "${account.email} · ${account.serverHost}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                )
                Text(
                    text = listOf(outcome.device, outcome.ip).filter { it.isNotBlank() }.joinToString(" · "),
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
                    .testTag("approval_outcome_back_to_list"),
            ) {
                Text(stringResource(R.string.bw_approval_return_list), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onDone,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("approval_outcome_done"),
            ) {
                Text(stringResource(R.string.bw_approval_done), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
