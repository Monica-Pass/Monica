package takagi.ru.monica.ui.password.design

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import takagi.ru.monica.R
import takagi.ru.monica.ui.accountsync.ProviderIcon
import takagi.ru.monica.ui.haptic.hapticClick

@Composable
private fun CloudMark(provider: Int, modifier: Modifier) {
    if (provider == R.string.keepass_webdav_database_badge) {
        Icon(Icons.Rounded.Dns, null, modifier.padding(1.dp))
    } else {
        ProviderIcon(provider, modifier.background(Color.White, CircleShape).padding(3.dp))
    }
}

@Composable
internal fun CloudSyncAction(state: PathSync, width: Dp, compact: Boolean, motion: Boolean) {
    var open by remember(state.provider) { mutableStateOf(false) }
    val animatedWidth by animateDpAsState(width, if (motion) tween(PathMotionMillis) else snap(), label = "sync width")
    Box(Modifier.width(animatedWidth)) {
        StageAction(state, compact, motion, onTap = hapticClick {
            if (state.busy) open = true else state.sync()
        }, onHold = hapticClick { open = true })
        StageDetails(state, motion, open) { open = false }
    }
}

@Composable
private fun StageAction(state: PathSync, compact: Boolean, motion: Boolean, onTap: () -> Unit, onHold: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val (surface, ink) = when {
        state.error -> c.errorContainer to c.onErrorContainer
        state.attention -> c.tertiaryContainer to c.onTertiaryContainer
        state.busy -> c.primaryContainer to c.onPrimaryContainer
        else -> c.secondaryContainer to c.onSecondaryContainer
    }
    val background by animateColorAsState(surface, if (motion) tween(220) else snap(), label = "stage background")
    val corner by animateDpAsState(if (compact) 20.dp else if (state.error) 12.dp else 18.dp,
        if (motion) tween(260) else snap(), label = "stage corner")
    val details = stringResource(R.string.keepass_remote_sync_status)
    val providerName = stringResource(requireNotNull(state.provider))
    Box(Modifier.fillMaxWidth().height(48.dp).semantics(mergeDescendants = true) {
        contentDescription = state.action
        stateDescription = listOfNotNull(providerName, state.label, state.detail).joinToString(" · ")
        liveRegion = LiveRegionMode.Polite
    }.clip(RoundedCornerShape(corner)).combinedClickable(role = Role.Button, onClick = onTap,
        onLongClick = onHold, onLongClickLabel = details, hapticFeedbackEnabled = false), contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxWidth().height(38.dp).padding(horizontal = 4.dp)
            .background(background, RoundedCornerShape(corner)).clipToBounds().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            CompositionLocalProvider(LocalContentColor provides ink) {
                BoxWithConstraints(Modifier.weight(1f).clipToBounds()) {
                    if (!compact && maxWidth >= 28.dp) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) {
                        CloudMark(requireNotNull(state.provider), Modifier.size(21.dp))
                        Text(state.label, Modifier.clearAndSetSemantics {}, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
                StageGlyph(state, motion)
            }
        }
    }
}

@Composable
private fun StageGlyph(state: PathSync, motion: Boolean) {
    val ink = LocalContentColor.current
    Box(Modifier.size(28.dp).testTag(state.tag), contentAlignment = Alignment.Center) {
        if (state.progress != null) {
            val amount by key(state.icon) {
                animateFloatAsState(state.progress, if (motion) tween(330) else snap(), label = "unit count")
            }
            CircularProgressIndicator({ amount }, Modifier.size(26.dp), color = ink, strokeWidth = 2.5.dp,
                trackColor = ink.copy(alpha = .19f), gapSize = 1.dp)
        } else if (state.busy && motion) {
            CircularProgressIndicator(Modifier.size(26.dp), color = ink, strokeWidth = 2.dp, trackColor = ink.copy(alpha = .14f))
        }
        AnimatedContent(state.icon, transitionSpec = {
            if (motion) (fadeIn(tween(170, 60)) + scaleIn(initialScale = .65f)) togetherWith fadeOut(tween(100))
            else EnterTransition.None togetherWith ExitTransition.None
        }, label = "direction") { icon -> Icon(icon, null, Modifier.size(if (state.busy) 16.dp else 21.dp)) }
    }
}

@Composable
private fun StageDetails(state: PathSync, motion: Boolean, expanded: Boolean, close: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val provider = requireNotNull(state.provider)
    val tone = when {
        state.error -> c.errorContainer
        state.attention -> c.tertiaryContainer
        else -> c.primaryContainer
    }
    DropdownMenu(expanded = expanded, onDismissRequest = close, modifier = Modifier.width(292.dp).testTag("cloud-sync-details"),
        shape = RoundedCornerShape(26.dp), containerColor = c.surfaceContainerHigh,
        offset = DpOffset(0.dp, 3.dp), shadowElevation = 6.dp) {
        Row(Modifier.fillMaxWidth().padding(start = 17.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            CloudMark(provider, Modifier.size(29.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(provider), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(state.format), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            }
            IconButton(close) { Icon(Icons.Rounded.Close, stringResource(R.string.close), Modifier.size(20.dp)) }
        }
        Surface(color = tone, shape = RoundedCornerShape(18.dp), modifier = Modifier.padding(horizontal = 9.dp).padding(top = 8.dp)) {
            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Icon(state.icon, null, Modifier.size(24.dp))
                    Text(state.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                if (state.progress != null) {
                    val amount by key(state.icon) {
                        animateFloatAsState(state.progress, if (motion) tween(330) else snap(), label = "details progress")
                    }
                    LinearProgressIndicator({ amount }, Modifier.fillMaxWidth().height(7.dp),
                        color = LocalContentColor.current, trackColor = LocalContentColor.current.copy(alpha = .15f))
                }
                state.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
        state.previous?.let { label ->
            Row(Modifier.fillMaxWidth().padding(start = 21.dp, end = 16.dp, top = 12.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.History, null, Modifier.size(17.dp), tint = c.primary)
                Text(label, style = MaterialTheme.typography.labelLarge,
                    color = c.onSurfaceVariant)
            }
        }
        if (!state.busy) {
            FilledTonalButton(onClick = hapticClick { close(); state.sync() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp).padding(top = 6.dp)) {
                Icon(Icons.Rounded.Refresh, null, Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(if (state.error) R.string.retry else R.string.sync_now))
            }
        }
    }
}
