package design.monica.details.sheetlab

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.approvaldesign.LocalApprovalMotionEnabled
import design.monica.details.swipedesign.SwipeActionCard

private data class KeyRow(val handle: String, val site: String, val icon: ImageVector)
private val keys = listOf(
    KeyRow("alex", "GitHub", Icons.Rounded.Code), KeyRow("studio", "Bitwarden", Icons.Rounded.Shield),
    KeyRow("river", "Google", Icons.Rounded.AccountCircle), KeyRow("•••• 0718", "WhatsApp", Icons.Rounded.Phone),
    KeyRow("@alex", "Telegram", Icons.AutoMirrored.Rounded.Send), KeyRow("@studio", "Telegram", Icons.AutoMirrored.Rounded.Send),
    KeyRow("Alex Chen", "Microsoft", Icons.Rounded.Window), KeyRow("work", "GitLab", Icons.Rounded.Terminal),
    KeyRow("team", "Figma", Icons.Rounded.Palette), KeyRow("studio", "Dropbox", Icons.Rounded.Cloud),
)

@Composable
private fun progress(active: Boolean): State<Float> = animateFloatAsState(if (active) 1f else 0f,
    if (LocalApprovalMotionEnabled.current) spring(dampingRatio = .92f, stiffness = 510f) else snap(), label = "select")

@Composable
internal fun PasskeyDemo(back: () -> Unit) {
    var selectedKeys by remember { mutableStateOf(emptySet<KeyRow>()) }
    var detail by remember { mutableStateOf<KeyRow?>(null) }
    var usb by remember { mutableStateOf(false) }
    val selecting = selectedKeys.isNotEmpty()
    val mode by progress(selecting)
    val cs = MaterialTheme.colorScheme
    val clear = { selectedKeys = emptySet<KeyRow>() }
    BackHandler(selecting, clear)
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp)) {
        Column(Modifier.padding(bottom = 84.dp)) {
            Row(Modifier.heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.lab_back)) }
                Text(stringResource(R.string.lab_passkeys), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Only the credential identifies a row. Selection must not restart its swipe coroutine.
                itemsIndexed(keys, key = { _, key -> key.site + ":" + key.handle }) { index, key ->
                    val checked = key in selectedKeys
                    val check by progress(checked)
                    val shape = RoundedCornerShape(18.dp + 8.dp * check)
                    val toggle = { selectedKeys = if (checked) selectedKeys - key else selectedKeys + key }
                    SwipeActionCard(shape, "", stringResource(if (checked) R.string.lab_unselect else R.string.lab_select),
                        checked, LocalApprovalMotionEnabled.current, null, toggle) {
                        Row(Modifier.fillMaxWidth().clip(shape).background(lerp(cs.surfaceContainer, cs.secondaryContainer, check))
                            .combinedClickable(onLongClick = toggle, onClick = { if (selecting) toggle() else detail = key })
                            .testTag("key_$index").semantics { if (selecting) selected = checked }
                            .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(shape = RoundedCornerShape(14.dp + 6.dp * check),
                                color = if (index % 3 == 1) cs.tertiaryContainer else cs.primaryContainer) {
                                Icon(key.icon, null, Modifier.padding(9.dp).size(22.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text("\u2066${key.handle}\u2069", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(key.site, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            // One measured slot, one full-row hit target, no 48dp Checkbox padding.
                            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.graphicsLayer {
                                    scaleX = 1f - mode; scaleY = scaleX; rotationZ = 55f * mode
                                })
                                Box(Modifier.graphicsLayer {
                                    scaleX = mode; scaleY = mode; rotationZ = -55f * (1f - mode)
                                }) { Checkbox(checked, onCheckedChange = null) }
                            }
                        }
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 16.dp, start = 4.dp, end = 4.dp)) {
            val width = 136.dp + (minOf(maxWidth, 214.dp) - 136.dp) * mode
            val travel = (maxWidth - width) * mode
            Surface(Modifier.align(Alignment.CenterEnd).offset(x = -travel).width(width).height(56.dp),
                shape = RoundedCornerShape(18.dp + 10.dp * mode), shadowElevation = 4.dp,
                color = lerp(cs.primaryContainer, cs.secondaryContainer, mode)) {
                if (mode < .5f) {
                    Row(Modifier.clickable(enabled = !selecting) { usb = true }.graphicsLayer { alpha = 1f - 2f * mode },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Icon(Icons.Rounded.Usb, null)
                        Text(stringResource(R.string.lab_usb), Modifier.padding(start = 6.dp),
                            style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Row(Modifier.padding(horizontal = 8.dp).graphicsLayer { alpha = 2f * mode - 1f },
                        verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = cs.primary, shape = RoundedCornerShape(22.dp)) {
                            Text("${selectedKeys.size}", Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton({ selectedKeys = keys.toSet() }, Modifier.testTag("select_all")) {
                            Icon(Icons.Rounded.SelectAll, stringResource(R.string.lab_all_keys))
                        }
                        IconButton(clear, Modifier.testTag("exit_selection")) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.lab_close))
                        }
                    }
                }
            }
        }
    }
    if (detail != null || usb) {
        val dismiss = { detail = null; usb = false }
        AlertDialog(onDismissRequest = dismiss, icon = { Icon(detail?.icon ?: Icons.Rounded.Usb, null) },
            title = { Text(detail?.site ?: stringResource(R.string.lab_usb)) },
            text = { Text(detail?.handle ?: stringResource(R.string.lab_no_key)) },
            confirmButton = { TextButton(dismiss) { Text(stringResource(R.string.lab_close)) } })
    }
}
