package design.monica.details.chooser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.sheetlab.SheetLabActivity
import design.monica.details.timeline.TimelinePreviewActivity
import design.monica.details.components.scenarioIcon
import design.monica.details.expansion.DatabaseExpansionKind
import design.monica.details.model.AtelierRefinement
import design.monica.details.model.DesignVariant
import design.monica.details.model.ScenarioId
import design.monica.details.motion.CreateMotionVariant
import design.monica.details.moveconfirm.MoveConfirmOperation
import design.monica.details.theme.colorSchemeFor
import design.monica.details.vaultmotion.VaultFormKind

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun ReviewChooserScreen(
    onOpenOriginalDetail: () -> Unit,
    onOpenFieldMenu: () -> Unit,
    onOpenVaultForm: (VaultFormKind) -> Unit,
    selectedScenario: ScenarioId,
    onSelectScenario: (ScenarioId) -> Unit,
    darkTheme: Boolean,
    onToggleDark: (Boolean) -> Unit,
    fontScale: Float,
    onSelectFontScale: (Float) -> Unit,
    rtl: Boolean,
    onToggleRtl: (Boolean) -> Unit,
    reduceMotion: Boolean,
    onToggleReduceMotion: (Boolean) -> Unit,
    secretLength: Int,
    onSelectSecretLength: (Int) -> Unit,
    onOpenCodeSheet: () -> Unit,
    onOpenTransferConfirm: (MoveConfirmOperation) -> Unit,
    onOpenSettingsDesign: (plusActivated: Boolean) -> Unit,
    onOpenDatabaseExpansion: (DatabaseExpansionKind) -> Unit,
    onOpenCreateMotion: (CreateMotionVariant) -> Unit,
    onOpenVariant: (DesignVariant) -> Unit,
    onOpenAtelierRefinement: (AtelierRefinement) -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text("密码详情页设计方案")
                        Text(
                            text = "Material 3 Expressive · 4 套方向 × 8 类场景",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .semantics { testTagsAsResourceId = true },
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item("original_detail_motion") {
                Surface(
                    onClick = onOpenOriginalDetail,
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().testTag("open_original_detail_motion"),
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("原版详情 · 密码展开动效", style = MaterialTheme.typography.titleMedium)
                        Text("保留原版布局，仅让密码显隐平滑展开与收起。", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item("autofill_rules") {
                val context = LocalContext.current
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val pages = design.monica.details.sheetlab.rulePages
                    pages.forEachIndexed { index, page ->
                        Surface(
                            onClick = {
                                context.startActivity(android.content.Intent(context, SheetLabActivity::class.java)
                                    .putExtra("view", page.id).putExtra("dark", darkTheme)
                                    .putExtra("fontScale", fontScale).putExtra("reduceMotion", reduceMotion)
                                    .putExtra("lang", if (rtl) "ar" else "zh"))
                            },
                            shape = design.monica.details.sheetlab.groupShape(index == 0, index == pages.lastIndex),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(page.icon, null)
                                Text(stringResource(page.label), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
            val destinations = listOf("cards", "history", "steam-confirm", "steam-inventory", "steam-market", "wallet-style", "folder-motion")
            items(destinations.size, key = { destinations[it] }) { index ->
                val route = destinations[index]
                val label = listOf(R.string.pc_preview, R.string.hist_title, R.string.sm_confirm, R.string.sm_inventory, R.string.sm_market, R.string.ws_title, R.string.fm_name)[index]
                val context = LocalContext.current
                Surface(
                    onClick = {
                        context.startActivity(android.content.Intent(context, SheetLabActivity::class.java)
                            .putExtra("view", route)
                            .putExtra("dark", darkTheme).putExtra("fontScale", fontScale)
                            .putExtra("reduceMotion", reduceMotion).putExtra("lang", if (rtl) "ar" else "zh"))
                    },
                    shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().testTag(if (index < 2) "open_password_$route" else "open_$route"),
                ) {
                    Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (route == "folder-motion") Icons.Rounded.Folder else if (route == "wallet-style") Icons.Rounded.Layers else if (index >= 2) takagi.ru.monica.ui.main.navigation.SteamDockIcon else if (index == 0) Icons.Rounded.Password else Icons.Rounded.History, contentDescription = null)
                        Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            item("timeline") {
                val context = LocalContext.current
                Surface(
                    onClick = {
                        context.startActivity(android.content.Intent(context, TimelinePreviewActivity::class.java)
                            .putExtra("view", "calendar")
                            .putExtra("dark", darkTheme).putExtra("fontScale", fontScale)
                            .putExtra("reduceMotion", reduceMotion).putExtra("lang", if (rtl) "ar" else "zh"))
                    },
                    shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().testTag("open_timeline"),
                ) {
                    Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                        Text(stringResource(R.string.tl_preview), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            item("field_menu") {
                Surface(
                    onClick = onOpenFieldMenu,
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().testTag("open_field_menu_demo"),
                ) {
                    Row(
                        Modifier.padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = null)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("密码 / TOTP · 触点菜单", style = MaterialTheme.typography.titleMedium)
                            Text("点密码或验证码，比较共用菜单的触摸反馈与进场动效。", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            items(VaultFormKind.entries, key = { "vault-form-${it.key}" }) { kind ->
                Surface(
                    onClick = { onOpenVaultForm(kind) },
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().testTag("open_vault_form_${kind.key}"),
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(kind.chooserTitleZh, style = MaterialTheme.typography.titleMedium)
                        Text(kind.chooserTaglineZh, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            // Scenario selector
            item("scenarios") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("选择预览场景", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ScenarioId.entries.forEach { scenario ->
                                FilterChip(
                                    selected = selectedScenario == scenario,
                                    onClick = { onSelectScenario(scenario) },
                                    label = { Text(scenario.shortLabelZh) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = scenarioIcon(scenario),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Display environment switches
            item("env_controls") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("环境参数", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = darkTheme,
                                onClick = { onToggleDark(!darkTheme) },
                                label = { Text(if (darkTheme) "深色模式" else "浅色模式") },
                                leadingIcon = {
                                    Icon(
                                        if (darkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                        null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                            listOf(1.0f to "1.0x", 1.3f to "1.3x", 1.5f to "1.5x").forEach { (scale, label) ->
                                FilterChip(
                                    selected = kotlin.math.abs(fontScale - scale) < 0.05f,
                                    onClick = { onSelectFontScale(scale) },
                                    label = { Text("字号 $label") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.TextFields, null, modifier = Modifier.size(16.dp))
                                    },
                                )
                            }
                            FilterChip(
                                selected = rtl,
                                onClick = { onToggleRtl(!rtl) },
                                label = { Text("RTL 布局") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.SwapHoriz, null, modifier = Modifier.size(16.dp))
                                },
                            )
                            FilterChip(
                                selected = reduceMotion,
                                onClick = { onToggleReduceMotion(!reduceMotion) },
                                label = { Text("减少动画") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Animation, null, modifier = Modifier.size(16.dp))
                                },
                            )
                            listOf(0 to "原长度", 8 to "8 位", 32 to "32 位", 128 to "128 位").forEach { (len, label) ->
                                FilterChip(
                                    selected = secretLength == len,
                                    onClick = { onSelectSecretLength(len) },
                                    label = { Text("密码 $label") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Password, null, modifier = Modifier.size(16.dp))
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // QR / Code 128 bottom sheet preview
            item("code_sheet_title") {
                Text(
                    text = "二维码 / 条形码查看弹窗（Material 3 Expressive）",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            item("code_sheet_entry") {
                val codeScheme = colorSchemeFor(DesignVariant.ATELIER_CAPSULE, darkTheme)
                Surface(
                    onClick = onOpenCodeSheet,
                    shape = RoundedCornerShape(24.dp),
                    color = codeScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chooser_code_sheet"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            shape = MaterialShapes.Clover4Leaf.toShape(),
                            color = codeScheme.primaryContainer,
                            contentColor = codeScheme.onPrimaryContainer,
                            modifier = Modifier.size(52.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "密码详情二维码与条形码弹窗",
                                style = MaterialTheme.typography.titleMedium,
                                color = codeScheme.onSurface,
                            )
                            Text(
                                text = "底部锚定平滑伸缩 · 真实 ZXing 矩阵 · 4 类场景",
                                style = MaterialTheme.typography.labelMedium,
                                color = codeScheme.primary,
                            )
                            Text(
                                text = "无嵌套纸面与 M3E 连通切换，QR 正方形与 Code 128 横条单驱动平滑过渡，保留掩码值菜单与保存回调。",
                                style = MaterialTheme.typography.bodySmall,
                                color = codeScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = codeScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Cross-vault transfer confirmation reviews
            item("move_confirm_title") {
                Text(
                    text = "跨库移动与复制 · 操作前确认",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            items(MoveConfirmOperation.entries, key = { "transfer_confirm_${it.name}" }) { operation ->
                val isCopy = operation == MoveConfirmOperation.COPY
                val moveScheme = colorSchemeFor(DesignVariant.ATELIER_CAPSULE, darkTheme)
                Surface(
                    onClick = { onOpenTransferConfirm(operation) },
                    shape = RoundedCornerShape(24.dp),
                    color = moveScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(if (isCopy) "chooser_copy_confirm" else "chooser_move_confirm"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            shape = MaterialShapes.Clover4Leaf.toShape(),
                            color = moveScheme.primaryContainer,
                            contentColor = moveScheme.onPrimaryContainer,
                            modifier = Modifier.size(52.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isCopy) Icons.Rounded.ContentCopy else Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (isCopy) "复制前确认" else "移动前确认",
                                style = MaterialTheme.typography.titleMedium,
                                color = moveScheme.onSurface,
                            )
                            Text(
                                text = "保留为兼容数据（设计提案）",
                                style = MaterialTheme.typography.labelMedium,
                                color = moveScheme.primary,
                            )
                            Text(
                                text = if (isCopy) {
                                    "来源条目始终保留；确认前可查看哪些内容需要兼容保存。"
                                } else {
                                    "确认前可查看受影响内容，并选择是否保留为兼容数据。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = moveScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = moveScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Redesigned Settings Home & Search previews (borderless M3E tonal cards)
            item("settings_design_title") {
                Text(
                    text = "设置主页与搜索重设计（2 种 Plus 状态）",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            item("settings_design_entries") {
                val settingsScheme = colorSchemeFor(DesignVariant.ATELIER_CAPSULE, darkTheme)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = { onOpenSettingsDesign(false) },
                        shape = RoundedCornerShape(24.dp),
                        color = settingsScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chooser_settings_plus_inactive"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Surface(
                                shape = MaterialShapes.Cookie7Sided.toShape(),
                                color = settingsScheme.primary,
                                contentColor = settingsScheme.onPrimary,
                                modifier = Modifier.size(52.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "设置主页与搜索 · 未激活 Plus",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = settingsScheme.onSurface,
                                )
                                Text(
                                    text = "顶部仅显示 Monica Plus 卡 · 隐藏安全分析入口",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = settingsScheme.primary,
                                )
                                Text(
                                    text = "右下搜索 FAB 连续展开为高斯模糊底部搜索框，搜索不露出未激活的安全分析入口，普通安全设置照常可见可搜。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = settingsScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = settingsScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Surface(
                        onClick = { onOpenSettingsDesign(true) },
                        shape = RoundedCornerShape(24.dp),
                        color = settingsScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chooser_settings_plus_active"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Surface(
                                shape = MaterialShapes.Sunny.toShape(),
                                color = settingsScheme.primaryContainer,
                                contentColor = settingsScheme.primary,
                                modifier = Modifier.size(52.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "设置主页与搜索 · 已激活 Plus",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = settingsScheme.onSurface,
                                )
                                Text(
                                    text = "顶部 Plus 卡替换为安全分析入口 · 搜索结果分组高亮",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = settingsScheme.primary,
                                )
                                Text(
                                    text = "已激活状态下安全分析卡片占据顶部位置，搜索可命中安全分析与 Plus 专属项，按原分类呈现结果并弱化路径。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = settingsScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = settingsScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Database card expansion motion preview (MDBX default + KeePass shared language)
            item("db_expansion_title") {
                Text(
                    text = "数据库卡片展开 / 收起动效（Bitwarden 同款时钟）",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            items(DatabaseExpansionKind.entries, key = { "db_expansion_${it.key}" }) { kind ->
                val expansionScheme = colorSchemeFor(DesignVariant.ATELIER_CAPSULE, darkTheme)
                val badgeShape = when (kind) {
                    DatabaseExpansionKind.MDBX -> MaterialShapes.Sunny.toShape()
                    DatabaseExpansionKind.KEEPASS -> MaterialShapes.Cookie9Sided.toShape()
                }
                Surface(
                    onClick = { onOpenDatabaseExpansion(kind) },
                    shape = RoundedCornerShape(24.dp),
                    color = expansionScheme.surfaceContainerLow,
                    border = BorderStroke(1.2.dp, expansionScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            shape = badgeShape,
                            color = expansionScheme.primaryContainer,
                            contentColor = expansionScheme.onPrimaryContainer,
                            modifier = Modifier.size(52.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (kind == DatabaseExpansionKind.MDBX) "MD" else "KP",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = kind.chooserNameZh,
                                style = MaterialTheme.typography.titleMedium,
                                color = expansionScheme.onSurface,
                            )
                            Text(
                                text = kind.chooserTaglineZh,
                                style = MaterialTheme.typography.labelMedium,
                                color = expansionScheme.primary,
                            )
                            Text(
                                text = kind.chooserSummaryZh,
                                style = MaterialTheme.typography.bodySmall,
                                color = expansionScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = expansionScheme.primary,
                        )
                    }
                }
            }

            // Selected KeePass transition and the archived alternative.
            item("create_motion_title") {
                Text(
                    text = "新建 KeePass 页面过渡 · 已选升幕展页",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            items(CreateMotionVariant.entries, key = { "create_motion_${it.index}" }) { motionVariant ->
                val motionScheme = colorSchemeFor(DesignVariant.ATELIER_CAPSULE, darkTheme)
                val isSelected = motionVariant == CreateMotionVariant.selected
                val badgeShape = when (motionVariant) {
                    CreateMotionVariant.RISING_SHEET -> MaterialShapes.Clover4Leaf.toShape()
                    CreateMotionVariant.SHARED_AXIS -> MaterialShapes.Cookie6Sided.toShape()
                }
                Surface(
                    onClick = { onOpenCreateMotion(motionVariant) },
                    shape = RoundedCornerShape(24.dp),
                    color = if (isSelected) motionScheme.surfaceContainer else motionScheme.surfaceContainerLow,
                    border = if (isSelected) BorderStroke(1.2.dp, motionScheme.primary.copy(alpha = 0.35f)) else null,
                    modifier = Modifier.fillMaxWidth().testTag("chooser_create_motion_${motionVariant.index}"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            shape = badgeShape,
                            color = motionScheme.primaryContainer,
                            contentColor = motionScheme.onPrimaryContainer,
                            modifier = Modifier.size(52.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "M${motionVariant.index}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "${motionVariant.nameZh} · ${if (isSelected) "已选" else "历史备选"}",
                                style = MaterialTheme.typography.titleMedium,
                                color = motionScheme.onSurface,
                            )
                            Text(
                                text = motionVariant.taglineZh,
                                style = MaterialTheme.typography.labelMedium,
                                color = motionScheme.primary,
                            )
                            Text(
                                text = motionVariant.summaryZh,
                                style = MaterialTheme.typography.bodySmall,
                                color = motionScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = motionScheme.primary,
                        )
                    }
                }
            }

            // Three Atelier Capsule refinements
            item("refinements_title") {
                Text(
                    text = "历史稿 · 星匣已取消，不接入（3 套留档）",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            items(AtelierRefinement.entries, key = { "ref_${it.index}" }) { refinement ->
                val atelierScheme = colorSchemeFor(DesignVariant.ATELIER_CAPSULE, darkTheme)
                val badgeShape = when (refinement) {
                    AtelierRefinement.DOCK -> MaterialShapes.Cookie9Sided.toShape()
                    AtelierRefinement.INLINE -> MaterialShapes.Sunny.toShape()
                    AtelierRefinement.COMPANION -> MaterialShapes.SoftBurst.toShape()
                }
                Surface(
                    onClick = { onOpenAtelierRefinement(refinement) },
                    shape = RoundedCornerShape(24.dp),
                    color = atelierScheme.surfaceContainerLow,
                    border = BorderStroke(1.2.dp, atelierScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            shape = badgeShape,
                            color = atelierScheme.primaryContainer,
                            contentColor = atelierScheme.onPrimaryContainer,
                            modifier = Modifier.size(52.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "R${refinement.index}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "${refinement.nameZh} · ${refinement.nameEn}",
                                style = MaterialTheme.typography.titleMedium,
                                color = atelierScheme.onSurface,
                            )
                            Text(
                                text = refinement.taglineZh,
                                style = MaterialTheme.typography.labelMedium,
                                color = atelierScheme.primary,
                            )
                            Text(
                                text = refinement.summaryZh,
                                style = MaterialTheme.typography.bodySmall,
                                color = atelierScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = atelierScheme.primary,
                        )
                    }
                }
            }

            // Original four design variant cards
            item("variants_title") {
                Text(
                    text = "历史整体稿 · 当前采用原版详情布局",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            items(DesignVariant.entries, key = { it.index }) { variant ->
                val previewScheme = colorSchemeFor(variant, darkTheme)
                val badgeShape = when (variant) {
                    DesignVariant.ATELIER_CAPSULE -> MaterialShapes.Cookie9Sided.toShape()
                    DesignVariant.PRISM_DECK -> MaterialShapes.Clover4Leaf.toShape()
                    DesignVariant.FOLIO_SHEET -> MaterialShapes.Sunny.toShape()
                    DesignVariant.OBSIDIAN_VAULT -> MaterialShapes.Gem.toShape()
                }
                Surface(
                    onClick = { onOpenVariant(variant) },
                    shape = RoundedCornerShape(24.dp),
                    color = previewScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, previewScheme.outlineVariant.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            shape = badgeShape,
                            color = previewScheme.primary,
                            contentColor = previewScheme.onPrimary,
                            modifier = Modifier.size(52.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${variant.index}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "${variant.nameZh} · ${variant.nameEn}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = previewScheme.onSurface,
                                )
                            }
                            Text(
                                text = variant.taglineZh,
                                style = MaterialTheme.typography.labelMedium,
                                color = previewScheme.primary,
                            )
                            Text(
                                text = variant.summaryZh,
                                style = MaterialTheme.typography.bodySmall,
                                color = previewScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SwatchDot(previewScheme.primary)
                                SwatchDot(previewScheme.primaryContainer)
                                SwatchDot(previewScheme.tertiary)
                                SwatchDot(previewScheme.inverseSurface)
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = previewScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwatchDot(color: Color) {
    Box(
        modifier = Modifier
            .size(14.dp)
            .clip(CircleShape)
            .background(color),
    )
}
