package design.monica.details.sheetlab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import design.monica.details.R
import takagi.ru.monica.ui.components.MonicaFilterMenu
import takagi.ru.monica.ui.haptic.rememberHapticFeedback

internal data class FilterOption(val name: String, val icon: ImageVector, val tone: SoftTone? = null)

internal enum class FilterGroup(val title: Int, val icon: ImageVector) {
    Database(R.string.filter_database, Icons.Rounded.Storage),
    Folders(R.string.filter_folders, Icons.Rounded.Folder),
    Quick(R.string.filter_quick, Icons.Rounded.Tune),
    Tags(R.string.lab_form_tags_label, Icons.AutoMirrored.Rounded.Label),
}

internal data class FilterSection(
    val group: FilterGroup,
    val options: List<FilterOption>,
    val selected: List<Int>,
)

private enum class Shortcut(val title: Int, val icon: ImageVector) {
    Favorites(R.string.favorite, Icons.Rounded.FavoriteBorder),
    Otp(R.string.filter_two_factor, Icons.Rounded.VerifiedUser),
    Notes(R.string.lab_form_notes_label, Icons.Rounded.Description),
    Unfiled(R.string.filter_unfiled, Icons.Rounded.FolderOff),
    Local(R.string.filter_local, Icons.Rounded.PhoneAndroid),
    Passkey(R.string.pc_key, Icons.Rounded.VpnKey),
}

private fun List<Int>.toggle(index: Int) = if (index in this) this - index else this + index

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FilterMenuDemo(onBack: () -> Unit) {
    val haptic = rememberHapticFeedback()
    val results = rememberLazyListState()
    val entries = passwordSamples().drop(1)
    val tags = entries.flatMap { it.labels }.distinct()
    val colors = MaterialTheme.colorScheme
    val databases = listOf(
        FilterOption(stringResource(R.string.sr_filter_all), Icons.Rounded.Apps),
        FilterOption("Monica", Icons.Rounded.PhoneAndroid),
        FilterOption(stringResource(R.string.filter_family), Icons.Rounded.Key),
        FilterOption(stringResource(R.string.filter_team), Icons.Rounded.Shield),
        FilterOption(stringResource(R.string.pc_finance), Icons.Rounded.Key),
        FilterOption(stringResource(R.string.pc_travel), Icons.Rounded.Shield),
        FilterOption(stringResource(R.string.pc_dev), Icons.Rounded.Key),
        FilterOption(stringResource(R.string.pc_personal), Icons.Rounded.Key),
        FilterOption(stringResource(R.string.pc_shared), Icons.Rounded.Shield),
        FilterOption(stringResource(R.string.pc_archive), Icons.Rounded.Key),
        FilterOption(stringResource(R.string.filter_project), Icons.Rounded.Shield),
        FilterOption(stringResource(R.string.pc_work), Icons.Rounded.Shield),
    )
    val initialFolders = listOf(R.string.pc_work, R.string.pc_personal, R.string.pc_finance,
        R.string.pc_travel, R.string.filter_project).map { stringResource(it) }
    val folderIcons = listOf(Icons.Rounded.Work, Icons.Rounded.Home, Icons.Rounded.AccountBalance,
        Icons.Rounded.Flight, Icons.Rounded.FolderShared)
    var folders by rememberSaveable { mutableStateOf(initialFolders) }
    var database by rememberSaveable { mutableIntStateOf(1) }
    var folder by rememberSaveable { mutableIntStateOf(0) }
    var shortcuts by rememberSaveable { mutableStateOf(emptyList<Shortcut>()) }
    var shortcutOrder by rememberSaveable { mutableStateOf(Shortcut.entries.toList()) }
    var selectedTags by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var favorites by rememberSaveable { mutableStateOf(listOf(0, 1, 3)) }
    var expandedCard by rememberSaveable { mutableIntStateOf(-1) }
    var menu by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<FilterGroup?>(FilterGroup.Quick) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var categoryDialog by rememberSaveable { mutableStateOf<Int?>(null) }
    val active = database != 0 || folder != 0 || shortcuts.isNotEmpty() || selectedTags.isNotEmpty()
    val sections = listOf(
        FilterSection(FilterGroup.Database, databases, listOf(database)),
        FilterSection(FilterGroup.Folders, listOf(FilterOption(stringResource(R.string.filter_all_folders), Icons.Rounded.FolderOpen)) +
            folders.mapIndexed { i, name -> FilterOption(name, folderIcons.getOrElse(i) { Icons.Rounded.Folder }) }, listOf(folder)),
        FilterSection(FilterGroup.Quick, shortcutOrder.map { FilterOption(stringResource(it.title), it.icon) },
            shortcuts.map { shortcutOrder.indexOf(it) }),
        FilterSection(FilterGroup.Tags, listOf(FilterOption(stringResource(R.string.filter_all_tags), Icons.Rounded.Sell)) +
            tags.map { FilterOption(it, Icons.Rounded.Circle, stableSoftTone(it, colors, colors.surface.luminance() < 0.5f)) },
            selectedTags.ifEmpty { listOf(0) }),
    )
    fun clear() {
        haptic.performLightClick()
        results.requestScrollToItem(0)
        database = 0
        folder = 0
        shortcuts = emptyList()
        selectedTags = emptyList()
    }
    fun choose(group: FilterGroup, index: Int) {
        haptic.performLightClick()
        results.requestScrollToItem(0)
        when (group) {
            FilterGroup.Database -> { database = index; folder = 0 }
            FilterGroup.Folders -> folder = index
            FilterGroup.Quick -> {
                val item = shortcutOrder[index]
                shortcuts = if (item in shortcuts) shortcuts - item else shortcuts + item
            }
            FilterGroup.Tags -> selectedTags = if (index == 0) emptyList() else selectedTags.toggle(index)
        }
    }
    // The preview uses only synthetic accounts. Folder membership survives renaming.
    val project = stringResource(R.string.pc_long)
    val folderKeys = initialFolders.dropLast(1) + project
    val selectedNames = selectedTags.map { tags[it - 1] }
    val bank = stringResource(R.string.pc_bank)
    val visible = entries.indices.filter { i ->
        val entry = entries[i]
        val source = when (entry.name) {
            "Slack", "Figma", "Canva" -> 3
            bank -> 4
            "Airbnb" -> 5
            "Bitbucket", "Cloudflare" -> 6
            "Proton Mail", "Bluesky" -> 7
            "Dropbox", "Notion" -> 8
            "Etsy" -> 9
            "GitHub Enterprise Cloud", "Zoom" -> 10
            "Linear", "Adobe" -> 11
            else -> if (entry.isKeePass) 2 else 1
        }
        val category = folderKeys.indexOfLast { it in entry.labels } + 1
        (database == 0 || database == source) && (folder == 0 || folder == category) &&
            entry.labels.containsAll(selectedNames) && shortcuts.all {
                when (it) {
                    Shortcut.Favorites -> i in favorites
                    Shortcut.Otp -> entry.otp
                    Shortcut.Notes -> entry.name in listOf("Google", "Microsoft 365", "Canva")
                    Shortcut.Unfiled -> category == 0
                    Shortcut.Local -> source == 1
                    Shortcut.Passkey -> entry.key
                }
            }
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Monica") }, navigationIcon = {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.lab_back)) }
        }, actions = {
            Box(Modifier.padding(end = 12.dp)) {
                FilledTonalIconButton({ haptic.performLightClick(); menu = true }, Modifier.testTag("open_filters")) {
                    Icon(Icons.Rounded.Folder, stringResource(R.string.filter_preview))
                }
                MonicaFilterMenu(menu, onDismissRequest = { menu = false; editing = false }) {
                    FilterMenuBody(sections, ::choose, open, onOpen = { open = it }, onCreate = { categoryDialog = folders.size },
                        editing = editing, onEdit = { editing = !editing },
                        onRename = { categoryDialog = it }, onMove = { from, to ->
                            shortcutOrder = shortcutOrder.toMutableList().apply { add(to, removeAt(from)) }
                        })
                }
            }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp)) {
            val summary = listOf(databases[database].name) + listOfNotNull(folders.getOrNull(folder - 1)) +
                shortcuts.map { stringResource(it.title) } + selectedNames
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(databases[database].icon, null, Modifier.size(18.dp), tint = colors.primary)
                Text(summary.joinToString(" · "), Modifier.weight(1f).padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (active) IconButton(::clear) { Icon(Icons.Rounded.Close, stringResource(R.string.filter_reset)) }
            }
            if (visible.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.filter_empty), color = colors.onSurfaceVariant)
            }
            LazyColumn(state = results, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it }) { id ->
                    val entry = entries[id]
                    PasswordPreviewCard(entry.name, entry.account, entry.labels, entry.icon, entry.isKeePass,
                        entry.key, entry.otp, id in favorites, expandedCard == id,
                        onToggle = { expandedCard = if (expandedCard == id) -1 else id },
                        onFavorite = { favorites = favorites.toggle(id) },
                        favoriteLabel = stringResource(if (id in favorites) R.string.pc_unstar else R.string.pc_star),
                        keyLabel = stringResource(R.string.pc_key), otpLabel = stringResource(R.string.pc_otp))
                }
            }
        }
    }
    categoryDialog?.let { index ->
        val creating = index == folders.size
        var name by rememberSaveable(index) { mutableStateOf(folders.getOrNull(index).orEmpty()) }
        AlertDialog(onDismissRequest = { categoryDialog = null },
            title = { Text(stringResource(if (creating) R.string.filter_create else R.string.filter_rename)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true,
                label = { Text(stringResource(R.string.filter_name)) }) },
            confirmButton = {
                TextButton(onClick = {
                    haptic.performLightClick()
                    folders = if (creating) folders + name.trim() else folders.toMutableList().apply { set(index, name.trim()) }
                    if (creating) open = FilterGroup.Folders
                    categoryDialog = null
                }, enabled = name.isNotBlank() && name.trim() !in folders) { Text(stringResource(R.string.lab_group_save)) }
            },
            dismissButton = { TextButton({ haptic.performLightClick(); categoryDialog = null }) { Text(stringResource(R.string.lab_form_cancel)) } })
    }
}
