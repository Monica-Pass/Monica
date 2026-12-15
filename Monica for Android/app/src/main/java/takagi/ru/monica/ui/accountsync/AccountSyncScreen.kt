@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.ui.accountsync

import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import takagi.ru.monica.navigation.Screen
import takagi.ru.monica.notifications.LoginRequestNotifications
import takagi.ru.monica.notifications.LoginService
import kotlinx.coroutines.flow.first
import takagi.ru.monica.bitwarden.ui.*

private val FabClearance = 88.dp

@Composable
internal fun AccountSyncScreen(back: () -> Unit) {
    val host = LocalAccounts.current ?: return
    val accounts = host.accounts()
    val notices = host.notices()
    var adding by rememberSaveable { mutableStateOf(host.addOnOpen) }
    var openId by remember { mutableStateOf(host.initialAccountId) }
    val expandedAccount = accounts.firstOrNull { it.id == openId }
    var removing by remember(expandedAccount?.id) { mutableStateOf(false) }
    var configuring by remember(expandedAccount?.id, expandedAccount?.needsLogin) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val enabled = LocalApprovalMotionEnabled.current
    val motion = LocalApprovalMotion.current
    val vaults = accounts.filterNot { it.needsLogin }.flatMap { it.vaults }
    val scroll = rememberScrollState()
    BackHandler(expandedAccount != null) { openId = null }
    val background = if (colors.surface.luminance() > .5f) colors.surfaceContainerLow else colors.surface
    Scaffold(
        containerColor = background,
        floatingActionButton = { AddAccountFab { adding = true } },
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = back, colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = approvalRaisedCardColor(), contentColor = colors.onSurface)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), Modifier.size(21.dp))
                }
                Text(stringResource(R.string.sync_dock_title), Modifier.weight(1f).padding(start = 10.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 14.dp)) {
                LoginService.entries.forEach { service ->
                    AnimatedContent(
                        targetState = notices.find { it.service == service },
                        transitionSpec = {
                            if (enabled) (expandVertically(motion.defaultSpatialSpec(), Alignment.Top) togetherWith
                                shrinkVertically(motion.defaultSpatialSpec(), Alignment.Top)).using(null)
                            else EnterTransition.None togetherWith ExitTransition.None
                        }, label = "loginNotice",
                    ) { notice ->
                        if (notice != null) Column(Modifier.padding(top = 4.dp)) {
                            LoginNoticeBanner(notice, enabled) { LoginRequestNotifications.open(service) }
                        }
                    }
                }
                if (accounts.isEmpty()) EmptyAccountSyncStage(host.providers.keys)
                else {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.account_management_connected), Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.titleSmall, color = colors.primary)
                        if (vaults.isNotEmpty()) {
                            val running = vaults.any { it.phase == SyncPhase.RUNNING }
                            val runnable = vaults.mapNotNull { it.sync }
                            TextButton(
                                onClick = { runnable.forEach { it() } },
                                enabled = !running && runnable.isNotEmpty(),
                                modifier = Modifier.testTag("sync_all"),
                            ) {
                                if (running) ApprovalExpressiveSpinner(colors.primary, Modifier.size(18.dp))
                                else Icon(Icons.Rounded.Sync, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(when {
                                    running -> stringResource(R.string.sync_overview_action_syncing)
                                    accounts.any { it.needsLogin } || runnable.size != vaults.size -> stringResource(R.string.account_management_available)
                                    else -> stringResource(R.string.account_management_all)
                                })
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        accounts.forEachIndexed { index, account ->
                            key(account.id) {
                                val expanded = openId == account.id
                                SyncAccountItemCard(account, index, accounts.size, expanded, scroll.viewportSize,
                                    onToggle = { openId = if (expanded) null else account.id },
                                    onOpen = { host.navigate(it.route) },
                                    onRun = { target ->
                                        if (target.phase == SyncPhase.LOCKED && target.kind == TargetKind.BITWARDEN) {
                                            host.navigate(Screen.BitwardenSettings.route)
                                        } else {
                                            target.sync?.invoke() ?: host.navigate(target.route)
                                        }
                                    },
                                    onConfigure = { configuring = true },
                                    onSignIn = { host.navigate(host.providers[account.provider] ?: account.route) },
                                    onRemove = { removing = true },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(FabClearance))
            }
        }
    }
    if (adding) {
        AddAccountSheet(host.providers.keys, onClose = { adding = false }) { provider ->
            adding = false
            host.providers[provider]?.let(host.navigate)
        }
    }
    if (removing && expandedAccount != null) {
        RemoveAccountDialog(expandedAccount, onDismiss = { removing = false }) {
            removing = false
            if (!expandedAccount.busy) host.navigate(expandedAccount.route)
        }
    }
    if (configuring && expandedAccount != null && !expandedAccount.needsLogin) {
        ConfigureAccountSheet(expandedAccount, onClose = { configuring = false }) { route ->
            configuring = false
            host.navigate(route)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LoginNoticeBanner(
    notice: LoginNotice,
    motionEnabled: Boolean,
    onReview: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by animateDpAsState(
        targetValue = if (pressed) 18.dp else 26.dp,
        animationSpec = if (motionEnabled) {
            spring(dampingRatio = 0.78f, stiffness = 560f)
        } else {
            snap()
        },
        label = "loginBannerCorner",
    )

    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(notice.tag)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onReview,
            ),
        shape = shape,
        color = colors.tertiaryContainer,
        contentColor = colors.onTertiaryContainer,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LoginServiceIcon(notice.service, Modifier.size(32.dp))
            Column(Modifier.weight(1f)) {
                Text(notice.title(),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(if (notice.count == 1) notice.device else notice.account, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, stringResource(R.string.account_management_review), Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SyncAccountItemCard(
    account: SyncAccount, index: Int, count: Int, expanded: Boolean, viewportHeight: Int,
    onToggle: () -> Unit, onOpen: (SyncItem) -> Unit, onRun: (SyncItem) -> Unit, onConfigure: () -> Unit,
    onSignIn: () -> Unit, onRemove: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motion = rememberBitwardenVaultMotion(expanded)
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val shape = rememberExpressiveGroupedShape(index, count, pressed)
    val large = LocalDensity.current.fontScale > 1.25f
    val status = @Composable {
        val target = account.attentionTarget
        if (account.needsLogin) {
            Text(stringResource(R.string.account_management_reauth), style = MaterialTheme.typography.labelMedium, color = colors.error)
        } else if (target != null) {
            SyncPhaseBadge(target.phase, target.backup, LocalApprovalMotionEnabled.current, LocalApprovalMotion.current)
        }
    }
    val expansionState = stringResource(if (expanded) R.string.account_management_expanded else R.string.account_management_collapsed)
    val actions = remember { BringIntoViewRequester() }
    val actionSize = remember { mutableStateOf(IntSize.Zero) }
    val clearance = with(LocalDensity.current) { FabClearance.toPx() }
    LaunchedEffect(expanded, count, account.targets.size, account.needsLogin, viewportHeight, clearance) {
        if (expanded && viewportHeight > 0) {
            snapshotFlow { motion.spatialProgress() }.first { it >= .999f }
            withFrameNanos { }
            val size = actionSize.value
            val height = (size.height + clearance).coerceAtMost(viewportHeight.toFloat())
            actions.bringIntoView(Rect(0f, 0f, size.width.toFloat(), height))
        }
    }
    Surface(Modifier.fillMaxWidth().bringIntoViewRequester(actions).onSizeChanged { actionSize.value = it },
        shape = shape, color = approvalRaisedCardColor()) {
        Column {
            Row(Modifier.fillMaxWidth().testTag("account_${account.id}")
                .semantics { stateDescription = expansionState }
                .clickable(interactions, ripple(), role = Role.Button, onClick = onToggle)
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).graphicsLayer {
                    val scale = 1f + .1f * motion.expressiveProgress()
                    scaleX = scale
                    scaleY = scale
                }, contentAlignment = Alignment.Center) {
                    ProviderIcon(account.provider, Modifier.size(29.dp))
                }
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(account.provider), Modifier.weight(1f).bitwardenIdentityMotion(motion, title = true),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!large) status()
                    }
                    Text(account.name, Modifier.bitwardenIdentityMotion(motion), style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (large) Box(Modifier.align(Alignment.End)) { status() }
                    Text(account.summary,
                        Modifier.bitwardenIdentityMotion(motion, depth = 1), style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant, maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis)
                }
                BitwardenVaultToggleButton(expanded, motion, onToggle)
            }
            BitwardenExpandableSection(motion) {
                AccountContents(account, motion, expanded, onOpen, onRun, onConfigure, onSignIn, onRemove)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SyncPhaseBadge(
    phase: SyncPhase,
    backup: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
) {
    val colors = MaterialTheme.colorScheme
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()

    val targetContainer = when (phase) {
        SyncPhase.CURRENT -> colors.secondaryContainer
        SyncPhase.RUNNING -> colors.primaryContainer
        SyncPhase.PENDING -> colors.surfaceContainerHighest
        SyncPhase.FAILED -> colors.errorContainer
        SyncPhase.LOCKED -> colors.surfaceContainerHighest
    }
    val targetContent = when (phase) {
        SyncPhase.CURRENT -> colors.onSecondaryContainer
        SyncPhase.RUNNING -> colors.onPrimaryContainer
        SyncPhase.PENDING -> colors.onSurfaceVariant
        SyncPhase.FAILED -> colors.onErrorContainer
        SyncPhase.LOCKED -> colors.onSurface
    }

    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = colorSpec,
        label = "syncPhaseBadgeBg",
    )
    val contentColor by animateColorAsState(
        targetValue = targetContent,
        animationSpec = colorSpec,
        label = "syncPhaseBadgeFg",
    )

    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        AnimatedContent(
            targetState = phase,
            transitionSpec = {
                if (!motionEnabled) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                }
            },
            label = "syncPhaseBadgeSwap",
        ) { targetPhase ->
            val label = when (targetPhase) {
                SyncPhase.CURRENT -> if (backup) stringResource(R.string.sync_overview_status_backed_up) else stringResource(R.string.sync_overview_status_synced)
                SyncPhase.RUNNING -> if (backup) stringResource(R.string.sync_overview_status_backup_running) else stringResource(R.string.sync_overview_action_syncing)
                SyncPhase.PENDING -> if (backup) stringResource(R.string.sync_overview_status_backup_pending) else stringResource(R.string.sync_overview_status_pending)
                SyncPhase.FAILED -> if (backup) stringResource(R.string.sync_overview_status_backup_failed) else stringResource(R.string.sync_overview_status_failed)
                SyncPhase.LOCKED -> stringResource(R.string.sync_overview_status_locked)
            }

            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (targetPhase == SyncPhase.RUNNING) {
                    ApprovalExpressiveSpinner(contentColor, Modifier.size(13.dp))
                } else {
                    val icon = when (targetPhase) {
                        SyncPhase.CURRENT -> if (backup) Icons.Rounded.CloudDone else Icons.Rounded.CheckCircle
                        SyncPhase.PENDING -> Icons.Rounded.Schedule
                        SyncPhase.FAILED -> Icons.Rounded.ErrorOutline
                        SyncPhase.LOCKED -> Icons.Rounded.Lock
                        SyncPhase.RUNNING -> Icons.Rounded.Sync
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyAccountSyncStage(providers: Set<Int>) {
    val colors = MaterialTheme.colorScheme
    val providerChipContainer = if (colors.surface.luminance() > 0.5f) {
        colors.surfaceContainerLowest
    } else {
        colors.surfaceContainerHigh
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        shape = RoundedCornerShape(30.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier.size(92.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier.size(92.dp),
                    shape = MaterialShapes.Cookie7Sided.toShape(),
                    color = colors.primaryContainer.copy(alpha = 0.55f),
                ) {}
                Surface(
                    modifier = Modifier.size(58.dp),
                    shape = MaterialShapes.Clover4Leaf.toShape(),
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.account_management_no_accounts),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.account_management_add_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                providers.forEach { provider ->
                    Surface(
                        shape = RoundedCornerShape(100),
                        color = providerChipContainer,
                        contentColor = colors.onSurfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ProviderIcon(provider, Modifier.size(16.dp))
                            Text(
                                text = stringResource(provider),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddAccountFab(onAdd: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val enabled = LocalApprovalMotionEnabled.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) .94f else 1f,
        animationSpec = if (enabled) LocalApprovalMotion.current.fastSpatialSpec() else snap(),
        label = "addAccountScale",
    )
    FloatingActionButton(
        onClick = onAdd,
        modifier = Modifier.testTag("account_add").graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        interactionSource = interactions,
        shape = rememberExpressiveGroupedShape(0, 1, pressed, outer = 18.dp, pressedRadius = 12.dp),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp, pressedElevation = 6.dp),
    ) {
        Icon(Icons.Rounded.Add, stringResource(R.string.account_management_sign_in), Modifier.size(26.dp))
    }
}
