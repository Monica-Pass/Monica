package design.monica.details.designs

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import design.monica.details.components.DetailInteractiveState
import design.monica.details.components.DetailModalSheetHost
import design.monica.details.components.DetailSheet
import design.monica.details.components.DeterministicQrCanvas
import design.monica.details.components.LocalFeedbackPill
import design.monica.details.components.activeAccount
import design.monica.details.components.buildSyntaxSecret
import design.monica.details.components.maskSecret
import design.monica.details.components.rememberDetailInteractiveState
import design.monica.details.components.scenarioIcon
import design.monica.details.model.AccountCredentialFixture
import design.monica.details.model.DetailFixture
import design.monica.details.model.ScenarioId

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun FolioSheetScreen(
    fixture: DetailFixture,
    onBack: () -> Unit,
) {
    val state = rememberDetailInteractiveState(fixture)
    val account = fixture.activeAccount(state)
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val heroBg = if (isDark) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.primary
    val heroFg = if (isDark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onPrimary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(heroBg),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 104.dp),
        ) {
            // 1. Saturated Editorial Hero Canvas
            item("hero_canvas") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(heroBg)
                        .statusBarsPadding()
                        .padding(bottom = 26.dp),
                ) {
                    // Decorative subtle expressive polygon watermark
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 34.dp, y = (-12).dp)
                            .size(164.dp)
                            .clip(MaterialShapes.Sunny.toShape())
                            .background(heroFg.copy(alpha = 0.08f)),
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Top Nav Row on Hero Canvas
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = heroFg)
                            }
                            Text(
                                text = fixture.storage.sourceKind,
                                style = MaterialTheme.typography.labelLarge,
                                color = heroFg.copy(alpha = 0.85f),
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { state.toggleFavorite() }) {
                                Icon(
                                    imageVector = if (state.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "收藏",
                                    tint = heroFg,
                                )
                            }
                            IconButton(onClick = { state.activeSheet = DetailSheet.MoreActions }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "更多", tint = heroFg)
                            }
                        }

                        // Hero Identity Block
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = heroFg.copy(alpha = 0.16f),
                                contentColor = heroFg,
                                modifier = Modifier.size(56.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = scenarioIcon(fixture.scenario),
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = state.editedTitle,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = heroFg,
                                )
                                Text(
                                    text = fixture.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = heroFg.copy(alpha = 0.82f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        // Subtle translucent metadata pills on Hero Canvas
                        FlowRow(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            fixture.categoryBadges.forEach { badge ->
                                Surface(
                                    shape = CircleShape,
                                    color = heroFg.copy(alpha = 0.15f),
                                ) {
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = heroFg,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Overlapping Warm Folio Paper Sheet
            item("folio_sheet_body") {
                Surface(
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        // Subtle sheet handle indicator
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        )

                        // Quick Action Pill Strip
                        FolioQuickActionStrip(
                            fixture = fixture,
                            account = account,
                            state = state,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )

                        // Editorial Account Tab Bar for Multi-account
                        if (fixture.accounts.size > 1) {
                            FolioAccountTabs(
                                accounts = fixture.accounts,
                                selectedIndex = state.activeAccountIndex,
                                onSelect = { idx ->
                                    state.activeAccountIndex = idx
                                    state.notify("已切换至 ${fixture.accounts[idx].label}")
                                },
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                        }

                        // Section 01: Primary Editorial Ledger
                        Column(modifier = Modifier.fillMaxWidth()) {
                            FolioSectionOverline(
                                numeral = "01",
                                title = when (fixture.scenario) {
                                    ScenarioId.WIFI -> "无线网络与安全密钥"
                                    ScenarioId.API -> "令牌凭据与作用域"
                                    ScenarioId.SSH -> "SSH 密钥对与指纹"
                                    ScenarioId.PASSKEY -> "通行密钥身份与绑定"
                                    else -> "核心凭据清单"
                                },
                            )
                            Spacer(Modifier.height(6.dp))

                            when (fixture.scenario) {
                                ScenarioId.WIFI -> fixture.wifiDetail?.let { wifi ->
                                    FolioWifiLedger(wifi = wifi, state = state)
                                }
                                ScenarioId.API -> fixture.apiTokenDetail?.let { api ->
                                    FolioApiLedger(api = api, state = state)
                                }
                                ScenarioId.SSH -> fixture.sshKeyDetail?.let { ssh ->
                                    FolioSshLedger(ssh = ssh, state = state)
                                }
                                ScenarioId.PASSKEY -> fixture.passkeyDetail?.let { pk ->
                                    FolioPasskeyLedger(passkey = pk, state = state)
                                }
                                else -> {
                                    AnimatedContent(
                                        targetState = account,
                                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                                        label = "folio_account_ledger",
                                    ) { activeAcc ->
                                        FolioLoginLedger(
                                            fixture = fixture,
                                            account = activeAcc,
                                            state = state,
                                        )
                                    }
                                }
                            }
                        }

                        // Section 02: Bitwarden URIs / Websites / Custom Fields / Attachments
                        val hasSection2 = fixture.bitwardenMeta != null ||
                            fixture.websites.isNotEmpty() ||
                            fixture.linkedApps.isNotEmpty() ||
                            fixture.customFields.isNotEmpty() ||
                            fixture.attachments.isNotEmpty()

                        if (hasSection2) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                FolioSectionOverline(numeral = "02", title = "关联属性与扩展内容")
                                Spacer(Modifier.height(6.dp))

                                // Bitwarden URIs & Folder
                                fixture.bitwardenMeta?.let { bw ->
                                    FolioLedgerRow(
                                        label = "Bitwarden 文件夹",
                                        value = "${bw.folderPath} · ${bw.collectionLabel}",
                                        onCopy = { state.notify("已复制文件夹路径") },
                                    )
                                    FolioInsetPanel(
                                        title = "自动填充 URI 规则 (${bw.uris.size})",
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                                    ) {
                                        bw.uris.forEachIndexed { idx, uri ->
                                            if (idx > 0) {
                                                HorizontalDivider(
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                                    modifier = Modifier.padding(vertical = 8.dp),
                                                )
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { state.notify("已复制 URI") },
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = uri.matchModeLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                    )
                                                    Text(
                                                        text = uri.uri,
                                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                    )
                                                }
                                                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }

                                // Non-Bitwarden websites & apps
                                if (fixture.bitwardenMeta == null) {
                                    fixture.websites.forEachIndexed { idx, url ->
                                        FolioLedgerRow(
                                            label = if (idx == 0) "关联网站" else "备用网址 #${idx + 1}",
                                            value = url,
                                            onCopy = { state.notify("已复制网址") },
                                        )
                                    }
                                    fixture.linkedApps.forEach { app ->
                                        FolioLedgerRow(
                                            label = "绑定应用",
                                            value = app,
                                            onCopy = { state.notify("已复制应用标识") },
                                        )
                                    }
                                }

                                // Custom Fields
                                fixture.customFields.forEach { cf ->
                                    val key = "folio_cf_${cf.id}"
                                    val revealed = !cf.isProtected || state.isRevealed(key)
                                    FolioLedgerRow(
                                        label = cf.kindTag?.let { "${cf.label} · $it" } ?: cf.label,
                                        value = if (revealed) cf.value else maskSecret(cf.value),
                                        monospace = cf.isProtected || cf.value.contains("{"),
                                        trailingExtra = if (cf.isProtected) {
                                            {
                                                IconButton(onClick = { state.toggleReveal(key) }) {
                                                    Icon(
                                                        if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                        contentDescription = "显示字段",
                                                        modifier = Modifier.size(19.dp),
                                                    )
                                                }
                                            }
                                        } else null,
                                        onCopy = { state.notify("已复制 ${cf.label}") },
                                    )
                                }

                                // KeePass Attachments inset
                                if (fixture.attachments.isNotEmpty()) {
                                    FolioInsetPanel(
                                        title = "原生附件 (${fixture.attachments.size})",
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                    ) {
                                        fixture.attachments.forEachIndexed { idx, att ->
                                            if (idx > 0) {
                                                HorizontalDivider(
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                                    modifier = Modifier.padding(vertical = 8.dp),
                                                )
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { state.notify("已预览 ${att.fileName}") },
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Icon(Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.primary)
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(att.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("${att.mimeLabel} · ${att.sizeLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Section 03: History, Notes & Archive Ledger
                        Column(modifier = Modifier.fillMaxWidth()) {
                            FolioSectionOverline(numeral = "03", title = "历史记录、备注与档案")
                            Spacer(Modifier.height(6.dp))

                            if (fixture.history.isNotEmpty()) {
                                FolioExpandableHistory(fixture = fixture, state = state)
                            }

                            if (state.editedNotes.isNotBlank()) {
                                FolioInsetPanel(
                                    title = "备注",
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = state.editedNotes,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }

                            FolioLedgerRow(
                                label = "存储位置",
                                value = "${fixture.storage.vaultName} · ${fixture.storage.folderOrPath}",
                                onCopy = { state.notify("已复制存储路径") },
                            )
                            FolioLedgerRow(
                                label = "同步状态",
                                value = fixture.storage.syncState,
                                onCopy = null,
                            )
                            fixture.keepassMeta?.let { kp ->
                                FolioLedgerRow(label = "KDBX UUID", value = kp.entryUuid, monospace = true, onCopy = { state.notify("已复制 UUID") })
                                FolioLedgerRow(label = "密钥派生", value = kp.kdfLabel, onCopy = null)
                            }
                            fixture.bitwardenMeta?.let { bw ->
                                FolioLedgerRow(label = "Cipher ID", value = bw.cipherId, monospace = true, onCopy = { state.notify("已复制 Cipher ID") })
                            }
                            FolioLedgerRow(
                                label = "创建与更新时间",
                                value = "创建 ${fixture.createdAt}\n更新 ${fixture.updatedAt}",
                                onCopy = null,
                                showDivider = false,
                            )
                        }
                    }
                }
            }
        }

        // Classic Expressive Extended FAB on Bottom-End
        ExtendedFloatingActionButton(
            onClick = { state.activeSheet = DetailSheet.EditPreview },
            icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
            text = { Text("编辑") },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(20.dp),
        )

        LocalFeedbackPill(
            message = state.feedbackMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp),
        )
    }

    DetailModalSheetHost(fixture = fixture, state = state)
}

@Composable
private fun FolioQuickActionStrip(
    fixture: DetailFixture,
    account: AccountCredentialFixture,
    state: DetailInteractiveState,
    modifier: Modifier = Modifier,
) {
    val actions: List<Triple<ImageVector, String, () -> Unit>> = when (fixture.scenario) {
        ScenarioId.WIFI -> listOf(
            Triple(Icons.Rounded.Wifi, "连接网络") { state.notify("已发起系统 Wi-Fi 连接") },
            Triple(Icons.Rounded.QrCode2, "二维码") { state.activeSheet = DetailSheet.WifiQr },
            Triple(Icons.Rounded.ContentCopy, "复制密码") { state.notify("已复制 Wi-Fi 密码") },
            Triple(Icons.Rounded.MoreHoriz, "更多") { state.activeSheet = DetailSheet.MoreActions },
        )
        ScenarioId.API -> listOf(
            Triple(Icons.Rounded.ContentCopy, "复制令牌") { state.notify("已复制 API 令牌") },
            Triple(Icons.Rounded.Link, "复制端点") { state.notify("已复制 API Base URL") },
            Triple(Icons.Rounded.Code, "cURL") { state.notify("已复制调用命令") },
            Triple(Icons.Rounded.MoreHoriz, "更多") { state.activeSheet = DetailSheet.MoreActions },
        )
        ScenarioId.SSH -> listOf(
            Triple(Icons.Rounded.Key, "复制公钥") { state.notify("已复制 OpenSSH 公钥") },
            Triple(Icons.Rounded.Lock, "复制私钥") { state.notify("已复制 OpenSSH 私钥") },
            Triple(Icons.Rounded.Security, "指纹") { state.notify("已复制 SHA-256 指纹") },
            Triple(Icons.Rounded.MoreHoriz, "更多") { state.activeSheet = DetailSheet.MoreActions },
        )
        ScenarioId.PASSKEY -> listOf(
            Triple(Icons.Rounded.VpnKey, "绑定密码") { state.notify("打开关联密码条目") },
            Triple(Icons.Rounded.Link, "复制 RP") { state.notify("已复制 RP ID") },
            Triple(Icons.Rounded.ContentCopy, "凭据 ID") { state.notify("已复制 Credential ID") },
            Triple(Icons.Rounded.MoreHoriz, "更多") { state.activeSheet = DetailSheet.MoreActions },
        )
        else -> buildList {
            add(Triple(Icons.Rounded.Person, "复制账号") { state.notify("已复制账号") })
            add(Triple(Icons.Rounded.VpnKey, "复制密码") { state.notify("已复制密码") })
            if (account.totp != null) {
                add(Triple(Icons.Rounded.Timer, "验证码") { state.notify("已复制 6 位验证码") })
            }
            add(Triple(Icons.Rounded.MoreHoriz, "更多") { state.activeSheet = DetailSheet.MoreActions })
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        actions.forEach { (icon, label, onClick) ->
            Surface(
                onClick = onClick,
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun FolioAccountTabs(
    accounts: List<AccountCredentialFixture>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            accounts.forEachIndexed { idx, acc ->
                val selected = idx == selectedIndex
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(idx) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = acc.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

@Composable
private fun FolioLoginLedger(
    fixture: DetailFixture,
    account: AccountCredentialFixture,
    state: DetailInteractiveState,
) {
    val secretKey = "folio_pw_${account.id}"
    val revealed = state.isRevealed(secretKey)

    Column(modifier = Modifier.fillMaxWidth()) {
        FolioLedgerRow(
            label = "账号 · ${account.roleTag}",
            value = account.username,
            supporting = account.emailAlias,
            onCopy = { state.notify("已复制账号") },
        )

        // Password row with syntax highlight & reveal
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("密码", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${account.strength.labelZh} · ${account.entropyBits} bit",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (fixture.bitwardenMeta?.requiresReprompt == true) {
                            Text(
                                text = "· 需二次验证",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }
                    if (revealed) {
                        Text(
                            text = buildSyntaxSecret(
                                secret = account.password,
                                baseColor = MaterialTheme.colorScheme.onSurface,
                                digitColor = MaterialTheme.colorScheme.primary,
                                symbolColor = MaterialTheme.colorScheme.tertiary,
                            ),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.6.sp,
                            ),
                        )
                    } else {
                        Text(
                            text = maskSecret(account.password),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.2.sp,
                            ),
                        )
                    }
                    Text(
                        text = "${account.passwordAgeLabel} · 最近使用：${account.lastUsedLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { state.toggleReveal(secretKey) }) {
                    Icon(if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "显示密码")
                }
                IconButton(onClick = { state.notify("已复制密码") }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "复制密码", modifier = Modifier.size(20.dp))
                }
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        // Warm Inset TOTP Panel
        account.totp?.let { totp ->
            Surface(
                onClick = { state.notify("已复制 6 位验证码") },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
                        CircularProgressIndicator(
                            progress = { totp.remainingSeconds.toFloat() / totp.periodSeconds.toFloat() },
                            modifier = Modifier.size(42.dp),
                            color = MaterialTheme.colorScheme.tertiary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            strokeWidth = 3.5.dp,
                        )
                        Text("${totp.remainingSeconds}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("两步动态验证码 · ${totp.algorithm}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = totp.codeFormatted,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Icon(Icons.Rounded.ContentCopy, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun FolioWifiLedger(
    wifi: design.monica.details.model.WifiDetailFixture,
    state: DetailInteractiveState,
) {
    val revealed = state.isRevealed("folio_wifi")
    Column(modifier = Modifier.fillMaxWidth()) {
        FolioLedgerRow("网络名称 (SSID)", wifi.ssid, supporting = wifi.bandAndChannel, onCopy = { state.notify("已复制 SSID") })
        FolioLedgerRow("安全加密", wifi.securityProtocol, supporting = if (wifi.isHidden) "隐藏网络 · 不广播 SSID" else null, onCopy = null)
        FolioLedgerRow(
            label = "无线密码",
            value = if (revealed) wifi.passphrase else maskSecret(wifi.passphrase),
            monospace = true,
            trailingExtra = {
                IconButton(onClick = { state.toggleReveal("folio_wifi") }) {
                    Icon(if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "显示密码")
                }
            },
            onCopy = { state.notify("已复制 Wi-Fi 密码") },
        )
        FolioInsetPanel(
            title = "扫码快速接入",
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { state.activeSheet = DetailSheet.WifiQr },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DeterministicQrCanvas(
                    payload = wifi.qrPayload,
                    darkColor = Color(0xFF1A1C20),
                    lightColor = Color.White,
                    modifier = Modifier.size(82.dp),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("轻点放大全屏二维码", style = MaterialTheme.typography.titleSmall)
                    Text(wifi.routerAdminNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolioApiLedger(
    api: design.monica.details.model.ApiTokenDetailFixture,
    state: DetailInteractiveState,
) {
    val revealed = state.isRevealed("folio_api")
    Column(modifier = Modifier.fillMaxWidth()) {
        FolioLedgerRow("服务提供方与环境", "${api.provider} · ${api.environment}", onCopy = null)
        FolioLedgerRow("API 端点", api.apiBaseUrl, monospace = true, onCopy = { state.notify("已复制 API 端点") })
        FolioLedgerRow(
            label = "访问令牌 · ${api.expiresLabel}",
            value = if (revealed) api.tokenSecret else api.tokenPrefix,
            monospace = true,
            trailingExtra = {
                IconButton(onClick = { state.toggleReveal("folio_api") }) {
                    Icon(if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "显示令牌")
                }
            },
            onCopy = { state.notify("已复制 API 令牌") },
        )
        FolioInsetPanel(
            title = "授权范围与调用示例",
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                api.scopes.forEach { scope ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = CircleShape,
                    ) {
                        Text(
                            text = scope,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = api.curlExample,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FolioSshLedger(
    ssh: design.monica.details.model.SshKeyDetailFixture,
    state: DetailInteractiveState,
) {
    val privRevealed = state.isRevealed("folio_ssh_priv")
    val passRevealed = state.isRevealed("folio_ssh_pass")
    Column(modifier = Modifier.fillMaxWidth()) {
        FolioLedgerRow("密钥算法", "${ssh.algorithm} · ${ssh.keyBits} bit", supporting = ssh.comment, onCopy = null)
        FolioLedgerRow("SHA-256 指纹", ssh.fingerprintSha256, monospace = true, onCopy = { state.notify("已复制指纹") })
        FolioLedgerRow("OpenSSH 公钥", ssh.publicKeyOpenSsh, monospace = true, onCopy = { state.notify("已复制公钥") })
        if (ssh.hasPassphrase) {
            FolioLedgerRow(
                label = "私钥口令",
                value = if (passRevealed) ssh.passphrase else maskSecret(ssh.passphrase),
                monospace = true,
                trailingExtra = {
                    IconButton(onClick = { state.toggleReveal("folio_ssh_pass") }) {
                        Icon(if (passRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "显示口令")
                    }
                },
                onCopy = { state.notify("已复制私钥口令") },
            )
        }
        FolioInsetPanel(
            title = "OpenSSH 私钥区块",
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            headerAction = {
                IconButton(onClick = { state.toggleReveal("folio_ssh_priv") }, modifier = Modifier.size(32.dp)) {
                    Icon(if (privRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "显示私钥", modifier = Modifier.size(18.dp))
                }
            },
        ) {
            Text(
                text = if (privRevealed) ssh.privateKeyOpenSsh else "-----BEGIN OPENSSH PRIVATE KEY-----\n•••• •••• •••• •••• •••• ••••\n-----END OPENSSH PRIVATE KEY-----",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
        }
        FolioInsetPanel(
            title = "授权主机 (${ssh.hostTargets.size})",
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
            Text(
                text = ssh.sshConfigSnippet,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FolioPasskeyLedger(
    passkey: design.monica.details.model.PasskeyDetailFixture,
    state: DetailInteractiveState,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FolioLedgerRow("依赖方服务", "${passkey.rpName} (${passkey.rpId})", onCopy = { state.notify("已复制 RP ID") })
        FolioLedgerRow("账号标识", passkey.userDisplayName, supporting = passkey.userName, onCopy = { state.notify("已复制用户名") })
        FolioLedgerRow("最近使用与频次", "${passkey.useCount} 次 · ${passkey.lastUsedLabel}", onCopy = null)
        FolioLedgerRow("便携与备份策略", "${passkey.portabilityLabel}\n${passkey.backupStateLabel}", onCopy = null)
        FolioInsetPanel(
            title = "已绑定密码条目",
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { state.notify("跳转至 ${passkey.boundPasswordTitle}") },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.VpnKey, null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(passkey.boundPasswordTitle, style = MaterialTheme.typography.titleSmall)
                    Text(passkey.boundPasswordSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FolioLedgerRow("Credential ID", passkey.credentialId, monospace = true, onCopy = { state.notify("已复制 Credential ID") })
        FolioLedgerRow("AAGUID", passkey.aaguid, monospace = true, onCopy = { state.notify("已复制 AAGUID") })
    }
}

@Composable
private fun FolioExpandableHistory(
    fixture: DetailFixture,
    state: DetailInteractiveState,
) {
    val expanded = state.isSectionExpanded("history")
    val rot by animateFloatAsState(if (expanded) 180f else 0f, label = "folio_hist")
    FolioInsetPanel(
        title = "历史版本 (${fixture.history.size})",
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        headerAction = {
            IconButton(onClick = { state.toggleSection("history") }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.ExpandMore, contentDescription = "展开历史", modifier = Modifier.graphicsLayer { rotationZ = rot })
            }
        },
    ) {
        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                fixture.history.forEach { rev ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { state.activeSheet = DetailSheet.HistoryDetail(rev) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.History, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("v${rev.versionIndex} · ${rev.summary}", style = MaterialTheme.typography.bodyMedium)
                            Text(rev.timestampLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (!expanded) {
            Text(
                text = "最新记录：${fixture.history.first().timestampLabel} · 点击展开全部 ${fixture.history.size} 个版本",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { state.toggleSection("history") },
            )
        }
    }
}

@Composable
private fun FolioSectionOverline(
    numeral: String,
    title: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = numeral,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FolioLedgerRow(
    label: String,
    value: String,
    supporting: String? = null,
    monospace: Boolean = false,
    trailingExtra: (@Composable () -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    showDivider: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onCopy != null) Modifier.clickable(onClick = onCopy) else Modifier)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                if (!supporting.isNullOrBlank()) {
                    Text(supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            trailingExtra?.invoke()
            if (onCopy != null) {
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "复制",
                        modifier = Modifier.size(19.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

@Composable
private fun FolioInsetPanel(
    title: String,
    modifier: Modifier = Modifier,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                headerAction?.invoke()
            }
            content()
        }
    }
}
