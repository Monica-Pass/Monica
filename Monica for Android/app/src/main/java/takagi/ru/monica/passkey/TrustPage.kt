package takagi.ru.monica.passkey

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.ui.rememberAppIcon
import takagi.ru.monica.passkey.TrustedBrowsers.Item
import takagi.ru.monica.ui.components.animateMonicaContentSize
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled
import takagi.ru.monica.ui.haptic.rememberHapticFeedback

private val columnWidth = 68.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun TrustPage(
    items: List<Item>,
    loaded: Boolean,
    saving: Boolean,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onAdd: () -> Unit,
    onHardware: (Item, Boolean) -> Unit,
    onSoftware: (Item, Boolean) -> Unit,
    onReview: (Item) -> Unit,
    onRemove: (Item) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptic = rememberHapticFeedback()
    var details by remember { mutableStateOf<String?>(null) }
    var infoOpen by remember { mutableStateOf(false) }
    var refreshTurns by remember { mutableIntStateOf(0) }
    val rotation by animateFloatAsState(refreshTurns * 360f, if (localExpressiveMotionEnabled()) tween(450) else snap(), label = "refresh")
    val (custom, browsers) = remember(items) { items.partition { it.customApp } }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = colors.surface,
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.hardware_key_trusted_browsers),
                        style = if (LocalDensity.current.fontScale > 1.2f) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("trusted-browsers-back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.hardware_key_back))
                    }
                },
                actions = {
                    IconButton(enabled = !saving, onClick = {
                        haptic.performLightClick()
                        refreshTurns++
                        onRefresh()
                    }) { Icon(Icons.Rounded.Refresh, stringResource(R.string.refresh), Modifier.rotate(rotation)) }
                },
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val stacked = maxWidth < 345.dp || LocalDensity.current.fontScale > 1.17f
            LazyColumn(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxSize().testTag("trusted-apps-list"),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 32.dp),
            ) {
                item("guide") {
                    TrustGuide(infoOpen) {
                        haptic.performLightClick()
                        infoOpen = !infoOpen
                    }
                }
                if (!loaded) {
                    item("loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    return@LazyColumn
                }
                for ((isCustom, group) in listOf(false to browsers, true to custom)) {
                    val section = if (isCustom) R.string.trusted_custom_apps_section else R.string.trusted_browsers_section
                    stickyHeader(key = section) { GroupHeading(section, group.size, stacked) }
                    if (group.isEmpty()) {
                        item {
                            Text(stringResource(if (isCustom) R.string.trusted_custom_apps_empty else R.string.hardware_key_trusted_browsers_empty),
                                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp))
                        }
                    }
                    itemsIndexed(group, key = { _, item -> item.packageName }) { index, item ->
                        val top = if (index == 0) 24.dp else 5.dp
                        val bottom = if (index == group.lastIndex) 24.dp else 5.dp
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp),
                            shape = RoundedCornerShape(top, top, bottom, bottom),
                            color = colors.surfaceContainer,
                        ) {
                            TrustRow(item, stacked, saving,
                                onDetails = {
                                    haptic.performLightClick()
                                    details = item.packageName
                                },
                                onHardware = { onHardware(item, it) },
                                onSoftware = { onSoftware(item, it) },
                            )
                        }
                    }
                }
                item("add") {
                    FilledTonalButton(
                        enabled = !saving,
                        onClick = onAdd,
                        modifier = Modifier.fillMaxWidth().padding(top = 9.dp).heightIn(min = 52.dp)
                            .testTag("trusted-custom-app-add"),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer),
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.trusted_custom_apps_add))
                    }
                    Text(stringResource(R.string.trusted_custom_apps_summary), style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                }
            }
        }
    }
    items.firstOrNull { it.packageName == details }?.let { item ->
        ModalBottomSheet(onDismissRequest = { details = null },
            sheetState = rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
            containerColor = colors.surfaceContainerLow,
        ) {
            AppDetails(
                item = item,
                saving = saving,
                onReview = {
                    details = null
                    onReview(item)
                },
                onRemove = {
                    details = null
                    onRemove(item)
                },
            )
        }
    }
}

@Composable
private fun TrustGuide(expanded: Boolean, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val angle by animateFloatAsState(if (expanded) 180f else 0f,
        if (localExpressiveMotionEnabled()) tween(250) else snap(), label = "guide")
    val title = stringResource(R.string.trusted_apps_guide_title)
    val action = stringResource(if (expanded) R.string.autofill_section_collapse else R.string.autofill_section_expand, title)
    Surface(onClick = onToggle, shape = RoundedCornerShape(24.dp), color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer, modifier = Modifier.testTag("trust-guide")) {
        Column(Modifier.fillMaxWidth().animateMonicaContentSize().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                    repeat(3) { i ->
                        Box(Modifier.size(35.dp).rotate(i * 30f + angle / 4).background(colors.primary, RoundedCornerShape(11.dp)))
                    }
                    Icon(Icons.Rounded.VerifiedUser, null, Modifier.size(21.dp), tint = colors.onPrimary)
                }
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading), fontWeight = FontWeight.Medium)
                Icon(Icons.Rounded.ExpandMore, action, Modifier.rotate(angle))
            }
            if (expanded) {
                val hint = stringResource(R.string.hardware_key_trusted_browsers_hint)
                Text(stringResource(R.string.hardware_key_trusted_browsers_summary),
                    Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp), style = MaterialTheme.typography.titleSmall)
                if (hint.isNotEmpty()) Text(hint, Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun GroupHeading(label: Int, size: Int, stacked: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(colors.surface).padding(start = 12.dp, top = 17.dp, end = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).semantics { heading() }, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                color = colors.primary, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(7.dp))
            Text(size.toString(), color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.background(colors.surfaceContainerHigh, CircleShape).padding(horizontal = 7.dp, vertical = 2.dp))
        }
        if (!stacked && size > 0) {
            ScopeHeading(false)
            ScopeHeading(true)
        }
    }
}

@Composable
private fun ScopeHeading(hardware: Boolean) {
    Text(stringResource(if (hardware) R.string.hardware_key_title else R.string.passkey_title),
        modifier = Modifier.width(columnWidth), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
        color = if (hardware) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
}

@Composable
internal fun AppMark(item: Item, modifier: Modifier = Modifier) {
    val icon = if (item.installed) rememberAppIcon(item.packageName) else null
    Box(modifier.size(40.dp).background(if (icon != null) Color.White else MaterialTheme.colorScheme.secondaryContainer,
        RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        if (icon != null) Image(icon, null, Modifier.size(30.dp))
        else Icon(if (item.customApp) Icons.Rounded.Apps else Icons.Rounded.Language, null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
private fun TrustRow(item: Item, stacked: Boolean, saving: Boolean, onDetails: () -> Unit,
    onHardware: (Boolean) -> Unit, onSoftware: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val prefix = if (item.customApp) "trusted-custom-app" else "trusted-browser"
    val available = item.installed && item.certificateSha256 != null && (item.customApp || item.browserCandidate)
    val warning = when {
        !item.installed -> R.string.hardware_key_trusted_browsers_not_installed
        item.signatureChanged -> R.string.hardware_key_trusted_browsers_signature_changed
        item.certificateSha256 == null -> R.string.trusted_custom_apps_multi_signer
        else -> null
    }
    val controls = available && !item.builtIn && warning == null
    Column {
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable(onClickLabel = stringResource(R.string.pm_details), onClick = onDetails)
                .testTag("$prefix-row-${item.packageName}").heightIn(min = 76.dp)
                .padding(start = 13.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                AppMark(item)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (controls && !stacked) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null,
                                Modifier.size(17.dp), tint = colors.onSurfaceVariant.copy(alpha = 0.72f))
                        }
                    }
                    Text(item.packageName, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            when {
                item.builtIn -> Box(Modifier.width(if (stacked) 110.dp else columnWidth * 2), contentAlignment = Alignment.Center) {
                    Surface(onClick = onDetails, modifier = Modifier.testTag("$prefix-builtin-${item.packageName}"),
                        color = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer, shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Rounded.Verified, null, Modifier.size(16.dp))
                            Text(stringResource(R.string.hardware_key_trusted_browsers_builtin), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                controls && !stacked -> {
                    PermissionSwitch(item, saving, false, onSoftware)
                    PermissionSwitch(item, saving, true, onHardware)
                }
                else -> IconButton(onClick = onDetails) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.pm_details)) }
            }
        }
        if (controls && stacked) {
            for (hardware in listOf(false, true)) {
                Row(Modifier.padding(start = 18.dp, end = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(if (hardware) R.string.hardware_key_title else R.string.passkey_title),
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    PermissionSwitch(item, saving, hardware, if (hardware) onHardware else onSoftware)
                }
            }
        }
        if (warning != null) {
            Row(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp).fillMaxWidth()
                .background(colors.errorContainer, RoundedCornerShape(14.dp)).clickable(onClick = onDetails)
                .padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.WarningAmber, null, Modifier.size(18.dp), tint = colors.onErrorContainer)
                Text(stringResource(warning), color = colors.onErrorContainer, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun PermissionSwitch(item: Item, saving: Boolean, hardware: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptic = rememberHapticFeedback()
    val checked = if (hardware) item.trusted else item.softwareTrusted
    val label = stringResource(if (hardware) R.string.trusted_apps_scope_hardware else R.string.trusted_apps_scope_software)
    val tag = when {
        item.customApp && hardware -> "trusted-custom-app-hardware"
        item.customApp -> "trusted-custom-app-software"
        hardware -> "trusted-browser"
        else -> "trusted-browser-software"
    }
    Box(Modifier.width(columnWidth), contentAlignment = Alignment.Center) {
        Switch(checked = checked, enabled = !saving, onCheckedChange = {
            haptic.performSwitchToggle()
            onChange(it)
        }, modifier = Modifier.testTag("$tag-${item.packageName}").semantics { contentDescription = "${item.label} · $label" },
            colors = SwitchDefaults.colors(
                checkedTrackColor = if (hardware) colors.tertiary else colors.primary,
                checkedThumbColor = if (hardware) colors.onTertiary else colors.onPrimary,
                checkedIconColor = if (hardware) colors.tertiary else colors.primary,
                uncheckedTrackColor = colors.surfaceContainerHighest,
                uncheckedThumbColor = colors.onSurfaceVariant,
                uncheckedBorderColor = Color.Transparent,
            ),
            thumbContent = if (checked) { { Icon(Icons.Rounded.Check, null, Modifier.size(15.dp)) } } else null,
        )
    }
}

@Composable
private fun AppDetails(item: Item, saving: Boolean, onReview: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppMark(item)
            Column {
                Text(item.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(item.packageName, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        if (item.signatureChanged) Text(stringResource(R.string.hardware_key_trusted_browsers_signature_changed), color = colors.error)
        if (!item.installed) Text(stringResource(R.string.hardware_key_trusted_browsers_not_installed), color = colors.error)
        if (item.builtIn) Text(stringResource(R.string.hardware_key_trusted_browsers_builtin), color = colors.primary)
        item.currentVersion?.let { Text(stringResource(R.string.hardware_key_trusted_browsers_current_version, it)) }
        item.trustedVersion?.takeIf { it != item.currentVersion }?.let { Text(stringResource(R.string.hardware_key_trusted_browsers_trusted_version, it)) }
        item.certificateSha256?.let { fingerprint ->
            Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.trusted_apps_fingerprint_label, "").trim().trimEnd(':', '：'),
                        style = MaterialTheme.typography.labelLarge, color = colors.primary)
                    val bytesPerLine = if (LocalDensity.current.fontScale > 1.2f) 4 else 8
                    Text(fingerprint.split(":").chunked(bytesPerLine).joinToString("\n") { it.joinToString(":") },
                        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                        fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 23.sp,
                        letterSpacing = 0.6.sp, color = colors.onSurface)
                }
            }
        }
        val prefix = if (item.customApp) "trusted-custom-app" else "trusted-browser"
        if (item.signatureChanged && item.installed && item.certificateSha256 != null && (item.browserCandidate || item.customApp)) {
            Button(onClick = onReview, enabled = !saving,
                modifier = Modifier.fillMaxWidth().testTag("$prefix-refresh-${item.packageName}")) {
                Text(stringResource(R.string.hardware_key_trusted_browsers_refresh))
            }
        }
        if (item.customApp || (item.hasStoredTrust && (!item.trusted || item.builtIn))) {
            TextButton(onClick = onRemove, enabled = !saving,
                modifier = Modifier.fillMaxWidth().testTag("$prefix-remove-${item.packageName}")) {
                Icon(Icons.Rounded.DeleteOutline, null, tint = colors.error)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.remove), color = colors.error)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
