@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.sheetlab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.approvaldesign.*
import takagi.ru.monica.ui.components.animateMonicaContentSize

internal enum class Source(val label: Int, val icon: ImageVector) {
    Local(R.string.lab_local, Icons.Rounded.PhoneAndroid),
    KeePass(R.string.lab_kp, Icons.Rounded.Storage),
    MDBX(R.string.lab_mdbx, Icons.Rounded.Dns),
    Bitwarden(R.string.lab_bw, Icons.Rounded.Cloud),
}

internal data class PickerItem(val id: String, val title: String, val subtitle: String,
    val source: Source, val vault: String? = null, val folder: String? = null)

private data class Scope(val source: Source? = null, val vault: String? = null, val folder: String? = null)

@Composable
internal fun PickerDemo(passwords: Boolean, previous: String?, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    val work = stringResource(R.string.lab_work)
    val personal = stringResource(R.string.lab_personal)
    val dev = stringResource(R.string.lab_dev)
    val travel = stringResource(R.string.lab_travel)
    val items = remember(passwords, work, personal, dev, travel) {
        fun entry(site: String, handle: String, source: Source, vault: String? = null, folder: String? = null) =
            PickerItem(site, site, if (passwords) "$handle · ${site.lowercase()}.com" else "$handle@example.org", source, vault, folder)
        listOf(
            entry("GitHub", "alex", Source.Bitwarden, personal, dev),
            entry("Google", "river", Source.Local),
            entry("Figma", "design", Source.KeePass, work),
            entry("Dropbox", "river", Source.MDBX, personal),
            entry("Airbnb", "alex", Source.Bitwarden, personal, travel),
            entry("GitLab", "studio", Source.Bitwarden, work, dev),
            entry("Microsoft", "team", Source.MDBX, work),
            entry("Notion", "alex", Source.KeePass, personal),
            entry("Discord", "studio", Source.Local),
        )
    }
    VaultItemPickerContent(
        title = stringResource(if (passwords) R.string.lab_pick_password_title else R.string.lab_pick_authenticator_title),
        placeholder = stringResource(if (passwords) R.string.lab_search_password else R.string.lab_search_auth),
        icon = if (passwords) Icons.Rounded.Key else Icons.Rounded.VerifiedUser,
        items = items, selectedId = previous, onDismiss = onDismiss, onSelect = { onSelect(it.id) },
    )
}

@Composable
internal fun VaultItemPickerContent(title: String, placeholder: String, icon: ImageVector,
    items: List<PickerItem>, selectedId: String?, onDismiss: () -> Unit, onSelect: (PickerItem) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf<Source?>(null) }
    var vault by rememberSaveable { mutableStateOf<String?>(null) }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    val filtered = remember(items, query, source, vault, folder) {
        val term = query.trim()
        items.filter { (source == null || it.source == source) && (vault == null || it.vault == vault) &&
            (folder == null || it.folder == folder) && (it.title.contains(term, true) || it.subtitle.contains(term, true)) }
    }
    val scope = Scope(source, vault, folder)
    var browsing by remember { mutableStateOf<Scope?>(null) }
    fun applyScope(next: Scope) {
        source = next.source
        vault = next.vault
        folder = next.folder
        browsing = null
        focus.clearFocus()
    }
    Column(Modifier.fillMaxHeight(.9f)) {
        LabHeader(title, icon, source != null || query.isNotBlank(), onDismiss, filtered.size)
        TextField(value = query, onValueChange = { query = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).testTag("search"),
            shape = RoundedCornerShape(28.dp), leadingIcon = { Icon(Icons.Rounded.Search, null) },
            placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (query.isNotEmpty()) IconButton({ query = "" }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.lab_clear))
                    }
                    Box {
                        IconButton({ focus.clearFocus(); browsing = Scope() }, Modifier.testTag("filters")) {
                            Icon(Icons.Rounded.Tune, stringResource(R.string.lab_filter),
                                tint = if (source != null) cs.primary else cs.onSurfaceVariant)
                        }
                        ScopeMenu(items, scope, browsing, { browsing = it }, ::applyScope)
                    }
                }
            }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent, focusedContainerColor = cs.secondaryContainer,
                unfocusedContainerColor = cs.surfaceContainerHighest))
        val path = listOfNotNull(source?.let { stringResource(it.label) }, vault, folder)
            .joinToString("  /  ") { "\u2068$it\u2069" }
        var lastPath by remember { mutableStateOf("") }
        if (path.isNotEmpty()) SideEffect { lastPath = path }
        Reveal(source != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(path.ifEmpty { lastPath }, Modifier.weight(1f).padding(start = 12.dp),
                    style = MaterialTheme.typography.labelLarge, color = cs.primary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton({ applyScope(Scope()) }, Modifier.testTag("clear_scope")) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.lab_reset), Modifier.size(18.dp))
                }
            }
        }
        LazyColumn(Modifier.weight(1f).testTag("results"), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (filtered.isEmpty()) item(key = "empty") {
                Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.SearchOff, null, Modifier.size(40.dp), tint = cs.primary)
                    Text(stringResource(R.string.lab_empty), Modifier.padding(10.dp), style = MaterialTheme.typography.titleMedium)
                    if (source != null || query.isNotEmpty()) FilledTonalButton({ query = ""; applyScope(Scope()) }, Modifier.testTag("reset")) {
                        Text(stringResource(R.string.lab_reset))
                    }
                }
            }
            itemsIndexed(filtered, key = { _, item -> item.id }) { i, item ->
                val chosen = selectedId == item.id
                Surface(onClick = { onSelect(item) }, shape = groupShape(i == 0, i == filtered.lastIndex),
                    color = if (chosen) cs.primaryContainer else approvalRaisedCardColor(),
                    modifier = Modifier.padding(bottom = 2.dp).testTag("pick_${item.id}").semantics { selected = chosen }) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = RoundedCornerShape(14.dp), color = when (item.source) {
                            Source.Bitwarden -> cs.primaryContainer
                            Source.KeePass -> cs.tertiaryContainer
                            Source.MDBX -> cs.secondaryContainer
                            Source.Local -> cs.surfaceContainerHigh
                        }) { Icon(item.source.icon, null, Modifier.padding(9.dp).size(20.dp)) }
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("\u2068${item.subtitle}\u2069", style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (chosen) Icon(Icons.Rounded.CheckCircle, null, tint = cs.primary)
                        else if (source == null) Text(stringResource(item.source.label), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScopeMenu(items: List<PickerItem>, active: Scope, browsing: Scope?,
    browse: (Scope?) -> Unit, choose: (Scope) -> Unit) {
    // Browsing is provisional: outside tap or Back leaves the current results intact.
    var last by remember { mutableStateOf(Scope()) }
    if (browsing != null) SideEffect { last = browsing }
    val level = browsing ?: last
    val cs = MaterialTheme.colorScheme
    DropdownMenu(expanded = browsing != null, onDismissRequest = { browse(null) },
        shape = RoundedCornerShape(24.dp), containerColor = cs.surfaceContainerHigh,
        modifier = Modifier.width(244.dp).semantics { testTagsAsResourceId = true }) {
        Column(Modifier.fillMaxWidth().animateMonicaContentSize().padding(horizontal = 8.dp)) {
            @Composable fun option(label: String, icon: ImageVector, tag: String, value: Scope, deeper: Boolean = false) {
                val current = value == active
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Surface(onClick = { choose(value) }, shape = RoundedCornerShape(16.dp),
                        color = if (current) cs.secondaryContainer else Color.Transparent,
                        modifier = Modifier.weight(1f).testTag(tag).semantics { selected = current }) {
                        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(if (current) Icons.Rounded.Check else icon, null, Modifier.size(20.dp))
                            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (deeper) IconButton({ browse(value) }, Modifier.testTag("open_$tag")) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            stringResource(if (value.vault == null) R.string.lab_open_vaults else R.string.lab_open_folders, label))
                    }
                }
            }
            if (level.source == null) {
                option(stringResource(R.string.lab_all), Icons.Rounded.Apps, "all", Scope())
                Source.entries.forEach { source ->
                    if (items.any { it.source == source }) option(stringResource(source.label), source.icon,
                        source.name, Scope(source), items.any { it.source == source && it.vault != null })
                }
            } else {
                val scoped = items.filter { it.source == level.source }
                TextButton({ browse(if (level.vault == null) Scope() else Scope(level.source)) },
                    Modifier.testTag("scope_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.lab_back), Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(level.vault ?: stringResource(level.source.label), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (level.vault == null) {
                    option(stringResource(R.string.lab_vaults), Icons.Rounded.Apps, "vault_all", level)
                    scoped.mapNotNull { it.vault }.distinct().forEachIndexed { i, vault ->
                        option(vault, Icons.Rounded.Storage, "vault_$i", level.copy(vault = vault),
                            scoped.any { it.vault == vault && it.folder != null })
                    }
                } else {
                    option(stringResource(R.string.lab_folders), Icons.Rounded.Folder, "folder_all", level)
                    scoped.filter { it.vault == level.vault }.mapNotNull { it.folder }.distinct().forEachIndexed { i, folder ->
                        option(folder, Icons.Rounded.Folder, "folder_$i", level.copy(folder = folder))
                    }
                }
            }
        }
    }
}
