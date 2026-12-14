package takagi.ru.monica.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.Normalizer
import takagi.ru.monica.R
import takagi.ru.monica.data.MdbxUnlockMethod
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.viewmodel.MdbxKeyFileSelection
import takagi.ru.monica.viewmodel.MdbxViewModel

internal sealed class ConnectionState {
    data object NotTested : ConnectionState()
    data object Testing : ConnectionState()
    data object Connected : ConnectionState()
    data class Failed(val error: String) : ConnectionState()
}

@Composable
internal fun MdbxVaultNameField(
    vaultName: String,
    onVaultNameChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        saveTextState = false,
        shape = MdbxFieldShape,
        value = vaultName,
        onValueChange = onVaultNameChange,
        label = { Text(stringResource(R.string.mdbx_vault_name)) },
        leadingIcon = { Icon(Icons.Default.Label, contentDescription = null) },
        singleLine = true,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
internal fun MdbxMasterPasswordField(masterPassword: String, onMasterPasswordChange: (String) -> Unit, enabled: Boolean = true) {
    var showMasterPassword by remember { mutableStateOf(false) }
    OutlinedTextField(
        saveTextState = false,
        shape = MdbxFieldShape,
        value = masterPassword,
        onValueChange = onMasterPasswordChange,
        label = { Text(stringResource(R.string.mdbx_master_password)) },
        leadingIcon = { Icon(Icons.Default.Password, contentDescription = null) },
        visualTransformation = if (showMasterPassword) VisualTransformation.None
            else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { showMasterPassword = !showMasterPassword }) {
                Icon(
                    if (showMasterPassword) Icons.Default.VisibilityOff
                    else Icons.Default.Visibility,
                    contentDescription = stringResource(if (showMasterPassword) R.string.hide_password else R.string.show_password)
                )
            }
        },
        singleLine = true,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun MdbxPasswordFieldSection(
    masterPassword: String,
    onMasterPasswordChange: (String) -> Unit,
    confirmPassword: String,
    onConfirmPasswordChange: (String) -> Unit,
    passwordRequired: Boolean
) {
    var showConfirmPassword by remember { mutableStateOf(false) }

    val normalizedMasterPassword = remember(masterPassword) {
        Normalizer.normalize(masterPassword, Normalizer.Form.NFC)
    }
    val normalizedConfirmPassword = remember(confirmPassword) {
        Normalizer.normalize(confirmPassword, Normalizer.Form.NFC)
    }

    MdbxMasterPasswordField(masterPassword, onMasterPasswordChange, passwordRequired)

    OutlinedTextField(
        saveTextState = false,
        shape = MdbxFieldShape,
        value = confirmPassword,
        onValueChange = onConfirmPasswordChange,
        label = { Text(stringResource(R.string.mdbx_confirm_password)) },
        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
        visualTransformation = if (showConfirmPassword) VisualTransformation.None
            else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                Icon(
                    if (showConfirmPassword) Icons.Default.VisibilityOff
                    else Icons.Default.Visibility,
                    contentDescription = stringResource(if (showConfirmPassword) R.string.hide_password else R.string.show_password)
                )
            }
        },
        isError = confirmPassword.isNotEmpty() && normalizedMasterPassword != normalizedConfirmPassword,
        supportingText = if (confirmPassword.isNotEmpty() && normalizedMasterPassword != normalizedConfirmPassword) {
            { Text(stringResource(R.string.mdbx_password_mismatch)) }
        } else null,
        singleLine = true,
        enabled = passwordRequired,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MdbxUnlockMethodSection(
    unlockMethod: MdbxUnlockMethod,
    onUnlockMethodChange: (MdbxUnlockMethod) -> Unit,
    includeDeviceKey: Boolean = false,
    embedded: Boolean = false
) {
    val strings = rememberScreenStrings()
    var expanded by remember { mutableStateOf(false) }
    val motion = rememberDatabaseManagementExpansionMotion(expanded)
    val motionEnabled = databaseManagementMotionEnabled()
    val colors = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val headerInteractionSource = remember { MutableInteractionSource() }
    val headerPressed by headerInteractionSource.collectIsPressedAsState()
    val containerShape = rememberDatabaseManagementInteractiveShape(
        radii = DatabaseManagementCornerRadii.uniform(
            when {
                embedded -> 16.dp
                expanded -> 28.dp
                else -> 24.dp
            }
        ),
        pressed = headerPressed,
        pressedRadius = if (embedded) 12.dp else 18.dp,
    )
    val containerBg by animateColorAsState(
        targetValue = if (embedded) {
            databaseManagementTintedInnerTileColor(emphasized = expanded)
        } else {
            databaseManagementTintedCardSurfaceColor(expanded = expanded)
        },
        animationSpec = colorSpec,
        label = "mdbxUnlockContainerBg",
    )

    val methods = buildList {
        add(Triple(MdbxUnlockMethod.MASTER_PASSWORD, Icons.Default.Key, strings.get(R.string.mdbx_ui_unlock_password_description)))
        add(Triple(MdbxUnlockMethod.KEY_FILE, Icons.Default.VpnKey, strings.get(R.string.mdbx_ui_unlock_keyfile_description)))
        add(
            Triple(
                MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE,
                Icons.Default.Shield,
                strings.get(R.string.mdbx_ui_unlock_both_description)
            )
        )
        if (includeDeviceKey) {
            add(Triple(MdbxUnlockMethod.DEVICE_KEY, Icons.Default.Smartphone, strings.get(R.string.mdbx_ui_unlock_device_description)))
        }
    }
    val titles = mapOf(
        MdbxUnlockMethod.MASTER_PASSWORD to strings.get(R.string.master_password),
        MdbxUnlockMethod.KEY_FILE to strings.get(R.string.local_keepass_key_file),
        MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE to strings.get(R.string.mdbx_ui_unlock_password_and_keyfile),
        MdbxUnlockMethod.DEVICE_KEY to strings.get(R.string.mdbx_ui_unlock_device_key)
    )
    val selected = methods.firstOrNull { it.first == unlockMethod } ?: methods.first()
    val toggleLabel = if (expanded) {
        strings.get(R.string.mdbx_ui_collapse_unlock_methods)
    } else {
        strings.get(R.string.mdbx_ui_expand_unlock_methods)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = containerShape,
        color = containerBg,
        contentColor = colors.onSurface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mdbx_unlock_method_toggle")
                    .clip(containerShape)
                    .semantics {
                        this[VaultMotionProgress] = motion.spatialProgress()
                    }
                    .clickable(
                        role = Role.Button,
                        interactionSource = headerInteractionSource,
                        indication = ripple(color = colors.primary),
                        onClickLabel = toggleLabel,
                        onClick = {
                            if (expanded) focusManager.clearFocus(force = false)
                            expanded = !expanded
                        },
                    )
                    .heightIn(min = 68.dp)
                    .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DatabaseManagementMorphingMedallion(
                    icon = selected.second,
                    containerColor = if (expanded) colors.primaryContainer else colors.secondaryContainer.copy(alpha = 0.65f),
                    contentColor = if (expanded) colors.onPrimaryContainer else colors.primary,
                    fromPolygon = MaterialShapes.Circle,
                    toPolygon = MaterialShapes.Cookie6Sided,
                    progress = { motion.expressiveProgress() },
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = strings.get(R.string.mdbx_ui_unlock_method),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        modifier = Modifier.databaseManagementHeaderMotion(motion, title = true),
                    )
                    Text(
                        text = "${titles[selected.first]} · ${selected.third}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.databaseManagementHeaderMotion(motion, depth = 0),
                    )
                }
                DatabaseManagementTogglePill(
                    expanded = expanded,
                    motion = motion,
                    contentDescription = toggleLabel,
                )
            }
            DatabaseManagementExpandableBody(
                motion = motion,
                interactive = expanded,
                modifier = Modifier.testTag("mdbx_unlock_method_body"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(DatabaseManagementGroupSpacing),
                ) {
                    methods.forEachIndexed { index, (method, icon, description) ->
                        val isSelected = unlockMethod == method
                        val optionInteraction = remember(method) { MutableInteractionSource() }
                        val optionPressed by optionInteraction.collectIsPressedAsState()
                        val optionRadii = if (isSelected) {
                            DatabaseManagementCornerRadii.uniform(16.dp)
                        } else {
                            DatabaseManagementCornerRadii.vertical(
                                first = index == 0,
                                last = index == methods.lastIndex,
                                outer = 16.dp,
                                inner = 6.dp,
                            )
                        }
                        val optionShape = rememberDatabaseManagementInteractiveShape(
                            radii = optionRadii,
                            pressed = optionPressed,
                            pressedRadius = 11.dp,
                        )
                        val optionBg by animateColorAsState(
                            targetValue = if (isSelected) {
                                colors.primaryContainer
                            } else if (embedded) {
                                databaseManagementCardSurfaceColor()
                            } else {
                                databaseManagementInnerTileColor()
                            },
                            animationSpec = colorSpec,
                            label = "mdbxUnlockOptionBg_${method.name}",
                        )
                        val optionTitleColor by animateColorAsState(
                            targetValue = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                            animationSpec = colorSpec,
                            label = "mdbxUnlockOptionTitle_${method.name}",
                        )
                        val optionDescColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                colors.onPrimaryContainer.copy(alpha = 0.85f)
                            } else {
                                colors.onSurfaceVariant
                            },
                            animationSpec = colorSpec,
                            label = "mdbxUnlockOptionDesc_${method.name}",
                        )
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .databaseManagementStaggerEntrance(motion, stage = index),
                            shape = optionShape,
                            color = optionBg,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(optionShape)
                                    .selectable(
                                        selected = isSelected,
                                        interactionSource = optionInteraction,
                                        indication = ripple(color = colors.primary),
                                        role = Role.RadioButton,
                                        onClick = {
                                            onUnlockMethodChange(method)
                                            expanded = false
                                        }
                                    )
                                    .testTag("mdbx_unlock_option_${method.name}")
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = titles[method].orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = optionTitleColor,
                                    )
                                    Text(
                                        text = description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = optionDescColor,
                                    )
                                }
                                if (isSelected) {
                                    Surface(
                                        shape = CircleShape,
                                        color = colors.primary,
                                        contentColor = colors.onPrimary,
                                        modifier = Modifier.size(22.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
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
internal fun MdbxKeyFileSection(
    keyFile: MdbxKeyFileSelection?,
    keyFileError: String?,
    keyFileRequired: Boolean,
    onPickKeyFile: () -> Unit,
    onGenerateKeyFile: () -> Unit,
    embedded: Boolean = false
) {
    val strings = rememberScreenStrings()
    val colors = MaterialTheme.colorScheme
    DatabaseManagementAnimatedReveal(visible = keyFileRequired) {
        val stacked = LocalDensity.current.fontScale > 1.3f
        val content: @Composable ColumnScope.() -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MdbxIconBadge(
                        icon = Icons.Default.Key,
                        tint = colors.onSecondaryContainer,
                        containerColor = colors.secondaryContainer,
                        expressiveShape = MaterialShapes.Cookie6Sided.toShape(),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = keyFile?.name ?: strings.get(R.string.mdbx_ui_mdbx_keyfile),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (keyFile != null) {
                            MdbxStatusPill("SHA-256 ${keyFile.shortFingerprint}…", Icons.Default.Fingerprint, emphasized = true)
                        } else {
                            Text(
                                text = strings.get(R.string.mdbx_ui_keyfile_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (stacked) {
                    Column(verticalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                        DatabaseManagementConnectedActionButton(
                            label = strings.get(R.string.select),
                            icon = Icons.Rounded.FolderOpen,
                            radii = DatabaseManagementCornerRadii.vertical(first = true, last = false, outer = 22.dp, inner = 8.dp),
                            containerColor = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                            onClick = onPickKeyFile,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        DatabaseManagementConnectedActionButton(
                            label = strings.get(R.string.generator_generate),
                            icon = Icons.Rounded.AutoAwesome,
                            radii = DatabaseManagementCornerRadii.vertical(first = false, last = true, outer = 22.dp, inner = 8.dp),
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                            onClick = onGenerateKeyFile,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                    ) {
                        DatabaseManagementConnectedActionButton(
                            label = strings.get(R.string.select),
                            icon = Icons.Rounded.FolderOpen,
                            radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false, outer = 22.dp, inner = 8.dp),
                            containerColor = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                            onClick = onPickKeyFile,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        DatabaseManagementConnectedActionButton(
                            label = strings.get(R.string.generator_generate),
                            icon = Icons.Rounded.AutoAwesome,
                            radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = true, outer = 22.dp, inner = 8.dp),
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                            onClick = onGenerateKeyFile,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
                keyFileError?.let { error ->
                    Text(
                        text = error,
                        color = colors.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (embedded) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MdbxFieldShape,
                color = databaseManagementInnerTileColor(),
            ) { Column(content = content) }
        } else {
            MdbxCard(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MdbxOperationFeedback(operationState: MdbxViewModel.OperationState) {
    val message = when (operationState) {
        is MdbxViewModel.OperationState.Success -> operationState.message
        is MdbxViewModel.OperationState.Error -> operationState.message
        else -> return
    }
    val isError = operationState is MdbxViewModel.OperationState.Error
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (isError) colors.errorContainer else colors.secondaryContainer,
        contentColor = if (isError) colors.onErrorContainer else colors.onSecondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(32.dp),
                shape = if (isError) MaterialShapes.SoftBurst.toShape() else MaterialShapes.Cookie6Sided.toShape(),
                color = if (isError) colors.error else colors.primary,
                contentColor = if (isError) colors.onError else colors.onPrimary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isError) Icons.Default.Error else Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MdbxWebDavConnectionSection(
    serverUrl: String,
    onServerUrlChange: (String) -> Unit,
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    showPassword: Boolean,
    onTogglePasswordVisibility: () -> Unit,
    connectionState: ConnectionState,
    onTestConnection: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    OutlinedTextField(
        saveTextState = false,
        shape = MdbxFieldShape,
        value = serverUrl,
        onValueChange = onServerUrlChange,
        label = { Text(stringResource(R.string.mdbx_webdav_url)) },
        leadingIcon = { Icon(Icons.Default.Cloud, null) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
        saveTextState = false,
        shape = MdbxFieldShape,
        value = username,
        onValueChange = onUsernameChange,
        label = { Text(stringResource(R.string.mdbx_webdav_username)) },
        leadingIcon = { Icon(Icons.Default.Person, null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
        saveTextState = false,
        shape = MdbxFieldShape,
        value = password,
        onValueChange = onPasswordChange,
        label = { Text(stringResource(R.string.mdbx_webdav_password)) },
        leadingIcon = { Icon(Icons.Default.Lock, null) },
        visualTransformation = if (showPassword) VisualTransformation.None
            else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = onTogglePasswordVisibility) {
                Icon(
                    if (showPassword) Icons.Default.VisibilityOff
                    else Icons.Default.Visibility,
                    contentDescription = stringResource(if (showPassword) R.string.hide_password else R.string.show_password)
                )
            }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    LocalServerPermission(serverUrl)
    DatabaseManagementConnectedActionButton(
        label = when (connectionState) {
            is ConnectionState.Connected -> stringResource(R.string.mdbx_connection_success)
            else -> stringResource(R.string.mdbx_test_connection)
        },
        icon = when (connectionState) {
            is ConnectionState.Connected -> Icons.Default.CheckCircle
            else -> Icons.Rounded.Sync
        },
        radii = DatabaseManagementCornerRadii.uniform(24.dp),
        enabled = serverUrl.isNotBlank() && username.isNotBlank() &&
            password.isNotBlank() && connectionState !is ConnectionState.Testing,
        busy = connectionState is ConnectionState.Testing,
        minHeight = 52.dp,
        containerColor = if (connectionState is ConnectionState.Connected) {
            colors.primaryContainer
        } else {
            colors.primary
        },
        contentColor = if (connectionState is ConnectionState.Connected) {
            colors.onPrimaryContainer
        } else {
            colors.onPrimary
        },
        onClick = onTestConnection,
        modifier = Modifier.fillMaxWidth(),
    )

    DatabaseManagementAnimatedReveal(visible = connectionState is ConnectionState.Connected) {
        Text(
            stringResource(R.string.mdbx_remote_move_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
    }

    DatabaseManagementAnimatedReveal(visible = connectionState is ConnectionState.Failed) {
        val failed = connectionState as? ConnectionState.Failed
        if (failed != null) {
            DatabaseManagementAlertBanner(
                title = stringResource(R.string.mdbx_connection_failed),
                supporting = failed.error,
            )
        }
    }
}
