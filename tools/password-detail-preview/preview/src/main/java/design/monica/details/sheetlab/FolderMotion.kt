@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package design.monica.details.sheetlab

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import design.monica.details.R
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

import takagi.ru.monica.ui.components.animateMonicaContentSize
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val folders = listOf(R.string.fm_root, R.string.fm_accounts, R.string.fm_shopping, R.string.fm_archive)

@Composable
internal fun FolderMotion(onBack: () -> Unit) {
    var depth by remember { mutableIntStateOf(1) }
    var target by remember { mutableIntStateOf(1) }
    var slow by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf(Rail.Path) }
    var picker by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    fun select(next: Rail) {
        if (next.locked) depth = 0
        target = depth
        slow = false
        state = next
    }
    fun navigate(index: Int) {
        if (state.locked || (index == target && state.path)) return
        if (!state.path) select(Rail.Path)
        slow = false
        target = index
    }
    LaunchedEffect(target, state) {
        if (target == depth) return@LaunchedEffect
        if (target == folders.lastIndex) {
            delay(180)
            slow = true
            delay(1050)
        } else delay(40)
        depth = target
        slow = false
    }
    var processed by remember(state) { mutableIntStateOf(0) }
    LaunchedEffect(state) {
        when {
            state == Rail.Move || state == Rail.Copy || state == Rail.Delete -> {
                repeat(12) { delay(480); processed++ }
                select(when (state) {
                    Rail.Move -> Rail.Moved
                    Rail.Copy -> Rail.Copied
                    else -> Rail.Deleted
                })
            }
            state.kind == Kind.Done -> { delay(3000); select(Rail.Path) }
            state == Rail.Syncing -> { delay(2200); select(Rail.Synced) }
            state == Rail.MdbxSync -> { delay(2200); select(Rail.Mdbx) }
            state == Rail.Busy -> { delay(1500); select(Rail.Reloaded) }
        }
    }
    val back = {
        when {
            state.locked -> onBack()
            target != depth -> navigate(depth)
            !state.path -> select(Rail.Path)
            depth > 0 -> navigate(depth - 1)
            else -> onBack()
        }
    }
    BackHandler { back() }
    val cs = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = cs.background) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.fm_up)) }
                Text(if (state.locked) "KeePass" else str(folders[depth]), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                IconButton({ picker = true }) { Icon(Icons.Rounded.MoreVert, str(R.string.rail_more_options)) }
            }
            // Drop outgoing content immediately at the lock boundary, even mid-transition.
            key(state.locked) {
                FolderRail(state, depth, slow, processed, ::navigate, ::select) { details = true }
            }
            if (!state.locked && state != Rail.Loading && state != Rail.Failed) {
                FolderList(depth, ::navigate)
            }
        }
    }
    if (picker) Dialog({ picker = false }) {
        Surface(shape = RoundedCornerShape(24.dp), color = cs.surfaceContainerHigh) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(8.dp)) {
                Rail.entries.forEach { sample ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (state == sample) cs.primaryContainer else cs.surfaceContainerHigh)
                        .clickable { picker = false; select(sample) }.heightIn(min = 48.dp).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(sample.icon, null, Modifier.size(20.dp), tint = if (sample.error) cs.error else cs.primary)
                        Text(sample.caption(), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
    if (details && !state.locked) AlertDialog(onDismissRequest = { details = false },
        title = { Text(state.caption()) }, text = { Text(str(folders[depth]) + " · " + str(R.string.fm_root)) },
        confirmButton = { TextButton({ details = false }) { Text(str(R.string.rail_close)) } })
}

@Composable
private fun FolderRail(state: Rail, depth: Int, slow: Boolean, processed: Int, navigate: (Int) -> Unit,
                       select: (Rail) -> Unit, details: () -> Unit) {
    val motion = LocalExpansionAnimationsEnabled.current
    val cs = MaterialTheme.colorScheme
    val (surface, ink) = when {
        state.path -> cs.surfaceVariant.copy(alpha = .35f) to cs.onSurfaceVariant
        state.error -> lerp(cs.surfaceContainer, cs.errorContainer, .55f) to cs.onErrorContainer
        state.attention -> cs.tertiaryContainer to cs.onTertiaryContainer
        state.locked -> cs.secondaryContainer to cs.onSecondaryContainer
        else -> cs.primaryContainer to cs.onPrimaryContainer
    }
    val color by animateColorAsState(surface, if (motion) tween(220) else snap(), label = "rail tone")
    Surface(Modifier.fillMaxWidth().animateMonicaContentSize(), color = color, contentColor = ink, shape = RoundedCornerShape(14.dp)) {
        AnimatedContent(state, contentKey = { it.path }, label = "rail",
            transitionSpec = {
                if (!motion) (EnterTransition.None togetherWith ExitTransition.None).using(null)
                else (slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Up, tween(260)) togetherWith
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Up, tween(260)))
                    .using(null)
            }) { item ->
            val action = when {
                item.locked || item.kind == Kind.Retry -> Modifier.clickable { select(Rail.Path) }
                item.kind == Kind.Batch -> Modifier.clickable { details() }
                else -> Modifier
            }
            Row(Modifier.fillMaxWidth().then(action).heightIn(min = 42.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.path) {
                    Trail(depth, slow, motion, navigate)
                    AnimatedVisibility(slow, enter = if (motion) expandHorizontally() else EnterTransition.None,
                        exit = if (motion) shrinkHorizontally() else ExitTransition.None) {
                        val loading = str(R.string.fm_loading)
                        Box(Modifier.semantics { contentDescription = loading }) {
                            FolderMark(Icons.Rounded.HourglassEmpty, true, false, motion)
                        }
                    }
                } else {
                    FolderMark(item.icon, item.busy, item.attention || item.error, motion)
                    AnimatedContent(item, Modifier.weight(1f).clipToBounds(), label = "status text",
                        transitionSpec = {
                            if (!motion) (EnterTransition.None togetherWith ExitTransition.None).using(null)
                            else (slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Up, tween(220)) togetherWith
                                slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Up, tween(220))).using(null)
                        }) { status ->
                        Text(status.caption(), Modifier.padding(vertical = 7.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    if (item == Rail.Move || item == Rail.Copy || item == Rail.Delete) {
                        Text("$processed / 12", style = MaterialTheme.typography.labelMedium)
                    }
                }
                when {
                    item.locked || item.kind == Kind.Retry -> Text(str(if (item.locked) R.string.rail_kp_list_unlock else R.string.rail_retry),
                        Modifier.padding(end = 6.dp), style = MaterialTheme.typography.labelMedium)
                    item.kind == Kind.Batch -> Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp))
                    item.kind == Kind.Sync || item.kind == Kind.Mdbx -> {
                        AnimatedVisibility(item.kind == Kind.Mdbx && item != Rail.Mdbx && !item.busy,
                            enter = if (motion) expandHorizontally() else EnterTransition.None,
                            exit = if (motion) shrinkHorizontally() else ExitTransition.None) {
                            var badge by remember { mutableStateOf(item) }
                            if (item.kind == Kind.Mdbx && item != Rail.Mdbx && !item.busy) SideEffect { badge = item }
                            Text(str(badge.label, 3), Modifier.widthIn(max = 108.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (badge.error) cs.errorContainer else cs.tertiaryContainer).padding(6.dp),
                                color = if (badge.error) cs.onErrorContainer else cs.onTertiaryContainer, style = MaterialTheme.typography.labelMedium)
                        }
                        IconButton({ select(if (item.path) Rail.MdbxSync else Rail.Syncing) }, Modifier.size(36.dp), enabled = !item.busy) {
                            if (item == Rail.MdbxSync) FolderMark(item.icon, true, false, motion)
                            else Icon(Icons.Rounded.Sync, str(if (item.path) R.string.rail_legacy_ui_sync_mdbx else R.string.rail_legacy_ui_sync_keepass), Modifier.size(20.dp))
                        }
                    }
                    item.kind == Kind.Error || item.kind == Kind.Notice -> {
                        if (item.kind == Kind.Error) IconButton({ select(Rail.Busy) }, Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Refresh, str(R.string.rail_kp_file_reload), Modifier.size(20.dp))
                        }
                        IconButton({ select(Rail.Path) }, Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Close, str(R.string.rail_close), Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

// One moving edge for the entire suffix. Keep the prefix anchored and follow the end on overflow.
@Composable
private fun RowScope.Trail(depth: Int, slow: Boolean, motion: Boolean, navigate: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val edge = animateFloatAsState(depth.toFloat(), if (motion) spring(1f, 380f) else snap(), label = "path edge")
    val scroll = rememberScrollState()
    LaunchedEffect(depth) { scroll.scrollTo(0) }
    Layout(modifier = Modifier.weight(1f).horizontalScroll(scroll, reverseScrolling = true)
        .wrapContentWidth(Alignment.Start).clipToBounds().padding(vertical = 5.dp),
        content = {
            folders.forEachIndexed { index, label ->
                val active = index == depth
                val tint by animateColorAsState(if (active) cs.primaryContainer else cs.secondaryContainer.copy(alpha = .68f),
                    if (motion) tween(200) else snap(), label = "active folder")
                Row(if (index > depth) Modifier.clearAndSetSemantics {} else Modifier, verticalAlignment = Alignment.CenterVertically) {
                    if (index > 0) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
                    Text(str(label), Modifier.clip(RoundedCornerShape(10.dp)).background(tint)
                        .then(if (index < depth || (active && slow)) Modifier.clickable { navigate(index) } else Modifier)
                        .padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium,
                        color = if (active) cs.onPrimaryContainer else cs.onSecondaryContainer)
                }
            }
        }) { children, constraints ->
        val items = children.map { it.measure(constraints.copy(minWidth = 0)) }
        val position = edge.value.coerceIn(0f, folders.lastIndex.toFloat())
        val width = items.mapIndexed { i, child -> child.width * (position + 1 - i).coerceIn(0f, 1f) }.sum().roundToInt()
        val height = items.maxOf { it.height }
        layout(width, height) {
            var x = 0
            for (child in items) {
                if (x >= width) break
                child.placeRelative(x, (height - child.height) / 2)
                x += child.width
            }
        }
    }
}

@Composable
private fun FolderList(depth: Int, navigate: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(str(R.string.fm_fav) to Icons.Rounded.FavoriteBorder, "2FA" to Icons.Rounded.Shield, str(R.string.fm_notes) to Icons.Rounded.Description).forEach { (name, icon) ->
            Row(Modifier.border(1.dp, cs.outlineVariant, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(name, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (depth > 0) OutlinedButton({ navigate(depth - 1) }) { Text(str(R.string.fm_up)) }
        if (depth < folders.lastIndex) OutlinedButton({ navigate(depth + 1) }) {
            Icon(Icons.Rounded.Folder, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(str(folders[depth + 1]))
        }
    }
    val labels = listOf(R.string.fm_mail, R.string.fm_work, R.string.fm_travel, R.string.fm_library)
    repeat(labels.size) { i ->
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = cs.surfaceContainerHigh) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(Icons.Rounded.Key, null, tint = cs.onSurfaceVariant)
                Text(str(labels[(i + depth) % labels.size]), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(Icons.Rounded.FavoriteBorder, null, Modifier.size(18.dp))
            }
        }
    }
}
