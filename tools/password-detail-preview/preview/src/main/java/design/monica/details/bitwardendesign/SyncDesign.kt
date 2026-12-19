@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.bitwardendesign

import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.approvaldesign.*
import takagi.ru.monica.bitwarden.ui.*
import takagi.ru.monica.ui.components.animateMonicaContentSize

@Composable
private fun Mark(icon: ImageVector, active: Boolean = false, size: Dp = 42.dp) {
    val cs = MaterialTheme.colorScheme
    ApprovalMorphingBadge(icon, active, MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf,
        cs.tertiaryContainer, cs.onTertiaryContainer, cs.primaryContainer, cs.onPrimaryContainer,
        size = size, iconSize = size * .52f)
}

@Composable
internal fun PanelTitle(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SyncButton(running: Boolean, onSync: () -> Unit) {
    FilledTonalIconButton(onSync, Modifier.size(48.dp).testTag("sync"), enabled = !running) {
        if (running && LocalApprovalMotionEnabled.current) LoadingIndicator(Modifier.size(32.dp))
        else Icon(Icons.Rounded.Sync, stringResource(if (running) R.string.bwp_running else R.string.bwp_sync))
    }
}

@Composable
internal fun SyncQueue(
    items: List<Issue>, resolved: Set<String>, locked: Boolean, running: Boolean, back: () -> Unit, sync: () -> Unit,
    showIssues: () -> Unit, compare: (Issue) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val issues = items.filterNot { it.id in resolved }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.bwp_queue)) }, navigationIcon = {
            IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.bwl_back)) }
        })
    }) { insets ->
        Column(Modifier.padding(insets).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (!locked) {
                Surface(shape = staticGroupedShape(0, 2, outer = 26.dp), color = cs.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Mark(Icons.Rounded.Shield, running, 48.dp)
                        Column(Modifier.weight(1f).animateMonicaContentSize()) {
                            Text(stringResource(R.string.bwp_personal), style = MaterialTheme.typography.titleMedium)
                            Text("alex@example.com", style = MaterialTheme.typography.bodyMedium)
                            Text(if (running) stringResource(R.string.bwp_running) else stringResource(R.string.bwp_status, 1, issues.size),
                                style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                        }
                        SyncButton(running, sync)
                    }
                }
                Surface(showIssues, Modifier.fillMaxWidth().testTag("issues"), shape = staticGroupedShape(1, 2, outer = 26.dp),
                    color = cs.secondaryContainer) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.SyncProblem, null)
                        Text(stringResource(R.string.bwp_issues), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Surface(shape = RoundedCornerShape(50), color = cs.primary) {
                            Text(issues.size.toString(), Modifier.padding(horizontal = 10.dp, vertical = 2.dp), style = MaterialTheme.typography.labelLarge)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                    }
                }
                val conflicts = issues.filter { it.conflict }
                Column(Modifier.fillMaxWidth()) {
                    BitwardenExpandableSection(rememberBitwardenVaultMotion(conflicts.isNotEmpty())) {
                        SectionLabel(stringResource(R.string.bwp_conflicts, conflicts.size))
                    }
                    // Keep each fixture in its own slot until its exit finishes, including the last one.
                    items.filter { it.conflict }.forEach { item -> key(item.id) {
                        val index = conflicts.indexOf(item)
                        val visible = rememberBitwardenVaultMotion(index >= 0)
                        val shape = rememberExpressiveGroupedShape(index, conflicts.size, false)
                        BitwardenExpandableSection(visible) {
                            Surface({ compare(item) }, Modifier.fillMaxWidth().padding(bottom = 2.dp).testTag("review$index"),
                                enabled = index >= 0, shape = shape, color = cs.surfaceContainer) {
                                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Icon(Icons.Rounded.Difference, null, tint = cs.primary)
                                    Column(Modifier.weight(1f).animateMonicaContentSize()) {
                                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                                        Text(item.shortId, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                    }
                                    Text(stringResource(R.string.bwp_compare), style = MaterialTheme.typography.labelLarge, color = cs.primary,
                                        modifier = Modifier.widthIn(max = 110.dp))
                                }
                            }
                        }
                    } }
                }
                SectionLabel(stringResource(R.string.bwp_pending))
                ListItem(headlineContent = { Text("Notion") }, supportingContent = { Text(stringResource(R.string.bwp_update)) },
                    leadingContent = { Icon(Icons.Rounded.Schedule, null) },
                    colors = ListItemDefaults.colors(containerColor = cs.surfaceContainer),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)))
                Spacer(Modifier.height(12.dp))
            }
            Surface(shape = RoundedCornerShape(22.dp), color = cs.surfaceContainer, modifier = Modifier.testTag("locked")) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Lock, null, tint = cs.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.bwp_work), style = MaterialTheme.typography.titleMedium)
                        Text("work@example.org", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(stringResource(R.string.bwp_locked), Modifier.widthIn(max = 112.dp),
                        style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, Modifier.padding(start = 12.dp, top = 14.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

private val Issue.shortId get() = "\u2066#${id.take(8)}\u2069"

internal class IssuePanelState {
    var query by mutableStateOf("")
    var expanded by mutableStateOf<String?>(null)
}

// Only a change of content owns this size transition. A row toggling inside it keeps its own clock.
@Composable
private fun <T> ResizingBody(value: T, content: @Composable (T) -> Unit) {
    val enabled = LocalApprovalMotionEnabled.current
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    AnimatedContent(value, modifier = Modifier.fillMaxWidth(), transitionSpec = {
        if (!enabled) (EnterTransition.None togetherWith ExitTransition.None).using(null)
        else (slideInHorizontally(spring(stiffness = 410f)) { it * sign } togetherWith
            slideOutHorizontally(spring(stiffness = 410f)) { -it * sign })
            .using(SizeTransform { _, _ -> spring(stiffness = 410f) })
    }, label = "bitwardenBody") { target -> Column(Modifier.fillMaxWidth()) { content(target) } }
}

@Composable
internal fun IssuesPanel(
    issues: List<Issue>, state: IssuePanelState, running: Boolean, sync: () -> Unit,
    compare: (Issue) -> Unit, open: (Issue, Boolean) -> Unit,
) {
    val query = state.query
    val filtered = issues.filter { it.title.contains(query.trim(), true) || it.id.contains(query.trim(), true) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Mark(Icons.Rounded.SyncProblem, running, 48.dp)
        PanelTitle(stringResource(R.string.bwp_issues), if (running) stringResource(R.string.bwp_running) else
            stringResource(R.string.bwp_personal) + " · alex@example.com", Modifier.weight(1f).animateMonicaContentSize())
        SyncButton(running, sync)
    }
    Spacer(Modifier.height(8.dp))
    if (issues.isNotEmpty()) Input(query, { state.query = it }, R.string.bwp_search, search = true)
    Spacer(Modifier.height(12.dp))
    val noResults = rememberBitwardenVaultMotion(filtered.isEmpty())
    BitwardenExpandableSection(noResults) {
        Text(stringResource(if (issues.isEmpty()) R.string.bwp_empty else R.string.bwp_none),
            Modifier.padding(18.dp).testTag("empty"))
    }
    // Keep matching cards mounted while the other rows shrink out of the list.
    issues.forEach { issue -> key(issue.id) {
        val index = filtered.indexOf(issue)
        val visible = rememberBitwardenVaultMotion(index >= 0)
        BitwardenExpandableSection(visible) {
            IssueCard(issue, index.coerceAtLeast(0), filtered.size, state.expanded == issue.id,
                { state.expanded = if (state.expanded == issue.id) null else issue.id }, compare, open)
        }
    } }
}

@Composable
private fun IssueCard(
    issue: Issue, index: Int, count: Int, active: Boolean, toggle: () -> Unit,
    compare: (Issue) -> Unit, open: (Issue, Boolean) -> Unit,
) {
    val motion = rememberBitwardenVaultMotion(active)
    val large = LocalDensity.current.fontScale > 1.2f
    val cs = MaterialTheme.colorScheme
    val status = stringResource(if (issue.conflict) R.string.bwp_conflict else R.string.bwp_network)
    Surface(shape = rememberExpressiveGroupedShape(index, count, active, pressedRadius = 18.dp), color = approvalRaisedCardColor(),
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
        Column {
            Surface(toggle, color = approvalRaisedCardColor(),
                modifier = Modifier.fillMaxWidth().testTag("issue$index")) {
                Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Mark(if (issue.conflict) Icons.Rounded.Difference else Icons.Rounded.AttachFile, active, 36.dp)
                    Column(Modifier.weight(1f).padding(start = 6.dp, end = 4.dp, bottom = 4.dp)) {
                        Text(issue.title, Modifier.bitwardenIdentityMotion(motion, title = true),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(issue.phase) + " · " + issue.shortId, Modifier.bitwardenIdentityMotion(motion),
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        if (large) Text(status, Modifier.bitwardenIdentityMotion(motion, depth = 1),
                            style = MaterialTheme.typography.labelMedium, color = cs.tertiary)
                    }
                    if (!large) Text(status, Modifier.widthIn(max = 82.dp), style = MaterialTheme.typography.labelMedium, color = cs.tertiary)
                    BitwardenVaultToggleButton(active, motion, toggle)
                }
            }
            BitwardenExpandableSection(motion) {
                Column(Modifier.padding(horizontal = 14.dp).padding(bottom = 10.dp)) {
                    Column(Modifier.bitwardenActionEntrance(motion)) {
                        Text(stringResource(if (issue.conflict) R.string.bwp_conflict_reason else R.string.bwp_retry_reason),
                            style = MaterialTheme.typography.bodyMedium)
                        ItemId(issue)
                    }
                    if (issue.conflict) FlowRow(Modifier.bitwardenActionEntrance(motion, stage = 1), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilledTonalButton({ compare(issue) }, Modifier.testTag("compare")) {
                            Text(stringResource(R.string.bwp_compare))
                        }
                        ItemActions { open(issue, it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemActions(open: (Boolean) -> Unit) {
    TextButton({ open(false) }, Modifier.testTag("details")) { Text(stringResource(R.string.bwp_details)) }
    TextButton({ open(true) }, Modifier.testTag("edit")) { Text(stringResource(R.string.bwp_edit)) }
}

@Composable
internal fun ItemId(issue: Issue) {
    SelectionContainer {
        Text(stringResource(R.string.bwp_id) + " · \u2066${issue.id}\u2069", Modifier.padding(vertical = 8.dp).testTag("fullId"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun Comparison(
    issue: Issue, available: Boolean, running: Boolean, readOnly: Boolean, retry: () -> Unit,
    later: () -> Unit, open: (Boolean) -> Unit, resolve: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val motion = rememberBitwardenVaultMotion(expanded)
    val toggle = { expanded = !expanded }
    var choice by remember { mutableStateOf<Boolean?>(null) }
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Mark(if (available) Icons.Rounded.Difference else Icons.Rounded.CloudOff, !available, 50.dp)
        PanelTitle(stringResource(if (available) R.string.bwp_compare else R.string.bwp_unavailable), null,
            Modifier.weight(1f).animateMonicaContentSize())
    }
    Spacer(Modifier.height(12.dp))
    Surface(shape = RoundedCornerShape(20.dp), color = approvalRaisedCardColor()) {
        Column {
            Surface(toggle, Modifier.fillMaxWidth().testTag("item"), color = approvalRaisedCardColor()) {
                Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(issue.title, Modifier.weight(1f).bitwardenIdentityMotion(motion), style = MaterialTheme.typography.titleMedium)
                    Text(issue.shortId, color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    BitwardenVaultToggleButton(expanded, motion, toggle)
                }
            }
            BitwardenExpandableSection(motion) {
                Column(Modifier.padding(horizontal = 16.dp).bitwardenActionEntrance(motion)) {
                    ItemId(issue)
                    FlowRow { ItemActions(open) }
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    ResizingBody(available) { ready ->
        if (!ready) {
            Text(stringResource(R.string.bwp_reason), Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            FlowRow(Modifier.fillMaxWidth().animateMonicaContentSize().padding(top = 12.dp), horizontalArrangement = Arrangement.End,
                itemVerticalAlignment = Alignment.CenterVertically) {
                TextButton(later, Modifier.testTag("later")) { Text(stringResource(R.string.bwp_later)) }
                Spacer(Modifier.width(8.dp))
                Button(retry, Modifier.heightIn(min = 48.dp).testTag("retry"), enabled = !running) {
                    if (running && LocalApprovalMotionEnabled.current) LoadingIndicator(Modifier.size(22.dp))
                    else Icon(Icons.Rounded.Sync, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (running) R.string.bwp_running else R.string.bwp_retry))
                }
            }
        } else {
            Text(stringResource(R.string.bwp_title), Modifier.padding(start = 8.dp, bottom = 6.dp),
                style = MaterialTheme.typography.labelLarge, color = cs.primary)
            listOf(R.string.bwp_local, R.string.bwp_cloud).forEachIndexed { index, label ->
                Surface(Modifier.fillMaxWidth().padding(bottom = 2.dp), shape = staticGroupedShape(index, 2),
                    color = cs.surfaceContainerHigh) {
                    Column(Modifier.padding(14.dp)) {
                        Text(stringResource(label) + if (index == 0) " · 12:04" else " · 12:08",
                            style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                        Text(if (index == 0) issue.title else "${issue.title} · ${stringResource(R.string.bwp_work)}")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (readOnly) Text(stringResource(R.string.bwp_readonly), Modifier.padding(8.dp))
            else FilledTonalButton({ choice = true }, Modifier.fillMaxWidth().testTag("keepLocal")) {
                Text(stringResource(R.string.bwp_keep_local))
            }
            FilledTonalButton({ choice = false }, Modifier.fillMaxWidth().testTag("keepCloud")) {
                Text(stringResource(R.string.bwp_keep_cloud))
            }
            TextButton(later, Modifier.fillMaxWidth().testTag("later")) { Text(stringResource(R.string.bwp_later)) }
        }
    }
    choice?.let { local ->
        AlertDialog(onDismissRequest = { choice = null },
            title = { Text(stringResource(if (local) R.string.bwp_confirm_local else R.string.bwp_confirm_cloud)) },
            text = { Column { Text(issue.title); ItemId(issue) } },
            dismissButton = { TextButton({ choice = null }) { Text(stringResource(R.string.bwp_cancel)) } },
            confirmButton = { Button({ choice = null; resolve() }) { Text(stringResource(R.string.bwp_confirm)) } })
    }
}
