@file:OptIn(ExperimentalMaterial3Api::class)

package takagi.ru.monica.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.AppIcon
import takagi.ru.monica.ui.components.AppInfo
import takagi.ru.monica.ui.components.loadInstalledApps
import takagi.ru.monica.ui.haptic.hapticSwitchToggleable

@Composable
internal fun RowScope.RuleIdentity(title: String, pkg: String?) {
    if (pkg == null) {
        Icon(Icons.Rounded.Language, null, Modifier.size(40.dp).padding(5.dp), tint = MaterialTheme.colorScheme.tertiary)
    } else {
        AppIcon(AppInfo(pkg, title, null), Modifier.size(40.dp))
    }
    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (pkg != null && title != pkg) {
            Text(pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun RemoveRule(onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.autofill_blocked_fields_remove),
            Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun <T> AutofillRuleList(
    padding: PaddingValues,
    description: String,
    entries: List<T>,
    key: (T) -> String,
    searchText: (T) -> String,
    emptyLabel: String,
    loading: Boolean = false,
    content: @Composable (Int, Int, T) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val term = query.trim()
    val matches = if (term.isEmpty()) entries else entries.filter { searchText(it).contains(term, ignoreCase = true) }
    LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        item {
            Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(description, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
                    singleLine = true, placeholder = { Text(stringResource(R.string.search)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton({ query = "" }) {
                            Icon(Icons.Rounded.Clear, stringResource(R.string.clear))
                        }
                    })
            }
        }
        if (loading) item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator() } }
        else if (matches.isEmpty()) item {
            Text(if (term.isEmpty()) emptyLabel else stringResource(R.string.autofill_blacklist_no_match, term),
                Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        itemsIndexed(matches, key = { _, entry -> key(entry) }) { index, entry ->
            content(index, matches.size, entry)
        }
    }
}

@Composable
internal fun BlacklistScreen(
    blacklistPackages: Set<String>,
    onDismiss: () -> Unit,
    onPackageToggle: (String, Boolean) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val installed by produceState<List<AppInfo>?>(null, context) { value = loadInstalledApps(context) }
    val initialBlocked = remember(installed) { blacklistPackages }
    val apps = remember(installed, blacklistPackages) {
        val visible = installed.orEmpty()
        val missing = blacklistPackages - visible.map { it.packageName }.toSet()
        (visible + missing.map { AppInfo(it, it, null) }).distinctBy { it.packageName }
            .sortedWith(compareByDescending<AppInfo> { it.packageName in initialBlocked }.thenBy { it.appName.lowercase() })
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.autofill_blacklist_dialog_title)) }, navigationIcon = {
            IconButton(onDismiss) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.autofill_settings_back)) }
        }, actions = { Text(blacklistPackages.size.toString(), Modifier.padding(horizontal = 16.dp)) })
    }) { padding ->
        AutofillRuleList(padding, stringResource(R.string.autofill_blacklist_dialog_desc), apps,
            { it.packageName }, { it.appName + " " + it.packageName }, stringResource(R.string.autofill_blacklist_no_apps),
            loading = installed == null) { index, total, app ->
            val checked = app.packageName in blacklistPackages
            Surface(Modifier.fillMaxWidth(), shape = settingsSectionItemShape(index, total),
                color = if (checked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.hapticSwitchToggleable(value = checked, role = Role.Switch,
                    onValueChange = { onPackageToggle(app.packageName, it) }).heightIn(min = 68.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    RuleIdentity(app.appName, app.packageName)
                    Switch(checked, onCheckedChange = null)
                }
            }
        }
    }
}
