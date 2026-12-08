package design.monica.details.designs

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import design.monica.details.components.AtelierExpandableBody
import design.monica.details.components.AtelierExpandableSecretSlot
import design.monica.details.components.AtelierMorphingEyeButton
import design.monica.details.components.AtelierPlaintextSecretText
import design.monica.details.components.AtelierProductionActionStrip
import design.monica.details.components.AtelierSectionToggleIndicator
import design.monica.details.components.AtelierSingleLineMaskText
import design.monica.details.components.AtelierSolidMorphTotpCard
import design.monica.details.components.DetailInteractiveState
import design.monica.details.components.DetailModalSheetHost
import design.monica.details.components.DetailSheet
import design.monica.details.components.DeterministicQrCanvas
import design.monica.details.components.LocalFeedbackPill
import design.monica.details.components.atelierMotionEnabled
import design.monica.details.components.groupedTileShape
import design.monica.details.components.rememberAtelierSecretMotion
import design.monica.details.components.rememberDetailInteractiveState
import design.monica.details.components.scenarioIcon
import design.monica.details.model.AccountCredentialFixture
import design.monica.details.model.ApiTokenDetailFixture
import design.monica.details.model.AtelierPreviewOptions
import design.monica.details.model.AtelierRefinement
import design.monica.details.model.AtelierTestTags
import design.monica.details.model.DetailFixture
import design.monica.details.model.PasskeyDetailFixture
import design.monica.details.model.ScenarioId
import design.monica.details.model.SshKeyDetailFixture
import design.monica.details.model.WifiDetailFixture

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun AtelierRefinedScreen(
    fixture: DetailFixture,
    refinement: AtelierRefinement,
    options: AtelierPreviewOptions,
    onBack: () -> Unit,
) {
    val state = rememberDetailInteractiveState(fixture)
    val motionEnabled = atelierMotionEnabled(options.reduceMotion)

    LaunchedEffect(fixture.scenario, options.revealSecret) {
        if (options.revealSecret) {
            val initialKey = when (fixture.scenario) {
                ScenarioId.WIFI -> "wifi_pass"
                ScenarioId.API -> "api_token"
                ScenarioId.SSH -> "ssh_pass"
                else -> "pw_${fixture.accounts.first().id}"
            }
            if (!state.isRevealed(initialKey)) {
                state.toggleReveal(initialKey)
            }
        }
    }

    val isLight = MaterialTheme.colorScheme.surface.luminance() >= 0.5f
    val cardSurfaceColor = when (refinement) {
        AtelierRefinement.INLINE -> if (isLight) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val pageBackgroundColor = when (refinement) {
        AtelierRefinement.INLINE -> if (isLight) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surface
        }
        else -> MaterialTheme.colorScheme.surface
    }

    val isSpecializedScenario = fixture.scenario == ScenarioId.WIFI ||
        fixture.scenario == ScenarioId.API ||
        fixture.scenario == ScenarioId.SSH ||
        fixture.scenario == ScenarioId.PASSKEY

    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true },
    ) {
        Scaffold(
            containerColor = pageBackgroundColor,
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
                    actions = {},
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = pageBackgroundColor,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
            },
            floatingActionButton = {
                AtelierProductionActionStrip(state = state)
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Clean Hero Identity: single sculptural site icon + title + website/subtitle
                item("hero") {
                    RefinedHeroHeader(
                        fixture = fixture,
                        title = state.editedTitle,
                    )
                }

                // 2. Primary Credential Flow: specialized stages or direct vertical account list (username + password + adjacent TOTP)
                if (isSpecializedScenario) {
                    item("primary_stage") {
                        when (fixture.scenario) {
                            ScenarioId.WIFI -> fixture.wifiDetail?.let { wifi ->
                                RefinedWifiStage(
                                    wifi = wifi,
                                    state = state,
                                    refinement = refinement,
                                    cardSurfaceColor = cardSurfaceColor,
                                    motionEnabled = motionEnabled,
                                )
                            }
                            ScenarioId.API -> fixture.apiTokenDetail?.let { api ->
                                RefinedApiTokenStage(
                                    api = api,
                                    state = state,
                                    refinement = refinement,
                                    cardSurfaceColor = cardSurfaceColor,
                                    motionEnabled = motionEnabled,
                                )
                            }
                            ScenarioId.SSH -> fixture.sshKeyDetail?.let { ssh ->
                                RefinedSshKeyStage(
                                    ssh = ssh,
                                    state = state,
                                    refinement = refinement,
                                    cardSurfaceColor = cardSurfaceColor,
                                    motionEnabled = motionEnabled,
                                )
                            }
                            ScenarioId.PASSKEY -> fixture.passkeyDetail?.let { pk ->
                                RefinedPasskeyStage(
                                    passkey = pk,
                                    state = state,
                                    cardSurfaceColor = cardSurfaceColor,
                                    motionEnabled = motionEnabled,
                                )
                            }
                            else -> Unit
                        }
                    }
                } else {
                    itemsIndexed(
                        items = fixture.accounts,
                        key = { _, acc -> "account_${acc.id}" },
                    ) { accountIndex, acc ->
                        val isMulti = fixture.accounts.size > 1
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (isMulti) {
                                RefinedAccountHeaderRow(
                                    index = accountIndex,
                                    account = acc,
                                )
                            } else {
                                Text(
                                    text = "账号密码",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }

                            RefinedCredentialCapsule(
                                account = acc,
                                accountIndex = accountIndex,
                                repromptRequired = fixture.bitwardenMeta?.requiresReprompt == true,
                                state = state,
                                refinement = refinement,
                                cardSurfaceColor = cardSurfaceColor,
                                motionEnabled = motionEnabled,
                            )

                            acc.totp?.let { totp ->
                                val effectiveCountdownStart = if (accountIndex == 0 ||
                                    options.countdownStart != AtelierPreviewOptions.DEFAULT_COUNTDOWN_START
                                ) {
                                    options.countdownStart
                                } else {
                                    totp.remainingSeconds
                                }
                                AtelierSolidMorphTotpCard(
                                    totp = totp,
                                    refinement = refinement,
                                    countdownStart = effectiveCountdownStart,
                                    motionEnabled = motionEnabled,
                                    onCopyCurrentCode = { liveCode ->
                                        state.notify("已复制验证码 $liveCode")
                                    },
                                    cardTag = AtelierTestTags.forAccount(AtelierTestTags.TOTP_CARD, accountIndex, acc.id),
                                    morphTag = AtelierTestTags.forAccount(AtelierTestTags.TOTP_MORPH, accountIndex, acc.id),
                                    countdownTag = AtelierTestTags.forAccount(AtelierTestTags.TOTP_COUNTDOWN, accountIndex, acc.id),
                                    codeTag = AtelierTestTags.forAccount(AtelierTestTags.TOTP_CODE, accountIndex, acc.id),
                                    nextTag = AtelierTestTags.forAccount(AtelierTestTags.TOTP_NEXT, accountIndex, acc.id),
                                )
                            }
                        }
                    }
                }

                // 3. Bitwarden Folder & URI Match Rules
                fixture.bitwardenMeta?.let { bw ->
                    item("bw_uris") {
                        RefinedSectionTitle(
                            title = "Bitwarden 同步与匹配规则",
                            icon = Icons.Rounded.Shield,
                            badge = "${bw.uris.size} 条 URI",
                        )
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Surface(
                                shape = groupedTileShape(0, bw.uris.size + 1),
                                color = cardSurfaceColor,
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
                                    color = cardSurfaceColor,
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

                // 4. Websites & Linked Apps
                if (fixture.bitwardenMeta == null && (fixture.websites.isNotEmpty() || fixture.linkedApps.isNotEmpty())) {
                    item("websites_apps") {
                        RefinedSectionTitle(
                            title = "关联网站与应用",
                            icon = Icons.Rounded.Language,
                        )
                        Spacer(Modifier.height(8.dp))
                        val totalRows = fixture.websites.size + fixture.linkedApps.size
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            fixture.websites.forEachIndexed { idx, url ->
                                RefinedValueTile(
                                    shape = groupedTileShape(idx, totalRows),
                                    surfaceColor = cardSurfaceColor,
                                    icon = Icons.Rounded.Link,
                                    label = if (idx == 0) "主网址" else "备用网址 #${idx + 1}",
                                    value = url,
                                    onCopy = { state.notify("已复制网址") },
                                )
                            }
                            fixture.linkedApps.forEachIndexed { idx, app ->
                                RefinedValueTile(
                                    shape = groupedTileShape(fixture.websites.size + idx, totalRows),
                                    surfaceColor = cardSurfaceColor,
                                    icon = Icons.Rounded.Apps,
                                    label = "绑定应用",
                                    value = app,
                                    onCopy = { state.notify("已复制应用包名") },
                                )
                            }
                        }
                    }
                }

                // 5. Custom Fields (protected fields strictly 1-line collapsed & smoothly expandable)
                if (fixture.customFields.isNotEmpty()) {
                    item("custom_fields") {
                        RefinedExpandableSection(
                            title = "自定义字段",
                            icon = Icons.Rounded.Tune,
                            badge = "${fixture.customFields.size} 项",
                            expanded = state.isSectionExpanded("custom_fields"),
                            motionEnabled = motionEnabled,
                            onToggle = { state.toggleSection("custom_fields") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                fixture.customFields.forEachIndexed { idx, cf ->
                                    val keyName = "cf_${cf.id}"
                                    val revealed = !cf.isProtected || state.isRevealed(keyName)
                                    val fieldMotion = rememberAtelierSecretMotion(
                                        expanded = revealed,
                                        motionEnabled = motionEnabled,
                                        stateKey = keyName,
                                    )
                                    Surface(
                                        shape = groupedTileShape(idx, fixture.customFields.size),
                                        color = cardSurfaceColor,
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
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(
                                                        text = cf.label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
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
                                                if (cf.isProtected) {
                                                    AtelierMorphingEyeButton(
                                                        revealed = revealed,
                                                        motion = fieldMotion,
                                                        onClick = { state.toggleReveal(keyName) },
                                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        revealedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        revealedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        motionEnabled = motionEnabled,
                                                        testTagValue = AtelierTestTags.customFieldToggle(cf.id),
                                                    )
                                                }
                                                IconButton(onClick = { state.notify("已复制 ${cf.label}") }) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ContentCopy,
                                                        contentDescription = "复制",
                                                        modifier = Modifier.size(19.dp),
                                                    )
                                                }
                                            }

                                            if (cf.isProtected) {
                                                AtelierExpandableSecretSlot(
                                                    revealed = revealed,
                                                    motion = fieldMotion,
                                                    stateKey = keyName,
                                                    collapsedContent = {
                                                        AtelierSingleLineMaskText(
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            testTagValue = AtelierTestTags.customFieldText(cf.id),
                                                        )
                                                    },
                                                    expandedContent = {
                                                        AtelierPlaintextSecretText(
                                                            secret = cf.value,
                                                            baseColor = MaterialTheme.colorScheme.onSurface,
                                                            digitColor = MaterialTheme.colorScheme.primary,
                                                            symbolColor = MaterialTheme.colorScheme.tertiary,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            testTagValue = AtelierTestTags.customFieldText(cf.id),
                                                        )
                                                    },
                                                )
                                            } else {
                                                Text(
                                                    text = cf.value,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontFamily = if (cf.value.contains("{")) FontFamily.Monospace else FontFamily.SansSerif,
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. KeePass Native Attachments
                if (fixture.attachments.isNotEmpty()) {
                    item("attachments") {
                        RefinedExpandableSection(
                            title = "原生二进制附件",
                            icon = Icons.Rounded.AttachFile,
                            badge = "${fixture.attachments.size} 个文件",
                            expanded = state.isSectionExpanded("attachments"),
                            motionEnabled = motionEnabled,
                            onToggle = { state.toggleSection("attachments") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                fixture.attachments.forEachIndexed { idx, att ->
                                    Surface(
                                        onClick = { state.notify("已预览附件 ${att.fileName}") },
                                        shape = groupedTileShape(idx, fixture.attachments.size),
                                        color = cardSurfaceColor,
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

                // 7. Revision History
                if (fixture.history.isNotEmpty()) {
                    item("history") {
                        RefinedExpandableSection(
                            title = "修订历史版本",
                            icon = Icons.Rounded.History,
                            badge = "${fixture.history.size} 条",
                            expanded = state.isSectionExpanded("history"),
                            motionEnabled = motionEnabled,
                            onToggle = { state.toggleSection("history") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                fixture.history.forEachIndexed { idx, rev ->
                                    Surface(
                                        onClick = { state.activeSheet = DetailSheet.HistoryDetail(rev) },
                                        shape = groupedTileShape(idx, fixture.history.size),
                                        color = cardSurfaceColor,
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

                // 8. Notes
                if (state.editedNotes.isNotBlank()) {
                    item("notes") {
                        RefinedSectionTitle(
                            title = "备注",
                            icon = Icons.AutoMirrored.Rounded.Notes,
                        )
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = cardSurfaceColor,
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

                // 9. Storage & Technical Metadata Footer
                item("metadata") {
                    RefinedSectionTitle(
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
                                color = cardSurfaceColor,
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

        // Feedback pill positioned cleanly above the bottom-end ActionStrip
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RefinedHeroHeader(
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

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            shape = badgeShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(60.dp),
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
}

@Composable
private fun RefinedAccountHeaderRow(
    index: Int,
    account: AccountCredentialFixture,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "账号 ${index + 1} · ${account.label}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = account.storageLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RefinedCredentialCapsule(
    account: AccountCredentialFixture,
    accountIndex: Int,
    repromptRequired: Boolean,
    state: DetailInteractiveState,
    refinement: AtelierRefinement,
    cardSurfaceColor: Color,
    motionEnabled: Boolean,
) {
    val secretKey = "pw_${account.id}"
    val revealed = state.isRevealed(secretKey)
    val secretMotion = rememberAtelierSecretMotion(
        expanded = revealed,
        motionEnabled = motionEnabled,
        stateKey = secretKey,
    )

    val containerTag = AtelierTestTags.forAccount(AtelierTestTags.SECRET_CONTAINER, accountIndex, account.id)
    val textTag = AtelierTestTags.forAccount(AtelierTestTags.SECRET_TEXT, accountIndex, account.id)
    val toggleTag = AtelierTestTags.forAccount(AtelierTestTags.SECRET_TOGGLE, accountIndex, account.id)
    val copyTag = AtelierTestTags.forAccount(AtelierTestTags.SECRET_COPY, accountIndex, account.id)

    // Outer Surface intentionally has NO animateContentSize: AtelierExpandableSecretSlot is the sole height animator.
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = cardSurfaceColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Half: Username (simple functional icon, no duplicate large avatar circle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { state.notify("已复制账号") }
                    .padding(start = 18.dp, end = 8.dp, top = 15.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AlternateEmail,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (account.roleTag.isNotBlank()) "用户名 · ${account.roleTag}" else "用户名",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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

            // Bottom Half: Borderless Tinted Secret Chamber (single-line collapsed -> Bitwarden-physics expand)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(
                    alpha = when (refinement) {
                        AtelierRefinement.INLINE -> 0.50f
                        AtelierRefinement.COMPANION -> 0.58f
                        AtelierRefinement.DOCK -> 0.55f
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
                    .testTag(containerTag),
            ) {
                val chamberModifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 14.dp)

                Column(
                    modifier = chamberModifier,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Header row: functional Key icon + label + pinned Eye/Copy controls (never jump on expand)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                            )
                            Text(
                                text = "密码",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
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
                            if (revealed) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                ) {
                                    Text(
                                        text = "${account.password.length} 位",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        AtelierMorphingEyeButton(
                            revealed = revealed,
                            motion = secretMotion,
                            onClick = { state.toggleReveal(secretKey) },
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                            revealedContainerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            revealedContentColor = MaterialTheme.colorScheme.onPrimary,
                            motionEnabled = motionEnabled,
                            testTagValue = toggleTag,
                        )
                        FilledTonalIconButton(
                            onClick = { state.notify("已复制密码") },
                            modifier = Modifier.testTag(copyTag),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "复制密码",
                            )
                        }
                    }

                    // Full-width Secret Slot: strictly 1-line dots when hidden, smooth Bitwarden-physics reveal
                    AtelierExpandableSecretSlot(
                        revealed = revealed,
                        motion = secretMotion,
                        stateKey = secretKey,
                        modifier = Modifier.padding(end = 6.dp),
                        collapsedContent = {
                            AtelierSingleLineMaskText(
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.titleMedium,
                                testTagValue = textTag,
                            )
                        },
                        expandedContent = {
                            AtelierPlaintextSecretText(
                                secret = account.password,
                                baseColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                digitColor = MaterialTheme.colorScheme.primary,
                                symbolColor = MaterialTheme.colorScheme.tertiary,
                                style = MaterialTheme.typography.titleMedium,
                                testTagValue = textTag,
                            )
                        },
                    )

                    Spacer(Modifier.height(2.dp))

                    // Compact strength label, matching the original detail layout
                    RefinedStrengthBadge(
                        account = account,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RefinedStrengthBadge(
    account: AccountCredentialFixture,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Text(
            text = account.strength.labelZh,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun RefinedWifiStage(
    wifi: WifiDetailFixture,
    state: DetailInteractiveState,
    refinement: AtelierRefinement,
    cardSurfaceColor: Color,
    motionEnabled: Boolean,
) {
    val revealed = state.isRevealed("wifi_pass")
    val secretMotion = rememberAtelierSecretMotion(
        expanded = revealed,
        motionEnabled = motionEnabled,
        stateKey = "wifi_pass",
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = cardSurfaceColor,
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
                    color = MaterialTheme.colorScheme.primaryContainer.copy(
                        alpha = if (refinement == AtelierRefinement.INLINE) 0.50f else 0.55f,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp)
                        .testTag(AtelierTestTags.SECRET_CONTAINER),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "无线密码",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                modifier = Modifier.weight(1f),
                            )
                            AtelierMorphingEyeButton(
                                revealed = revealed,
                                motion = secretMotion,
                                onClick = { state.toggleReveal("wifi_pass") },
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                revealedContainerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                revealedContentColor = MaterialTheme.colorScheme.onPrimary,
                                motionEnabled = motionEnabled,
                                testTagValue = AtelierTestTags.SECRET_TOGGLE,
                            )
                            FilledTonalIconButton(
                                onClick = { state.notify("已复制 Wi-Fi 密码") },
                                modifier = Modifier.testTag(AtelierTestTags.SECRET_COPY),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "复制")
                            }
                        }
                        AtelierExpandableSecretSlot(
                            revealed = revealed,
                            motion = secretMotion,
                            stateKey = "wifi_pass",
                            modifier = Modifier.padding(end = 6.dp),
                            collapsedContent = {
                                AtelierSingleLineMaskText(
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    style = MaterialTheme.typography.titleMedium,
                                    testTagValue = AtelierTestTags.SECRET_TEXT,
                                )
                            },
                            expandedContent = {
                                AtelierPlaintextSecretText(
                                    secret = wifi.passphrase,
                                    baseColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    digitColor = MaterialTheme.colorScheme.primary,
                                    symbolColor = MaterialTheme.colorScheme.tertiary,
                                    style = MaterialTheme.typography.titleMedium,
                                    testTagValue = AtelierTestTags.SECRET_TEXT,
                                )
                            },
                        )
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
            color = cardSurfaceColor,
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
private fun RefinedApiTokenStage(
    api: ApiTokenDetailFixture,
    state: DetailInteractiveState,
    refinement: AtelierRefinement,
    cardSurfaceColor: Color,
    motionEnabled: Boolean,
) {
    val revealed = state.isRevealed("api_token")
    val secretMotion = rememberAtelierSecretMotion(
        expanded = revealed,
        motionEnabled = motionEnabled,
        stateKey = "api_token",
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = cardSurfaceColor,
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
                    color = MaterialTheme.colorScheme.primaryContainer.copy(
                        alpha = if (refinement == AtelierRefinement.INLINE) 0.50f else 0.55f,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp)
                        .testTag(AtelierTestTags.SECRET_CONTAINER),
                ) {
                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Bearer 令牌密钥",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                modifier = Modifier.weight(1f),
                            )
                            AtelierMorphingEyeButton(
                                revealed = revealed,
                                motion = secretMotion,
                                onClick = { state.toggleReveal("api_token") },
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                revealedContainerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                revealedContentColor = MaterialTheme.colorScheme.onPrimary,
                                motionEnabled = motionEnabled,
                                testTagValue = AtelierTestTags.SECRET_TOGGLE,
                            )
                            FilledTonalIconButton(
                                onClick = { state.notify("已复制 API 令牌") },
                                modifier = Modifier.testTag(AtelierTestTags.SECRET_COPY),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "复制令牌")
                            }
                        }
                        AtelierExpandableSecretSlot(
                            revealed = revealed,
                            motion = secretMotion,
                            stateKey = "api_token",
                            modifier = Modifier.padding(end = 6.dp),
                            collapsedContent = {
                                AtelierSingleLineMaskText(
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    style = MaterialTheme.typography.bodyLarge,
                                    testTagValue = AtelierTestTags.SECRET_TEXT,
                                )
                            },
                            expandedContent = {
                                AtelierPlaintextSecretText(
                                    secret = api.tokenSecret,
                                    baseColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    digitColor = MaterialTheme.colorScheme.primary,
                                    symbolColor = MaterialTheme.colorScheme.tertiary,
                                    style = MaterialTheme.typography.bodyLarge,
                                    testTagValue = AtelierTestTags.SECRET_TEXT,
                                )
                            },
                        )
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

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cardSurfaceColor,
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
private fun RefinedSshKeyStage(
    ssh: SshKeyDetailFixture,
    state: DetailInteractiveState,
    refinement: AtelierRefinement,
    cardSurfaceColor: Color,
    motionEnabled: Boolean,
) {
    val privRevealed = state.isRevealed("ssh_private")
    val passRevealed = state.isRevealed("ssh_pass")
    val privMotion = rememberAtelierSecretMotion(privRevealed, motionEnabled, stateKey = "ssh_private")
    val passMotion = rememberAtelierSecretMotion(passRevealed, motionEnabled, stateKey = "ssh_pass")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = cardSurfaceColor,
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

        // Public Key + Private Key Capsule (zero animateContentSize on outer Surface)
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cardSurfaceColor,
            modifier = Modifier.fillMaxWidth(),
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
                    color = MaterialTheme.colorScheme.primaryContainer.copy(
                        alpha = if (refinement == AtelierRefinement.INLINE) 0.50f else 0.55f,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp)
                        .testTag(AtelierTestTags.SECRET_CONTAINER),
                ) {
                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 14.dp),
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
                            AtelierMorphingEyeButton(
                                revealed = privRevealed,
                                motion = privMotion,
                                onClick = { state.toggleReveal("ssh_private") },
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                revealedContainerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                revealedContentColor = MaterialTheme.colorScheme.onPrimary,
                                motionEnabled = motionEnabled,
                                testTagValue = null,
                            )
                            IconButton(onClick = { state.notify("已复制私钥") }) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "复制私钥",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        AtelierExpandableSecretSlot(
                            revealed = privRevealed,
                            motion = privMotion,
                            stateKey = "ssh_private",
                            modifier = Modifier.padding(end = 6.dp),
                            collapsedContent = {
                                AtelierSingleLineMaskText(
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    style = MaterialTheme.typography.bodyMedium,
                                    testTagValue = null,
                                )
                            },
                            expandedContent = {
                                Text(
                                    text = ssh.privateKeyOpenSsh,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            },
                        )

                        if (ssh.hasPassphrase) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f),
                                modifier = Modifier.padding(end = 6.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "私钥口令",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                    modifier = Modifier.weight(1f),
                                )
                                AtelierMorphingEyeButton(
                                    revealed = passRevealed,
                                    motion = passMotion,
                                    onClick = { state.toggleReveal("ssh_pass") },
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                    revealedContainerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    revealedContentColor = MaterialTheme.colorScheme.onPrimary,
                                    motionEnabled = motionEnabled,
                                    testTagValue = AtelierTestTags.SECRET_TOGGLE,
                                )
                                FilledTonalIconButton(
                                    onClick = { state.notify("已复制私钥口令") },
                                    modifier = Modifier.testTag(AtelierTestTags.SECRET_COPY),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "复制私钥口令")
                                }
                            }
                            AtelierExpandableSecretSlot(
                                revealed = passRevealed,
                                motion = passMotion,
                                stateKey = "ssh_pass",
                                modifier = Modifier.padding(end = 6.dp),
                                collapsedContent = {
                                    AtelierSingleLineMaskText(
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        style = MaterialTheme.typography.bodyMedium,
                                        testTagValue = AtelierTestTags.SECRET_TEXT,
                                    )
                                },
                                expandedContent = {
                                    AtelierPlaintextSecretText(
                                        secret = ssh.passphrase,
                                        baseColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        digitColor = MaterialTheme.colorScheme.primary,
                                        symbolColor = MaterialTheme.colorScheme.tertiary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        testTagValue = AtelierTestTags.SECRET_TEXT,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }

        RefinedExpandableSection(
            title = "授权主机与 SSH 配置片段",
            icon = Icons.Rounded.Terminal,
            badge = "${ssh.hostTargets.size} 台",
            expanded = state.isSectionExpanded("hosts"),
            motionEnabled = motionEnabled,
            onToggle = { state.toggleSection("hosts") },
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cardSurfaceColor,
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
private fun RefinedPasskeyStage(
    passkey: PasskeyDetailFixture,
    state: DetailInteractiveState,
    cardSurfaceColor: Color,
    motionEnabled: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = cardSurfaceColor,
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

        RefinedExpandableSection(
            title = "WebAuthn 凭据详情",
            icon = Icons.Rounded.VerifiedUser,
            badge = passkey.transports.joinToString(" · "),
            expanded = state.isSectionExpanded("crypto"),
            motionEnabled = motionEnabled,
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
                        color = cardSurfaceColor,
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
private fun RefinedSectionTitle(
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
private fun RefinedExpandableSection(
    title: String,
    icon: ImageVector,
    badge: String,
    expanded: Boolean,
    motionEnabled: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val sectionMotion = rememberAtelierSecretMotion(
        expanded = expanded,
        motionEnabled = motionEnabled,
        stateKey = title,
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
            AtelierSectionToggleIndicator(motion = sectionMotion)
        }
        AtelierExpandableBody(motion = sectionMotion) {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun RefinedValueTile(
    shape: Shape,
    surfaceColor: Color,
    icon: ImageVector,
    label: String,
    value: String,
    onCopy: () -> Unit,
) {
    Surface(
        onClick = onCopy,
        shape = shape,
        color = surfaceColor,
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
