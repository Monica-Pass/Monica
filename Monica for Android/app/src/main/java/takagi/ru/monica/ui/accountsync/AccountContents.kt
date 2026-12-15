package takagi.ru.monica.ui.accountsync

import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import takagi.ru.monica.bitwarden.ui.BitwardenVaultMotion
import takagi.ru.monica.bitwarden.ui.bitwardenActionEntrance

private val GroupOuterRadius = 20.dp
private val GroupInnerRadius = 6.dp
private val GroupGap = 2.dp
private val ActionBarHeight = 48.dp
private val ActionOuterRadius = 21.dp
private val ActionInnerRadius = 8.dp
private val ActionPressedRadius = 12.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AccountContents(
    account: SyncAccount,
    motion: BitwardenVaultMotion,
    expanded: Boolean,
    onOpen: (SyncItem) -> Unit,
    onRun: (SyncItem) -> Unit,
    onConfigure: () -> Unit,
    onSignIn: () -> Unit,
    onRemove: () -> Unit,
) {
    val hasRunning = account.busy
    val canConfigure = account.provider != R.string.filter_bitwarden && !account.needsLogin
    var nextStage = 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (account.needsLogin) {
            ReauthNoticeBanner(
                hasTargets = account.targets.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .bitwardenActionEntrance(motion, stage = nextStage++),
            )
        }

        if (account.targets.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .bitwardenActionEntrance(motion, stage = nextStage++),
                verticalArrangement = Arrangement.spacedBy(GroupGap),
            ) {
                account.targets.forEachIndexed { index, target ->
                    TargetTile(
                        target = target,
                        first = index == 0,
                        last = index == account.targets.lastIndex,
                        runEnabled = expanded && !account.needsLogin && target.phase != SyncPhase.RUNNING &&
                            (target.phase == SyncPhase.LOCKED || target.backup || target.canRun),
                        openEnabled = expanded,
                        onOpen = { onOpen(target) },
                        dimmedForAuth = account.needsLogin,
                        onRun = { onRun(target) },
                    )
                }
            }
        } else if (!account.needsLogin) {
            EmptyTargetsCard(
                provider = account.provider,
                modifier = Modifier
                    .fillMaxWidth()
                    .bitwardenActionEntrance(motion, stage = nextStage++),
            )
        }

        AccountActionBar(
            needsLogin = account.needsLogin,
            showConfigure = canConfigure,
            hasBackup = account.hasBackup,
            expanded = expanded,
            hasRunning = hasRunning,
            onConfigure = onConfigure,
            onSignIn = onSignIn,
            onRemove = onRemove,
            modifier = Modifier
                .fillMaxWidth()
                .bitwardenActionEntrance(motion, stage = nextStage),
        )
    }
}

@Composable
private fun ReauthNoticeBanner(
    hasTargets: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.errorContainer.copy(alpha = 0.72f),
        contentColor = colorScheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colorScheme.error.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyOff,
                    contentDescription = null,
                    tint = colorScheme.onErrorContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.legacy_ui_login_expired),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onErrorContainer,
                )
                Text(
                    text = if (hasTargets) {
                        stringResource(R.string.account_management_reauth_existing)
                    } else {
                        stringResource(R.string.account_management_reauth_empty)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onErrorContainer.copy(alpha = 0.86f),
                )
            }
        }
    }
}

@Composable
private fun EmptyTargetsCard(
    provider: Int,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val subtitle = when (provider) {
        R.string.filter_bitwarden -> stringResource(R.string.account_management_personal_hint)
        else -> stringResource(R.string.account_management_create_hint)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GroupOuterRadius),
        color = innerTileColor(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (provider == R.string.filter_bitwarden) {
                        Icons.Rounded.Shield
                    } else {
                        Icons.Rounded.FolderOpen
                    },
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (provider == R.string.filter_bitwarden) {
                        stringResource(R.string.account_management_no_available)
                    } else {
                        stringResource(R.string.account_management_not_set)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TargetTile(
    target: SyncItem,
    first: Boolean,
    last: Boolean,
    runEnabled: Boolean,
    openEnabled: Boolean,
    onOpen: () -> Unit,
    dimmedForAuth: Boolean,
    onRun: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isBackup = target.backup
    val baseSurface = innerTileColor()
    val targetSurface = when (target.phase) {
        SyncPhase.FAILED -> lerp(baseSurface, colorScheme.errorContainer, 0.16f)
        SyncPhase.RUNNING -> lerp(baseSurface, colorScheme.primaryContainer, 0.16f)
        SyncPhase.LOCKED -> lerp(baseSurface, colorScheme.tertiaryContainer, 0.12f)
        SyncPhase.CURRENT,
        SyncPhase.PENDING -> baseSurface
    }
    val tileColor by animateColorAsState(
        targetValue = targetSurface,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "targetTileBg",
    )

    val statusStyle = resolveStatusStyle(target.phase, isBackup)
    val shape = RoundedCornerShape(
        topStart = if (first) GroupOuterRadius else GroupInnerRadius,
        topEnd = if (first) GroupOuterRadius else GroupInnerRadius,
        bottomStart = if (last) GroupOuterRadius else GroupInnerRadius,
        bottomEnd = if (last) GroupOuterRadius else GroupInnerRadius,
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = tileColor,
        onClick = onOpen,
        enabled = openEnabled,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TargetKindMedallion(
                    kind = target.kind,
                    isBackup = isBackup,
                    phase = target.phase,
                    dimmed = dimmedForAuth,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = target.name,
                        style = MaterialTheme.typography.titleSmall.copy(
                            textDirection = if (target.kind.extension.isNotEmpty()) androidx.compose.ui.text.style.TextDirection.Ltr
                                else androidx.compose.ui.text.style.TextDirection.Content,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = if (dimmedForAuth) {
                            colorScheme.onSurface.copy(alpha = 0.72f)
                        } else {
                            colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(statusStyle.accentColor),
                            )
                            Text(
                                text = statusStyle.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = statusStyle.accentColor,
                            )
                        }

                        target.lastSuccess?.let {
                            Text(stringResource(R.string.account_management_last, it), style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant)
                        }
                    }
                }

                TargetRunButton(
                    target = target,
                    isBackup = isBackup,
                    enabled = runEnabled,
                    dimmed = dimmedForAuth,
                    onClick = onRun,
                    modifier = Modifier.testTag("run_${target.id}"),
                )
            }

            val issueText = target.issue?.takeIf { it.isNotBlank() }
            if (issueText != null) {
                TargetIssueStrip(
                    issue = issueText,
                    phase = target.phase,
                )
            }
        }
    }
}

@Composable
private fun TargetKindMedallion(
    kind: TargetKind,
    isBackup: Boolean,
    phase: SyncPhase,
    dimmed: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val icon = if (isBackup) {
        Icons.Rounded.Backup
    } else {
        when (kind) {
            TargetKind.KDBX -> Icons.Rounded.Key
            TargetKind.MDBX -> Icons.Rounded.Storage
            TargetKind.BITWARDEN -> Icons.Rounded.Shield
            TargetKind.BACKUP -> Icons.Rounded.Backup
        }
    }

    val (rawContainer, rawTint) = when (phase) {
        SyncPhase.FAILED -> colorScheme.errorContainer to colorScheme.onErrorContainer
        SyncPhase.LOCKED -> colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
        SyncPhase.RUNNING -> colorScheme.primaryContainer to colorScheme.onPrimaryContainer
        SyncPhase.PENDING -> colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
        SyncPhase.CURRENT -> if (isBackup) {
            colorScheme.tertiaryContainer.copy(alpha = 0.72f) to colorScheme.onTertiaryContainer
        } else {
            colorScheme.secondaryContainer.copy(alpha = 0.78f) to colorScheme.onSecondaryContainer
        }
    }

    val container = if (dimmed) colorScheme.surfaceContainerHighest.copy(alpha = 0.65f) else rawContainer
    val tint = if (dimmed) colorScheme.onSurfaceVariant.copy(alpha = 0.65f) else rawTint
    val shape = if (isBackup) CircleShape else RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(shape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TargetRunButton(
    target: SyncItem,
    isBackup: Boolean,
    enabled: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isRunning = target.phase == SyncPhase.RUNNING
    val label = when (target.phase) {
        SyncPhase.LOCKED -> stringResource(R.string.unlock)
        SyncPhase.RUNNING -> if (isBackup) stringResource(R.string.sync_overview_status_backup_running) else stringResource(R.string.sync_overview_action_syncing)
        SyncPhase.FAILED -> stringResource(R.string.retry)
        SyncPhase.CURRENT,
        SyncPhase.PENDING -> if (isBackup) stringResource(R.string.quick_action_backup) else stringResource(R.string.sync_overview_action_sync)
    }
    val icon: ImageVector = when (target.phase) {
        SyncPhase.LOCKED -> Icons.Rounded.LockOpen
        SyncPhase.CURRENT,
        SyncPhase.RUNNING,
        SyncPhase.PENDING,
        SyncPhase.FAILED -> if (isBackup) Icons.Rounded.CloudUpload else Icons.Rounded.Sync
    }

    val (activeContainer, activeContent) = when (target.phase) {
        SyncPhase.LOCKED -> colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
        SyncPhase.FAILED -> colorScheme.errorContainer to colorScheme.onErrorContainer
        SyncPhase.RUNNING,
        SyncPhase.PENDING -> colorScheme.primaryContainer to colorScheme.onPrimaryContainer
        SyncPhase.CURRENT -> colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
    }

    val containerColor = if (dimmed && !isRunning) {
        colorScheme.surfaceContainerHighest.copy(alpha = 0.62f)
    } else {
        activeContainer
    }
    val contentColor = if (dimmed && !isRunning) {
        colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
    } else {
        activeContent
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by animateDpAsState(
        targetValue = if (pressed && enabled && LocalApprovalMotionEnabled.current) 10.dp else 18.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "targetRunRadius",
    )
    val shape = RoundedCornerShape(cornerRadius)
    val description = "$label ${target.name}"

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = activeContent),
                onClickLabel = description,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isRunning) {
                ApprovalExpressiveSpinner(contentColor, Modifier.size(16.dp))
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun TargetIssueStrip(
    issue: String,
    phase: SyncPhase,
) {
    val colorScheme = MaterialTheme.colorScheme
    val (container, content, icon) = when (phase) {
        SyncPhase.FAILED -> Triple(
            colorScheme.errorContainer.copy(alpha = 0.68f),
            colorScheme.onErrorContainer,
            Icons.Rounded.ErrorOutline,
        )
        SyncPhase.LOCKED -> Triple(
            colorScheme.tertiaryContainer.copy(alpha = 0.68f),
            colorScheme.onTertiaryContainer,
            Icons.Rounded.Lock,
        )
        SyncPhase.CURRENT,
        SyncPhase.RUNNING,
        SyncPhase.PENDING -> Triple(
            colorScheme.surfaceContainerHighest.copy(alpha = 0.78f),
            colorScheme.onSurfaceVariant,
            Icons.Rounded.ErrorOutline,
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = issue,
                style = MaterialTheme.typography.bodySmall,
                color = content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AccountActionBar(
    needsLogin: Boolean,
    showConfigure: Boolean,
    hasBackup: Boolean,
    expanded: Boolean,
    hasRunning: Boolean,
    onConfigure: () -> Unit,
    onSignIn: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val canRemove = expanded && !hasRunning
    val hasPrimaryAction = needsLogin || showConfigure

    if (!hasPrimaryAction) {
        ConnectedActionButton(
            label = stringResource(R.string.preview_remove),
            icon = Icons.Outlined.DeleteOutline,
            radii = CornerRadii.uniform(ActionOuterRadius),
            containerColor = innerTileColor(),
            contentColor = colorScheme.error,
            enabled = canRemove,
            visuallyDisabled = hasRunning,
            onClick = onRemove,
            modifier = modifier
                .fillMaxWidth()
                .testTag("remove_account"),
        )
        return
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (needsLogin) {
            ConnectedActionButton(
                label = stringResource(R.string.account_management_sign_again),
                icon = Icons.AutoMirrored.Rounded.Login,
                radii = CornerRadii.horizontalConnected(first = true, last = false),
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
                enabled = expanded,
                visuallyDisabled = false,
                onClick = onSignIn,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sign_in"),
            )
        } else if (showConfigure) {
            ConnectedActionButton(
                label = if (hasBackup) stringResource(R.string.legacy_ui_add_vault) else stringResource(R.string.account_management_add_target),
                icon = Icons.Rounded.Add,
                radii = CornerRadii.horizontalConnected(first = true, last = false),
                containerColor = colorScheme.secondaryContainer,
                contentColor = colorScheme.onSecondaryContainer,
                enabled = expanded,
                visuallyDisabled = false,
                onClick = onConfigure,
                modifier = Modifier
                    .weight(1f)
                    .testTag("configure_account"),
            )
        }

        ConnectedIconActionButton(
            icon = Icons.Outlined.DeleteOutline,
            contentDescription = stringResource(R.string.preview_remove),
            radii = CornerRadii.horizontalConnected(first = false, last = true),
            containerColor = innerTileColor(),
            contentColor = colorScheme.error,
            enabled = canRemove,
            visuallyDisabled = hasRunning,
            onClick = onRemove,
            modifier = Modifier
                .width(48.dp)
                .testTag("remove_account"),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectedActionButton(
    label: String,
    icon: ImageVector,
    radii: CornerRadii,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean,
    visuallyDisabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberMorphingShape(radii = radii, pressed = pressed && enabled && LocalApprovalMotionEnabled.current)
    val displayContainer = if (visuallyDisabled) containerColor.copy(alpha = 0.55f) else containerColor
    val displayContent = if (visuallyDisabled) contentColor.copy(alpha = 0.42f) else contentColor

    Surface(
        modifier = modifier
            .height(ActionBarHeight)
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = contentColor),
                onClickLabel = label,
                onClick = onClick,
            ),
        shape = shape,
        color = displayContainer,
        contentColor = displayContent,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = displayContent,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = displayContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectedIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    radii: CornerRadii,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean,
    visuallyDisabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberMorphingShape(radii = radii, pressed = pressed && enabled && LocalApprovalMotionEnabled.current)
    val displayContainer = if (visuallyDisabled) containerColor.copy(alpha = 0.55f) else containerColor
    val displayContent = if (visuallyDisabled) contentColor.copy(alpha = 0.38f) else contentColor

    Surface(
        modifier = modifier
            .height(ActionBarHeight)
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = contentColor),
                onClickLabel = contentDescription,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        shape = shape,
        color = displayContainer,
        contentColor = displayContent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = displayContent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Immutable
private data class TargetStatusStyle(
    val label: String,
    val accentColor: Color,
)

@Composable
private fun resolveStatusStyle(
    phase: SyncPhase,
    isBackup: Boolean,
): TargetStatusStyle {
    val colorScheme = MaterialTheme.colorScheme
    return when (phase) {
        SyncPhase.CURRENT -> TargetStatusStyle(
            label = if (isBackup) stringResource(R.string.sync_overview_status_backed_up) else stringResource(R.string.sync_overview_status_synced),
            accentColor = colorScheme.primary,
        )
        SyncPhase.RUNNING -> TargetStatusStyle(
            label = if (isBackup) stringResource(R.string.sync_overview_status_backup_running) else stringResource(R.string.sync_overview_action_syncing),
            accentColor = colorScheme.primary,
        )
        SyncPhase.PENDING -> TargetStatusStyle(
            label = if (isBackup) stringResource(R.string.sync_overview_status_backup_pending) else stringResource(R.string.sync_overview_status_pending),
            accentColor = colorScheme.tertiary,
        )
        SyncPhase.FAILED -> TargetStatusStyle(
            label = if (isBackup) stringResource(R.string.sync_overview_status_backup_failed) else stringResource(R.string.sync_overview_status_failed),
            accentColor = colorScheme.error,
        )
        SyncPhase.LOCKED -> TargetStatusStyle(
            label = stringResource(R.string.sync_overview_status_locked),
            accentColor = colorScheme.tertiary,
        )
    }
}

@Composable
private fun innerTileColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        lerp(scheme.surfaceContainer, scheme.surfaceContainerHigh, 0.45f)
    } else {
        scheme.surfaceContainerLow
    }
}

@Immutable
private data class CornerRadii(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomStart: Dp,
    val bottomEnd: Dp,
) {
    companion object {
        fun uniform(radius: Dp) = CornerRadii(radius, radius, radius, radius)

        fun horizontalConnected(
            first: Boolean,
            last: Boolean,
            outer: Dp = ActionOuterRadius,
            inner: Dp = ActionInnerRadius,
        ): CornerRadii {
            val start = if (first) outer else inner
            val end = if (last) outer else inner
            return CornerRadii(
                topStart = start,
                topEnd = end,
                bottomStart = start,
                bottomEnd = end,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun rememberMorphingShape(
    radii: CornerRadii,
    pressed: Boolean,
    pressedRadius: Dp = ActionPressedRadius,
): RoundedCornerShape {
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val topStart by animateDpAsState(if (pressed) pressedRadius else radii.topStart, spec, label = "ts")
    val topEnd by animateDpAsState(if (pressed) pressedRadius else radii.topEnd, spec, label = "te")
    val bottomStart by animateDpAsState(if (pressed) pressedRadius else radii.bottomStart, spec, label = "bs")
    val bottomEnd by animateDpAsState(if (pressed) pressedRadius else radii.bottomEnd, spec, label = "be")
    return RoundedCornerShape(
        topStart = topStart,
        topEnd = topEnd,
        bottomEnd = bottomEnd,
        bottomStart = bottomStart,
    )
}
