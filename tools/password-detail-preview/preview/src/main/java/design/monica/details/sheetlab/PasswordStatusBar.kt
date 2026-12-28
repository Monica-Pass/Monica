package design.monica.details.sheetlab

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import design.monica.details.R
import kotlinx.coroutines.delay
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.animateMonicaContentSize

private const val BatchSize = 12
private val Rail.runningBatch get() = this == Rail.Move || this == Rail.Copy || this == Rail.Delete

private fun Rail.showsPath(keepass: Boolean) = path ||
    (keepass && (this == Rail.Pending || this == Rail.Syncing || this == Rail.Synced))

@Composable
private fun Rail.localizedCaption(): String {
    val text = caption()
    return if (LocalLayoutDirection.current == LayoutDirection.Rtl) text.replace('→', '←') else text
}

@Composable
internal fun PasswordStatusPicker(current: Rail, select: (Rail) -> Unit) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(Icons.Rounded.MoreVert, stringResource(R.string.rail_more_options))
    }
    if (open) Dialog(onDismissRequest = { open = false }) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            LazyColumn(Modifier.padding(8.dp), state = rememberLazyListState(current.ordinal)) {
                items(Rail.entries, key = { it.name }) { item ->
                    Surface(onClick = { open = false; select(item) }, shape = RoundedCornerShape(14.dp),
                        color = if (item == current) MaterialTheme.colorScheme.primaryContainer else Color.Transparent) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(item.icon, null, Modifier.size(20.dp))
                            Text(item.localizedCaption(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PasswordStatusBar(
    status: Rail,
    section: State<Char>,
    sections: List<Char>,
    groups: List<PreviewGroup>,
    slow: Boolean,
    keepass: Boolean,
    onNavigate: (Int) -> Unit,
    select: (Rail) -> Unit,
) {
    var processed by remember(status) { mutableIntStateOf(0) }
    var details by remember(status.kind) { mutableStateOf(false) }
    // Fixture transitions only. Leaving a state cancels any outstanding completion.
    LaunchedEffect(status) {
        if (status.runningBatch) {
            repeat(BatchSize) { delay(550); processed++ }
            select(when (status) {
                Rail.Move -> Rail.Moved
                Rail.Copy -> Rail.Copied
                else -> Rail.Deleted
            })
        } else {
            val next = when (status) {
                Rail.MdbxSync -> Rail.Mdbx
                Rail.Syncing -> Rail.Synced
                Rail.Busy -> Rail.Reloaded
                Rail.Loading, Rail.Previous, Rail.All, Rail.BwSync, Rail.Synced -> Rail.Path
                else -> if (status.kind == Kind.Done) Rail.Path else return@LaunchedEffect
            }
            delay(3000)
            select(next)
        }
    }
    val motion = LocalExpansionAnimationsEnabled.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).animateMonicaContentSize()) {
        // Never retain a previous path, status label or menu through a lock transition.
        key(status.locked) {
            AnimatedContent(status, contentKey = { it.showsPath(keepass) }, label = "passwordStatus", transitionSpec = {
                val enter = if (motion) fadeIn(tween(160, delayMillis = 80)) else EnterTransition.None
                val exit = if (motion) fadeOut(tween(90)) else ExitTransition.None
                (enter togetherWith exit).using(null)
            }) { item ->
                if (item.showsPath(keepass)) {
                    PasswordLocation(item, section, sections, groups, slow, keepass, onNavigate) {
                        select(if (keepass) Rail.Syncing else Rail.MdbxSync)
                    }
                } else {
                    PasswordStatusContent(item, processed, select) { details = true }
                }
            }
        }
    }
    if (details && status.kind == Kind.Batch) {
        AlertDialog(onDismissRequest = { details = false }, title = { Text(status.localizedCaption()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(groups.joinToString(" › ") { it.name })
                    if (status.runningBatch) BatchCount(processed)
                }
            },
            confirmButton = { TextButton({ details = false }) { Text(stringResource(R.string.rail_close)) } })
    }
}

@Composable
private fun PasswordLocation(
    status: Rail, section: State<Char>, sections: List<Char>, groups: List<PreviewGroup>,
    slow: Boolean, keepass: Boolean, onNavigate: (Int) -> Unit, sync: () -> Unit,
) {
    val motion = LocalExpansionAnimationsEnabled.current
    val labels = groups.map { it.name }
    val widths = measurePasswordPath(labels)
    val hasSync = keepass || status.kind == Kind.Mdbx
    val label = when {
        !hasSync || status == Rail.Mdbx || status == Rail.Path -> ""
        keepass && status == Rail.Pending -> stringResource(R.string.rail_legacy_ui_unsynced_count, 3)
        status == Rail.MdbxPending -> stringResource(status.label, 3)
        else -> stringResource(status.label)
    }
    val labelPixels = rememberTextMeasurer().measure(label, MaterialTheme.typography.labelMedium, maxLines = 1).size.width
    val labelWidth = with(LocalDensity.current) { labelPixels.toDp() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Decide both destinations before the animation starts. Intermediate widths must not
        // toggle the breadcrumb layout again while the sync label is sliding in or out.
        val available = maxWidth - 40.dp - (if (slow) 36.dp else 0.dp) - (if (hasSync) 8.dp else 0.dp)
        // The 48dp icon target stays anchored. The label adds its width and 10dp padding.
        val preferredWidth = labelWidth + 58.dp
        val expandedWidth = minOf(preferredWidth, maxOf(48.dp, available - 80.dp))
        val compact = widths.total + preferredWidth > available
        var revealed by remember(labels, status, compact) { mutableStateOf(false) }
        var menuOpen by remember { mutableStateOf(false) }
        val interactions = remember { MutableInteractionSource() }
        val pressed by interactions.collectIsPressedAsState()
        LaunchedEffect(revealed, pressed, menuOpen) {
            if (revealed && !pressed && !menuOpen) {
                delay(3000)
                revealed = false
            }
        }
        val showLabel = label.isNotEmpty() && (!compact || revealed)
        val syncWidth = when {
            !hasSync -> 0.dp
            showLabel -> expandedWidth
            else -> 48.dp
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val letter = section.value
            SectionLetterBadge(letter, sections.indexOf(letter).coerceAtLeast(0), motion)
            PasswordPath(groups, widths, available - syncWidth, onNavigate, { menuOpen = it }, Modifier.weight(1f))
            if (slow) {
                val loading = stringResource(R.string.fm_loading)
                Box(Modifier.semantics { contentDescription = loading }) {
                    FolderMark(Icons.Rounded.HourglassEmpty, busy = true, attention = false, motion = motion)
                }
            }
            if (hasSync) {
                PasswordSync(status, label, expandedWidth, showLabel, interactions, { revealed = true }, sync)
            }
        }
    }
}

@Composable
private fun PasswordSync(
    status: Rail, label: String, expandedWidth: Dp, showLabel: Boolean,
    interactions: MutableInteractionSource, onReveal: () -> Unit, sync: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tint = when {
        status.error -> colors.errorContainer
        status.attention -> colors.tertiaryContainer
        else -> colors.secondaryContainer
    }
    val action = stringResource(if (status.kind == Kind.Mdbx) R.string.rail_legacy_ui_sync_mdbx else R.string.rail_legacy_ui_sync_keepass)
    if (status == Rail.Mdbx || status == Rail.Path) {
        FilledTonalIconButton(onClick = sync) { Icon(Icons.Rounded.Sync, action, Modifier.size(20.dp)) }
        return
    }
    val motion = LocalExpansionAnimationsEnabled.current
    val style = MaterialTheme.typography.labelMedium
    val shape = RoundedCornerShape(50)
    Surface(shape = shape, color = tint, modifier = Modifier
        .widthIn(max = expandedWidth)
        .minimumInteractiveComponentSize()
        .padding(horizontal = 4.dp)
        .semantics(mergeDescendants = true) {
            contentDescription = label
            liveRegion = LiveRegionMode.Polite
        }) {
        Row(Modifier.combinedClickable(
            interactionSource = interactions, indication = ripple(), role = Role.Button,
            enabled = !status.busy, onClickLabel = action, onClick = sync,
            onLongClickLabel = if (!showLabel) stringResource(R.string.qs_expand) else null,
            onLongClick = onReveal,
        ).heightIn(min = 40.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(visible = showLabel, modifier = Modifier.weight(1f, fill = false),
                enter = if (motion) expandHorizontally(expandFrom = Alignment.End, animationSpec = tween(PathMotionMillis)) + fadeIn(tween(180, 100)) else EnterTransition.None,
                exit = if (motion) shrinkHorizontally(shrinkTowards = Alignment.End, animationSpec = tween(PathMotionMillis)) + fadeOut(tween(140)) else ExitTransition.None) {
                Text(label, Modifier.padding(start = 6.dp, end = 4.dp).clearAndSetSemantics {},
                    style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (status.busy) {
                FolderMark(status.icon, busy = true, attention = false, motion = motion)
            } else {
                Icon(when (status) {
                    Rail.MdbxError -> Icons.Rounded.Refresh
                    Rail.Pending -> Icons.Rounded.CloudUpload
                    else -> status.icon
                },
                    null, Modifier.size(28.dp).padding(3.dp))
            }
        }
    }
}

@Composable
private fun BatchCount(processed: Int) {
    Text("$processed / $BatchSize", style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Ltr))
}

@Composable
private fun PasswordStatusContent(state: Rail, processed: Int, select: (Rail) -> Unit, details: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalExpansionAnimationsEnabled.current
    val batch = state.kind == Kind.Batch
    val tint = when {
        state.error -> lerp(colors.surfaceContainer, colors.errorContainer, .58f)
        state.attention -> colors.tertiaryContainer
        state.locked || batch || state.kind == Kind.Done || state == Rail.Synced -> colors.primaryContainer
        else -> colors.secondaryContainer
    }
    val interaction = if (batch) Modifier.clickable(role = Role.Button, onClick = details) else Modifier
    Surface(color = tint, contentColor = if (state.error) colors.onErrorContainer else contentColorFor(tint),
        shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().then(interaction).padding(start = 10.dp, end = 6.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                FolderMark(state.icon, state.busy, state.error || state.attention, motion)
                Text(state.localizedCaption(), Modifier.weight(1f).padding(8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleSmall)
                when {
                    state.locked || state.kind == Kind.Retry -> {
                        val label = if (state.locked) R.string.rail_kp_list_unlock else R.string.rail_retry
                        Button(onClick = { select(if (state.locked) Rail.Path else Rail.Loading) },
                            modifier = Modifier.widthIn(max = 144.dp).padding(vertical = 2.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (state.locked) colors.primary else colors.error,
                                contentColor = if (state.locked) colors.onPrimary else colors.onError),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                            Text(stringResource(label))
                        }
                    }
                    batch -> {
                        if (state.runningBatch) BatchCount(processed)
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.padding(horizontal = 4.dp))
                    }
                    state.kind == Kind.Sync && !state.busy -> IconButton({ select(Rail.Syncing) }) {
                        Icon(Icons.Rounded.Sync, stringResource(R.string.rail_legacy_ui_sync_keepass))
                    }
                    state.kind == Kind.Error || state.kind == Kind.Notice -> {
                        if (state.kind == Kind.Error) IconButton({ select(Rail.Busy) }) {
                            Icon(Icons.Rounded.Refresh, stringResource(R.string.rail_kp_file_reload))
                        }
                        IconButton({ select(Rail.Path) }) { Icon(Icons.Rounded.Close, stringResource(R.string.rail_close)) }
                    }
                }
            }
            if (state.runningBatch) {
                val progress by animateFloatAsState(processed.toFloat() / BatchSize,
                    animationSpec = if (motion) tween(350) else snap(), label = "batchProgress")
                LinearProgressIndicator(progress = { progress },
                    modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 10.dp, bottom = 12.dp),
                    color = colors.primary, trackColor = colors.primary.copy(alpha = .16f))
            }
        }
    }
}
