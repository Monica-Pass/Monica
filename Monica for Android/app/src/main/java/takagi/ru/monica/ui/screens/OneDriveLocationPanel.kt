package takagi.ru.monica.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.utils.FileSourceEntry

/**
 * Shared Material 3 Expressive OneDrive context for backup and database flows.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun OneDriveLocationPanel(
    session: CloudLocationAccount?,
    provider: String = "OneDrive",
    isConnecting: Boolean,
    accountActionLabel: String,
    connectionLabel: String,
    connectionFailed: Boolean,
    errorMessage: String?,
    onAccountAction: () -> Unit,
    browserTitle: String,
    currentPath: String,
    isLoadingEntries: Boolean,
    entries: List<FileSourceEntry>,
    emptyMessage: String,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onCreateFolder: (() -> Unit)? = null,
    entryEnabled: (FileSourceEntry) -> Boolean = { true },
    entrySelected: (FileSourceEntry) -> Boolean = { false },
    entryIcon: (FileSourceEntry) -> ImageVector = { Icons.Default.Folder },
    entrySupportingText: @Composable (FileSourceEntry) -> String? = { null },
    onEntryClick: (FileSourceEntry) -> Unit,
    footer: @Composable ColumnScope.() -> Unit = {}
) {
    val motion = databaseManagementMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val cardBg by animateColorAsState(
        targetValue = databaseManagementTintedCardSurfaceColor(
            warning = connectionFailed,
            emphasized = session != null,
        ),
        animationSpec = colorSpec,
        label = "oneDrivePanelBg",
    )
    val innerTileBg by animateColorAsState(
        targetValue = databaseManagementTintedInnerTileColor(
            warning = connectionFailed,
            emphasized = session != null,
        ),
        animationSpec = colorSpec,
        label = "oneDriveInnerTileBg",
    )

    DatabaseManagementCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OneDriveAccountRow(
                session = session,
                provider = provider,
                isConnecting = isConnecting,
                actionLabel = accountActionLabel,
                connectionLabel = connectionLabel,
                connectionFailed = connectionFailed,
                onAction = onAccountAction
            )

            DatabaseManagementAnimatedReveal(visible = !errorMessage.isNullOrBlank()) {
                errorMessage?.takeIf { it.isNotBlank() }?.let { message ->
                    DatabaseManagementAlertBanner(
                        title = connectionLabel,
                        supporting = message,
                    )
                }
            }

            DatabaseManagementAnimatedReveal(visible = session != null) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val compact = maxWidth < 360.dp
                        if (compact) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OneDrivePathIdentity(
                                    browserTitle = browserTitle,
                                    currentPath = currentPath,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OneDriveBrowserActions(
                                    currentPath = currentPath,
                                    isLoadingEntries = isLoadingEntries,
                                    onNavigateUp = onNavigateUp,
                                    onRefresh = onRefresh,
                                    onCreateFolder = onCreateFolder,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OneDrivePathIdentity(
                                    browserTitle = browserTitle,
                                    currentPath = currentPath,
                                    modifier = Modifier.weight(1f)
                                )
                                OneDriveBrowserActions(
                                    currentPath = currentPath,
                                    isLoadingEntries = isLoadingEntries,
                                    onNavigateUp = onNavigateUp,
                                    onRefresh = onRefresh,
                                    onCreateFolder = onCreateFolder
                                )
                            }
                        }
                    }

                    OneDriveEntryList(
                        entries = entries,
                        isLoading = isLoadingEntries,
                        emptyMessage = emptyMessage,
                        entryEnabled = entryEnabled,
                        entrySelected = entrySelected,
                        entryIcon = entryIcon,
                        entrySupportingText = entrySupportingText,
                        onEntryClick = onEntryClick,
                        tileContainerColor = innerTileBg,
                    )

                    footer()
                }
            }
        }
    }
}

@Composable
private fun OneDriveAccountRow(
    session: CloudLocationAccount?,
    provider: String = "OneDrive",
    isConnecting: Boolean,
    actionLabel: String,
    connectionLabel: String,
    connectionFailed: Boolean,
    onAction: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compact = maxWidth < 360.dp
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OneDriveAccountIdentity(
                    session = session,
                    provider = provider,
                    isConnecting = isConnecting,
                    connectionLabel = connectionLabel,
                    connectionFailed = connectionFailed,
                    modifier = Modifier.fillMaxWidth()
                )
                OneDriveAccountAction(
                    session = session,
                    isConnecting = isConnecting,
                    actionLabel = actionLabel,
                    onAction = onAction,
                    modifier = if (session == null) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier.align(Alignment.End)
                    }
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OneDriveAccountIdentity(
                    session = session,
                    provider = provider,
                    isConnecting = isConnecting,
                    connectionLabel = connectionLabel,
                    connectionFailed = connectionFailed,
                    modifier = Modifier.weight(1f)
                )
                OneDriveAccountAction(
                    session = session,
                    isConnecting = isConnecting,
                    actionLabel = actionLabel,
                    onAction = onAction
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OneDriveAccountIdentity(
    session: CloudLocationAccount?,
    provider: String = "OneDrive",
    isConnecting: Boolean,
    connectionLabel: String,
    connectionFailed: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val title = session?.displayName?.ifBlank { session.username } ?: provider
    val accountName = session?.username?.takeIf { it.isNotBlank() && it != title }
    val targetPolygon = when {
        connectionFailed -> MaterialShapes.SoftBurst
        session != null -> MaterialShapes.Clover4Leaf
        isConnecting -> MaterialShapes.Cookie7Sided
        else -> MaterialShapes.Cookie6Sided
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DatabaseManagementStateMorphBadge(
            icon = when {
                connectionFailed -> Icons.Default.Error
                session != null -> Icons.Rounded.CloudDone
                else -> Icons.Default.Cloud
            },
            targetPolygon = targetPolygon,
            containerColor = when {
                connectionFailed -> colors.errorContainer
                session != null -> colors.primaryContainer
                else -> colors.tertiaryContainer
            },
            contentColor = when {
                connectionFailed -> colors.onErrorContainer
                session != null -> colors.onPrimaryContainer
                else -> colors.onTertiaryContainer
            },
            busy = isConnecting,
            size = 44.dp,
            iconSize = 22.dp,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            accountName?.let { name ->
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            DatabaseManagementStatusPill(
                label = connectionLabel,
                icon = when {
                    connectionFailed -> Icons.Default.Error
                    session != null -> Icons.Default.CheckCircle
                    else -> Icons.Default.Cloud
                },
                warning = connectionFailed,
                emphasized = session != null && !connectionFailed,
                busy = isConnecting,
                subtle = session == null && !connectionFailed,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OneDriveAccountAction(
    session: CloudLocationAccount?,
    isConnecting: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (session == null) {
        Button(
            onClick = onAction,
            enabled = !isConnecting,
            shapes = ButtonDefaults.shapes(),
            modifier = modifier.heightIn(min = 48.dp)
        ) {
            if (isConnecting) {
                DatabaseManagementExpressiveSpinner(
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(actionLabel, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        FilledTonalButton(
            onClick = onAction,
            enabled = !isConnecting,
            shapes = ButtonDefaults.shapes(),
            modifier = modifier.heightIn(min = 42.dp)
        ) {
            Text(actionLabel, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OneDrivePathIdentity(
    browserTitle: String,
    currentPath: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DatabaseManagementIconBadge(
            icon = Icons.Default.Folder,
            tint = colors.onSecondaryContainer,
            containerColor = colors.secondaryContainer,
            expressiveShape = MaterialShapes.Cookie6Sided.toShape(),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = browserTitle,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            Text(
                text = currentPath.toOneDriveDisplayPath(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OneDriveBrowserActions(
    currentPath: String,
    isLoadingEntries: Boolean,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onCreateFolder: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val hasCreateFolder = onCreateFolder != null
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween, Alignment.End),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DatabaseManagementConnectedIconButton(
            icon = Icons.Default.ArrowUpward,
            contentDescription = stringResource(R.string.onedrive_parent_folder),
            radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false, outer = 20.dp, inner = 6.dp),
            enabled = currentPath.isNotBlank() && !isLoadingEntries,
            minHeight = 42.dp,
            onClick = onNavigateUp,
            modifier = Modifier.width(42.dp),
        )
        DatabaseManagementConnectedIconButton(
            icon = Icons.Default.Refresh,
            contentDescription = stringResource(R.string.onedrive_refresh_folder),
            radii = DatabaseManagementCornerRadii.horizontalConnected(
                first = false,
                last = !hasCreateFolder,
                outer = 20.dp,
                inner = 6.dp,
            ),
            enabled = !isLoadingEntries,
            minHeight = 42.dp,
            onClick = onRefresh,
            modifier = Modifier.width(42.dp),
        )
        onCreateFolder?.let { createFolder ->
            DatabaseManagementConnectedIconButton(
                icon = Icons.Default.CreateNewFolder,
                contentDescription = stringResource(R.string.onedrive_create_folder),
                radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = true, outer = 20.dp, inner = 6.dp),
                enabled = !isLoadingEntries,
                minHeight = 42.dp,
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                onClick = createFolder,
                modifier = Modifier.width(42.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OneDriveEntryList(
    entries: List<FileSourceEntry>,
    isLoading: Boolean,
    emptyMessage: String,
    entryEnabled: (FileSourceEntry) -> Boolean,
    entrySelected: (FileSourceEntry) -> Boolean,
    entryIcon: (FileSourceEntry) -> ImageVector,
    entrySupportingText: @Composable (FileSourceEntry) -> String?,
    onEntryClick: (FileSourceEntry) -> Unit,
    tileContainerColor: Color = databaseManagementInnerTileColor(),
) {
    val colors = MaterialTheme.colorScheme
    when {
        isLoading -> Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 26.dp),
            contentAlignment = Alignment.Center
        ) {
            DatabaseManagementExpressiveSpinner(
                color = colors.primary,
                modifier = Modifier.size(28.dp),
            )
        }
        entries.isEmpty() -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = tileContainerColor,
        ) {
            Text(
                text = emptyMessage,
                modifier = Modifier.padding(18.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant
            )
        }
        else -> LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
            verticalArrangement = Arrangement.spacedBy(DatabaseManagementGroupSpacing),
        ) {
            itemsIndexed(entries, key = { _, it -> it.id ?: "${it.path}:${it.isDirectory}" }) { index, entry ->
                val enabled = entryEnabled(entry)
                val selected = entrySelected(entry)
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val shape = rememberDatabaseManagementInteractiveShape(
                    radii = DatabaseManagementCornerRadii.vertical(
                        first = index == 0,
                        last = index == entries.lastIndex,
                        outer = 20.dp,
                        inner = 6.dp,
                    ),
                    pressed = pressed && enabled,
                    pressedRadius = 12.dp,
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .clickable(
                            enabled = enabled,
                            role = Role.Button,
                            interactionSource = interactionSource,
                            indication = ripple(color = colors.primary),
                            onClick = { onEntryClick(entry) },
                        ),
                    shape = shape,
                    color = if (selected) {
                        colors.primaryContainer.copy(alpha = 0.72f)
                    } else {
                        tileContainerColor
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(34.dp),
                            shape = if (selected) MaterialShapes.Cookie6Sided.toShape() else RoundedCornerShape(10.dp),
                            color = when {
                                selected -> colors.primary.copy(alpha = 0.16f)
                                entry.isDirectory -> colors.primaryContainer.copy(alpha = 0.58f)
                                enabled -> colors.secondaryContainer.copy(alpha = 0.50f)
                                else -> colors.surfaceContainerHighest.copy(alpha = 0.45f)
                            },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = entryIcon(entry),
                                    contentDescription = null,
                                    tint = when {
                                        selected -> colors.primary
                                        entry.isDirectory -> colors.primary
                                        enabled -> colors.onSurfaceVariant
                                        else -> colors.outlineVariant
                                    },
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = when {
                                    selected -> colors.onPrimaryContainer
                                    enabled -> colors.onSurface
                                    else -> colors.outline
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            entrySupportingText(entry)?.let { supporting ->
                                Text(
                                    text = supporting,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) colors.onPrimaryContainer.copy(alpha = 0.82f) else colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = if (selected) Icons.Default.CheckCircle
                            else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = if (selected) colors.primary
                            else colors.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

internal fun String.toOneDriveDisplayPath(): String =
    trim('/').takeIf { it.isNotBlank() }?.let { "/$it" } ?: "/"
