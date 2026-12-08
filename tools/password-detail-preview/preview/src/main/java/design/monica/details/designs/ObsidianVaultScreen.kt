package design.monica.details.designs

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import design.monica.details.components.maskSecret
import design.monica.details.components.rememberDetailInteractiveState
import design.monica.details.components.scenarioIcon
import design.monica.details.model.AccountCredentialFixture
import design.monica.details.model.DetailFixture
import design.monica.details.model.ScenarioId
import kotlinx.coroutines.launch

private data class ObsidianJumpChip(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun ObsidianVaultScreen(
    fixture: DetailFixture,
    onBack: () -> Unit,
) {
    val state = rememberDetailInteractiveState(fixture)
    val account = fixture.activeAccount(state)
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var activeJumpChip by remember(fixture.scenario) { mutableStateOf("primary") }

    val jumpChips = remember(fixture) {
        buildList {
            add(ObsidianJumpChip("primary", "核心密文", Icons.Rounded.Lock))
            if (fixture.accounts.size > 1) add(ObsidianJumpChip("accounts", "账号 ${fixture.accounts.size}", Icons.Rounded.Person))
            if (fixture.bitwardenMeta != null) add(ObsidianJumpChip("uris", "URI ${fixture.bitwardenMeta.uris.size}", Icons.Rounded.Shield))
            if (fixture.customFields.isNotEmpty()) add(ObsidianJumpChip("fields", "字段 ${fixture.customFields.size}", Icons.Rounded.Tune))
            if (fixture.attachments.isNotEmpty()) add(ObsidianJumpChip("attachments", "附件 ${fixture.attachments.size}", Icons.Rounded.AttachFile))
            if (fixture.history.isNotEmpty()) add(ObsidianJumpChip("history", "历史 ${fixture.history.size}", Icons.Rounded.History))
            if (fixture.notes.isNotBlank()) add(ObsidianJumpChip("notes", "备注", Icons.AutoMirrored.Rounded.Notes))
            add(ObsidianJumpChip("archive", "档案", Icons.Rounded.Storage))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "${fixture.storage.vaultName} › ${fixture.storage.folderOrPath}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                        }
                    },
                    actions = {
                        IconButton(onClick = { state.toggleFavorite() }) {
                            Icon(
                                imageVector = if (state.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "收藏",
                                tint = if (state.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                )
            },
            bottomBar = {
                ObsidianCommandBar(
                    fixture = fixture,
                    state = state,
                )
            },
        ) { innerPadding ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. Geometric Identity Strip
                item("identity") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(46.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                        Surface(
                            shape = MaterialShapes.Gem.toShape(),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(54.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = scenarioIcon(fixture.scenario),
                                    contentDescription = null,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = state.editedTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = fixture.subtitle,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // 2. Interactive Section Jump Chips
                item("jump_chips") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(jumpChips, key = { it.id }) { chip ->
                            FilterChip(
                                selected = activeJumpChip == chip.id,
                                onClick = {
                                    activeJumpChip = chip.id
                                    val targetIdx = when (chip.id) {
                                        "primary" -> 2
                                        "accounts" -> 3
                                        else -> {
                                            val chipPos = jumpChips.indexOfFirst { it.id == chip.id }
                                            (chipPos + 2).coerceAtMost(listState.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
                                        }
                                    }
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(targetIdx.coerceAtLeast(0))
                                    }
                                },
                                label = { Text(chip.label, style = MaterialTheme.typography.labelMedium) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = chip.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                        }
                    }
                }

                // 3. Signature High-Contrast Obsidian Cipher Slab
                item("cipher_slab") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        when (fixture.scenario) {
                            ScenarioId.WIFI -> fixture.wifiDetail?.let { wifi ->
                                ObsidianWifiCipherSlab(wifi = wifi, state = state)
                            }
                            ScenarioId.API -> fixture.apiTokenDetail?.let { api ->
                                ObsidianApiCipherSlab(api = api, state = state)
                            }
                            ScenarioId.SSH -> fixture.sshKeyDetail?.let { ssh ->
                                ObsidianSshCipherSlab(ssh = ssh, state = state)
                            }
                            ScenarioId.PASSKEY -> fixture.passkeyDetail?.let { pk ->
                                ObsidianPasskeyCipherSlab(passkey = pk, state = state)
                            }
                            else -> {
                                AnimatedContent(
                                    targetState = account,
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                                    label = "obsidian_cipher_slab",
                                ) { activeAcc ->
                                    ObsidianLoginCipherSlab(
                                        fixture = fixture,
                                        account = activeAcc,
                                        state = state,
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Vertical Stacked Account Switcher (Multi-account)
                if (fixture.accounts.size > 1) {
                    item("account_stack") {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ObsidianSectionHeader(
                                title = "项目账号组",
                                countText = "${fixture.accounts.size} 账号",
                            )
                            fixture.accounts.forEachIndexed { idx, acc ->
                                val isActive = idx == state.activeAccountIndex
                                Surface(
                                    onClick = {
                                        state.activeAccountIndex = idx
                                        state.notify("已激活 ${acc.label}")
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (isActive) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(4.dp)
                                                .height(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                ),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(acc.label, style = MaterialTheme.typography.titleSmall)
                                                Surface(
                                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                    shape = RoundedCornerShape(6.dp),
                                                ) {
                                                    Text(
                                                        text = acc.roleTag,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "${acc.username} · ${acc.storageLabel}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(onClick = { state.notify("已复制 ${acc.username}") }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "复制账号", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Bitwarden URI Match Module
                fixture.bitwardenMeta?.let { bw ->
                    item("bw_uris") {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ObsidianSectionHeader(title = "Bitwarden URI 与匹配策略", countText = "${bw.uris.size}")
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Rounded.Shield, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                        Text(
                                            text = "${bw.folderPath} · ${bw.serverLabel}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    bw.uris.forEachIndexed { idx, uri ->
                                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { state.notify("已复制 URI") }
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(6.dp),
                                            ) {
                                                Text(
                                                    text = uri.matchModeLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                )
                                            }
                                            Text(
                                                text = uri.uri,
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Websites & Apps (non-Bitwarden)
                if (fixture.bitwardenMeta == null && (fixture.websites.isNotEmpty() || fixture.linkedApps.isNotEmpty())) {
                    item("sites") {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ObsidianSectionHeader(title = "端点与绑定应用", countText = "${fixture.websites.size + fixture.linkedApps.size}")
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    fixture.websites.forEach { url ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { state.notify("已复制网址") },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(Icons.Rounded.Link, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                            Text(url, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), modifier = Modifier.weight(1f))
                                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    fixture.linkedApps.forEach { app ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { state.notify("已复制包名") },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(Icons.Rounded.Apps, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
                                            Text(app, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 7. Custom Fields
                if (fixture.customFields.isNotEmpty()) {
                    item("custom_fields") {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ObsidianSectionHeader(title = "扩展自定义字段", countText = "${fixture.customFields.size}")
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    fixture.customFields.forEachIndexed { idx, cf ->
                                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                        val key = "obs_cf_${cf.id}"
                                        val revealed = !cf.isProtected || state.isRevealed(key)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(cf.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    cf.kindTag?.let { tag ->
                                                        Text(
                                                            text = "[$tag]",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                            color = if (cf.isProtected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                                        )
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
                                                    Icon(if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "显示", modifier = Modifier.size(19.dp))
                                                }
                                            }
                                            IconButton(onClick = { state.notify("已复制 ${cf.label}") }) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = "复制", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 8. KeePass Attachments
                if (fixture.attachments.isNotEmpty()) {
                    item("attachments") {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ObsidianSectionHeader(title = "KDBX 二进制附件", countText = "${fixture.attachments.size}")
                            fixture.attachments.forEach { att ->
                                Surface(
                                    onClick = { state.notify("已预览附件 ${att.fileName}") },
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Rounded.Description, null, modifier = Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(att.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${att.mimeLabel} · ${att.sizeLabel} · ${att.shaShort}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                // 9. Revision History
                if (fixture.history.isNotEmpty()) {
                    item("history") {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ObsidianSectionHeader(title = "修订历史时间轴", countText = "${fixture.history.size}")
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    fixture.history.forEachIndexed { idx, rev ->
                                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { state.activeSheet = DetailSheet.HistoryDetail(rev) }
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Text(
                                                text = "#${rev.versionIndex}",
                                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(rev.summary, style = MaterialTheme.typography.bodyMedium)
                                                Text(rev.timestampLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 10. Notes
                if (state.editedNotes.isNotBlank()) {
                    item("notes") {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ObsidianSectionHeader(title = "安全备注", countText = null)
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = state.editedNotes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    }
                }

                // 11. Technical Footer Grid
                item("archive") {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ObsidianSectionHeader(title = "档案与校验信息", countText = fixture.storage.sourceKind)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    ObsidianMetaCell("创建于", fixture.createdAt, Modifier.weight(1f))
                                    ObsidianMetaCell("最近更新", fixture.updatedAt, Modifier.weight(1f))
                                }
                                ObsidianMetaCell("同步状态", fixture.storage.syncState, Modifier.fillMaxWidth())
                                fixture.keepassMeta?.let { kp ->
                                    ObsidianMetaCell("Entry UUID", kp.entryUuid, Modifier.fillMaxWidth(), monospace = true)
                                    ObsidianMetaCell("KDF 参数", kp.kdfLabel, Modifier.fillMaxWidth())
                                }
                                fixture.bitwardenMeta?.let { bw ->
                                    ObsidianMetaCell("Cipher ID", bw.cipherId, Modifier.fillMaxWidth(), monospace = true)
                                }
                            }
                        }
                    }
                }
            }
        }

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
private fun ObsidianLoginCipherSlab(
    fixture: DetailFixture,
    account: AccountCredentialFixture,
    state: DetailInteractiveState,
) {
    val secretKey = "obs_pw_${account.id}"
    val revealed = state.isRevealed(secretKey)
    val slabBg = MaterialTheme.colorScheme.inverseSurface
    val slabFg = MaterialTheme.colorScheme.inverseOnSurface
    val slabAccent = MaterialTheme.colorScheme.inversePrimary

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // High-Contrast Obsidian Cipher Chamber
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = slabBg,
            contentColor = slabFg,
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Account Row inside Chamber
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { state.notify("已复制账号") }
                        .background(slabFg.copy(alpha = 0.08f))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Person, null, modifier = Modifier.size(19.dp), tint = slabAccent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${account.label} · ${account.roleTag}",
                            style = MaterialTheme.typography.labelSmall,
                            color = slabFg.copy(alpha = 0.7f),
                        )
                        Text(
                            text = account.username,
                            style = MaterialTheme.typography.titleMedium,
                            color = slabFg,
                        )
                    }
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp), tint = slabFg.copy(alpha = 0.8f))
                }

                // Secret Display Window
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (revealed) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = slabAccent,
                            )
                            Text(
                                text = if (fixture.bitwardenMeta?.requiresReprompt == true) "受保护密文 · 二次确认" else "加密口令 · ${account.entropyBits} bit",
                                style = MaterialTheme.typography.labelMedium,
                                color = slabAccent,
                            )
                        }
                        Text(
                            text = "${account.strength.labelZh} · ${account.password.length} 位",
                            style = MaterialTheme.typography.labelSmall,
                            color = slabFg.copy(alpha = 0.72f),
                        )
                    }

                    if (revealed) {
                        Text(
                            text = buildSyntaxSecret(
                                secret = account.password,
                                baseColor = slabFg,
                                digitColor = slabAccent,
                                symbolColor = Color(0xFFFFB68A),
                            ),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.8.sp,
                            ),
                        )
                    } else {
                        Text(
                            text = maskSecret(account.password),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.6.sp,
                            ),
                            color = slabFg,
                        )
                    }
                }

                // Kinetic Shutter Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        onClick = { state.toggleReveal(secretKey) },
                        shape = RoundedCornerShape(14.dp),
                        color = slabFg.copy(alpha = 0.12f),
                        contentColor = slabFg,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (revealed) "隐藏明文" else "揭示明文",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                    Surface(
                        onClick = { state.notify("已复制密码") },
                        shape = RoundedCornerShape(14.dp),
                        color = slabAccent,
                        contentColor = Color(0xFF062614),
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("复制密码", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Companion 2FA Strip right below Cipher Slab
        account.totp?.let { totp ->
            Surface(
                onClick = { state.notify("已复制 6 位验证码") },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("2FA 动态令牌 · ${totp.algorithm}", style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = totp.codeFormatted,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 2.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = "${totp.remainingSeconds}s",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { totp.remainingSeconds.toFloat() / totp.periodSeconds.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.14f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ObsidianWifiCipherSlab(
    wifi: design.monica.details.model.WifiDetailFixture,
    state: DetailInteractiveState,
) {
    val revealed = state.isRevealed("obs_wifi")
    val slabBg = MaterialTheme.colorScheme.inverseSurface
    val slabFg = MaterialTheme.colorScheme.inverseOnSurface
    val slabAccent = MaterialTheme.colorScheme.inversePrimary

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = slabBg,
        contentColor = slabFg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(wifi.securityProtocol, style = MaterialTheme.typography.labelMedium, color = slabAccent)
                    Text(wifi.ssid, style = MaterialTheme.typography.titleLarge, color = slabFg)
                    Text("${wifi.bandAndChannel} · 网关 ${wifi.gatewayIp}", style = MaterialTheme.typography.bodySmall, color = slabFg.copy(alpha = 0.72f))
                }
                Surface(
                    onClick = { state.activeSheet = DetailSheet.WifiQr },
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    modifier = Modifier.size(66.dp),
                ) {
                    DeterministicQrCanvas(
                        payload = wifi.qrPayload,
                        darkColor = Color(0xFF0D130F),
                        lightColor = Color.White,
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = slabFg.copy(alpha = 0.08f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("无线接入密码", style = MaterialTheme.typography.labelSmall, color = slabFg.copy(alpha = 0.7f))
                        Text(
                            text = if (revealed) wifi.passphrase else maskSecret(wifi.passphrase),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                            color = slabFg,
                        )
                    }
                    IconButton(onClick = { state.toggleReveal("obs_wifi") }) {
                        Icon(if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "显示密码", tint = slabFg)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = { state.notify("已发起连接 ${wifi.ssid}") },
                    shape = RoundedCornerShape(14.dp),
                    color = slabAccent,
                    contentColor = Color(0xFF062614),
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Wifi, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("连接网络", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Surface(
                    onClick = { state.activeSheet = DetailSheet.WifiQr },
                    shape = RoundedCornerShape(14.dp),
                    color = slabFg.copy(alpha = 0.12f),
                    contentColor = slabFg,
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.QrCode2, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("全屏二维码", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObsidianApiCipherSlab(
    api: design.monica.details.model.ApiTokenDetailFixture,
    state: DetailInteractiveState,
) {
    val revealed = state.isRevealed("obs_api")
    val slabBg = MaterialTheme.colorScheme.inverseSurface
    val slabFg = MaterialTheme.colorScheme.inverseOnSurface
    val slabAccent = MaterialTheme.colorScheme.inversePrimary

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = slabBg,
            contentColor = slabFg,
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
                    Text("${api.provider} · ${api.environment}", style = MaterialTheme.typography.labelMedium, color = slabAccent)
                    Text("69 天后到期", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFFB68A))
                }
                Text(
                    text = if (revealed) api.tokenSecret else api.tokenPrefix,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                    color = slabFg,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    api.scopes.forEach { scope ->
                        Surface(
                            color = slabFg.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = scope,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = slabAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = { state.toggleReveal("obs_api") },
                        shape = RoundedCornerShape(14.dp),
                        color = slabFg.copy(alpha = 0.12f),
                        contentColor = slabFg,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (revealed) "隐藏令牌" else "显示完整令牌", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Surface(
                        onClick = { state.notify("已复制 API 令牌") },
                        shape = RoundedCornerShape(14.dp),
                        color = slabAccent,
                        contentColor = Color(0xFF062614),
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("复制令牌", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        Surface(
            onClick = { state.notify("已复制 cURL 示例") },
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("调用示例 · ${api.rateLimitLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(api.curlExample, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
            }
        }
    }
}

@Composable
private fun ObsidianSshCipherSlab(
    ssh: design.monica.details.model.SshKeyDetailFixture,
    state: DetailInteractiveState,
) {
    val privRevealed = state.isRevealed("obs_ssh_priv")
    val passRevealed = state.isRevealed("obs_ssh_pass")
    val slabBg = MaterialTheme.colorScheme.inverseSurface
    val slabFg = MaterialTheme.colorScheme.inverseOnSurface
    val slabAccent = MaterialTheme.colorScheme.inversePrimary

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = slabBg,
            contentColor = slabFg,
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(),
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
                    Text("${ssh.algorithm} · ${ssh.keyBits} bit", style = MaterialTheme.typography.titleMedium, color = slabAccent)
                    Text(if (ssh.hasPassphrase) "口令加密" else "无口令", style = MaterialTheme.typography.labelSmall, color = slabFg.copy(alpha = 0.78f))
                }
                Text(
                    text = ssh.fingerprintSha256,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = slabFg.copy(alpha = 0.85f),
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = slabFg.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (privRevealed) ssh.privateKeyOpenSsh else "-----BEGIN OPENSSH PRIVATE KEY-----\n•••• •••• •••• •••• •••• ••••\n-----END OPENSSH PRIVATE KEY-----",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = slabFg,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                if (ssh.hasPassphrase) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("私钥口令", style = MaterialTheme.typography.labelSmall, color = slabFg.copy(alpha = 0.68f))
                            Text(
                                text = if (passRevealed) ssh.passphrase else maskSecret(ssh.passphrase),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                color = slabFg,
                            )
                        }
                        IconButton(onClick = { state.toggleReveal("obs_ssh_pass") }) {
                            Icon(if (passRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "口令", tint = slabFg)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = { state.toggleReveal("obs_ssh_priv") },
                        shape = RoundedCornerShape(14.dp),
                        color = slabFg.copy(alpha = 0.12f),
                        contentColor = slabFg,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (privRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (privRevealed) "遮罩私钥" else "揭示私钥", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Surface(
                        onClick = { state.notify("已复制公钥") },
                        shape = RoundedCornerShape(14.dp),
                        color = slabAccent,
                        contentColor = Color(0xFF062614),
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("复制公钥", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        Surface(
            onClick = { state.notify("已复制 ~/.ssh/config") },
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("SSH 主机配置 (${ssh.hostTargets.size} 台)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(ssh.sshConfigSnippet, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
            }
        }
    }
}

@Composable
private fun ObsidianPasskeyCipherSlab(
    passkey: design.monica.details.model.PasskeyDetailFixture,
    state: DetailInteractiveState,
) {
    val slabBg = MaterialTheme.colorScheme.inverseSurface
    val slabFg = MaterialTheme.colorScheme.inverseOnSurface
    val slabAccent = MaterialTheme.colorScheme.inversePrimary

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = slabBg,
            contentColor = slabFg,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Fingerprint, null, tint = slabAccent)
                        Text(passkey.rpName, style = MaterialTheme.typography.titleMedium, color = slabFg)
                    }
                    Surface(
                        color = slabAccent.copy(alpha = 0.2f),
                        shape = CircleShape,
                    ) {
                        Text(
                            text = "认证 ${passkey.useCount} 次",
                            style = MaterialTheme.typography.labelSmall,
                            color = slabAccent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(passkey.userDisplayName, style = MaterialTheme.typography.titleLarge, color = slabFg)
                    Text("${passkey.userName} · ${passkey.rpId}", style = MaterialTheme.typography.bodySmall, color = slabFg.copy(alpha = 0.75f))
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = slabFg.copy(alpha = 0.08f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { state.notify("已复制 Credential ID") },
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Credential ID · ${passkey.backupStateLabel}", style = MaterialTheme.typography.labelSmall, color = slabAccent)
                        Text(passkey.credentialId, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = slabFg)
                    }
                }
                Surface(
                    onClick = { state.notify("跳转至关联密码：${passkey.boundPasswordTitle}") },
                    shape = RoundedCornerShape(14.dp),
                    color = slabAccent,
                    contentColor = Color(0xFF062614),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.VpnKey, null, modifier = Modifier.size(18.dp))
                            Text("查看绑定密码 · ${passkey.boundPasswordTitle}", style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("WebAuthn 属性", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text("传输方式：${passkey.transports.joinToString(" · ")}", style = MaterialTheme.typography.bodySmall)
                Text("凭据类型：${passkey.discoverableLabel}", style = MaterialTheme.typography.bodySmall)
                Text("AAGUID：${passkey.aaguid}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
            }
        }
    }
}

@Composable
private fun ObsidianCommandBar(
    fixture: DetailFixture,
    state: DetailInteractiveState,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = { state.activeSheet = DetailSheet.EditPreview },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("编辑条目", style = MaterialTheme.typography.labelLarge)
            }
            FilledTonalIconButton(
                onClick = {
                    if (fixture.wifiDetail != null) {
                        state.activeSheet = DetailSheet.WifiQr
                    } else {
                        state.notify("已创建安全发送草稿")
                    }
                },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = if (fixture.wifiDetail != null) Icons.Rounded.QrCode2 else Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "发送或二维码",
                )
            }
            FilledTonalIconButton(
                onClick = { state.activeSheet = DetailSheet.MoreActions },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作")
            }
        }
    }
}

@Composable
private fun ObsidianSectionHeader(
    title: String,
    countText: String?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (countText != null) {
            Text(
                text = countText,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ObsidianMetaCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    monospace: Boolean = false,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
            ),
        )
    }
}
