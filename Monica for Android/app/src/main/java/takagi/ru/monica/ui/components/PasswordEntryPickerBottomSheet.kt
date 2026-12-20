package takagi.ru.monica.ui.components

import takagi.ru.monica.utils.decodeKeePassPathForDisplay
import androidx.compose.ui.window.PopupProperties
import takagi.ru.monica.utils.rememberDialogScreenshotPolicy
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.displayLabel
import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.repository.MdbxRepositoryFactory
import takagi.ru.monica.security.SecurityManager

@Composable
fun PasswordEntryPickerBottomSheet(
    visible: Boolean,
    title: String,
    passwords: List<PasswordEntry>,
    selectedEntryId: Long? = null,
    onSelect: (PasswordEntry) -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val rows = remember(passwords) {
        passwords.map { entry ->
            BindingRow(entry, entry.id, entry.title, listOf(entry.username, entry.website), entry.appName,
                entry.isLocalOnlyEntry(), entry.categoryId, entry.keepassDatabaseId, entry.keepassGroupPath,
                entry.mdbxDatabaseId, entry.mdbxFolderId, entry.bitwardenVaultId, entry.bitwardenFolderId)
        }
    }
    VaultItemPicker(title, rows, selectedEntryId, onSelect, onDismiss)
}

internal class BindingRow<T>(
    val item: T, val id: Long, val title: String, val details: List<String>, val appName: String,
    val local: Boolean, val category: Long?, val keepass: Long?, val groupPath: String?,
    val mdbx: Long?, val mdbxFolder: String?, val vault: Long?, val folder: String?,
) {
    val supporting = details.filter(String::isNotBlank).joinToString(" · ")
}

private enum class Source(val label: Int, val icon: ImageVector) {
    ALL(R.string.filter_all, Icons.Default.AllInclusive),
    LOCAL(R.string.filter_local_only, Icons.Default.PhoneAndroid),
    KEEPASS(R.string.filter_keepass, Icons.Default.Storage),
    MDBX(R.string.filter_mdbx, Icons.Default.Folder),
    BITWARDEN(R.string.filter_bitwarden, Icons.Default.Cloud)
}

private data class Scope(val source: Source, val database: Long? = null, val folder: String? = null) {
    fun matches(row: BindingRow<*>): Boolean = when (source) {
        Source.ALL -> true
        Source.LOCAL -> row.local && (folder == null || row.category?.toString() == folder)
        Source.KEEPASS -> row.keepass != null && (database == null || row.keepass == database) &&
            (folder == null || row.groupPath == folder)
        Source.MDBX -> row.mdbx != null && (database == null || row.mdbx == database) &&
            (folder == null || row.mdbxFolder == folder)
        Source.BITWARDEN -> row.vault != null && (database == null || row.vault == database) &&
            (folder == null || row.folder == folder)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> VaultItemPicker(
    title: String, rows: List<BindingRow<T>>, selectedId: Long?, onSelect: (T) -> Unit, onDismiss: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val db = remember(context) { PasswordDatabase.getDatabase(context) }
    val remarks = rememberBitwardenVaultRemarks()
    val keepass by remember(db) { db.localKeePassDatabaseDao().getAllDatabases() }.collectAsState(emptyList())
    val mdbx by remember(db) { db.localMdbxDatabaseDao().getAvailableDatabases() }.collectAsState(emptyList())
    val vaults by remember(db) { db.bitwardenVaultDao().getAllVaultsFlow() }.collectAsState(emptyList())
    val categories by remember(db) { db.categoryDao().getAllCategories() }.collectAsState(emptyList())
    val databases = remember(keepass, mdbx, vaults, remarks) {
        mapOf(Source.KEEPASS to keepass.associate { it.id to it.name },
            Source.MDBX to mdbx.associate { it.id to it.name },
            Source.BITWARDEN to vaults.associate { it.id to it.displayLabel(remarks) })
    }
    val folders = remember { mutableStateMapOf<Scope, Map<String, String>>() }
    LaunchedEffect(categories) {
        folders[Scope(Source.LOCAL)] = categories.associate { it.id.toString() to it.name }
    }
    LaunchedEffect(rows) {
        folders.keys.filter { it.source == Source.KEEPASS }.forEach { folders.remove(it) }
        rows.groupBy { it.keepass }.forEach { (id, entries) ->
            if (id != null) folders[Scope(Source.KEEPASS, id)] = entries.mapNotNull { it.groupPath }
                .filter(String::isNotBlank).distinct().associateWith(::decodeKeePassPathForDisplay)
        }
    }
    var query by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf(Source.ALL) }
    var database by rememberSaveable { mutableStateOf<Long?>(null) }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    val active = Scope(source, database, folder)
    var browsing by remember { mutableStateOf<Scope?>(null) }
    val vaultId = browsing?.takeIf { it.source == Source.BITWARDEN }?.database
        ?: database?.takeIf { source == Source.BITWARDEN && folder != null }
    LaunchedEffect(vaultId) {
        if (vaultId != null) {
            db.bitwardenFolderDao().getFoldersByVaultFlow(vaultId).collect { list ->
                folders[Scope(Source.BITWARDEN, vaultId)] = list.associate { it.bitwardenFolderId to it.name }
            }
        }
    }
    val mdbxId = browsing?.takeIf { it.source == Source.MDBX }?.database
        ?: database?.takeIf { source == Source.MDBX && folder != null }
    LaunchedEffect(mdbxId) {
        if (mdbxId == null) return@LaunchedEffect
        folders[Scope(Source.MDBX, mdbxId)] = withContext(Dispatchers.IO) {
            val list = runCatching {
                MdbxRepositoryFactory.create(context, db, SecurityManager(context)).listFolders(mdbxId)
            }.getOrDefault(emptyList())
            val names = list.associate { it.folderId to it.name }
            list.associate { folder ->
                val path = folder.pathKey.split('/').mapNotNull(names::get).joinToString(" / ")
                folder.folderId to path.ifBlank { folder.name }
            }
        }
    }
    val filtered = remember(rows, query, active) {
        val term = query.trim()
        if (active.source == Source.ALL && term.isEmpty()) return@remember rows
        rows.filter { row -> active.matches(row) && (term.isEmpty() || row.title.contains(term, true) ||
            row.appName.contains(term, true) || row.details.any { it.contains(term, true) }) }
    }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    fun applyFilter(next: Scope) {
        source = next.source
        database = next.database
        folder = next.folder
        browsing = null
    }
    MonicaModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
            SheetHeading(title, onDismiss)
            TextField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = 8.dp),
                placeholder = { Text(stringResource(R.string.search)) }, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    Box {
                        IconButton({ browsing = Scope(Source.ALL) }) {
                            Icon(Icons.Default.Tune, stringResource(R.string.filter_title),
                                tint = if (source == Source.ALL) colors.onSurfaceVariant else colors.primary)
                        }
                        ScopeMenu(browsing, active, databases, folders, { browsing = it }, ::applyFilter)
                    }
                }, shape = RoundedCornerShape(28.dp), colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
            Column(Modifier.fillMaxWidth().animateMonicaContentSize()) {
                if (source != Source.ALL) {
                    val path = listOfNotNull(stringResource(source.label), databases[source]?.get(database),
                        folders[active.copy(folder = null)]?.get(folder)).joinToString(" / ")
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(path, Modifier.weight(1f), color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton({ applyFilter(Scope(Source.ALL)) }) { Icon(Icons.Default.Close, stringResource(R.string.clear)) }
                    }
                }
            }
            Text(stringResource(R.string.password_picker_results_count, filtered.size),
                Modifier.padding(start = 12.dp, bottom = 6.dp), style = MaterialTheme.typography.labelMedium)
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (filtered.isEmpty()) item { Text(stringResource(R.string.no_results), Modifier.padding(24.dp)) }
                itemsIndexed(filtered, key = { _, row -> row.id }) { index, row ->
                    val origin = when {
                        row.vault != null -> Scope(Source.BITWARDEN, row.vault, row.folder)
                        row.keepass != null -> Scope(Source.KEEPASS, row.keepass, row.groupPath)
                        row.mdbx != null -> Scope(Source.MDBX, row.mdbx, row.mdbxFolder)
                        else -> Scope(Source.LOCAL, folder = row.category?.toString())
                    }
                    val label = listOfNotNull(stringResource(origin.source.label),
                        databases[origin.source]?.get(origin.database),
                        folders[origin.copy(folder = null)]?.get(origin.folder)).joinToString(" · ")
                    val chosen = row.id == selectedId
                    Surface(onClick = { scope.launch { state.hide(); onSelect(row.item) } },
                        modifier = Modifier.fillMaxWidth().semantics { selected = chosen },
                        shape = entryGroupShape(index, filtered.size),
                        color = if (chosen) colors.secondaryContainer else colors.surfaceContainerHigh) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(origin.source.icon, null, tint = colors.primary)
                            Column(Modifier.weight(1f)) {
                                Text(row.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (row.supporting.isNotBlank()) Text(row.supporting, style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (chosen) Icon(Icons.Default.CheckCircle, null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScopeMenu(
    browsing: Scope?, active: Scope, databases: Map<Source, Map<Long, String>>,
    folders: Map<Scope, Map<String, String>>, browse: (Scope?) -> Unit, select: (Scope) -> Unit,
) {
    if (browsing == null) return
    DropdownMenu(expanded = true, onDismissRequest = { browse(null) }, modifier = Modifier.width(260.dp),
        properties = PopupProperties(focusable = true, securePolicy = rememberDialogScreenshotPolicy())) {
        Column(Modifier.fillMaxWidth().animateMonicaContentSize().padding(horizontal = 8.dp)) {
            @Composable fun option(label: String, value: Scope, deeper: Boolean) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable { select(value) }.heightIn(min = 48.dp).padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (active == value) Icons.Default.Check else value.source.icon, null, Modifier.size(20.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (deeper) IconButton({ browse(value) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.expand) + " " + label)
                    }
                }
            }
            if (browsing.source == Source.ALL) {
                Source.entries.forEach { source ->
                    option(stringResource(source.label), Scope(source),
                        !databases[source].isNullOrEmpty() || !folders[Scope(source)].isNullOrEmpty())
                }
            } else {
                val parent = if (browsing.database == null) Scope(Source.ALL) else Scope(browsing.source)
                DropdownMenuItem(text = { Text(stringResource(R.string.back)) }, onClick = { browse(parent) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) })
                option(databases[browsing.source]?.get(browsing.database) ?: stringResource(browsing.source.label), browsing, false)
                if (browsing.database == null) databases[browsing.source]?.forEach { (id, label) ->
                    val child = Scope(browsing.source, id)
                    option(label, child, child.source != Source.KEEPASS || !folders[child].isNullOrEmpty())
                }
                folders[browsing]?.forEach { (id, label) -> option(label, browsing.copy(folder = id), false) }
            }
        }
    }
}
