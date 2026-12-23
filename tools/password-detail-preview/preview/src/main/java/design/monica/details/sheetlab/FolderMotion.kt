package design.monica.details.sheetlab

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import design.monica.details.R
import kotlinx.coroutines.delay
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.animateMonicaContentSize

// A synthetic single unlocked vault. Never retain content across a lock or vault change.
@Composable
internal fun FolderMotion(onBack: () -> Unit) {
    val path = listOf(R.string.fm_root, R.string.fm_accounts, R.string.fm_shopping, R.string.fm_archive)
    var depth by rememberSaveable { mutableIntStateOf(1) }
    var previousDepth by remember { mutableIntStateOf(depth) }
    var target by remember { mutableIntStateOf(depth) }
    var slow by remember { mutableStateOf(false) }
    val motion = LocalExpansionAnimationsEnabled.current
    LaunchedEffect(target) {
        slow = false
        if (target == depth) return@LaunchedEffect
        if (target == path.lastIndex) {
            delay(180)
            slow = true
            delay(1050)
        } else delay(40)
        previousDepth = depth
        depth = target
        slow = false
    }
    val back = { if (target != depth) target = depth else if (depth > 0) target = depth - 1 else onBack() }
    BackHandler { back() }
    val cs = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = cs.background) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.fm_up)) }
                Text(str(path[depth]), style = MaterialTheme.typography.headlineSmall)
            }
            Row(Modifier.fillMaxWidth().animateMonicaContentSize().heightIn(min = 36.dp)
                .clip(RoundedCornerShape(14.dp)).background(cs.surfaceVariant.copy(alpha = .35f)),
                verticalAlignment = Alignment.CenterVertically) {
                val scroll = rememberScrollState()
                LaunchedEffect(scroll.maxValue, depth) {
                    if (scroll.maxValue != Int.MAX_VALUE) scroll.scrollTo(scroll.maxValue)
                }
                Row(Modifier.weight(1f).horizontalScroll(scroll).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    path.forEachIndexed { i, res ->
                        val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
                        // A jump to an ancestor retracts the visible suffix from its tip.
                        val exitDelay = (previousDepth - i).coerceAtLeast(0) * 65
                        AnimatedVisibility(i <= depth,
                            enter = if (motion) expandHorizontally(tween(240, easing = FastOutSlowInEasing), Alignment.Start) + slideInHorizontally(tween(210)) { -sign * it / 5 } else EnterTransition.None,
                            exit = if (motion) shrinkHorizontally(tween(140, delayMillis = exitDelay), Alignment.Start) + fadeOut(tween(85, delayMillis = exitDelay)) else ExitTransition.None) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (i > 0) Text(">", Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                                val active = depth == i
                                val tint by animateColorAsState(if (active) cs.primaryContainer else cs.secondaryContainer.copy(alpha = .68f), if (motion) tween(180) else snap(), label = "folder tint")
                                Text(str(res), Modifier.clip(RoundedCornerShape(10.dp)).background(tint)
                                    .clickable(enabled = i < depth || (active && slow)) { target = i }
                                    .padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium,
                                    color = if (active) cs.onPrimaryContainer else cs.onSecondaryContainer)
                            }
                        }
                    }
                }
                if (slow) Box(Modifier.padding(end = 10.dp).size(16.dp)) {
                    if (motion) CircularProgressIndicator(Modifier.fillMaxSize(), strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.HourglassEmpty, str(R.string.fm_loading))
                }
            }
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
                if (depth > 0) OutlinedButton(back) { Text(str(R.string.fm_up)) }
                if (depth < path.lastIndex) OutlinedButton({ target = depth + 1 }) {
                    Icon(Icons.Rounded.Folder, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(path[depth + 1]))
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
    }
}
