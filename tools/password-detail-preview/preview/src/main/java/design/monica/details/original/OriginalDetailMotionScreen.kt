package design.monica.details.original

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import design.monica.details.components.AtelierExpandableSecretSlot
import design.monica.details.components.AtelierSingleLineMaskText
import design.monica.details.components.PreviewActionStrip
import design.monica.details.components.PreviewActionStripItem
import design.monica.details.components.atelierMotionEnabled
import design.monica.details.components.rememberAtelierSecretMotion
import design.monica.details.fieldmenu.DemoInlineTotpCard
import design.monica.details.fieldmenu.DemoMenuKind
import design.monica.details.fieldmenu.DemoMenuOverlay
import design.monica.details.fieldmenu.FieldMenuDemoOverlay
import design.monica.details.fieldmenu.FieldMenuDemoState
import design.monica.details.fieldmenu.TouchFieldMenu
import design.monica.details.fieldmenu.demoMenuGroups
import design.monica.details.fieldmenu.touchFieldMenuTrigger

private const val PREVIEW_SITE_TITLE = "github.com"
private const val PREVIEW_SITE_URL = "https://github.com"
private const val PREVIEW_PRIMARY_USERNAME = "review@example.com"
private const val PREVIEW_SECONDARY_USERNAME = "release-bot@example.com"
private const val MAX_SYNTHETIC_SECRET_LENGTH = 256

@Immutable
private data class OriginalAccountFixture(
    val index: Int,
    val sectionTitle: String,
    val username: String,
    val password: String,
)

@Immutable
private data class StrengthDisplay(
    val label: String,
    val color: Color,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OriginalDetailMotionScreen(
    secretLength: Int = 96,
    multiAccount: Boolean = false,
    reduceMotion: Boolean = false,
    onBack: () -> Unit,
    fieldMenuPreview: Boolean = false,
    fieldMenuHaptics: Boolean = true,
) {
    val resolvedLength = secretLength.coerceIn(1, MAX_SYNTHETIC_SECRET_LENGTH)
    val motionEnabled = atelierMotionEnabled(reduceMotion)
    var isFavorite by remember { mutableStateOf(false) }
    val fieldMenus = remember(fieldMenuPreview, fieldMenuHaptics) {
        if (fieldMenuPreview) FieldMenuDemoState(fieldMenuHaptics) else null
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, fieldMenus) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) fieldMenus?.clear()
        }
        if (fieldMenus != null) lifecycle.addObserver(observer)
        onDispose {
            if (fieldMenus != null) lifecycle.removeObserver(observer)
        }
    }
    fieldMenus?.let { state ->
        val feedback = state.feedback
        LaunchedEffect(feedback) {
            if (feedback != null) {
                state.snackbar.showSnackbar("预览选择：${feedback.label}")
                if (state.feedback == feedback) state.feedback = null
            }
        }
    }

    val accounts = remember(resolvedLength, multiAccount) {
        buildList {
            add(
                OriginalAccountFixture(
                    index = 0,
                    sectionTitle = if (multiAccount) "账号密码 1" else "账号密码",
                    username = PREVIEW_PRIMARY_USERNAME,
                    password = synthesizePreviewSecret(resolvedLength, salt = 0),
                ),
            )
            if (multiAccount) {
                add(
                    OriginalAccountFixture(
                        index = 1,
                        sectionTitle = "账号密码 2",
                        username = PREVIEW_SECONDARY_USERNAME,
                        password = synthesizePreviewSecret(resolvedLength, salt = 3),
                    ),
                )
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true },
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = {
            if (fieldMenus != null) {
                SnackbarHost(fieldMenus.snackbar, Modifier.testTag("field_menu_preview_feedback"))
            }
        },
        topBar = {
            TopAppBar(
                title = { Text(PREVIEW_SITE_TITLE) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                        )
                    }
                },
                actions = {},
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        floatingActionButton = {
            PreviewActionStrip(
                actions = listOf(
                    PreviewActionStripItem(
                        icon = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "收藏",
                        onClick = { isFavorite = !isFavorite },
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary else null,
                    ),
                    PreviewActionStripItem(
                        icon = Icons.Filled.Edit,
                        contentDescription = "编辑",
                        onClick = {},
                    ),
                    PreviewActionStripItem(
                        icon = Icons.Default.Archive,
                        contentDescription = "归档",
                        onClick = {},
                    ),
                    PreviewActionStripItem(
                        icon = Icons.Filled.Delete,
                        contentDescription = "删除",
                        onClick = {},
                        tint = MaterialTheme.colorScheme.error,
                    ),
                ),
                modifier = Modifier.testTag("original_actions"),
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .testTag("original_detail_scroll"),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                OriginalHeaderSection(
                    title = PREVIEW_SITE_TITLE,
                    website = PREVIEW_SITE_URL,
                )
            }

            accounts.forEach { account ->
                item(key = "credential_group_${account.index}") {
                    OriginalCredentialGroupSection(
                        account = account,
                        motionEnabled = motionEnabled,
                        fieldMenus = fieldMenus,
                        reduceMotion = reduceMotion,
                        showTotp = fieldMenus != null && account.index == accounts.lastIndex,
                    )
                }
            }

            item(key = "websites") {
                OriginalWebsiteSection(website = PREVIEW_SITE_URL)
            }

            item(key = "bound_note") {
                OriginalBoundNoteCard()
            }

            item(key = "security_analysis") {
                OriginalSecurityAnalysisSection()
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }
    if (fieldMenus != null) FieldMenuDemoOverlay(fieldMenus, reduceMotion)
}

@Composable
private fun OriginalHeaderSection(
    title: String,
    website: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Box(modifier = Modifier.padding(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .padding(2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = website,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OriginalCredentialGroupSection(
    account: OriginalAccountFixture,
    motionEnabled: Boolean,
    fieldMenus: FieldMenuDemoState?,
    reduceMotion: Boolean,
    showTotp: Boolean,
) {
    val index = account.index
    var revealed by remember(index, account.password) { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, account, fieldMenus) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) revealed = false
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            fieldMenus?.dropOwner(index)
        }
    }
    val stateKey = "original_secret_${index}_${account.password.length}"
    val motion = rememberAtelierSecretMotion(
        expanded = revealed,
        motionEnabled = motionEnabled,
        stateKey = stateKey,
    )
    val strength = rememberStrengthDisplay(account.password)
    val count = if (showTotp) 3 else 2

    OriginalDetailSectionLayout(title = account.sectionTitle) {
        OriginalDetailGroupItem(
            index = 0,
            count = count,
            compact = true,
            modifier = Modifier.testTag("original_account_$index"),
            interaction = fieldTrigger(fieldMenus, index, DemoMenuKind.USERNAME),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.AlternateEmail,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "用户名",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = account.username,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(onClick = {}) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "复制",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        OriginalDetailGroupItem(
            index = 1,
            count = count,
            compact = true,
            modifier = Modifier.testTag("original_password_$index"),
            interaction = fieldTrigger(fieldMenus, index, DemoMenuKind.PASSWORD),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Default.Key,
                        contentDescription = null,
                        modifier = Modifier.padding(top = 12.dp).size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "密码",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        AtelierExpandableSecretSlot(
                            revealed = revealed,
                            motion = motion,
                            stateKey = stateKey,
                            collapsedContent = {
                                AtelierSingleLineMaskText(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.Medium,
                                        textDirection = TextDirection.Ltr,
                                    ),
                                    testTagValue = "original_secret_$index",
                                )
                            },
                            expandedContent = {
                                Text(
                                    text = account.password,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = FontFamily.Monospace,
                                        textDirection = TextDirection.Ltr,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("original_secret_$index"),
                                )
                            },
                        )
                    }
                    IconButton(
                        onClick = { revealed = !revealed },
                        modifier = Modifier.testTag("original_eye_$index"),
                    ) {
                        Icon(
                            imageVector = if (revealed) {
                                Icons.Filled.VisibilityOff
                            } else {
                                Icons.Filled.Visibility
                            },
                            contentDescription = if (revealed) "隐藏" else "显示",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = {}) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "复制",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        Surface(
                            modifier = Modifier.testTag("original_strength_$index"),
                            shape = RoundedCornerShape(8.dp),
                            color = strength.color.copy(alpha = 0.16f),
                            contentColor = strength.color,
                        ) {
                            Text(
                                text = strength.label,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
        if (showTotp && fieldMenus != null) {
            OriginalDetailGroupItem(
                index = 2,
                count = count,
                compact = true,
                modifier = Modifier.testTag("field_menu_totp"),
                interaction = fieldTrigger(fieldMenus, index, DemoMenuKind.TOTP),
            ) {
                DemoInlineTotpCard(index, fieldMenus)
            }
        }
    }
    if (fieldMenus != null) {
        val menu = fieldMenus.request?.takeIf { it.owner == index }
        if (menu != null) {
            TouchFieldMenu(
                anchor = menu.anchor,
                title = menu.kind.title,
                groups = demoMenuGroups(menu.kind, revealed),
                reduceMotion = reduceMotion,
                onDismiss = { fieldMenus.close(menu) },
                onAction = { item ->
                    when (item.id) {
                        "visibility" -> revealed = !revealed
                        "large", "qr" -> {
                            val username = menu.kind == DemoMenuKind.USERNAME
                            fieldMenus.overlay = DemoMenuOverlay(
                                if (username) "用户名" else "密码",
                                if (username) account.username else account.password,
                                codeSheet = item.id == "qr",
                            )
                        }
                        else -> fieldMenus.feedback = item
                    }
                },
            )
        }
    }
}

@Composable
private fun fieldTrigger(state: FieldMenuDemoState?, owner: Int, kind: DemoMenuKind): Modifier =
    if (state == null) Modifier else Modifier.touchFieldMenuTrigger(
        label = kind.title,
        hapticsEnabled = state.hapticsEnabled,
        allowLongPress = kind == DemoMenuKind.TOTP,
        onOpen = { state.open(owner, kind, it) },
    )

@Composable
private fun OriginalWebsiteSection(
    website: String,
) {
    OriginalDetailSectionLayout(title = "网站/网址") {
        Surface(
            onClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .testTag("original_website"),
            shape = originalEntryGroupShape(index = 0, count = 1),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            ListItem(
                headlineContent = {
                    Text(
                        text = website,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

@Composable
private fun OriginalBoundNoteCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "关联笔记",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = "暂未绑定笔记。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(onClick = {}) {
                Text("绑定笔记")
            }
        }
    }
}

@Composable
private fun OriginalSecurityAnalysisSection() {
    val colorScheme = MaterialTheme.colorScheme
    OriginalDetailSectionLayout(title = "安全分析") {
        OriginalDetailGroupItem(index = 0, count = 2, compact = false) {
            OriginalSecurityStatusRow(
                icon = Icons.Default.Key,
                label = "通行密钥",
                value = "可用通行密钥",
                color = colorScheme.tertiary,
            )
        }
        OriginalDetailGroupItem(index = 1, count = 2, compact = false) {
            OriginalSecurityStatusRow(
                icon = Icons.Default.Lock,
                label = "2FA",
                value = "未启用2FA",
                color = colorScheme.error,
            )
        }
    }
}

@Composable
private fun OriginalSecurityStatusRow(
    icon: ImageVector,
    label: String,
    value: String,
    color: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = color,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun OriginalDetailSectionLayout(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content,
        )
    }
}

@Composable
private fun OriginalDetailGroupItem(
    index: Int,
    count: Int,
    compact: Boolean,
    modifier: Modifier = Modifier,
    interaction: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = originalEntryGroupShape(index, count),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = interaction.padding(
                horizontal = 16.dp,
                vertical = if (compact) 10.dp else 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

private fun originalEntryGroupShape(index: Int, count: Int) = RoundedCornerShape(
    topStart = if (index == 0) 24.dp else 4.dp,
    topEnd = if (index == 0) 24.dp else 4.dp,
    bottomStart = if (index == count - 1) 24.dp else 4.dp,
    bottomEnd = if (index == count - 1) 24.dp else 4.dp,
)

@Composable
private fun rememberStrengthDisplay(password: String): StrengthDisplay {
    val colorScheme = MaterialTheme.colorScheme
    return when {
        password.length < 8 -> StrengthDisplay("弱", colorScheme.error)
        password.length < 12 -> StrengthDisplay("一般", colorScheme.tertiary)
        password.length < 16 -> StrengthDisplay("强", colorScheme.secondary)
        else -> StrengthDisplay("非常强", colorScheme.primary)
    }
}

private fun synthesizePreviewSecret(length: Int, salt: Int = 0): String {
    val clamped = length.coerceIn(1, MAX_SYNTHETIC_SECRET_LENGTH)
    val blocks = listOf(
        "K9#mV2!q",
        "L8x@Rp4\$",
        "Tn7wB3%c",
        "H6^fJ5&d",
        "Z0*eW1+g",
        "Y4~uM9?s",
        "Q2=nC7-v",
        "A5!kD8#p",
        "E3@rF6\$h",
        "G9%tN2^j",
        "U7&bX4*w",
        "P1+yS5~z",
        "M8?cV3=k",
        "R6-qL9!n",
        "W2#fT4@m",
        "D5\$hK7%r",
    )
    val start = ((salt % blocks.size) + blocks.size) % blocks.size
    return buildString(clamped) {
        var blockIdx = 0
        while (this.length < clamped) {
            val block = blocks[(start + blockIdx) % blocks.size]
            val remain = clamped - this.length
            if (remain >= block.length) {
                append(block)
            } else {
                append(block, 0, remain)
            }
            blockIdx++
        }
    }
}
