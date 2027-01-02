package takagi.ru.monica.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.cardwallet.WalletExpiryScan
import takagi.ru.monica.ui.cardwallet.WalletScanState
import takagi.ru.monica.ui.cardwallet.rememberWalletToday
import takagi.ru.monica.ui.cardwallet.WalletExpiryResults
import takagi.ru.monica.security.WalletExpiryReport
import takagi.ru.monica.security.WalletExpiryRecord
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.MonicaExpandableContent
import takagi.ru.monica.ui.components.MonicaExpansionChevron
import takagi.ru.monica.data.CompromisedPassword
import takagi.ru.monica.data.DuplicatePasswordGroup
import takagi.ru.monica.data.DuplicateUrlGroup
import takagi.ru.monica.data.InactivePasskeyAccount
import takagi.ru.monica.data.No2FAAccount
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.primaryLinkedAppPackageName
import takagi.ru.monica.data.SecurityAnalysisData
import takagi.ru.monica.data.SecurityAnalysisScopeOption
import takagi.ru.monica.data.SecurityAnalysisScopeType
import takagi.ru.monica.security.securityPasswordMask
import takagi.ru.monica.ui.securitycenter.CenterIssue
import takagi.ru.monica.ui.securitycenter.CenterState
import takagi.ru.monica.ui.securitycenter.DomainReviews
import takagi.ru.monica.ui.securitycenter.SecurityCenterScreen
import takagi.ru.monica.ui.securitycenter.StrengthBand

private enum class SecurityIssueType {
    DUPLICATE_PASSWORDS,
    DUPLICATE_URLS,
    COMPROMISED,
    NO_2FA,
    INACTIVE_PASSKEY,
    SITES,
    WALLET_EXPIRY
}

internal fun SecurityAnalysisData.affectedAccountCount(): Int = buildSet<Long> {
    addAll(domainReviewEntryIds)
    duplicatePasswords.forEach { group -> group.entries.mapTo(this) { it.id } }
    duplicateUrls.forEach { group -> group.entries.mapTo(this) { it.id } }
    compromisedPasswords.mapTo(this) { it.entry.id }
    no2FAAccounts.forEach { if (it.supports2FA) add(it.entry.id) }
    inactivePasskeyAccounts.mapTo(this) { it.entry.id }
}.size

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SecurityAnalysisScreen(
    analysisData: SecurityAnalysisData,
    autoAnalysisEnabled: Boolean,
    onStartAnalysis: () -> Unit,
    onAutoAnalysisEnabledChange: (Boolean) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToPassword: (Long) -> Unit,
    onSelectScope: (String) -> Unit,
    walletScan: WalletExpiryScan = WalletExpiryScan(WalletScanState.IDLE),
    onScanWallet: () -> Unit = {},
    onOpenWallet: (WalletExpiryRecord) -> Unit = {},
) {
    val today = rememberWalletToday()
    val walletReport = remember(walletScan, analysisData.selectedScopeKey, today) {
        walletScan.inventory.report(analysisData.selectedScopeKey, today)
    }
    val scopes = remember(analysisData.availableScopes, analysisData.selectedScopeKey, walletScan) {
        analysisData.availableScopes.map { scope ->
            val count = if (scope.type == SecurityAnalysisScopeType.ALL) walletScan.inventory.records.size
                else walletScan.inventory.scopeCounts[scope.key] ?: 0
            scope.copy(itemCount = scope.itemCount + count)
        }.filter { it.itemCount > 0 || it.key == analysisData.selectedScopeKey || it.key in walletScan.inventory.incompleteScopes ||
            it.type == SecurityAnalysisScopeType.ALL || it.type == SecurityAnalysisScopeType.LOCAL }
    }
    var selectedIssue by rememberSaveable { mutableStateOf<SecurityIssueType?>(null) }
    var lastSelectedIssue by rememberSaveable { mutableStateOf(SecurityIssueType.DUPLICATE_PASSWORDS) }

    val context = LocalContext.current
    var showScope by remember { mutableStateOf(false) }
    val distribution = analysisData.passwordStrengthDistribution
    val selected = scopes.firstOrNull { it.key == analysisData.selectedScopeKey }
    val walletCount = walletReport.expired.size + walletReport.upcoming.size
    val riskTitle = stringResource(R.string.security_risk_cards_title)
    val reviewTitle = if (analysisData.analysisProgress == 100) {
        val count = remember(analysisData) { analysisData.affectedAccountCount() }
        val summary = if (count == 0) {
            stringResource(R.string.security_no_accounts_need_attention)
        } else {
            stringResource(R.string.security_accounts_need_attention, count)
        }
        "$riskTitle · $summary"
    } else {
        riskTitle
    }
    val state = CenterState(
        keyScope = selected,
        title = stringResource(R.string.center_title), back = stringResource(R.string.back),
        scope = scopeDisplayName(selected ?: SecurityAnalysisScopeOption.all(), context),
        score = analysisData.securityScore.takeIf { analysisData.analysisProgress == 100 },
        scoreLabel = stringResource(R.string.security_analysis_score),
        scan = stringResource(if (analysisData.isAnalyzing) R.string.security_analysis_in_progress_short else R.string.refresh),
        scanning = analysisData.isAnalyzing, motion = takagi.ru.monica.ui.components.localExpressiveMotionEnabled(),
        strengthTitle = stringResource(R.string.security_strength_distribution),
        strengths = listOf(
            StrengthBand(stringResource(R.string.strength_weak), distribution.weak),
            StrengthBand(stringResource(R.string.security_strength_medium), distribution.medium),
            StrengthBand(stringResource(R.string.strength_strong), distribution.strong),
            StrengthBand(stringResource(R.string.security_strength_very_strong), distribution.veryStrong),
        ),
        reviewTitle = reviewTitle,
        issues = listOf(
            CenterIssue(SecurityIssueType.SITES.name, stringResource(R.string.center_sites), analysisData.domainReviews.size, Icons.Default.Public),
            CenterIssue(SecurityIssueType.COMPROMISED.name, stringResource(R.string.compromised_passwords), analysisData.compromisedPasswords.size, Icons.Default.Warning),
            CenterIssue(SecurityIssueType.DUPLICATE_PASSWORDS.name, stringResource(R.string.duplicate_passwords), analysisData.duplicatePasswords.sumOf { it.count }, Icons.Default.ContentCopy),
            CenterIssue(SecurityIssueType.NO_2FA.name, stringResource(R.string.no_twofa), analysisData.no2FAAccounts.count { it.supports2FA }, Icons.Default.Security),
            CenterIssue(SecurityIssueType.INACTIVE_PASSKEY.name, stringResource(R.string.inactive_passkeys), analysisData.inactivePasskeyAccounts.size, Icons.Default.VpnKey),
            CenterIssue(SecurityIssueType.DUPLICATE_URLS.name, stringResource(R.string.duplicate_urls), analysisData.duplicateUrls.sumOf { it.count }, Icons.Default.Link),
            CenterIssue(SecurityIssueType.WALLET_EXPIRY.name, stringResource(R.string.wallet_expiry_title),
                walletCount.takeIf { walletScan.state == WalletScanState.READY && (!walletReport.incomplete || it > 0) }, Icons.Default.Event,
                when (walletScan.state) {
                    WalletScanState.IDLE -> stringResource(R.string.wallet_expiry_idle)
                    WalletScanState.READING -> stringResource(R.string.loading)
                    WalletScanState.FAILED -> stringResource(R.string.wallet_expiry_partial)
                    WalletScanState.READY -> if (walletReport.incomplete) stringResource(R.string.wallet_expiry_partial)
                        else stringResource(R.string.wallet_expiry_summary, walletReport.expired.size, walletReport.upcoming.size)
                }),
        ),
        autoLabel = stringResource(R.string.security_analysis_auto_toggle_title), auto = autoAnalysisEnabled,
    )
    Box(Modifier.fillMaxSize()) {
        SecurityCenterScreen(state, onNavigateBack, onStartAnalysis, { showScope = true }, onAutoAnalysisEnabledChange) { issue ->
            val type = SecurityIssueType.valueOf(issue.key)
            if (type == SecurityIssueType.WALLET_EXPIRY && walletScan.state == WalletScanState.IDLE) onScanWallet()
            lastSelectedIssue = type
            selectedIssue = type
        }
        if (showScope) {
            androidx.compose.material3.ModalBottomSheet(onDismissRequest = { showScope = false }) {
                LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                    items(scopes, key = { it.key }) { scope ->
                        androidx.compose.material3.ListItem(
                            headlineContent = { Text(scopeDisplayName(scope, context)) },
                            trailingContent = { Text(scope.itemCount.toString()) },
                            modifier = Modifier.clickable { showScope = false; onSelectScope(scope.key) },
                        )
                    }
                }
            }
        }
        analysisData.error?.let { Snackbar(Modifier.align(Alignment.BottomCenter).padding(16.dp)) { Text(it) } }
        AnimatedVisibility(
            visible = selectedIssue != null,
            enter = slideInHorizontally(
                animationSpec = tween(durationMillis = 300),
                initialOffsetX = { fullWidth -> fullWidth / 8 }
            ) + fadeIn(animationSpec = tween(durationMillis = 280)),
            exit = slideOutHorizontally(
                animationSpec = tween(durationMillis = 280),
                targetOffsetX = { fullWidth -> fullWidth / 8 }
            ) + fadeOut(animationSpec = tween(durationMillis = 150))
        ) {
            SecurityIssueDetailScreen(
                issueType = selectedIssue ?: lastSelectedIssue,
                analysisData = analysisData,
                walletReport = walletReport, walletState = walletScan.state, today = today,
                onScanWallet = onScanWallet, onOpenWallet = { record -> if (walletScan.canOpen()) onOpenWallet(record) },
                onNavigateBack = { selectedIssue = null },
                onNavigateToPassword = onNavigateToPassword
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SecurityIssueDetailScreen(
    issueType: SecurityIssueType,
    analysisData: SecurityAnalysisData,
    walletReport: WalletExpiryReport,
    walletState: WalletScanState,
    today: java.time.LocalDate,
    onScanWallet: () -> Unit,
    onOpenWallet: (WalletExpiryRecord) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToPassword: (Long) -> Unit
) {
    BackHandler(onBack = onNavigateBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (issueType) {
                            SecurityIssueType.SITES -> stringResource(R.string.center_sites)
                            SecurityIssueType.WALLET_EXPIRY -> stringResource(R.string.wallet_expiry_title)
                            SecurityIssueType.DUPLICATE_PASSWORDS -> stringResource(R.string.duplicate_passwords)
                            SecurityIssueType.DUPLICATE_URLS -> stringResource(R.string.duplicate_urls)
                            SecurityIssueType.COMPROMISED -> stringResource(R.string.compromised_passwords)
                            SecurityIssueType.NO_2FA -> stringResource(R.string.no_twofa)
                            SecurityIssueType.INACTIVE_PASSKEY -> stringResource(R.string.inactive_passkeys)
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        when (issueType) {
            SecurityIssueType.SITES -> DomainReviews(analysisData.domainReviews, Modifier.padding(paddingValues))
            SecurityIssueType.WALLET_EXPIRY -> WalletExpiryResults(walletReport, walletState, today, onOpenWallet, onScanWallet, Modifier.padding(paddingValues))
            SecurityIssueType.DUPLICATE_PASSWORDS -> DuplicatePasswordsFlatList(
                groups = analysisData.duplicatePasswords,
                onNavigateToPassword = onNavigateToPassword,
                modifier = Modifier.padding(paddingValues)
            )
            SecurityIssueType.DUPLICATE_URLS -> DuplicateUrlsFlatList(
                groups = analysisData.duplicateUrls,
                onNavigateToPassword = onNavigateToPassword,
                modifier = Modifier.padding(paddingValues)
            )
            SecurityIssueType.COMPROMISED -> CompromisedFlatList(
                items = analysisData.compromisedPasswords,
                onNavigateToPassword = onNavigateToPassword,
                modifier = Modifier.padding(paddingValues)
            )
            SecurityIssueType.NO_2FA -> No2faFlatList(
                items = analysisData.no2FAAccounts,
                onNavigateToPassword = onNavigateToPassword,
                modifier = Modifier.padding(paddingValues)
            )
            SecurityIssueType.INACTIVE_PASSKEY -> InactivePasskeyFlatList(
                items = analysisData.inactivePasskeyAccounts,
                onNavigateToPassword = onNavigateToPassword,
                modifier = Modifier.padding(paddingValues)
            )
        }
    }
}

@Composable
private fun DuplicatePasswordsFlatList(
    groups: List<DuplicatePasswordGroup>,
    onNavigateToPassword: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (groups.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.CheckCircle,
            message = stringResource(R.string.no_duplicate_passwords),
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(groups, key = { it.passwordHash }) { group ->
            CollapsibleSecurityGroupCard(
                title = securityPasswordMask(group.entries.firstOrNull()?.password.orEmpty()),
                subtitle = stringResource(R.string.used_in_accounts, group.count),
                icon = Icons.Default.ContentCopy,
                stateKey = group.passwordHash,
                initiallyExpanded = false
            ) {
                group.entries.forEachIndexed { index, entry ->
                    SecurityDetailEntryRow(
                                entry = entry,
                                title = entry.title,
                                subtitle = entry.username,
                                detail = entry.website,
                                onClick = { onNavigateToPassword(entry.id) }
                            )
                    if (index < group.entries.lastIndex) HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun DuplicateUrlsFlatList(
    groups: List<DuplicateUrlGroup>,
    onNavigateToPassword: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (groups.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.CheckCircle,
            message = stringResource(R.string.no_duplicate_urls),
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(groups, key = { it.url }) { group ->
            CollapsibleSecurityGroupCard(
                title = group.url,
                subtitle = stringResource(R.string.used_in_accounts, group.count),
                icon = Icons.Default.Public,
                stateKey = group.url,
                initiallyExpanded = false
            ) {
                group.entries.forEachIndexed { index, entry ->
                    SecurityDetailEntryRow(
                                entry = entry,
                                title = entry.title,
                                subtitle = entry.username,
                                detail = entry.website,
                                onClick = { onNavigateToPassword(entry.id) }
                            )
                    if (index < group.entries.lastIndex) HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun CollapsibleSecurityGroupCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    stateKey: String,
    initiallyExpanded: Boolean,
    content: @Composable () -> Unit
) {
    var expanded by rememberSaveable(stateKey) { mutableStateOf(initiallyExpanded) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .heightIn(min = 64.dp)
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { expanded = !expanded }) {
                MonicaExpansionChevron(
                    expanded = expanded,
                    contentDescription = stringResource(if (expanded) R.string.collapse else R.string.expand)
                )
            }
        }
        MonicaExpandableContent(expanded = expanded) {
            Column {
                HorizontalDivider()
                content()
            }
        }
    }
}

@Composable
private fun CompromisedFlatList(
    items: List<CompromisedPassword>,
    onNavigateToPassword: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.CheckCircle,
            message = stringResource(R.string.no_compromised_passwords),
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items) { item ->
            SecurityDetailEntryRow(
                entry = item.entry,
                title = item.entry.title,
                subtitle = item.entry.username,
                detail = stringResource(R.string.breached_times, item.breachCount),
                onClick = { onNavigateToPassword(item.entry.id) }
            )
        }
    }
}

@Composable
private fun No2faFlatList(
    items: List<No2FAAccount>,
    onNavigateToPassword: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.CheckCircle,
            message = stringResource(R.string.all_accounts_have_twofa),
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items) { item ->
            SecurityDetailEntryRow(
                entry = item.entry,
                title = item.entry.title,
                subtitle = item.entry.username,
                detail = item.domain,
                onClick = { onNavigateToPassword(item.entry.id) }
            )
        }
    }
}

@Composable
private fun InactivePasskeyFlatList(
    items: List<InactivePasskeyAccount>,
    onNavigateToPassword: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.CheckCircle,
            message = stringResource(R.string.all_accounts_have_passkeys),
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items) { item ->
            SecurityDetailEntryRow(
                entry = item.entry,
                title = item.entry.title,
                subtitle = item.entry.username,
                detail = item.domain,
                onClick = { onNavigateToPassword(item.entry.id) }
            )
        }
    }
}

@Composable
private fun SecurityDetailEntryRow(
    entry: PasswordEntry,
    title: String,
    subtitle: String?,
    detail: String?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SecurityPasswordEntryIcon(entry = entry)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title.ifBlank { "—" },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SecurityPasswordEntryIcon(entry: PasswordEntry) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val simpleIcon = if (entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_SIMPLE) {
        takagi.ru.monica.ui.icons.rememberSimpleIconBitmap(
            slug = entry.customIconValue,
            tintColor = primaryColor
        )
    } else null
    val uploadedIcon = if (entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_UPLOADED) {
        takagi.ru.monica.ui.icons.rememberUploadedPasswordIcon(entry.customIconValue)
    } else null
    val emojiIcon = entry.customIconValue.takeIf {
        entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_EMOJI
    }
    val appPackageName = entry.primaryLinkedAppPackageName()
    val appIcon = if (
        appPackageName.isNotBlank() &&
        !takagi.ru.monica.autofill_ng.ui.isWebAddress(entry.website)
    ) {
        takagi.ru.monica.autofill_ng.ui.rememberAppIcon(appPackageName)
    } else null
    val autoMatchedIcon = takagi.ru.monica.ui.icons.rememberAutoMatchedSimpleIcon(
        website = entry.website,
        title = entry.title,
        appPackageName = appPackageName,
        tintColor = primaryColor,
        enabled = entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_NONE
    )
    val favicon = if (entry.website.isNotBlank()) {
        takagi.ru.monica.autofill_ng.ui.rememberFavicon(
            url = entry.website,
            enabled = autoMatchedIcon.resolved && autoMatchedIcon.slug == null
        )
    } else null
    val bitmap = simpleIcon ?: uploadedIcon ?: autoMatchedIcon.bitmap ?: favicon ?: appIcon

    Box(
        modifier = Modifier
            .size(40.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (emojiIcon != null) {
            takagi.ru.monica.ui.icons.EmojiIconText(emoji = emojiIcon, size = 22.dp)
        } else if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(32.dp).padding(2.dp)
            )
        } else {
            Text(
                text = entry.title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "#",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun EmptyStateView(
    icon: ImageVector,
    message: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(52.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun scopeDisplayName(
    scope: SecurityAnalysisScopeOption,
    context: android.content.Context
): String {
    return when (scope.type) {
        SecurityAnalysisScopeType.ALL -> context.getString(R.string.security_analysis_scope_all)
        SecurityAnalysisScopeType.LOCAL -> context.getString(R.string.security_analysis_scope_local)
        SecurityAnalysisScopeType.KEEPASS -> {
            val name = scope.displayName
            if (!name.isNullOrBlank()) {
                "KeePass · $name"
            } else {
                context.getString(R.string.security_analysis_scope_keepass, scope.sourceId ?: 0L)
            }
        }
        SecurityAnalysisScopeType.BITWARDEN -> {
            val name = scope.displayName
            if (!name.isNullOrBlank()) {
                "Bitwarden · $name"
            } else {
                context.getString(R.string.security_analysis_scope_bitwarden, scope.sourceId ?: 0L)
            }
        }
    }
}
