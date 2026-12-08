package design.monica.details.designs

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QrCode2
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import design.monica.details.components.maskSecret
import design.monica.details.components.rememberDetailInteractiveState
import design.monica.details.components.scenarioIcon
import design.monica.details.model.AccountCredentialFixture
import design.monica.details.model.DetailFixture
import design.monica.details.model.ScenarioId

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun PrismDeckScreen(
    fixture: DetailFixture,
    onBack: () -> Unit,
) {
    val state = rememberDetailInteractiveState(fixture)
    val account = fixture.activeAccount(state)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Edge-to-edge Tinted Architectural Header Slab with SplitButton
            item("header_slab") {
                PrismHeaderSlab(
                    fixture = fixture,
                    title = state.editedTitle,
                    state = state,
                    onBack = onBack,
                )
            }

            // 2. Multi-Account Horizontal Deck Strip
            if (fixture.accounts.size > 1) {
                item("account_deck") {
                    PrismAccountDeckRow(
                        accounts = fixture.accounts,
                        selectedIndex = state.activeAccountIndex,
                        onSelect = { idx ->
                            state.activeAccountIndex = idx
                            state.notify("切换至 ${fixture.accounts[idx].label}")
                        },
                    )
                }
            }

            // 3. Signature 2-Column Bento Metric Row
            item("bento_metrics") {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    AnimatedContent(
                        targetState = account,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "prism_bento",
                    ) { activeAcc ->
                        PrismBentoMetricRow(
                            fixture = fixture,
                            account = activeAcc,
                            state = state,
                        )
                    }
                }
            }

            // 4. Primary Structured Credential Panels
            item("primary_panels") {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    when (fixture.scenario) {
                        ScenarioId.WIFI -> fixture.wifiDetail?.let { wifi ->
                            PrismWifiBody(wifi = wifi, state = state)
                        }
                        ScenarioId.API -> fixture.apiTokenDetail?.let { api ->
                            PrismApiTokenBody(api = api, state = state)
                        }
                        ScenarioId.SSH -> fixture.sshKeyDetail?.let { ssh ->
                            PrismSshBody(ssh = ssh, state = state)
                        }
                        ScenarioId.PASSKEY -> fixture.passkeyDetail?.let { pk ->
                            PrismPasskeyBody(passkey = pk, state = state)
                        }
                        else -> {
                            AnimatedContent(
                                targetState = account,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "prism_cred_body",
                            ) { activeAcc ->
                                PrismLoginCredentialDeck(
                                    fixture = fixture,
                                    account = activeAcc,
                                    state = state,
                                )
                            }
                        }
                    }
                }
            }

            // 5. Bitwarden URI Rules Accordion
            fixture.bitwardenMeta?.let { bw ->
                item("bw_accordion") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PrismAccordionCard(
                            title = "URI 自动匹配规则",
                            subtitle = "${bw.folderPath} · ${bw.collectionLabel}",
                            icon = Icons.Rounded.Shield,
                            countBadge = "${bw.uris.size}",
                            expanded = state.isSectionExpanded("uris"),
                            onToggle = { state.toggleSection("uris") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                bw.uris.forEach { uriItem ->
                                    Surface(
                                        onClick = { state.notify("已复制 URI") },
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.primaryContainer,
                                                    shape = RoundedCornerShape(6.dp),
                                                ) {
                                                    Text(
                                                        text = uriItem.matchModeLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    )
                                                }
                                                Icon(
                                                    Icons.Rounded.ContentCopy,
                                                    null,
                                                    modifier = Modifier.size(15.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Text(
                                                text = uriItem.uri,
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. Websites & Linked Apps (non-Bitwarden)
            if (fixture.bitwardenMeta == null && (fixture.websites.isNotEmpty() || fixture.linkedApps.isNotEmpty())) {
                item("websites_block") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PrismBorderedCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                PrismCardHeader(
                                    title = "网站与绑定应用",
                                    icon = Icons.Rounded.Language,
                                    badge = "${fixture.websites.size + fixture.linkedApps.size}",
                                )
                                fixture.websites.forEach { url ->
                                    PrismInlineFieldRow(
                                        icon = Icons.Rounded.Link,
                                        label = "网址",
                                        value = url,
                                        monospace = false,
                                        onCopy = { state.notify("已复制网址") },
                                    )
                                }
                                fixture.linkedApps.forEach { app ->
                                    PrismInlineFieldRow(
                                        icon = Icons.Rounded.Apps,
                                        label = "Android 应用",
                                        value = app,
                                        monospace = false,
                                        onCopy = { state.notify("已复制应用标识") },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 7. Custom Fields Accordion
            if (fixture.customFields.isNotEmpty()) {
                item("custom_fields") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PrismAccordionCard(
                            title = "自定义字段",
                            subtitle = "含受保护字段与原生扩展属性",
                            icon = Icons.Rounded.Tune,
                            countBadge = "${fixture.customFields.size}",
                            expanded = state.isSectionExpanded("custom_fields"),
                            onToggle = { state.toggleSection("custom_fields") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                fixture.customFields.forEach { cf ->
                                    val key = "prism_cf_${cf.id}"
                                    val revealed = !cf.isProtected || state.isRevealed(key)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp),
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
                                                        Text(
                                                            text = "· $tag",
                                                            style = MaterialTheme.typography.labelSmall,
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
                                                    Icon(
                                                        if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                        contentDescription = "显示字段",
                                                        modifier = Modifier.size(19.dp),
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { state.notify("已复制 ${cf.label}") }) {
                                                Icon(
                                                    Icons.Rounded.ContentCopy,
                                                    contentDescription = "复制",
                                                    modifier = Modifier.size(18.dp),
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

            // 8. KeePass Attachments Accordion
            if (fixture.attachments.isNotEmpty()) {
                item("attachments") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PrismAccordionCard(
                            title = "原生附件",
                            subtitle = "随 KDBX 文件完整加密存储",
                            icon = Icons.Rounded.AttachFile,
                            countBadge = "${fixture.attachments.size}",
                            expanded = state.isSectionExpanded("attachments"),
                            onToggle = { state.toggleSection("attachments") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                fixture.attachments.forEach { att ->
                                    Surface(
                                        onClick = { state.notify("已准备预览 ${att.fileName}") },
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.primary)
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
                }
            }

            // 9. Revision History Accordion
            if (fixture.history.isNotEmpty()) {
                item("history") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PrismAccordionCard(
                            title = "版本修订记录",
                            subtitle = "点击任意版本查看快照",
                            icon = Icons.Rounded.History,
                            countBadge = "${fixture.history.size}",
                            expanded = state.isSectionExpanded("history"),
                            onToggle = { state.toggleSection("history") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                fixture.history.forEach { rev ->
                                    Surface(
                                        onClick = { state.activeSheet = DetailSheet.HistoryDetail(rev) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Text(
                                                    text = "v${rev.versionIndex}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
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
            }

            // 10. Notes Card
            if (state.editedNotes.isNotBlank()) {
                item("notes") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PrismBorderedCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PrismCardHeader(title = "备注说明", icon = Icons.AutoMirrored.Rounded.Notes)
                                Text(
                                    text = state.editedNotes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            // 11. Compact 2-Column Technical Audit Footer
            item("audit_footer") {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .navigationBarsPadding(),
                ) {
                    PrismBorderedCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PrismCardHeader(title = "存储与技术档案", icon = Icons.Rounded.Storage)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PrismKeyMetaColumn("来源库", fixture.storage.vaultName, Modifier.weight(1f))
                                PrismKeyMetaColumn("目录", fixture.storage.folderOrPath, Modifier.weight(1f))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PrismKeyMetaColumn("创建时间", fixture.createdAt, Modifier.weight(1f))
                                PrismKeyMetaColumn("最近修改", fixture.updatedAt, Modifier.weight(1f))
                            }
                            fixture.keepassMeta?.let { kp ->
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                PrismKeyMetaColumn("KDBX 派生与 UUID", "${kp.kdfLabel}\n${kp.entryUuid}", Modifier.fillMaxWidth(), monospace = true)
                            }
                            fixture.bitwardenMeta?.let { bw ->
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                PrismKeyMetaColumn("Cipher ID · 同步状态", "${bw.cipherId}\n${bw.syncStatusLabel}", Modifier.fillMaxWidth(), monospace = true)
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
                .padding(bottom = 20.dp),
        )
    }

    DetailModalSheetHost(fixture = fixture, state = state)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PrismHeaderSlab(
    fixture: DetailFixture,
    title: String,
    state: DetailInteractiveState,
    onBack: () -> Unit,
) {
    var splitExpanded by remember { mutableStateOf(false) }
    val splitRotation by animateFloatAsState(
        targetValue = if (splitExpanded) 180f else 0f,
        label = "prism_split_rot",
    )

    val primarySplitLabel = when (fixture.scenario) {
        ScenarioId.WIFI -> "连接网络"
        ScenarioId.API -> "复制令牌"
        ScenarioId.SSH -> "复制公钥"
        ScenarioId.PASSKEY -> "查看绑定密码"
        else -> "复制密码"
    }
    val primarySplitIcon = when (fixture.scenario) {
        ScenarioId.WIFI -> Icons.Rounded.Wifi
        ScenarioId.PASSKEY -> Icons.Rounded.VpnKey
        else -> Icons.Rounded.ContentCopy
    }

    Surface(
        shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f),
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ),
                )
                .statusBarsPadding()
                .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top Utility Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                ) {
                    Text(
                        text = fixture.scenario.categoryZh,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { state.toggleFavorite() }) {
                    Icon(
                        imageVector = if (state.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "收藏",
                        tint = if (state.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { state.activeSheet = DetailSheet.EditPreview }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "编辑")
                }
                IconButton(onClick = { state.activeSheet = DetailSheet.MoreActions }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多")
                }
            }

            // Identity Row + Expressive SplitButton
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = MaterialShapes.Clover4Leaf.toShape(),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = fixture.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Material 3 Expressive SplitButtonLayout + Vault Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box {
                        SplitButtonLayout(
                            leadingButton = {
                                SplitButtonDefaults.TonalLeadingButton(
                                    onClick = {
                                        val msg = when (fixture.scenario) {
                                            ScenarioId.WIFI -> "已发起连接 ${fixture.wifiDetail?.ssid}"
                                            ScenarioId.API -> "已复制 API 访问令牌"
                                            ScenarioId.SSH -> "已复制 OpenSSH 公钥"
                                            ScenarioId.PASSKEY -> "已定位绑定密码条目"
                                            else -> "已复制当前密码"
                                        }
                                        state.notify(msg)
                                    },
                                ) {
                                    Icon(
                                        imageVector = primarySplitIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(SplitButtonDefaults.LeadingIconSize),
                                    )
                                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                    Text(primarySplitLabel)
                                }
                            },
                            trailingButton = {
                                SplitButtonDefaults.TonalTrailingButton(
                                    checked = splitExpanded,
                                    onCheckedChange = { splitExpanded = it },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ExpandMore,
                                        contentDescription = "更多快捷复制",
                                        modifier = Modifier
                                            .size(SplitButtonDefaults.TrailingIconSize)
                                            .graphicsLayer { rotationZ = splitRotation },
                                    )
                                }
                            },
                        )
                        DropdownMenu(
                            expanded = splitExpanded,
                            onDismissRequest = { splitExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("复制账号 / 标识") },
                                onClick = {
                                    splitExpanded = false
                                    state.notify("已复制账号标识")
                                },
                            )
                            if (fixture.wifiDetail != null) {
                                DropdownMenuItem(
                                    text = { Text("出示连接二维码") },
                                    onClick = {
                                        splitExpanded = false
                                        state.activeSheet = DetailSheet.WifiQr
                                    },
                                )
                            }
                            if (fixture.activeAccount(state).totp != null) {
                                DropdownMenuItem(
                                    text = { Text("复制动态验证码") },
                                    onClick = {
                                        splitExpanded = false
                                        state.notify("已复制 6 位验证码")
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("快速编辑条目") },
                                onClick = {
                                    splitExpanded = false
                                    state.activeSheet = DetailSheet.EditPreview
                                },
                            )
                        }
                    }

                    Text(
                        text = fixture.storage.vaultName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PrismAccountDeckRow(
    accounts: List<AccountCredentialFixture>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(accounts) { idx, acc ->
            val selected = idx == selectedIndex
            Surface(
                onClick = { onSelect(idx) },
                shape = RoundedCornerShape(18.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                },
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
            ) {
                Column(
                    modifier = Modifier
                        .width(152.dp)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = acc.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(8.dp),
                        ) {}
                    }
                    Text(
                        text = acc.username,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${acc.roleTag} · ${acc.storageLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PrismBentoMetricRow(
    fixture: DetailFixture,
    account: AccountCredentialFixture,
    state: DetailInteractiveState,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (fixture.scenario) {
            ScenarioId.WIFI -> {
                val wifi = fixture.wifiDetail!!
                PrismBentoTile(
                    modifier = Modifier
                        .weight(1.2f)
                        .fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    bordered = true,
                ) {
                    Text("安全协议", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(wifi.securityProtocol, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${wifi.bandAndChannel}${if (wifi.isHidden) "\n已隐藏广播" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                PrismBentoTile(
                    modifier = Modifier
                        .weight(0.85f)
                        .fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    bordered = false,
                    onClick = { state.activeSheet = DetailSheet.WifiQr },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("扫码接入", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        Icon(Icons.Rounded.QrCode2, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        DeterministicQrCanvas(
                            payload = wifi.qrPayload,
                            darkColor = Color(0xFF161D1D),
                            lightColor = Color.White,
                            modifier = Modifier.size(66.dp),
                        )
                    }
                }
            }

            ScenarioId.API -> {
                val api = fixture.apiTokenDetail!!
                PrismBentoTile(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    bordered = true,
                ) {
                    Text("服务提供方", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(api.provider, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(api.environment, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                PrismBentoTile(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    bordered = false,
                ) {
                    Text("到期提醒", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    Spacer(Modifier.height(4.dp))
                    Text("69 天", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    Text("2027-02-15 截止", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f))
                }
            }

            ScenarioId.SSH -> {
                val ssh = fixture.sshKeyDetail!!
                PrismBentoTile(
                    modifier = Modifier
                        .weight(1.15f)
                        .fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    bordered = true,
                ) {
                    Text("密钥规格", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text("${ssh.algorithm} · ${ssh.keyBits} bit", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(if (ssh.hasPassphrase) "私钥已口令保护" else "无口令保护", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PrismBentoTile(
                    modifier = Modifier
                        .weight(0.85f)
                        .fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    bordered = false,
                ) {
                    Text("授权节点", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    Spacer(Modifier.height(4.dp))
                    Text("${ssh.hostTargets.size} 台主机", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text("跳板机优先", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
                }
            }

            ScenarioId.PASSKEY -> {
                val pk = fixture.passkeyDetail!!
                PrismBentoTile(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    bordered = false,
                ) {
                    Text("认证活跃度", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.height(4.dp))
                    Text("${pk.useCount} 次", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(pk.lastUsedLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                }
                PrismBentoTile(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    bordered = true,
                ) {
                    Text("便携与同步", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text("已备份", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(pk.transports.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            else -> {
                val totp = account.totp
                if (totp != null) {
                    PrismBentoTile(
                        modifier = Modifier
                            .weight(1.25f)
                            .fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        bordered = false,
                        onClick = { state.notify("已复制 6 位验证码") },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("2FA 验证码", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text("${totp.remainingSeconds}s", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = totp.codeFormatted,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.6.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { totp.remainingSeconds.toFloat() / totp.periodSeconds.toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f),
                        )
                    }
                } else {
                    PrismBentoTile(
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        bordered = true,
                    ) {
                        Text("所属密码库", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(account.storageLabel, style = MaterialTheme.typography.titleMedium)
                        Text(account.lastUsedLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                PrismBentoTile(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    bordered = true,
                ) {
                    Text("密码强度", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${account.strength.labelZh} · ${account.entropyBits}b",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = account.passwordAgeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PrismLoginCredentialDeck(
    fixture: DetailFixture,
    account: AccountCredentialFixture,
    state: DetailInteractiveState,
) {
    val secretKey = "prism_pw_${account.id}"
    val revealed = state.isRevealed(secretKey)

    PrismBorderedCard {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PrismCardHeader(
                title = "核心登录凭据",
                icon = Icons.Rounded.VpnKey,
                badge = if (fixture.bitwardenMeta?.requiresReprompt == true) "需二次验证" else account.roleTag,
            )

            // Username row
            Surface(
                onClick = { state.notify("已复制账号") },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("账号 / 用户名", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(account.username, style = MaterialTheme.typography.titleMedium)
                        account.emailAlias?.let { alias ->
                            Text(alias, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = { state.notify("已复制账号") }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "复制账号", modifier = Modifier.size(19.dp))
                    }
                }
            }

            // Password monospace framed vault strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("密码 (${account.password.length} 位)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Row {
                            IconButton(
                                onClick = { state.toggleReveal(secretKey) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "显示或隐藏",
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            IconButton(
                                onClick = { state.notify("已复制密码") },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "复制密码",
                                    modifier = Modifier.size(19.dp),
                                )
                            }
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
                                letterSpacing = 0.7.sp,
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
                }
            }
        }
    }
}

@Composable
private fun PrismWifiBody(
    wifi: design.monica.details.model.WifiDetailFixture,
    state: DetailInteractiveState,
) {
    val revealed = state.isRevealed("prism_wifi")
    PrismBorderedCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PrismCardHeader(title = "接入参数", icon = Icons.Rounded.Wifi, badge = wifi.gatewayIp)
            PrismInlineFieldRow(
                icon = Icons.Rounded.Wifi,
                label = "网络名称 (SSID)",
                value = wifi.ssid,
                monospace = false,
                onCopy = { state.notify("已复制 SSID") },
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("无线密码", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (revealed) wifi.passphrase else maskSecret(wifi.passphrase),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                        )
                    }
                    IconButton(onClick = { state.toggleReveal("prism_wifi") }) {
                        Icon(if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "显示密码")
                    }
                    IconButton(onClick = { state.notify("已复制 Wi-Fi 密码") }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "复制")
                    }
                }
            }
            Text(wifi.routerAdminNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrismApiTokenBody(
    api: design.monica.details.model.ApiTokenDetailFixture,
    state: DetailInteractiveState,
) {
    val revealed = state.isRevealed("prism_api")
    PrismBorderedCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PrismCardHeader(title = "令牌密钥与权限", icon = Icons.Rounded.Code, badge = "${api.scopes.size} Scopes")
            PrismInlineFieldRow(
                icon = Icons.Rounded.Language,
                label = "API Base URL",
                value = api.apiBaseUrl,
                monospace = true,
                onCopy = { state.notify("已复制 API 地址") },
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bearer Token", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (revealed) api.tokenSecret else api.tokenPrefix,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
                        )
                    }
                    IconButton(onClick = { state.toggleReveal("prism_api") }) {
                        Icon(if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "显示令牌")
                    }
                    IconButton(onClick = { state.notify("已复制 API 令牌") }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "复制")
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                api.scopes.forEach { scope ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = scope,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Surface(
                onClick = { state.notify("已复制 cURL 命令") },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun PrismSshBody(
    ssh: design.monica.details.model.SshKeyDetailFixture,
    state: DetailInteractiveState,
) {
    val privRevealed = state.isRevealed("prism_ssh_priv")
    val passRevealed = state.isRevealed("prism_ssh_pass")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PrismBorderedCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PrismCardHeader(title = "指纹与公钥", icon = Icons.Rounded.Key, badge = ssh.comment)
                PrismInlineFieldRow(
                    icon = Icons.Rounded.Security,
                    label = "SHA-256 指纹",
                    value = ssh.fingerprintSha256,
                    monospace = true,
                    onCopy = { state.notify("已复制指纹") },
                )
                PrismInlineFieldRow(
                    icon = Icons.Rounded.Terminal,
                    label = "OpenSSH 公钥",
                    value = ssh.publicKeyOpenSsh,
                    monospace = true,
                    onCopy = { state.notify("已复制公钥") },
                )
            }
        }

        PrismBorderedCard {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PrismCardHeader(title = "私钥内容", icon = Icons.Rounded.Lock, modifier = Modifier.weight(1f))
                    IconButton(onClick = { state.toggleReveal("prism_ssh_priv") }) {
                        Icon(if (privRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "显示私钥")
                    }
                    IconButton(onClick = { state.notify("已复制私钥") }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "复制私钥")
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (privRevealed) ssh.privateKeyOpenSsh else "-----BEGIN OPENSSH PRIVATE KEY-----\n•••• •••• •••• •••• •••• ••••\n-----END OPENSSH PRIVATE KEY-----",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(12.dp),
                    )
                }
                if (ssh.hasPassphrase) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("私钥口令", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (passRevealed) ssh.passphrase else maskSecret(ssh.passphrase),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                        IconButton(onClick = { state.toggleReveal("prism_ssh_pass") }) {
                            Icon(if (passRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "显示口令")
                        }
                    }
                }
            }
        }

        PrismAccordionCard(
            title = "授权主机与配置片段",
            subtitle = ssh.hostTargets.firstOrNull().orEmpty(),
            icon = Icons.Rounded.Terminal,
            countBadge = "${ssh.hostTargets.size}",
            expanded = state.isSectionExpanded("hosts"),
            onToggle = { state.toggleSection("hosts") },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ssh.hostTargets.forEach { host ->
                    Text("• $host", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                }
                Surface(
                    onClick = { state.notify("已复制 SSH 配置") },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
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

@Composable
private fun PrismPasskeyBody(
    passkey: design.monica.details.model.PasskeyDetailFixture,
    state: DetailInteractiveState,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PrismBorderedCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PrismCardHeader(title = "依赖方与账号绑定", icon = Icons.Rounded.VerifiedUser, badge = passkey.rpId)
                PrismInlineFieldRow(
                    icon = Icons.Rounded.Language,
                    label = "服务名称 / RP ID",
                    value = "${passkey.rpName} (${passkey.rpId})",
                    monospace = false,
                    onCopy = { state.notify("已复制 RP ID") },
                )
                PrismInlineFieldRow(
                    icon = Icons.Rounded.VpnKey,
                    label = "关联密码条目",
                    value = "${passkey.boundPasswordTitle} · ${passkey.boundPasswordSubtitle}",
                    monospace = false,
                    onCopy = { state.notify("已打开关联密码") },
                )
            }
        }

        PrismAccordionCard(
            title = "WebAuthn 密码学元数据",
            subtitle = passkey.discoverableLabel,
            icon = Icons.Rounded.Security,
            countBadge = "FIDO2",
            expanded = state.isSectionExpanded("crypto"),
            onToggle = { state.toggleSection("crypto") },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrismInlineFieldRow(Icons.Rounded.Key, "Credential ID", passkey.credentialId, monospace = true) {
                    state.notify("已复制 Credential ID")
                }
                PrismInlineFieldRow(Icons.Rounded.Code, "AAGUID", passkey.aaguid, monospace = true) {
                    state.notify("已复制 AAGUID")
                }
                Text("验证策略：${passkey.userVerificationLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("备份标记：${passkey.backupStateLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PrismBentoTile(
    modifier: Modifier = Modifier,
    containerColor: Color,
    bordered: Boolean,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val border = if (bordered) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)) else null
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(22.dp),
            color = containerColor,
            border = border,
            modifier = modifier,
        ) {
            Column(modifier = Modifier.padding(14.dp)) { content() }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = containerColor,
            border = border,
            modifier = modifier,
        ) {
            Column(modifier = Modifier.padding(14.dp)) { content() }
        }
    }
}

@Composable
private fun PrismBorderedCard(
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        content()
    }
}

@Composable
private fun PrismCardHeader(
    title: String,
    icon: ImageVector,
    badge: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        if (badge != null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun PrismAccordionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    countBadge: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "prism_acc_rot",
    )
    PrismBorderedCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(icon, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = countBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.graphicsLayer { rotationZ = rotation },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    content()
                }
            }
        }
    }
}

@Composable
private fun PrismInlineFieldRow(
    icon: ImageVector,
    label: String,
    value: String,
    monospace: Boolean,
    onCopy: () -> Unit,
) {
    Surface(
        onClick = onCopy,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, null, modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
                    ),
                )
            }
            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PrismKeyMetaColumn(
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
