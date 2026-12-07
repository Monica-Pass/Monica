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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import design.monica.details.components.groupedTileShape
import design.monica.details.components.maskSecret
import design.monica.details.components.rememberDetailInteractiveState
import design.monica.details.components.scenarioIcon
import design.monica.details.model.AccountCredentialFixture
import design.monica.details.model.ApiTokenDetailFixture
import design.monica.details.model.DetailFixture
import design.monica.details.model.PasskeyDetailFixture
import design.monica.details.model.ScenarioId
import design.monica.details.model.SshKeyDetailFixture
import design.monica.details.model.TotpFixture
import design.monica.details.model.WifiDetailFixture

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun AtelierCapsuleScreen(
    fixture: DetailFixture,
    onBack: () -> Unit,
) {
    val state = rememberDetailInteractiveState(fixture)
    val account = fixture.activeAccount(state)

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                TopAppBar(
                    title = {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = CircleShape,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Storage,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = fixture.storage.vaultName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
                            )
                        }
                    },
                    actions = {
                        FilledTonalIconToggleButton(
                            checked = state.isFavorite,
                            onCheckedChange = { state.toggleFavorite() },
                        ) {
                            Icon(
                                imageVector = if (state.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "收藏",
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                )
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding()),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 124.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Sculptural Hero Identity
                item("hero") {
                    AtelierHeroHeader(
                        fixture = fixture,
                        title = state.editedTitle,
                    )
                }

                // 2. Multi-account connected M3E ToggleButton group
                if (fixture.accounts.size > 1) {
                    item("account_switcher") {
                        AtelierAccountSwitcher(
                            accounts = fixture.accounts,
                            selectedIndex = state.activeAccountIndex,
                            onSelect = { idx ->
                                state.activeAccountIndex = idx
                                state.notify("已切换至 ${fixture.accounts[idx].label}")
                            },
                        )
                    }
                }

                // 3. Scenario-tailored Primary Capsule Stage
                item("primary_stage") {
                    when (fixture.scenario) {
                        ScenarioId.WIFI -> fixture.wifiDetail?.let { wifi ->
                            AtelierWifiStage(wifi = wifi, state = state)
                        }
                        ScenarioId.API -> fixture.apiTokenDetail?.let { api ->
                            AtelierApiTokenStage(api = api, state = state)
                        }
                        ScenarioId.SSH -> fixture.sshKeyDetail?.let { ssh ->
                            AtelierSshKeyStage(ssh = ssh, state = state)
                        }
                        ScenarioId.PASSKEY -> fixture.passkeyDetail?.let { pk ->
                            AtelierPasskeyStage(passkey = pk, state = state)
                        }
                        else -> {
                            AnimatedContent(
                                targetState = account,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "atelier_account_capsule",
                            ) { activeAcc ->
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    AtelierCredentialCapsule(
                                        account = activeAcc,
                                        repromptRequired = fixture.bitwardenMeta?.requiresReprompt == true,
                                        state = state,
                                    )
                                    activeAcc.totp?.let { totp ->
                                        AtelierTotpCapsule(totp = totp, onCopy = {
                                            state.notify("已复制 6 位验证码")
                                        })
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Bitwarden Folder, Reprompt & URI Match Rules
                fixture.bitwardenMeta?.let { bw ->
                    item("bw_uris") {
                        AtelierSectionTitle(
                            title = "Bitwarden 同步与匹配规则",
                            icon = Icons.Rounded.Shield,
                            badge = "${bw.uris.size} 条 URI",
                        )
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Surface(
                                shape = groupedTileShape(0, bw.uris.size + 1),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bw.folderPath,
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        Text(
                                            text = "${bw.collectionLabel} · ${bw.serverLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            bw.uris.forEachIndexed { idx, uriItem ->
                                Surface(
                                    onClick = { state.notify("已复制网址") },
                                    shape = groupedTileShape(idx + 1, bw.uris.size + 1),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Surface(
                                                color = if (uriItem.matchModeLabel == "从不匹配") {
                                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                                } else {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Text(
                                                    text = uriItem.matchModeLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (uriItem.matchModeLabel == "从不匹配") {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    } else {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    },
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            text = uriItem.uri,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = if (uriItem.matchModeLabel == "正则表达式") FontFamily.Monospace else FontFamily.SansSerif,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Websites & Linked Apps (for non-Bitwarden scenarios that have websites)
                if (fixture.bitwardenMeta == null && (fixture.websites.isNotEmpty() || fixture.linkedApps.isNotEmpty())) {
                    item("websites_apps") {
                        AtelierSectionTitle(
                            title = "关联网站与应用",
                            icon = Icons.Rounded.Language,
                        )
                        Spacer(Modifier.height(8.dp))
                        val totalRows = fixture.websites.size + fixture.linkedApps.size
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            fixture.websites.forEachIndexed { idx, url ->
                                AtelierValueTile(
                                    shape = groupedTileShape(idx, totalRows),
                                    icon = Icons.Rounded.Link,
                                    label = if (idx == 0) "主网址" else "备用网址 #${idx + 1}",
                                    value = url,
                                    onCopy = { state.notify("已复制网址") },
                                )
                            }
                            fixture.linkedApps.forEachIndexed { idx, app ->
                                AtelierValueTile(
                                    shape = groupedTileShape(fixture.websites.size + idx, totalRows),
                                    icon = Icons.Rounded.Apps,
                                    label = "绑定应用",
                                    value = app,
                                    onCopy = { state.notify("已复制应用包名") },
                                )
                            }
                        }
                    }
                }

                // 6. Custom Fields (expandable group with per-field protection)
                if (fixture.customFields.isNotEmpty()) {
                    item("custom_fields") {
                        AtelierExpandableSection(
                            title = "自定义字段",
                            icon = Icons.Rounded.Tune,
                            badge = "${fixture.customFields.size} 项",
                            expanded = state.isSectionExpanded("custom_fields"),
                            onToggle = { state.toggleSection("custom_fields") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                fixture.customFields.forEachIndexed { idx, cf ->
                                    val key = "cf_${cf.id}"
                                    val revealed = !cf.isProtected || state.isRevealed(key)
                                    Surface(
                                        shape = groupedTileShape(idx, fixture.customFields.size),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(
                                                        text = cf.label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    cf.kindTag?.let { tag ->
                                                        Surface(
                                                            color = if (cf.isProtected) {
                                                                MaterialTheme.colorScheme.tertiaryContainer
                                                            } else {
                                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                                            },
                                                            shape = RoundedCornerShape(6.dp),
                                                        ) {
                                                            Text(
                                                                text = tag,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (cf.isProtected) {
                                                                    MaterialTheme.colorScheme.onTertiaryContainer
                                                                } else {
                                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                                },
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = if (revealed) cf.value else maskSecret(cf.value),
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontFamily = if (cf.isProtected || cf.value.contains("{")) FontFamily.Monospace else FontFamily.SansSerif,
                                                    ),
                                                )
                                            }
                                            if (cf.isProtected) {
                                                IconButton(onClick = { state.toggleReveal(key) }) {
                                                    Icon(
                                                        imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                        contentDescription = "显示或隐藏字段",
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { state.notify("已复制 ${cf.label}") }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentCopy,
                                                    contentDescription = "复制",
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 7. KeePass Native Attachments
                if (fixture.attachments.isNotEmpty()) {
                    item("attachments") {
                        AtelierExpandableSection(
                            title = "原生二进制附件",
                            icon = Icons.Rounded.AttachFile,
                            badge = "${fixture.attachments.size} 个文件",
                            expanded = state.isSectionExpanded("attachments"),
                            onToggle = { state.toggleSection("attachments") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                fixture.attachments.forEachIndexed { idx, att ->
                                    Surface(
                                        onClick = { state.notify("已预览附件 ${att.fileName}") },
                                        shape = groupedTileShape(idx, fixture.attachments.size),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(40.dp),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Rounded.Description, null, modifier = Modifier.size(20.dp))
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = att.fileName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${att.mimeLabel} · ${att.sizeLabel} · ${att.shaShort}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(onClick = { state.notify("已准备导出 ${att.fileName}") }) {
                                                Icon(Icons.Rounded.Download, contentDescription = "导出附件")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 8. Revision History
                if (fixture.history.isNotEmpty()) {
                    item("history") {
                        AtelierExpandableSection(
                            title = "修订历史版本",
                            icon = Icons.Rounded.History,
                            badge = "${fixture.history.size} 条",
                            expanded = state.isSectionExpanded("history"),
                            onToggle = { state.toggleSection("history") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                fixture.history.forEachIndexed { idx, rev ->
                                    Surface(
                                        onClick = { state.activeSheet = DetailSheet.HistoryDetail(rev) },
                                        shape = groupedTileShape(idx, fixture.history.size),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "v${rev.versionIndex}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = rev.summary,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                                Text(
                                                    text = rev.timestampLabel,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 9. Notes
                if (state.editedNotes.isNotBlank()) {
                    item("notes") {
                        AtelierSectionTitle(
                            title = "备注",
                            icon = Icons.AutoMirrored.Rounded.Notes,
                        )
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.editedNotes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                // 10. Storage & Technical Metadata Footer
                item("metadata") {
                    AtelierSectionTitle(
                        title = "存储位置与档案信息",
                        icon = Icons.Rounded.CloudDone,
                    )
                    Spacer(Modifier.height(8.dp))
                    val metaRows = buildList {
                        add("来源类型" to fixture.storage.sourceKind)
                        add("所属数据库" to fixture.storage.vaultName)
                        add("目录路径" to fixture.storage.folderOrPath)
                        add("同步状态" to fixture.storage.syncState)
                        fixture.keepassMeta?.let { kp ->
                            add("派生参数" to kp.kdfLabel)
                            add("条目 UUID" to kp.entryUuid)
                        }
                        fixture.bitwardenMeta?.let { bw ->
                            add("Cipher ID" to bw.cipherId)
                            add("远端修订" to bw.revisionDate)
                        }
                        add("创建时间" to fixture.createdAt)
                        add("最近更新" to fixture.updatedAt)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        metaRows.forEachIndexed { idx, (label, value) ->
                            Surface(
                                shape = groupedTileShape(idx, metaRows.size),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(0.36f),
                                    )
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = if (label.contains("ID") || label.contains("UUID")) FontFamily.Monospace else FontFamily.SansSerif,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(0.64f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Signature Floating Capsule Dock
        AtelierFloatingCapsuleDock(
            fixture = fixture,
            state = state,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        )

        // Feedback pill floating above dock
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun AtelierHeroHeader(
    fixture: DetailFixture,
    title: String,
) {
    val badgeShape: Shape = when (fixture.scenario) {
        ScenarioId.LOGIN, ScenarioId.MULTI -> MaterialShapes.Cookie9Sided.toShape()
        ScenarioId.KEEPASS, ScenarioId.SSH -> MaterialShapes.Pentagon.toShape()
        ScenarioId.BITWARDEN, ScenarioId.PASSKEY -> MaterialShapes.SoftBurst.toShape()
        ScenarioId.WIFI -> MaterialShapes.Clover4Leaf.toShape()
        ScenarioId.API -> MaterialShapes.Gem.toShape()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                shape = badgeShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = scenarioIcon(fixture.scenario),
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = fixture.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            fixture.categoryBadges.forEachIndexed { idx, badge ->
                Surface(
                    shape = CircleShape,
                    color = if (idx == 0) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (idx == 0) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AtelierAccountSwitcher(
    accounts: List<AccountCredentialFixture>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        accounts.forEachIndexed { index, acc ->
            val shapes = when {
                accounts.size == 1 -> ToggleButtonDefaults.shapesFor(44.dp)
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == accounts.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = selectedIndex == index,
                onCheckedChange = { if (it) onSelect(index) },
                shapes = shapes,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = acc.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun AtelierCredentialCapsule(
    account: AccountCredentialFixture,
    repromptRequired: Boolean,
    state: DetailInteractiveState,
) {
    val secretKey = "pw_${account.id}"
    val revealed = state.isRevealed(secretKey)

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Half: Username / Identity
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { state.notify("已复制账号") }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "账号",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = account.roleTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = account.username,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    account.emailAlias?.let { alias ->
                        Text(
                            text = alias,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = { state.notify("已复制账号") }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "复制账号")
                }
            }

            // Bottom Half: Tinted Secret Capsule
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "密码",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                )
                                if (repromptRequired) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        shape = CircleShape,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Lock,
                                                null,
                                                modifier = Modifier.size(11.dp),
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            )
                                            Text(
                                                text = "二次确认",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            )
                                        }
                                    }
                                }
                            }
                            if (revealed) {
                                Text(
                                    text = buildSyntaxSecret(
                                        secret = account.password,
                                        baseColor = MaterialTheme.colorScheme.onPrimaryContainer,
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
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        IconButton(onClick = { state.toggleReveal(secretKey) }) {
                            Icon(
                                imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "显示或隐藏密码",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        FilledTonalIconButton(onClick = { state.notify("已复制密码") }) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "复制密码",
                            )
                        }
                    }

                    // Password Strength Meter Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val activeBars = when {
                                account.strength.score >= 0.85f -> 4
                                account.strength.score >= 0.65f -> 3
                                else -> 2
                            }
                            repeat(4) { barIdx ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (barIdx < activeBars) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f)
                                            },
                                        ),
                                )
                            }
                        }
                        Text(
                            text = "${account.strength.labelZh} · ${account.entropyBits} bit · ${account.passwordAgeLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AtelierTotpCapsule(
    totp: TotpFixture,
    onCopy: () -> Unit,
) {
    val progress = totp.remainingSeconds.toFloat() / totp.periodSeconds.toFloat()
    Surface(
        onClick = onCopy,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(46.dp),
                    color = MaterialTheme.colorScheme.tertiary,
                    trackColor = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.16f),
                    strokeWidth = 4.dp,
                )
                Text(
                    text = "${totp.remainingSeconds}s",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "动态验证码 · ${totp.algorithm}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                )
                Text(
                    text = totp.codeFormatted,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 2.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                    Text("复制", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun AtelierWifiStage(
    wifi: WifiDetailFixture,
    state: DetailInteractiveState,
) {
    val revealed = state.isRevealed("wifi_pass")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("网络名称 (SSID)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(wifi.ssid, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${wifi.securityProtocol} · ${wifi.bandAndChannel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        onClick = { state.activeSheet = DetailSheet.WifiQr },
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        modifier = Modifier.size(64.dp),
                    ) {
                        DeterministicQrCanvas(
                            payload = wifi.qrPayload,
                            darkColor = Color(0xFF14151C),
                            lightColor = Color.White,
                            modifier = Modifier.padding(4.dp),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "无线密码",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                            Text(
                                text = if (revealed) wifi.passphrase else maskSecret(wifi.passphrase),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        IconButton(onClick = { state.toggleReveal("wifi_pass") }) {
                            Icon(
                                if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "显示或隐藏密码",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        FilledTonalIconButton(onClick = { state.notify("已复制 Wi-Fi 密码") }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "复制")
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = { state.notify("已发起连接 ${wifi.ssid}") },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.Rounded.Wifi, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("连接网络")
            }
            FilledTonalButton(
                onClick = { state.activeSheet = DetailSheet.WifiQr },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.Rounded.QrCode2, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("出示二维码")
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.Router, null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text("默认网关 ${wifi.gatewayIp}", style = MaterialTheme.typography.titleSmall)
                    Text(wifi.routerAdminNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AtelierApiTokenStage(
    api: ApiTokenDetailFixture,
    state: DetailInteractiveState,
) {
    val revealed = state.isRevealed("api_token")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(api.provider, style = MaterialTheme.typography.titleMedium)
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = api.environment,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Text(
                        text = api.apiBaseUrl,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Bearer 令牌密钥",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                )
                                Text(
                                    text = if (revealed) api.tokenSecret else api.tokenPrefix,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            IconButton(onClick = { state.toggleReveal("api_token") }) {
                                Icon(
                                    if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "显示或隐藏令牌",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            FilledTonalIconButton(onClick = { state.notify("已复制 API 令牌") }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "复制令牌")
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Schedule,
                                null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                            Text(
                                text = api.expiresLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        }

        // Permission Scopes & cURL Example
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("授权范围 (Scopes)", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    api.scopes.forEach { scope ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = scope,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Text(api.rateLimitLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { state.notify("已复制调用示例") },
                ) {
                    Text(
                        text = api.curlExample,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AtelierSshKeyStage(
    ssh: SshKeyDetailFixture,
    state: DetailInteractiveState,
) {
    val privRevealed = state.isRevealed("ssh_private")
    val passRevealed = state.isRevealed("ssh_pass")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Fingerprint + Key Summary Capsule
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("算法与位数", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${ssh.algorithm} · ${ssh.keyBits} bit", style = MaterialTheme.typography.titleLarge)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = CircleShape,
                    ) {
                        Text(
                            text = if (ssh.hasPassphrase) "口令加密" else "无口令",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                Surface(
                    onClick = { state.notify("已复制 SHA-256 指纹") },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SHA-256 指纹", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = ssh.fingerprintSha256,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Public Key + Private Key Capsule
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("OpenSSH 公钥", style = MaterialTheme.typography.titleSmall)
                        FilledTonalButton(
                            onClick = { state.notify("已复制公钥") },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("复制公钥", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Text(
                        text = ssh.publicKeyOpenSsh,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "OpenSSH 私钥",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { state.toggleReveal("ssh_private") }) {
                                Icon(
                                    if (privRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "显示私钥",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            IconButton(onClick = { state.notify("已复制私钥") }) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "复制私钥",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        Text(
                            text = if (privRevealed) ssh.privateKeyOpenSsh else "-----BEGIN OPENSSH PRIVATE KEY-----\n•••• •••• •••• •••• •••• ••••\n-----END OPENSSH PRIVATE KEY-----",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        if (ssh.hasPassphrase) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("私钥口令", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f))
                                    Text(
                                        text = if (passRevealed) ssh.passphrase else maskSecret(ssh.passphrase),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                IconButton(onClick = { state.toggleReveal("ssh_pass") }) {
                                    Icon(
                                        if (passRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "显示私钥口令",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Authorized Hosts & SSH Config
        AtelierExpandableSection(
            title = "授权主机与 SSH 配置片段",
            icon = Icons.Rounded.Terminal,
            badge = "${ssh.hostTargets.size} 台",
            expanded = state.isSectionExpanded("hosts"),
            onToggle = { state.toggleSection("hosts") },
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ssh.hostTargets.forEach { host ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Code, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(host, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                        }
                    }
                    Surface(
                        onClick = { state.notify("已复制 ~/.ssh/config 片段") },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = ssh.sshConfigSnippet,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AtelierPasskeyStage(
    passkey: PasskeyDetailFixture,
    state: DetailInteractiveState,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Primary Passkey Identity Capsule
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("依赖方 (RP)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${passkey.rpName} · ${passkey.rpId}", style = MaterialTheme.typography.titleMedium)
                        }
                        IconButton(onClick = { state.notify("已复制 RP ID") }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "复制")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("用户身份", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(passkey.userDisplayName, style = MaterialTheme.typography.titleMedium)
                            Text(passkey.userName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = "已使用 ${passkey.useCount} 次",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                // Bound Password Card inside capsule
                Surface(
                    onClick = { state.notify("打开关联密码：${passkey.boundPasswordTitle}") },
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            Icons.Rounded.VpnKey,
                            null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "已绑定密码条目",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                            Text(
                                text = passkey.boundPasswordTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = passkey.boundPasswordSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }

        // Expandable WebAuthn / FIDO2 Cryptographic Details
        AtelierExpandableSection(
            title = "WebAuthn 凭据详情",
            icon = Icons.Rounded.VerifiedUser,
            badge = passkey.transports.joinToString(" · "),
            expanded = state.isSectionExpanded("crypto"),
            onToggle = { state.toggleSection("crypto") },
        ) {
            val rows = listOf(
                "便携与备份" to "${passkey.portabilityLabel} (${passkey.backupStateLabel})",
                "凭据类型" to passkey.discoverableLabel,
                "用户核验" to passkey.userVerificationLabel,
                "最近使用" to passkey.lastUsedLabel,
                "Credential ID" to passkey.credentialId,
                "AAGUID" to passkey.aaguid,
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                rows.forEachIndexed { idx, (label, value) ->
                    Surface(
                        onClick = { state.notify("已复制 $label") },
                        shape = groupedTileShape(idx, rows.size),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = value,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = if (label.contains("ID") || label == "AAGUID") FontFamily.Monospace else FontFamily.SansSerif,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AtelierFloatingCapsuleDock(
    fixture: DetailFixture,
    state: DetailInteractiveState,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 8.dp,
        tonalElevation = 4.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Button(
                onClick = { state.activeSheet = DetailSheet.EditPreview },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("编辑", style = MaterialTheme.typography.labelLarge)
            }
            FilledTonalIconButton(
                onClick = {
                    val copiedWhat = when (fixture.scenario) {
                        ScenarioId.WIFI -> "已复制 Wi-Fi 密码"
                        ScenarioId.API -> "已复制 API 令牌"
                        ScenarioId.SSH -> "已复制 SSH 公钥"
                        ScenarioId.PASSKEY -> "已复制 Credential ID"
                        else -> "已复制密码"
                    }
                    state.notify(copiedWhat)
                },
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "快捷复制")
            }
            if (fixture.wifiDetail != null) {
                FilledTonalIconButton(onClick = { state.activeSheet = DetailSheet.WifiQr }) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = "Wi-Fi 二维码")
                }
            } else {
                FilledTonalIconButton(onClick = { state.toggleFavorite() }) {
                    Icon(
                        if (state.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "收藏",
                    )
                }
            }
            FilledTonalIconButton(onClick = { state.activeSheet = DetailSheet.MoreActions }) {
                Icon(Icons.Rounded.MoreHoriz, contentDescription = "更多操作")
            }
        }
    }
}

@Composable
private fun AtelierSectionTitle(
    title: String,
    icon: ImageVector,
    badge: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (badge != null) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AtelierExpandableSection(
    title: String,
    icon: ImageVector,
    badge: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "atelier_chevron",
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggle)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = CircleShape,
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = rotation },
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun AtelierValueTile(
    shape: Shape,
    icon: ImageVector,
    label: String,
    value: String,
    onCopy: () -> Unit,
) {
    Surface(
        onClick = onCopy,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
