package design.monica.details.accountsync

import androidx.compose.ui.res.stringResource
import design.monica.details.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import design.monica.details.approvaldesign.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountPanel(onClose: () -> Unit, content: @Composable ColumnScope.(() -> Unit) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        sheetState = state, onDismissRequest = onClose,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
        ) {
            content { scope.launch { state.hide(); if (!state.isVisible) onClose() } }
        }
    }
}

@Composable
internal fun AddAccountSheet(onClose: () -> Unit, onAdd: (Provider) -> Unit) {
    var choice by remember { mutableStateOf<Provider?>(null) }
    AccountPanel(onClose = { choice?.let(onAdd) ?: onClose() }) { close ->
        Text(stringResource(R.string.preview_sign_in), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        Provider.entries.forEachIndexed { index, provider ->
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp).testTag("add_${provider.name}"),
                color = approvalRaisedCardColor(), shape = staticGroupedShape(index, Provider.entries.size),
                onClick = { if (choice == null) { choice = provider; close() } },
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ProviderIcon(provider, Modifier.size(26.dp))
                    Text(provider.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                }
            }
        }
        Text(stringResource(R.string.preview_simulated), Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ConfigureAccountSheet(
    owner: SyncAccount, onClose: () -> Unit, onAdd: (TargetKind, String) -> Unit,
) {
    var choice by remember { mutableStateOf<TargetKind?>(null) }
    var confirmed by remember { mutableStateOf<Pair<TargetKind, String>?>(null) }
    val backupName = stringResource(R.string.preview_full)
    val options = listOfNotNull(TargetKind.KDBX, TargetKind.MDBX, TargetKind.BACKUP.takeUnless { owner.hasBackup })
    val enabled = LocalApprovalMotionEnabled.current
    val motion = LocalApprovalMotion.current
    AccountPanel(onClose = { confirmed?.let { onAdd(it.first, it.second) } ?: onClose() }) { close ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProviderIcon(owner.provider, Modifier.size(30.dp))
            Column {
                Text(owner.provider.title, style = MaterialTheme.typography.titleLarge)
                Text(owner.identity, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
        AnimatedContent(choice, transitionSpec = {
            if (enabled) (expandVertically(motion.defaultSpatialSpec(), Alignment.Top) togetherWith
                shrinkVertically(motion.defaultSpatialSpec(), Alignment.Top)).using(null)
            else EnterTransition.None togetherWith ExitTransition.None
        }, label = "targetChoice") { kind ->
            Column(Modifier.fillMaxWidth()) {
                if (kind == null) {
                    options.forEachIndexed { index, option ->
                        val (icon, title, detail) = when (option) {
                            TargetKind.KDBX -> Triple(Icons.Rounded.Key, stringResource(R.string.preview_kdbx), stringResource(R.string.preview_compatible))
                            TargetKind.MDBX -> Triple(Icons.Rounded.Storage, stringResource(R.string.preview_mdbx), stringResource(R.string.preview_native))
                            TargetKind.BACKUP -> Triple(Icons.Rounded.CloudUpload, stringResource(R.string.preview_setup_backup), stringResource(R.string.preview_backup_summary))
                            TargetKind.BITWARDEN -> return@forEachIndexed
                        }
                        Surface(onClick = { choice = option }, shape = staticGroupedShape(index, options.size),
                            color = approvalRaisedCardColor(),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp).testTag("choose_${option.name}")) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f)) {
                                    Text(title, style = MaterialTheme.typography.titleMedium)
                                    Text(detail, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                            }
                        }
                    }
                } else {
                    val backup = kind == TargetKind.BACKUP
                    var input by remember(kind) { mutableStateOf("") }
                    val name = input.trim().let {
                        if (it.endsWith(kind.extension, ignoreCase = true)) it.dropLast(kind.extension.length).trim() else it
                    }
                    val file = name + kind.extension
                    val duplicate = owner.targets.any { it.name.equals(file, ignoreCase = true) }
                    val invalid = name.any { it in "/\\:*?\"<>|" } || name == "." || name == ".."
                    if (backup) {
                        Text(stringResource(R.string.preview_setup_backup), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.preview_manual), Modifier.padding(top = 6.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        VaultNameField(kind, input, onChange = { input = it },
                            error = when {
                                duplicate -> stringResource(R.string.preview_duplicate)
                                invalid -> stringResource(R.string.preview_invalid)
                                else -> null
                            })
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        TextButton(onClick = { choice = null }) { Text(stringResource(R.string.preview_back)) }
                        Button(onClick = {
                            if (confirmed == null) {
                                confirmed = kind to if (backup) backupName else file
                                close()
                            }
                        }, modifier = Modifier.testTag("confirm_target"), shapes = ButtonDefaults.shapes(),
                            enabled = backup || (name.isNotBlank() && !invalid && !duplicate)) {
                            Text(if (backup) stringResource(R.string.preview_add_backup) else stringResource(R.string.preview_create))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VaultNameField(kind: TargetKind, value: String, onChange: (String) -> Unit, error: String?) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val enabled = LocalApprovalMotionEnabled.current
    val motion = LocalApprovalMotion.current
    val radius by animateDpAsState(if (focused) 18.dp else 28.dp,
        if (enabled) motion.fastSpatialSpec() else snap(), label = "vaultNameCorner")
    val container by animateColorAsState(when {
        error != null -> colors.errorContainer
        focused -> colors.primaryContainer
        else -> approvalRaisedCardColor()
    }, if (enabled) motion.fastEffectsSpec() else snap(), label = "vaultNameSurface")
    TextField(
        value = value, onValueChange = onChange, singleLine = true, interactionSource = interactions,
        modifier = Modifier.fillMaxWidth().testTag("vault_name"), shape = RoundedCornerShape(radius),
        textStyle = MaterialTheme.typography.titleMedium, isError = error != null,
        label = { Text(stringResource(R.string.preview_name), maxLines = 1) },
        leadingIcon = {
            ApprovalMorphingBadge(
                icon = if (kind == TargetKind.KDBX) Icons.Rounded.Key else Icons.Rounded.Storage,
                active = focused, inactivePolygon = MaterialShapes.Circle, activePolygon = MaterialShapes.Cookie7Sided,
                activeContainer = if (error == null) colors.primary else colors.error,
                activeContent = if (error == null) colors.onPrimary else colors.onError,
                inactiveContainer = colors.secondaryContainer, inactiveContent = colors.onSecondaryContainer,
                modifier = Modifier.padding(start = 12.dp, end = 4.dp), size = 36.dp, iconSize = 18.dp,
            )
        },
        trailingIcon = {
            Surface(Modifier.padding(end = 12.dp), shape = CircleShape,
                color = if (focused || error != null) approvalRaisedCardColor() else colors.surfaceContainerHigh) {
                Text(kind.extension, Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant, maxLines = 1)
            }
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = container, unfocusedContainerColor = container, errorContainerColor = container,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent, focusedTextColor = colors.onPrimaryContainer,
            errorTextColor = colors.onErrorContainer,
        ),
    )
    if (error != null) {
        Text(error, Modifier.padding(start = 12.dp, top = 4.dp), style = MaterialTheme.typography.bodySmall,
            color = colors.error)
    }
}

@Composable
internal fun RemoveAccountDialog(account: SyncAccount, onDismiss: () -> Unit, onRemove: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.preview_remove_title)) },
        text = { Text(stringResource(R.string.preview_remove_detail, account.identity)) },
        confirmButton = {
            TextButton(onClick = onRemove, enabled = !account.busy, modifier = Modifier.testTag("confirm_remove")) {
                Text(stringResource(R.string.preview_confirm_remove), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.preview_cancel)) } },
        modifier = Modifier.semantics { testTagsAsResourceId = true },
    )
}
