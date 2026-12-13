@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.accountsync

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import design.monica.details.R
import design.monica.details.approvaldesign.ApprovalSteamIcon
import design.monica.details.approvaldesign.ApprovalService
import design.monica.details.approvaldesign.ApprovalExpressiveSpinner
import design.monica.details.approvaldesign.ApprovalMorphingPolygonShape
import design.monica.details.approvaldesign.LocalApprovalMotion
import design.monica.details.approvaldesign.LocalApprovalMotionEnabled

private val OverviewPadding = 14.dp
private val SectionGap = 10.dp
private val GroupOuterRadius = 18.dp
private val GroupInnerRadius = 5.dp
private val GroupGap = 2.dp
private val ActionOuterRadius = 22.dp
private val ActionInnerRadius = 7.dp
private val ActionPressedRadius = 12.dp
private val ActionHeight = 48.dp

@Composable
internal fun SyncOverviewContent(
    accounts: List<SyncAccount>,
    notices: List<LoginNotice>,
    progress: Float,
    event: LoginNotice?,
    compactTitleWidth: Dp,
    onManage: (String?) -> Unit,
    onReview: (ApprovalService) -> Unit,
    onSyncAll: () -> Unit,
    onCollapse: () -> Unit,
) {
    val motionEnabled = LocalApprovalMotionEnabled.current
    val clampedProgress = progress.coerceIn(0f, 1f)
    val snapshot = remember(accounts, notices.size) { buildOverviewSnapshot(accounts, notices.size) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(OverviewPadding),
        verticalArrangement = Arrangement.spacedBy(SectionGap),
    ) {
        OverviewHeader(
            snapshot = snapshot,
            requestCount = notices.sumOf { it.count },
            event = event,
            compactTitleWidth = compactTitleWidth,
            progress = clampedProgress,
            motionEnabled = motionEnabled,
            onCollapse = onCollapse,
        )

        if (notices.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                notices.forEachIndexed { index, notice ->
                    key(notice.service) {
                        LoginNoticeCard(notice, stageProgress(progress, .14f, .78f), motionEnabled,
                            first = index == 0, last = index == notices.lastIndex) { onReview(notice.service) }
                    }
                }
            }
        }
        if (snapshot.visibleAccounts.isNotEmpty()) {
            AccountOverviewGroup(snapshot, clampedProgress, motionEnabled, onManage)
        }

        val actionStage = stageProgress(clampedProgress, start = 0.34f, end = 0.96f)
        OverviewActionBar(
            snapshot = snapshot,
            stage = actionStage,
            motionEnabled = motionEnabled,
            onSyncAll = onSyncAll,
            onManage = { onManage(null) },
        )
    }
}

@Composable
private fun OverviewHeader(
    snapshot: OverviewSnapshot,
    requestCount: Int,
    event: LoginNotice?,
    compactTitleWidth: Dp,
    progress: Float,
    motionEnabled: Boolean,
    onCollapse: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalApprovalMotion.current
    val stage = stageProgress(progress, start = .14f, end = .52f)
    val summaryText = if (requestCount > 0) stringResource(R.string.sync_dock_count, requestCount)
        else resolveSummaryText(snapshot)
    val summaryColor by animateColorAsState(
        targetValue = when (snapshot.tone) {
            OverviewTone.LOGIN_REQUEST -> colors.tertiary
            OverviewTone.ATTENTION -> colors.error
            OverviewTone.RUNNING -> colors.primary
            OverviewTone.PENDING,
            OverviewTone.SYNCED,
            OverviewTone.EMPTY -> colors.onSurfaceVariant
        },
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "overviewSummaryColor",
    )

    // Only the secondary line and chevron enter. Keep the title at full opacity,
    // laid out at its final font size, and transform around its leading edge.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val compact = 1f - progress
    val typography = MaterialTheme.typography
    val smallScale = typography.labelLarge.fontSize.value / typography.titleMedium.fontSize.value
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OverviewHeroBadge(snapshot.tone, progress, motionEnabled, event)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = event?.title() ?: stringResource(R.string.sync_dock_title),
                style = typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = lerp(colors.onSecondaryContainer, colors.onSurface, progress),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("sync_shared_title").graphicsLayer {
                    transformOrigin = TransformOrigin(if (rtl) 1f else 0f, .5f)
                    val fit = (compactTitleWidth.toPx() / size.width.coerceAtLeast(1f)).coerceIn(0f, smallScale)
                    scaleX = 1f - compact * (1f - fit)
                    scaleY = scaleX
                    translationX = (if (rtl) 10f else -10f).dp.toPx() * compact
                    translationY = (14.dp.toPx() - size.height / 2f) * compact
                }.semantics { heading() },
            )
            AnimatedContent(
                modifier = Modifier.graphicsLayer { alpha = stage },
                targetState = summaryText,
                transitionSpec = {
                    if (motionEnabled) {
                        fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "overviewSummarySwap",
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = summaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(Modifier.graphicsLayer { scaleX = stage; scaleY = stage }) {
            CollapseIconButton(progress, motionEnabled, onCollapse)
        }
    }
}

@Composable
private fun OverviewHeroBadge(
    tone: OverviewTone,
    progress: Float,
    motionEnabled: Boolean,
    event: LoginNotice?,
) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalApprovalMotion.current
    val (targetPolygon, targetContainer, targetContent) = when (tone) {
        OverviewTone.LOGIN_REQUEST -> BadgeSpec(
            polygon = MaterialShapes.SoftBurst,
            container = colors.tertiary,
            content = colors.onTertiary,
        )
        OverviewTone.ATTENTION -> BadgeSpec(
            polygon = MaterialShapes.Cookie7Sided,
            container = colors.errorContainer,
            content = colors.onErrorContainer,
        )
        OverviewTone.RUNNING -> BadgeSpec(
            polygon = MaterialShapes.Clover4Leaf,
            container = colors.primaryContainer,
            content = colors.onPrimaryContainer,
        )
        OverviewTone.PENDING -> BadgeSpec(
            polygon = MaterialShapes.Cookie6Sided,
            container = colors.secondaryContainer,
            content = colors.onSecondaryContainer,
        )
        OverviewTone.SYNCED -> BadgeSpec(
            polygon = MaterialShapes.Sunny,
            container = colors.primaryContainer,
            content = colors.onPrimaryContainer,
        )
        OverviewTone.EMPTY -> BadgeSpec(
            polygon = MaterialShapes.Clover4Leaf,
            container = colors.surfaceContainerHighest,
            content = colors.onSurfaceVariant,
        )
    }

    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()
    val container by animateColorAsState(targetContainer, colorSpec, label = "heroBadgeBg")
    val content by animateColorAsState(targetContent, colorSpec, label = "heroBadgeFg")

    val morph = remember(targetPolygon) { Morph(MaterialShapes.Cookie7Sided, targetPolygon) }
    val morphFraction = if (motionEnabled) FastOutSlowInEasing.transform(progress) else progress
    // Read the clock only in the shape layer. The icon and text stay still.
    val spin = remember { androidx.compose.animation.core.Animatable(0f) }
    val rotating = motionEnabled && progress > 0f
    LaunchedEffect(rotating) {
        // Pause at the current angle when closed, including midway through a turn.
        while (rotating) {
            spin.animateTo(360f, tween(((360f - spin.value) * 12000f / 360f).toInt(), easing = LinearEasing))
            spin.snapTo(0f)
        }
    }
    val outline = remember(morph, morphFraction) { ApprovalMorphingPolygonShape(morph, morphFraction) }

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(Modifier.size(38.dp).graphicsLayer {
        val compact = 1f - progress
        translationX = (if (rtl) 5.5f else -5.5f).dp.toPx() * compact
        translationY = -5.dp.toPx() * compact
        scaleX = 1f - 3f / 38f * compact
        scaleY = scaleX
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().graphicsLayer {
            rotationZ = if (motionEnabled) 144f * progress + spin.value else 0f
        }.background(lerp(colors.primary, container, morphFraction), outline))
        val currentIcon = when {
            event?.service == ApprovalService.STEAM -> ApprovalSteamIcon
            event == null && progress < .36f && tone != OverviewTone.RUNNING -> Icons.Rounded.Person
            else -> when (tone) {
                OverviewTone.LOGIN_REQUEST -> Icons.Rounded.VerifiedUser
                OverviewTone.ATTENTION -> Icons.Rounded.SyncProblem
                OverviewTone.RUNNING -> Icons.Rounded.Sync
                OverviewTone.PENDING -> Icons.Rounded.CloudSync
                OverviewTone.SYNCED -> Icons.Rounded.CloudDone
                OverviewTone.EMPTY -> Icons.Rounded.CloudQueue
            }
        }
        Icon(currentIcon, null, Modifier.size(20.dp), tint = lerp(colors.onPrimary, content, morphFraction))
    }
}

@Composable
private fun CollapseIconButton(
    progress: Float,
    motionEnabled: Boolean,
    onCollapse: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalApprovalMotion.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed && motionEnabled) 10.dp else 18.dp,
        animationSpec = if (motionEnabled) motion.fastSpatialSpec() else snap(),
        label = "collapseCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && motionEnabled) 0.92f else 1f,
        animationSpec = if (motionEnabled) motion.fastSpatialSpec() else snap(),
        label = "collapseScale",
    )
    val description = stringResource(R.string.sync_overview_collapse)
    val shape = RoundedCornerShape(corner)

    Surface(
        modifier = Modifier
            .size(36.dp)
            .testTag("overview_collapse")
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactions,
                indication = ripple(color = colors.onSurfaceVariant),
                role = Role.Button,
                onClickLabel = description,
                onClick = onCollapse,
            )
            .semantics { contentDescription = description },
        shape = shape,
        color = colors.surfaceContainerHighest,
        contentColor = colors.onSurfaceVariant,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        if (motionEnabled) {
                            rotationZ = 180f * (1f - progress.coerceIn(0f, 1f))
                        }
                    },
            )
        }
    }
}

@Composable
private fun LoginNoticeCard(
    notice: LoginNotice,
    stage: Float,
    motionEnabled: Boolean,
    first: Boolean,
    last: Boolean,
    onReview: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalApprovalMotion.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed && motionEnabled) 13.dp else 20.dp,
        animationSpec = if (motionEnabled) motion.fastSpatialSpec() else snap(),
        label = "overviewNoticeCorner",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && motionEnabled) 0.98f else 1f,
        animationSpec = if (motionEnabled) motion.fastSpatialSpec() else snap(),
        label = "overviewNoticeScale",
    )
    val top = if (first) corner else GroupInnerRadius
    val bottom = if (last) corner else GroupInnerRadius
    val shape = RoundedCornerShape(top, top, bottom, bottom)
    val title = notice.title()
    val detail = if (notice.count <= 1) notice.device else notice.account
    val reviewCd = stringResource(R.string.sync_overview_review_cd)
    val largeText = LocalDensity.current.fontScale > 1.2f

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overview_${notice.tag}")
            .graphicsLayer {
                alpha = stage
                val entryScale = if (motionEnabled) 0.94f + 0.06f * stage else 1f
                scaleX = entryScale * pressScale
                scaleY = entryScale * pressScale
                if (motionEnabled) {
                    translationY = (1f - stage) * 10.dp.toPx()
                }
            }
            .clip(shape)
            .clickable(
                interactionSource = interactions,
                indication = ripple(color = colors.onTertiaryContainer),
                role = Role.Button,
                onClickLabel = reviewCd,
                onClick = onReview,
            ),
        shape = shape,
        color = colors.tertiaryContainer,
        contentColor = colors.onTertiaryContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LoginServiceIcon(notice.service, Modifier.size(28.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (largeText) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onTertiaryContainer.copy(alpha = 0.84f),
                    maxLines = if (largeText) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (largeText) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
            } else Surface(
                shape = CircleShape,
                color = colors.tertiary,
                contentColor = colors.onTertiary,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = stringResource(R.string.sync_overview_review_action),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountOverviewGroup(
    snapshot: OverviewSnapshot,
    progress: Float,
    motionEnabled: Boolean,
    onManage: (String) -> Unit,
) {
    val visibleAccounts = snapshot.visibleAccounts
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(GroupGap),
    ) {
        visibleAccounts.forEachIndexed { index, account ->
            key(account.id) {
                val rowStage = stageProgress(
                    progress = progress,
                    start = (0.22f + index * 0.06f).coerceAtMost(0.62f),
                    end = (0.80f + index * 0.05f).coerceAtMost(0.98f),
                )
                AccountCompactRow(
                    account = account,
                    showIdentity = account.provider in snapshot.duplicateProviders,
                    first = index == 0,
                    last = index == visibleAccounts.lastIndex,
                    stage = rowStage,
                    motionEnabled = motionEnabled,
                    onClick = { onManage(account.id) },
                )
            }
        }

    }
}

@Composable
private fun AccountCompactRow(
    account: SyncAccount,
    showIdentity: Boolean,
    first: Boolean,
    last: Boolean,
    stage: Float,
    motionEnabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalApprovalMotion.current
    val status = resolveAccountRowStatus(account)
    val baseColor = overviewTileColor()
    val targetBg = when (status.kind) {
        RowStatusKind.ATTENTION -> lerp(baseColor, colors.errorContainer, 0.18f)
        RowStatusKind.RUNNING -> lerp(baseColor, colors.primaryContainer, 0.16f)
        RowStatusKind.LOCKED -> lerp(baseColor, colors.tertiaryContainer, 0.12f)
        RowStatusKind.PENDING,
        RowStatusKind.SYNCED,
        RowStatusKind.UNCONFIGURED -> baseColor
    }
    val containerColor by animateColorAsState(
        targetValue = targetBg,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "accountRowBg",
    )

    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val shape = rememberRowMorphShape(
        first = first,
        last = last,
        pressed = pressed && motionEnabled,
        motionEnabled = motionEnabled,
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overview_account_${account.id}")
            .graphicsLayer {
                alpha = stage
                if (motionEnabled) {
                    translationY = (1f - stage) * 12.dp.toPx()
                }
            }
            .clip(shape)
            .clickable(
                interactionSource = interactions,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick,
            ),
        shape = shape,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AccountShapeBadge(
                provider = account.provider,
                kind = status.kind,
                motionEnabled = motionEnabled,
                stage = stage,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = account.provider.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showIdentity) {
                    Text(
                        text = account.identity,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            CompactStatusPill(status = status, motionEnabled = motionEnabled)
        }
    }
}

@Composable
private fun AccountShapeBadge(
    provider: Provider,
    kind: RowStatusKind,
    motionEnabled: Boolean,
    stage: Float,
) {
    val colors = MaterialTheme.colorScheme
    val (polygon, bg) = when (kind) {
        RowStatusKind.ATTENTION -> MaterialShapes.Cookie7Sided to colors.errorContainer
        RowStatusKind.RUNNING -> MaterialShapes.Clover4Leaf to colors.primaryContainer
        RowStatusKind.LOCKED -> MaterialShapes.Cookie6Sided to colors.tertiaryContainer
        RowStatusKind.PENDING -> MaterialShapes.Cookie6Sided to colors.secondaryContainer
        RowStatusKind.SYNCED,
        RowStatusKind.UNCONFIGURED -> MaterialShapes.Circle to colors.surfaceContainerHigh
    }
    val spin = if (motionEnabled && kind == RowStatusKind.RUNNING && stage > 0.85f) {
        val infinite = rememberInfiniteTransition(label = "rowRunningSpin")
        val angle by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "rowRunningAngle",
        )
        angle
    } else {
        0f
    }

    Box(
        modifier = Modifier.size(30.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .graphicsLayer { rotationZ = spin }
                .clip(polygon.toShape())
                .background(bg),
        )
        ProviderIcon(
            provider = provider,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun CompactStatusPill(
    status: AccountRowStatus,
    motionEnabled: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalApprovalMotion.current
    val (targetBg, targetFg) = when (status.kind) {
        RowStatusKind.ATTENTION -> colors.errorContainer to colors.onErrorContainer
        RowStatusKind.RUNNING -> colors.primaryContainer to colors.onPrimaryContainer
        RowStatusKind.LOCKED -> colors.tertiaryContainer to colors.onTertiaryContainer
        RowStatusKind.PENDING -> colors.surfaceContainerHighest to colors.onSurfaceVariant
        RowStatusKind.SYNCED -> colors.secondaryContainer to colors.onSecondaryContainer
        RowStatusKind.UNCONFIGURED -> colors.surfaceContainerHighest to colors.onSurfaceVariant
    }
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()
    val bg by animateColorAsState(targetBg, colorSpec, label = "pillBg")
    val fg by animateColorAsState(targetFg, colorSpec, label = "pillFg")

    Surface(
        shape = CircleShape,
        color = bg,
        contentColor = fg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (status.kind == RowStatusKind.RUNNING) {
                ApprovalExpressiveSpinner(
                    color = fg,
                    modifier = Modifier.size(12.dp),
                )
            } else {
                Icon(
                    imageVector = status.icon,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                )
            }
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun OverviewActionBar(
    snapshot: OverviewSnapshot,
    stage: Float,
    motionEnabled: Boolean,
    onSyncAll: () -> Unit,
    onManage: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val containerModifier = Modifier
        .fillMaxWidth()
        .graphicsLayer {
            alpha = stage
            if (motionEnabled) {
                translationY = (1f - stage) * 14.dp.toPx()
            }
        }

    if (snapshot.totalAccounts == 0) {
        OverviewConnectedButton(
            label = stringResource(R.string.sync_overview_action_add),
            icon = Icons.Rounded.Add,
            leadingIcon = true,
            spinning = false,
            startRadius = ActionOuterRadius,
            endRadius = ActionOuterRadius,
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            enabled = true,
            motionEnabled = motionEnabled,
            onClick = onManage,
            modifier = containerModifier.testTag("overview_manage"),
        )
        return
    }

    if (!snapshot.hasAnyVault) {
        OverviewConnectedButton(
            label = stringResource(R.string.sync_overview_action_manage),
            icon = Icons.AutoMirrored.Rounded.ArrowForward,
            leadingIcon = false,
            spinning = false,
            startRadius = ActionOuterRadius,
            endRadius = ActionOuterRadius,
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            enabled = true,
            motionEnabled = motionEnabled,
            onClick = onManage,
            modifier = containerModifier.testTag("overview_manage"),
        )
        return
    }

    Row(
        modifier = containerModifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val syncLabel = if (snapshot.vaultSyncRunning) {
            stringResource(R.string.sync_overview_action_syncing)
        } else {
            stringResource(R.string.sync_overview_action_sync)
        }
        OverviewConnectedButton(
            label = syncLabel,
            icon = Icons.Rounded.Sync,
            leadingIcon = true,
            spinning = snapshot.vaultSyncRunning,
            startRadius = ActionOuterRadius,
            endRadius = ActionInnerRadius,
            containerColor = if (snapshot.canSyncAll || snapshot.vaultSyncRunning) {
                colors.secondaryContainer
            } else {
                colors.surfaceContainerHighest
            },
            contentColor = if (snapshot.canSyncAll || snapshot.vaultSyncRunning) {
                colors.onSecondaryContainer
            } else {
                colors.onSurfaceVariant.copy(alpha = 0.55f)
            },
            enabled = snapshot.canSyncAll,
            motionEnabled = motionEnabled,
            onClick = onSyncAll,
            modifier = Modifier
                .weight(0.9f)
                .testTag("overview_sync_all"),
        )

        OverviewConnectedButton(
            label = stringResource(R.string.sync_overview_action_manage),
            icon = Icons.AutoMirrored.Rounded.ArrowForward,
            leadingIcon = false,
            spinning = false,
            startRadius = ActionInnerRadius,
            endRadius = ActionOuterRadius,
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            enabled = true,
            motionEnabled = motionEnabled,
            onClick = onManage,
            modifier = Modifier
                .weight(1.15f)
                .testTag("overview_manage"),
        )
    }
}

@Composable
private fun OverviewConnectedButton(
    label: String,
    icon: ImageVector,
    leadingIcon: Boolean,
    spinning: Boolean,
    startRadius: Dp,
    endRadius: Dp,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean,
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = LocalApprovalMotion.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val activePress = pressed && enabled && motionEnabled
    val radiusSpec = if (motionEnabled) motion.fastSpatialSpec<Dp>() else snap()
    val start by animateDpAsState(if (activePress) ActionPressedRadius else startRadius, radiusSpec, label = "btnStartR")
    val end by animateDpAsState(if (activePress) ActionPressedRadius else endRadius, radiusSpec, label = "btnEndR")
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()
    val bg by animateColorAsState(containerColor, colorSpec, label = "btnBg")
    val fg by animateColorAsState(contentColor, colorSpec, label = "btnFg")
    val shape = RoundedCornerShape(
        topStart = start,
        bottomStart = start,
        topEnd = end,
        bottomEnd = end,
    )

    Surface(
        modifier = modifier
            .heightIn(min = ActionHeight)
            .defaultMinSize(minHeight = ActionHeight)
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactions,
                indication = ripple(color = fg),
                onClickLabel = label,
                onClick = onClick,
            ),
        shape = shape,
        color = bg,
        contentColor = fg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon) {
                if (spinning) {
                    ApprovalExpressiveSpinner(color = fg, modifier = Modifier.size(16.dp))
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!leadingIcon) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun rememberRowMorphShape(
    first: Boolean,
    last: Boolean,
    pressed: Boolean,
    motionEnabled: Boolean,
): RoundedCornerShape {
    val motion = LocalApprovalMotion.current
    val spec = if (motionEnabled) motion.fastSpatialSpec<Dp>() else snap()
    val baseTop = if (first) GroupOuterRadius else GroupInnerRadius
    val baseBottom = if (last) GroupOuterRadius else GroupInnerRadius
    val top by animateDpAsState(if (pressed) 11.dp else baseTop, spec, label = "rowTopR")
    val bottom by animateDpAsState(if (pressed) 11.dp else baseBottom, spec, label = "rowBottomR")
    return RoundedCornerShape(
        topStart = top,
        topEnd = top,
        bottomStart = bottom,
        bottomEnd = bottom,
    )
}

@Composable
private fun overviewTileColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() > 0.5f) {
        scheme.surfaceContainerLowest
    } else {
        scheme.surfaceContainer
    }
}

private enum class OverviewTone {
    LOGIN_REQUEST,
    ATTENTION,
    RUNNING,
    PENDING,
    SYNCED,
    EMPTY,
}

private enum class RowStatusKind {
    ATTENTION,
    RUNNING,
    LOCKED,
    PENDING,
    SYNCED,
    UNCONFIGURED,
}

private data class BadgeSpec(
    val polygon: RoundedPolygon,
    val container: Color,
    val content: Color,
)

@Immutable
private data class AccountRowStatus(
    val kind: RowStatusKind,
    val label: String,
    val icon: ImageVector,
)

@Immutable
private data class OverviewSnapshot(
    val totalAccounts: Int,
    val visibleAccounts: List<SyncAccount>,
    val duplicateProviders: Set<Provider>,
    val syncedAccounts: Int,
    val runningAccounts: Int,
    val attentionItems: Int,
    val pendingItems: Int,
    val hasAnyVault: Boolean,
    val vaultSyncRunning: Boolean,
    val canSyncAll: Boolean,
    val tone: OverviewTone,
)

private fun buildOverviewSnapshot(
    accounts: List<SyncAccount>,
    noticeGroups: Int,
): OverviewSnapshot {
    // Surface exceptions only. Healthy accounts are already covered by the header.
    val visible = accounts.filter { it.needsLogin || it.attentionTarget?.phase != SyncPhase.CURRENT }
        .sortedBy(::accountPriority).take(if (noticeGroups > 1) 1 else 2)

    val duplicateProviders = accounts
        .groupingBy { it.provider }
        .eachCount()
        .filterValues { it > 1 }
        .keys

    var syncedAccounts = 0
    var runningAccounts = 0
    var pendingAccounts = 0
    var attentionAccounts = 0

    accounts.forEach { account ->
        val phase = account.attentionTarget?.phase
        when {
            account.needsLogin || phase == SyncPhase.FAILED -> attentionAccounts++
            phase == SyncPhase.RUNNING -> runningAccounts++
            phase == SyncPhase.LOCKED || phase == SyncPhase.PENDING || phase == null -> pendingAccounts++
            phase == SyncPhase.CURRENT -> syncedAccounts++
        }
    }

    val attentionItems = accounts.count { it.needsLogin } +
        accounts.filterNot { it.needsLogin }.sumOf { owner ->
            owner.targets.count { it.phase == SyncPhase.FAILED || it.phase == SyncPhase.LOCKED }
        }
    val pendingItems = accounts.filterNot { it.needsLogin }.sumOf { owner ->
        owner.targets.count { it.phase == SyncPhase.PENDING }
    }

    val signedInVaults = accounts.filterNot { it.needsLogin }.flatMap { it.vaults }
    val vaultSyncRunning = signedInVaults.any { it.phase == SyncPhase.RUNNING }
    val canSyncAll = !vaultSyncRunning && signedInVaults.any { it.canRun }

    val tone = when {
        noticeGroups > 0 -> OverviewTone.LOGIN_REQUEST
        accounts.isEmpty() -> OverviewTone.EMPTY
        attentionAccounts > 0 -> OverviewTone.ATTENTION
        runningAccounts > 0 -> OverviewTone.RUNNING
        pendingAccounts > 0 -> OverviewTone.PENDING
        else -> OverviewTone.SYNCED
    }

    return OverviewSnapshot(
        totalAccounts = accounts.size,
        visibleAccounts = visible,
        duplicateProviders = duplicateProviders,
        syncedAccounts = syncedAccounts,
        runningAccounts = runningAccounts,
        attentionItems = attentionItems,
        pendingItems = pendingItems,
        hasAnyVault = signedInVaults.isNotEmpty(),
        vaultSyncRunning = vaultSyncRunning,
        canSyncAll = canSyncAll,
        tone = tone,
    )
}

private fun accountPriority(account: SyncAccount): Int {
    if (account.needsLogin) return 0
    return when (account.attentionTarget?.phase) {
        SyncPhase.FAILED -> 1
        SyncPhase.RUNNING -> 2
        SyncPhase.LOCKED -> 3
        SyncPhase.PENDING -> 4
        SyncPhase.CURRENT -> 5
        null -> 6
    }
}

@Composable
private fun resolveSummaryText(snapshot: OverviewSnapshot): String = when {
    snapshot.totalAccounts == 0 -> stringResource(R.string.sync_overview_summary_empty)
    snapshot.runningAccounts > 0 -> stringResource(R.string.sync_overview_summary_running)
    snapshot.attentionItems > 0 -> stringResource(R.string.sync_overview_summary_attention, snapshot.attentionItems)
    snapshot.pendingItems > 0 -> stringResource(R.string.sync_overview_summary_pending, snapshot.pendingItems)
    snapshot.syncedAccounts == snapshot.totalAccounts ->
        stringResource(R.string.sync_overview_summary_synced, snapshot.totalAccounts)
    else -> stringResource(R.string.sync_overview_summary_accounts, snapshot.totalAccounts)
}

@Composable
private fun resolveAccountRowStatus(account: SyncAccount): AccountRowStatus {
    if (account.needsLogin) {
        return AccountRowStatus(
            kind = RowStatusKind.ATTENTION,
            label = stringResource(R.string.sync_overview_status_reauth),
            icon = Icons.Rounded.KeyOff,
        )
    }
    val target = account.attentionTarget
        ?: return AccountRowStatus(
            kind = RowStatusKind.UNCONFIGURED,
            label = stringResource(R.string.sync_overview_status_unconfigured),
            icon = Icons.Rounded.CloudQueue,
        )
    val backup = target.backup
    return when (target.phase) {
        SyncPhase.FAILED -> AccountRowStatus(
            kind = RowStatusKind.ATTENTION,
            label = stringResource(
                if (backup) R.string.sync_overview_status_backup_failed else R.string.sync_overview_status_failed,
            ),
            icon = Icons.Rounded.ErrorOutline,
        )
        SyncPhase.RUNNING -> AccountRowStatus(
            kind = RowStatusKind.RUNNING,
            label = stringResource(
                if (backup) R.string.sync_overview_status_backup_running else R.string.sync_overview_status_running,
            ),
            icon = Icons.Rounded.Sync,
        )
        SyncPhase.LOCKED -> AccountRowStatus(
            kind = RowStatusKind.LOCKED,
            label = stringResource(R.string.sync_overview_status_locked),
            icon = Icons.Rounded.Lock,
        )
        SyncPhase.PENDING -> AccountRowStatus(
            kind = RowStatusKind.PENDING,
            label = stringResource(
                if (backup) R.string.sync_overview_status_backup_pending else R.string.sync_overview_status_pending,
            ),
            icon = Icons.Rounded.Schedule,
        )
        SyncPhase.CURRENT -> AccountRowStatus(
            kind = RowStatusKind.SYNCED,
            label = stringResource(
                if (backup) R.string.sync_overview_status_backed_up else R.string.sync_overview_status_synced,
            ),
            icon = if (backup) Icons.Rounded.CloudDone else Icons.Rounded.CheckCircle,
        )
    }
}

private fun stageProgress(progress: Float, start: Float, end: Float): Float {
    val span = (end - start).coerceAtLeast(0.001f)
    val raw = ((progress - start) / span).coerceIn(0f, 1f)
    return FastOutSlowInEasing.transform(raw)
}
