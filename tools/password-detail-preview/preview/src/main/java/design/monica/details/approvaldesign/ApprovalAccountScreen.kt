package design.monica.details.approvaldesign

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalAccountScreen(
    service: ApprovalService,
    bwState: BitwardenApprovalUiState,
    steamState: SteamApprovalUiState,
    onBack: () -> Unit,
    onOpenSheet: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motionEnabled = LocalApprovalMotionEnabled.current
    val motion = LocalApprovalMotion.current
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val collapseDistancePx = with(density) { 88.dp.toPx() }
    val scrollProgress by remember(scrollState, collapseDistancePx, motionEnabled) {
        derivedStateOf {
            if (motionEnabled) (scrollState.value / collapseDistancePx).coerceIn(0f, 1f) else 0f
        }
    }

    var nowMs by remember(service, bwState.requests) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(service, bwState.requests) {
        if (service != ApprovalService.BITWARDEN) return@LaunchedEffect
        nowMs = System.currentTimeMillis()
        while (bwState.requests.any { it.expiresAtMs > nowMs }) {
            val nextExpiry = bwState.requests
                .asSequence()
                .filter { it.expiresAtMs > nowMs }
                .minOfOrNull { it.expiresAtMs - nowMs }
                ?: break
            delay(nextExpiry.coerceIn(500L, 15_000L))
            nowMs = System.currentTimeMillis()
        }
    }

    val entranceAlpha = remember(service) { Animatable(if (motionEnabled) 0f else 1f) }
    val entranceOffsetY = remember(service) { Animatable(if (motionEnabled) 14f else 0f) }
    LaunchedEffect(service, motionEnabled) {
        if (motionEnabled) {
            launch { entranceAlpha.animateTo(1f, animationSpec = motion.defaultEffectsSpec()) }
            launch { entranceOffsetY.animateTo(0f, animationSpec = motion.defaultSpatialSpec()) }
        } else {
            entranceAlpha.snapTo(1f)
            entranceOffsetY.snapTo(0f)
        }
    }

    val topBarTitle = "${service.labelZh} 账号"
    val topBarContainer by animateColorAsState(
        targetValue = if (scrollState.value > 8) colors.surfaceContainerLow else colors.surface,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "accountTopBarBg",
    )

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag(ApprovalTestTags.HOST_ROOT),
        color = colors.surface,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AccountTopBar(
                title = topBarTitle,
                containerColor = topBarContainer,
                onBack = onBack,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .graphicsLayer {
                        alpha = entranceAlpha.value
                        translationY = with(density) { entranceOffsetY.value.dp.toPx() }
                    },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (service) {
                    ApprovalService.BITWARDEN -> BitwardenAccountBody(
                        state = bwState,
                        nowMs = nowMs,
                        scrollProgress = scrollProgress,
                        onOpenSheet = onOpenSheet,
                    )

                    ApprovalService.STEAM -> SteamAccountBody(
                        state = steamState,
                        scrollProgress = scrollProgress,
                        onOpenSheet = onOpenSheet,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AccountTopBar(
    title: String,
    containerColor: Color,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                FilledTonalIconButton(
                    onClick = onBack,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = colors.surfaceContainerHigh,
                        contentColor = colors.onSurface,
                    ),
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BitwardenAccountBody(
    state: BitwardenApprovalUiState,
    nowMs: Long,
    scrollProgress: Float,
    onOpenSheet: () -> Unit,
) {
    val active = state.requests.filter { nowMs < it.expiresAtMs }
    AccountIdentityCard(
        steam = false,
        name = state.account.email,
        detail = state.account.serverHost,
        scrollProgress = scrollProgress,
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ApprovalSectionHeader(title = "账号管理")
        ApprovalEntryCard(
            title = "登录请求",
            subtitle = state.error ?: state.unavailableMessage ?: when {
                active.isNotEmpty() -> active.first().let { "${it.device} · ${formatShortClock(it.createdAtMs)}" }
                state.requests.isNotEmpty() -> "请求已过期"
                else -> "暂无待处理请求"
            },
            badgeCount = active.size,
            busy = state.busy,
            unavailable = !state.unavailableMessage.isNullOrBlank() || state.error != null,
            onClick = onOpenSheet,
        )
    }
}

@Composable
private fun SteamAccountBody(
    state: SteamApprovalUiState,
    scrollProgress: Float,
    onOpenSheet: () -> Unit,
) {
    val account = state.account
    AccountIdentityCard(
        steam = true,
        name = account.displayName.ifBlank { account.accountName },
        detail = account.accountName.takeIf { account.displayName.isNotBlank() }.orEmpty(),
        scrollProgress = scrollProgress,
    )
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (account.steamId.isNotBlank()) {
            Surface(
                shape = staticGroupedShape(0, 2),
                color = approvalRaisedCardColor(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(Icons.Rounded.Tag, null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("SteamID", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(account.steamId, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        ApprovalEntryCard(
            title = "登录批准",
            subtitle = state.error ?: account.unavailableReason?.titleZh ?: state.expiredNotice
                ?: state.pendingLogins.firstOrNull()?.let { "${it.deviceName} · ${it.location}" }
                ?: "暂无待批准登录，可确认二维码",
            badgeCount = state.pendingLogins.size,
            busy = state.busy,
            unavailable = !account.canApproveLogins || state.error != null,
            grouped = account.steamId.isNotBlank(),
            onClick = onOpenSheet,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AccountIdentityCard(steam: Boolean, name: String, detail: String, scrollProgress: Float) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ApprovalProgressMorphBadge(
                icon = if (steam) ApprovalSteamIcon else Icons.Rounded.VerifiedUser,
                fromPolygon = if (steam) MaterialShapes.Cookie7Sided else MaterialShapes.Clover4Leaf,
                toPolygon = MaterialShapes.SoftBurst,
                progress = scrollProgress,
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
                size = 44.dp,
                iconSize = 22.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ApprovalEntryCard(
    title: String,
    subtitle: String,
    badgeCount: Int,
    busy: Boolean,
    unavailable: Boolean,
    onClick: () -> Unit,
    grouped: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberExpressiveGroupedShape(
        index = if (grouped) 1 else 0,
        count = if (grouped) 2 else 1,
        pressed = pressed,
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ApprovalTestTags.HOST_OPEN_SHEET)
            .clip(shape)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary),
                onClickLabel = "打开$title",
                onClick = onClick,
            ),
        shape = shape,
        color = approvalRaisedCardColor(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.Rounded.Devices, null, tint = colors.primary)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (unavailable) colors.error else colors.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when {
                    busy -> {
                        ApprovalExpressiveSpinner(
                            color = colors.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    !unavailable && badgeCount > 0 -> {
                        Surface(
                            shape = CircleShape,
                            color = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                            modifier = Modifier.semantics {
                                contentDescription = "$badgeCount 条待处理"
                            },
                        ) {
                            Text(
                                text = badgeCount.toString(),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
