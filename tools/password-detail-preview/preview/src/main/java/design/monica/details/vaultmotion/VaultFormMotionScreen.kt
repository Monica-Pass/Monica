package design.monica.details.vaultmotion

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import design.monica.details.expansion.DatabaseCardExpansionClock
import design.monica.details.expansion.databaseCardActionEntrance
import design.monica.details.expansion.rememberScaledInteractiveShape
import design.monica.details.expansion.scaledEffectsColorSpec
import design.monica.details.motion.MotionCard
import design.monica.details.motion.MotionCornerRadii
import design.monica.details.motion.MotionIconBadge
import design.monica.details.motion.MotionTonalIconButton
import design.monica.details.motion.MotionTopAppBar
import design.monica.details.motion.motionInnerTileColor
import design.monica.details.motion.motionPageBackgroundColor

private enum class PreviewMdbxUnlockMethod(
    val label: String,
    val icon: ImageVector,
    val requiresPassword: Boolean,
) {
    MASTER_PASSWORD("主密码", Icons.Rounded.Lock, true),
    KEY_FILE("密钥文件", Icons.Rounded.VpnKey, false),
    PASSWORD_AND_KEY_FILE("主密码 + 密钥文件", Icons.Rounded.Key, true),
    DEVICE_KEY("设备密钥", Icons.Rounded.Smartphone, false),
}

private data class KeePassSpecItem(
    val label: String,
    val value: String,
)

private val KeePassEncryptionSpecs = listOf(
    KeePassSpecItem("KDBX 版本", "KDBX 4.x"),
    KeePassSpecItem("加密算法", "AES-256"),
    KeePassSpecItem("密钥派生函数", "Argon2id"),
)

private val KeePassKdfSpecs = listOf(
    KeePassSpecItem("转换轮次 / 迭代次数", "8"),
    KeePassSpecItem("内存", "32 MiB"),
    KeePassSpecItem("并行度", "2"),
)

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalComposeUiApi::class,
)
@Composable
fun VaultFormMotionScreen(
    options: VaultFormMotionOptions,
    onBack: () -> Unit,
) {
    val motionEnabled = rememberVaultFormMotionEnabled(options.reduceMotion)
    val haptics = rememberVaultFormHaptics(options.hapticsEnabled)
    val timeScale = options.animationScale
        .takeIf { it.isFinite() && it > 0f }
        ?: VaultFormMotionOptions.DEFAULT_ANIMATION_SCALE

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollState = rememberScrollState()

    val isKeePass = options.formKind == VaultFormKind.KEEPASS
    val pageTitle = if (isKeePass) "创建 KeePass 数据库" else "创建 MDBX Vault"
    val submitLabel = if (isKeePass) "创建数据库" else "创建 Vault"

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true }
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = motionPageBackgroundColor(),
        topBar = {
            MotionTopAppBar(
                title = { Text(pageTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    MotionTonalIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        motionEnabled = motionEnabled,
                        onClick = onBack,
                        modifier = Modifier.testTag(VaultFormTestTags.BACK),
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            Surface(
                color = motionPageBackgroundColor(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Button(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag(VaultFormTestTags.SUBMIT),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = submitLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag(VaultFormTestTags.FORM_SCROLL)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isKeePass) {
                KeePassCreateFormBody(
                    initialExpanded = options.initialExpanded,
                    motionEnabled = motionEnabled,
                    timeScale = timeScale,
                )
            } else {
                MdbxCreateFormBody(
                    initialExpanded = options.initialExpanded,
                    motionEnabled = motionEnabled,
                    haptics = haptics,
                    timeScale = timeScale,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KeePassCreateFormBody(
    initialExpanded: Boolean,
    motionEnabled: Boolean,
    timeScale: Float,
) {
    var databaseName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var useKeyFile by remember { mutableStateOf(false) }
    var advancedExpanded by remember(initialExpanded) { mutableStateOf(initialExpanded) }

    val passwordMismatch = confirmPassword.isNotEmpty() && confirmPassword != password
    val colors = MaterialTheme.colorScheme

    // 1. 基本信息卡
    MotionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            VaultFormFilledTextField(
                value = databaseName,
                onValueChange = { databaseName = it },
                label = "数据库名称",
                leadingIcon = Icons.Rounded.Description,
            )
            VaultFormFilledTextField(
                value = password,
                onValueChange = { password = it },
                label = "数据库密码",
                leadingIcon = Icons.Rounded.Lock,
                trailingIcon = {
                    PasswordVisibilityButton(
                        visible = showPassword,
                        onToggle = { showPassword = !showPassword },
                    )
                },
                visualTransformation = if (showPassword) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            VaultFormFilledTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                label = "确认密码",
                leadingIcon = Icons.Rounded.Lock,
                trailingIcon = {
                    PasswordVisibilityButton(
                        visible = showConfirmPassword,
                        onToggle = { showConfirmPassword = !showConfirmPassword },
                    )
                },
                isError = passwordMismatch,
                supportingText = if (passwordMismatch) "两次输入的密码不一致" else null,
                visualTransformation = if (showConfirmPassword) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
        }
    }

    Text("安全选项", style = MaterialTheme.typography.labelLarge)
    // 2. 安全选项卡（使用密钥文件）
    MotionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = motionInnerTileColor(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .toggleable(
                            value = useKeyFile,
                            role = Role.Switch,
                            onValueChange = { useKeyFile = it },
                        )
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VpnKey,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "使用密钥文件",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = useKeyFile,
                        onCheckedChange = null,
                    )
                }
            }
            VaultFormAnimatedReveal(
                visible = useKeyFile,
                motionEnabled = motionEnabled,
                timeScale = timeScale,
            ) {
                DisplayRowTile(
                    icon = Icons.Rounded.Key,
                    label = "密钥文件",
                    value = "未选择",
                    shape = RoundedCornerShape(16.dp),
                    containerColor = colors.surfaceContainerHigh,
                )
            }
        }
    }

    // 3. 高级加密选项折叠板
    VaultFormExpandableSection(
        title = "高级加密选项",
        subtitle = "KDBX 4.x · AES-256 · Argon2id",
        icon = Icons.Rounded.Tune,
        expanded = advancedExpanded,
        onToggle = { advancedExpanded = !advancedExpanded },
        motionEnabled = motionEnabled,
        timeScale = timeScale,
        toggleTag = VaultFormTestTags.ADVANCED_TOGGLE,
        bodyTag = VaultFormTestTags.ADVANCED_BODY,
    ) { clock ->
        KeePassSpecGroup(
            specs = KeePassEncryptionSpecs,
            clock = clock,
            baseStage = 0,
        )
        KeePassSpecGroup(
            specs = KeePassKdfSpecs,
            clock = clock,
            baseStage = 2,
        )
    }

    Text("存储位置", style = MaterialTheme.typography.labelLarge)
    // 4. 存储位置卡
    MotionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DisplayRowTile(
                icon = Icons.Rounded.FolderOpen,
                label = "应用内部存储",
                value = "本地",
                shape = RoundedCornerShape(16.dp),
                containerColor = motionInnerTileColor(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MdbxCreateFormBody(
    initialExpanded: Boolean,
    motionEnabled: Boolean,
    haptics: VaultFormHaptics,
    timeScale: Float,
) {
    var tigaMode by remember { mutableStateOf(PreviewTigaMode.MULTI) }
    var vaultName by remember { mutableStateOf("") }
    var masterPassword by remember { mutableStateOf("") }
    var confirmMasterPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var unlockMethod by remember { mutableStateOf(PreviewMdbxUnlockMethod.MASTER_PASSWORD) }
    var unlockExpanded by remember(initialExpanded) { mutableStateOf(initialExpanded) }

    val passwordMismatch = unlockMethod.requiresPassword &&
        confirmMasterPassword.isNotEmpty() &&
        confirmMasterPassword != masterPassword
    val colors = MaterialTheme.colorScheme

    // 1. Tiga 三档安全模式选择器
    VaultTigaModeSelector(
        selectedMode = tigaMode,
        onModeChange = { tigaMode = it },
        motionEnabled = motionEnabled,
        haptics = haptics,
        timeScale = timeScale,
    )

    Text("存储位置", style = MaterialTheme.typography.labelLarge)
    // 2. 存储位置卡
    MotionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DisplayRowTile(
                icon = Icons.Rounded.Storage,
                label = "保存到指定本地文件夹",
                value = null,
                shape = RoundedCornerShape(16.dp),
                containerColor = motionInnerTileColor(),
            )
        }
    }

    Text("Vault 设置", style = MaterialTheme.typography.labelLarge)
    // 3. Vault 设置卡（名称 / 主密码 / 确认主密码 + 嵌入「解锁方式」折叠面板）
    MotionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            VaultFormFilledTextField(
                value = vaultName,
                onValueChange = { vaultName = it },
                label = "名称",
                leadingIcon = Icons.Rounded.Description,
            )
            VaultFormFilledTextField(
                value = masterPassword,
                onValueChange = { masterPassword = it },
                label = "主密码",
                enabled = unlockMethod.requiresPassword,
                leadingIcon = Icons.Rounded.Lock,
                trailingIcon = {
                    PasswordVisibilityButton(
                        visible = showPassword,
                        enabled = unlockMethod.requiresPassword,
                        onToggle = { showPassword = !showPassword },
                    )
                },
                visualTransformation = if (showPassword) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            VaultFormFilledTextField(
                value = confirmMasterPassword,
                onValueChange = { confirmMasterPassword = it },
                label = "确认主密码",
                enabled = unlockMethod.requiresPassword,
                leadingIcon = Icons.Rounded.Lock,
                trailingIcon = {
                    PasswordVisibilityButton(
                        visible = showConfirmPassword,
                        enabled = unlockMethod.requiresPassword,
                        onToggle = { showConfirmPassword = !showConfirmPassword },
                    )
                },
                isError = passwordMismatch,
                supportingText = if (passwordMismatch) "两次输入的主密码不一致" else null,
                visualTransformation = if (showConfirmPassword) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )

            VaultFormExpandableSection(
                title = "解锁方式",
                subtitle = unlockMethod.label,
                icon = unlockMethod.icon,
                expanded = unlockExpanded,
                onToggle = { unlockExpanded = !unlockExpanded },
                motionEnabled = motionEnabled,
                timeScale = timeScale,
                toggleTag = VaultFormTestTags.UNLOCK_TOGGLE,
                bodyTag = VaultFormTestTags.UNLOCK_BODY,
                embedded = true,
            ) { clock ->
                val methods = PreviewMdbxUnlockMethod.entries
                methods.forEachIndexed { index, method ->
                    UnlockMethodOptionRow(
                        method = method,
                        selected = method == unlockMethod,
                        radii = MotionCornerRadii.vertical(
                            first = index == 0,
                            last = index == methods.lastIndex,
                            outer = 16.dp,
                            inner = 6.dp,
                        ),
                        motionEnabled = motionEnabled,
                        timeScale = timeScale,
                        onSelect = { unlockMethod = method },
                        modifier = Modifier.databaseCardActionEntrance(clock, stage = index),
                    )
                }
            }
        }
    }
}

@Composable
private fun PasswordVisibilityButton(
    visible: Boolean,
    onToggle: () -> Unit,
    enabled: Boolean = true,
) {
    IconButton(
        onClick = onToggle,
        enabled = enabled,
    ) {
        Icon(
            imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
            contentDescription = if (visible) "隐藏密码" else "显示密码",
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DisplayRowTile(
    icon: ImageVector?,
    label: String,
    value: String?,
    shape: Shape,
    containerColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        contentColor = colors.onSurface,
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                )
            }
            if (value != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceContainerHighest.copy(alpha = 0.7f),
                    contentColor = colors.onSurfaceVariant,
                ) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun KeePassSpecGroup(
    specs: List<KeePassSpecItem>,
    clock: DatabaseCardExpansionClock,
    baseStage: Int,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        specs.forEachIndexed { index, spec ->
            val radii = MotionCornerRadii.vertical(
                first = index == 0,
                last = index == specs.lastIndex,
                outer = 16.dp,
                inner = 6.dp,
            )
            DisplayRowTile(
                icon = null,
                label = spec.label,
                value = spec.value,
                shape = RoundedCornerShape(
                    topStart = radii.topStart,
                    topEnd = radii.topEnd,
                    bottomEnd = radii.bottomEnd,
                    bottomStart = radii.bottomStart,
                ),
                containerColor = motionInnerTileColor(),
                modifier = Modifier.databaseCardActionEntrance(clock, stage = baseStage + index),
            )
        }
    }
}

@Composable
private fun UnlockMethodOptionRow(
    method: PreviewMdbxUnlockMethod,
    selected: Boolean,
    radii: MotionCornerRadii,
    motionEnabled: Boolean,
    timeScale: Float,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val colorSpec = scaledEffectsColorSpec(motionEnabled = motionEnabled, timeScale = timeScale)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val shape = rememberScaledInteractiveShape(
        radii = if (selected) MotionCornerRadii.uniform(16.dp) else radii,
        pressed = pressed,
        motionEnabled = motionEnabled,
        timeScale = timeScale,
        pressedRadius = 11.dp,
    )
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
        animationSpec = colorSpec,
        label = "unlockOptionBg_${method.name}",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurface,
        animationSpec = colorSpec,
        label = "unlockOptionFg_${method.name}",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = bg,
        contentColor = fg,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    interactionSource = interactionSource,
                    indication = ripple(color = colors.primary),
                    onClick = onSelect,
                )
                .heightIn(min = 52.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = method.icon,
                contentDescription = null,
                tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = method.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = fg,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Surface(
                    shape = CircleShape,
                    color = colors.primary,
                    contentColor = colors.onPrimary,
                    modifier = Modifier.size(24.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}
