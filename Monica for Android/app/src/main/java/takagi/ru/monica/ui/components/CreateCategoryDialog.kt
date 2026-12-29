package takagi.ru.monica.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.displayLabel
import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.data.Category
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.data.isMonicaLocalCategory
import takagi.ru.monica.repository.MdbxStoredFolderEntry
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.utils.KeePassGroupInfo
import takagi.ru.monica.utils.buildLocalCategoryPathOptions
import takagi.ru.monica.utils.decodeKeePassPathForDisplay
import takagi.ru.monica.utils.rememberDialogScreenshotPolicy

enum class CreateDialogTarget { Local, Bitwarden, KeePass, Mdbx }

private enum class LocationEntry { Database, Parent }

private data class CreateSource(
    val type: CreateDialogTarget,
    val id: Long?,
    val name: String,
    val provider: String?,
    val icon: ImageVector,
)

private data class ParentFolder(val value: String?, val address: FolderAddress)

@Composable
internal fun CreateCategoryDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    categories: List<Category>,
    keepassDatabases: List<LocalKeePassDatabase>,
    mdbxDatabases: List<LocalMdbxDatabase> = emptyList(),
    bitwardenVaults: List<BitwardenVault>,
    getKeePassGroups: ((Long) -> Flow<List<KeePassGroupInfo>>)? = null,
    getMdbxFolders: (Long) -> Flow<List<MdbxStoredFolderEntry>> = { flowOf(emptyList()) },
    onCreateCategory: (() -> Unit)? = null,
    onCreateCategoryWithName: ((String) -> Unit)? = null,
    onCreateBitwardenFolder: ((Long, String) -> Unit)? = null,
    onCreateKeePassGroup: ((databaseId: Long, parentPath: String?, name: String) -> Unit)? = null,
    onCreateMdbxProject: ((databaseId: Long, parentFolderId: String?, name: String) -> Unit)? = null,
    initialLocalParentPath: String? = null,
    initialTarget: CreateDialogTarget? = null,
    initialKeePassDbId: Long? = null,
    initialKeePassParentPath: String? = null,
    initialMdbxDbId: Long? = null,
    initialMdbxParentFolderId: String? = null,
    initialBitwardenVaultId: Long? = null
) {
    if (!visible) return
    val remarks = rememberBitwardenVaultRemarks()
    val local = stringResource(R.string.create_target_local)
    val bitwarden = stringResource(R.string.create_target_bitwarden)
    val keepass = stringResource(R.string.create_target_keepass)
    val mdbx = stringResource(R.string.vault_format_mdbx)
    val sources = buildList {
        if (onCreateCategoryWithName != null || onCreateCategory != null) {
            add(CreateSource(CreateDialogTarget.Local, null, local, null, Icons.Rounded.Smartphone))
        }
        if (onCreateBitwardenFolder != null) bitwardenVaults.forEach { vault ->
            add(CreateSource(CreateDialogTarget.Bitwarden, vault.id, vault.displayLabel(remarks), bitwarden, Icons.Rounded.CloudSync))
        }
        if (onCreateKeePassGroup != null) keepassDatabases.forEach { db ->
            add(CreateSource(CreateDialogTarget.KeePass, db.id, db.name, keepass, Icons.Rounded.Key))
        }
        if (onCreateMdbxProject != null) mdbxDatabases.forEach { db ->
            add(CreateSource(CreateDialogTarget.Mdbx, db.id, db.name, mdbx, Icons.Rounded.Storage))
        }
    }
    if (sources.isEmpty()) return
    val initialId = when (initialTarget) {
        CreateDialogTarget.Bitwarden -> initialBitwardenVaultId
        CreateDialogTarget.KeePass -> initialKeePassDbId
        CreateDialogTarget.Mdbx -> initialMdbxDbId
        else -> null
    }
    var selected by remember {
        mutableStateOf(if (initialTarget == null) sources.first() else sources.firstOrNull {
            it.type == initialTarget && (initialId == null || it.id == initialId)
        })
    }
    val current = sources.firstOrNull { it.type == selected?.type && it.id == selected?.id }
    var parent by remember {
        mutableStateOf(when (current?.type) {
            CreateDialogTarget.Local -> initialLocalParentPath
            CreateDialogTarget.KeePass -> initialKeePassParentPath
            CreateDialogTarget.Mdbx -> initialMdbxParentFolderId?.takeUnless { it.trim().equals("root", ignoreCase = true) }
            else -> null
        }?.takeIf { it.isNotBlank() })
    }
    var name by remember { mutableStateOf("") }
    var locationEntry by remember { mutableStateOf<LocationEntry?>(null) }
    val root = stringResource(R.string.root_directory)

    val entry = locationEntry
    if (entry != null) {
        CreateFolderLocationSheet(
            entry = entry, sources = sources, current = current, currentParent = parent, root = root,
            categories = categories, getKeePassGroups = getKeePassGroups, getMdbxFolders = getMdbxFolders,
            onDismiss = { locationEntry = null },
            onConfirm = { source, folder ->
                selected = source
                parent = folder
                locationEntry = null
            },
        )
        return
    }

    val parents = createParentFolders(current, categories, getKeePassGroups, getMdbxFolders)
    val parentLabel = when {
        parent == null -> root
        current?.type == CreateDialogTarget.KeePass -> decodeKeePassPathForDisplay(parent)
        current?.type == CreateDialogTarget.Local -> parent.orEmpty().replace("/", " / ")
        else -> parents.firstOrNull { it.value == parent }?.address?.path
    }
    val child = if (current?.type == CreateDialogTarget.Local) {
        buildCreateDialogNestedLocalPath(parent, name)
    } else name.trim()
    val canSubmit = current != null && child.isNotBlank() && parentLabel != null &&
        (current.type != CreateDialogTarget.KeePass || parent == null || parents.any { it.value == parent })

    val create: () -> Unit = create@{
        if (!canSubmit || current == null) return@create
        when (current.type) {
            CreateDialogTarget.Local -> if (onCreateCategoryWithName != null) {
                onCreateCategoryWithName(child)
            } else onCreateCategory?.invoke()
            CreateDialogTarget.Bitwarden -> onCreateBitwardenFolder?.invoke(requireNotNull(current.id), child)
            CreateDialogTarget.KeePass -> onCreateKeePassGroup?.invoke(requireNotNull(current.id), parent, child)
            CreateDialogTarget.Mdbx -> onCreateMdbxProject?.invoke(requireNotNull(current.id), parent, child)
        }
        onDismiss()
    }

    val callerDensity = LocalDensity.current
    val callerDirection = LocalLayoutDirection.current
    val callerConfiguration = LocalConfiguration.current
    val callerResources = LocalResources.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            securePolicy = rememberDialogScreenshotPolicy(),
        ),
    ) {
        CompositionLocalProvider(
            LocalDensity provides callerDensity,
            LocalLayoutDirection provides callerDirection,
            LocalConfiguration provides callerConfiguration,
            LocalResources provides callerResources,
        ) {
            val colors = MaterialTheme.colorScheme
            Surface(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = 480.dp)
                    .fillMaxWidth().testTag("create_folder_dialog"),
                shape = RoundedCornerShape(32.dp), color = colors.surfaceContainer,
            ) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(48.dp).background(colors.primaryContainer, RoundedCornerShape(17.dp)),
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.CreateNewFolder, null, Modifier.size(26.dp), colors.onPrimaryContainer)
                        }
                        Text(stringResource(R.string.create_folder_dialog_title),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(18.dp))
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        FolderInput(name, { name = it })
                        Spacer(Modifier.height(16.dp))
                        val hasParent = current != null && current.type != CreateDialogTarget.Bitwarden
                        LocationRow(
                            label = current?.provider ?: stringResource(R.string.storage_location),
                            value = current?.name ?: stringResource(R.string.category_selection_menu_databases),
                            icon = current?.icon ?: Icons.Rounded.Storage,
                            top = true, bottom = !hasParent, enabled = sources.size > 1 || current == null,
                            tag = "create_folder_source", onClick = { locationEntry = LocationEntry.Database },
                        )
                        if (hasParent) {
                            Spacer(Modifier.height(3.dp))
                            LocationRow(
                                label = stringResource(R.string.mdbx_webdav_parent_dir),
                                value = parentLabel ?: stringResource(R.string.loading), icon = Icons.Rounded.Folder,
                                top = false, bottom = true, enabled = true,
                                tag = "create_folder_parent", onClick = { locationEntry = LocationEntry.Parent },
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(onClick = hapticClick(onDismiss), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.cancel))
                        }
                        Button(onClick = hapticClick(create), enabled = canSubmit,
                            modifier = Modifier.weight(1.35f).heightIn(min = 48.dp).testTag("create_folder_submit")) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.create))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun createParentFolders(
    source: CreateSource?,
    categories: List<Category>,
    getKeePassGroups: ((Long) -> Flow<List<KeePassGroupInfo>>)?,
    getMdbxFolders: (Long) -> Flow<List<MdbxStoredFolderEntry>>,
): List<ParentFolder> = key(source?.type, source?.id) {
    when (source?.type) {
        CreateDialogTarget.Local -> remember(categories) {
            buildLocalCategoryPathOptions(categories.filter(Category::isMonicaLocalCategory)).map {
                ParentFolder(it.path, pathAddress(it.path))
            }
        }
        CreateDialogTarget.KeePass -> {
            val groupFlow = remember(getKeePassGroups) { getKeePassGroups?.invoke(requireNotNull(source.id)) }
            val groups = groupFlow?.collectAsState(initial = emptyList())?.value.orEmpty()
            remember(groups) {
                keepassAddresses(groups.sortedBy { it.displayPath.lowercase() }).map {
                    ParentFolder(requireNotNull(it.group).path, it)
                }
            }
        }
        CreateDialogTarget.Mdbx -> {
            val folderFlow = remember(getMdbxFolders) { getMdbxFolders(requireNotNull(source.id)) }
            val folders by folderFlow.collectAsState(initial = emptyList())
            remember(folders) { mdbxAddresses(folders).map { (id, address) -> ParentFolder(id, address) } }
        }
        else -> emptyList()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateFolderLocationSheet(
    entry: LocationEntry,
    sources: List<CreateSource>,
    current: CreateSource?,
    currentParent: String?,
    root: String,
    categories: List<Category>,
    getKeePassGroups: ((Long) -> Flow<List<KeePassGroupInfo>>)?,
    getMdbxFolders: (Long) -> Flow<List<MdbxStoredFolderEntry>>,
    onDismiss: () -> Unit,
    onConfirm: (CreateSource, String?) -> Unit,
) {
    var draftSource by remember { mutableStateOf(current) }
    val source = sources.firstOrNull { it.type == draftSource?.type && it.id == draftSource?.id }
    var parent by remember { mutableStateOf(currentParent) }
    var showSources by remember { mutableStateOf(entry == LocationEntry.Database) }
    val browsingSources = showSources || source == null
    var sourceQuery by remember { mutableStateOf("") }
    val sourceListState = rememberLazyListState()
    var folderQuery by remember(source?.type, source?.id) { mutableStateOf("") }
    val folderListState = rememberLazyListState()
    val expansion = remember(source?.type, source?.id) { mutableStateMapOf<String, Boolean>() }
    val parents = createParentFolders(source, categories, getKeePassGroups, getMdbxFolders)
    val rows = visibleFolders(
        entries = listOf(ParentFolder(null, FolderAddress(root))) + parents,
        keyOf = { it.address.id ?: "root" },
        address = ParentFolder::address,
        isSelected = { it.value == parent },
        expansion = expansion,
        query = folderQuery,
    )
    val query = sourceQuery.trim()
    val filteredSources = sources.filter {
        it.name.contains(query, ignoreCase = true) || it.provider?.contains(query, ignoreCase = true) == true
    }
    LaunchedEffect(sourceQuery) { sourceListState.requestScrollToItem(0) }
    LaunchedEffect(folderQuery, source?.type, source?.id) { folderListState.requestScrollToItem(0) }
    val callerDensity = LocalDensity.current
    val callerDirection = LocalLayoutDirection.current
    val callerConfiguration = LocalConfiguration.current
    val callerResources = LocalResources.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    MonicaModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        fun browseSources(show: Boolean) {
            if (source == null && !show) return
            focus.clearFocus()
            keyboard?.hide()
            showSources = show
        }
        StoragePickerBrowserBackHandler(enabled = browsingSources && source != null) { browseSources(false) }
        CompositionLocalProvider(
            LocalDensity provides callerDensity,
            LocalLayoutDirection provides callerDirection,
            LocalConfiguration provides callerConfiguration,
            LocalResources provides callerResources,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.90f).navigationBarsPadding()
                    .padding(horizontal = 20.dp).padding(bottom = 16.dp).testTag("create_folder_location_sheet"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(R.string.vault_select_storage),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp),
                )
                StoragePickerBrowserContent(
                    browsingSources = browsingSources,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    header = { revealProgress ->
                        StoragePickerBrowserBar(
                            sourceLabel = source?.name ?: stringResource(R.string.category_selection_menu_databases),
                            sourceIcon = source?.icon ?: Icons.Rounded.Storage,
                            browsingSources = browsingSources,
                            onBrowseSources = ::browseSources,
                            query = if (browsingSources) sourceQuery else folderQuery,
                            onQueryChange = { if (browsingSources) sourceQuery = it else folderQuery = it },
                            revealProgress = revealProgress,
                        )
                    },
                ) { databases ->
                    LazyColumn(
                        state = if (databases) sourceListState else folderListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (databases) {
                            item { StoragePickerSectionTitle(stringResource(R.string.category_selection_menu_databases)) }
                            if (filteredSources.isEmpty()) item { StoragePickerSectionTitle(stringResource(R.string.no_results)) }
                            itemsIndexed(filteredSources, key = { _, item -> "${item.type}:${item.id}" }) { index, item ->
                                StoragePickerRow(item.name, item.icon, source == item, onClick = {
                                    if (item != source) parent = null
                                    draftSource = item
                                    sourceQuery = ""
                                    focus.clearFocus()
                                    keyboard?.hide()
                                    showSources = false
                                }, position = index, lastIndex = filteredSources.lastIndex, supportingText = item.provider)
                            }
                        } else {
                            item { StoragePickerSectionTitle(stringResource(R.string.category_selection_menu_folders)) }
                            if (rows.isEmpty()) item { StoragePickerSectionTitle(stringResource(R.string.no_results)) }
                            folderTree(rows, folderQuery.isNotBlank()) { row, first, last, modifier ->
                                FolderTreeRow(row, first, last, modifier,
                                    icon = if (row.item.value == null) Icons.Rounded.Home else Icons.Rounded.Folder,
                                    selected = row.item.value == parent,
                                    databaseId = source?.id,
                                    onClick = {
                                        parent = row.item.value
                                        focus.clearFocus()
                                        keyboard?.hide()
                                    },
                                )
                            }
                        }
                    }
                }
                Button(
                    onClick = hapticClick {
                        val chosen = source ?: return@hapticClick
                        val folder = parent
                        focus.clearFocus()
                        keyboard?.hide()
                        scope.launch {
                            sheetState.hide()
                            if (!sheetState.isVisible) onConfirm(chosen, folder)
                        }
                    },
                    enabled = !browsingSources && source != null && (parent == null || parents.any { it.value == parent }),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("storage_picker_confirm"),
                ) {
                    Text(stringResource(R.string.confirm))
                }
            }
        }
    }
}

@Composable
private fun FolderInput(value: String, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val colors = MaterialTheme.colorScheme
    TextField(
        value, onChange, modifier = Modifier.fillMaxWidth().testTag("create_folder_name"), singleLine = true,
        label = { Text(stringResource(R.string.folder_name_label)) }, shape = RoundedCornerShape(18.dp),
        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            focus.clearFocus()
            keyboard?.hide()
        }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerHighest,
            unfocusedContainerColor = colors.surfaceContainerHighest,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun LocationRow(
    label: String, value: String, icon: ImageVector, top: Boolean, bottom: Boolean,
    enabled: Boolean, tag: String, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val upper = if (top) 22.dp else 5.dp
    val lower = if (bottom) 22.dp else 5.dp
    val click = hapticClick(onClick)
    val action = if (enabled) Modifier.clickable(role = Role.Button, onClick = click) else Modifier
    Row(Modifier.fillMaxWidth().testTag(tag).clip(RoundedCornerShape(upper, upper, lower, lower))
        .background(colors.surfaceContainerLowest).then(action).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(38.dp).background(if (top) colors.secondaryContainer else colors.tertiaryContainer, CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), if (top) colors.onSecondaryContainer else colors.onTertiaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        if (enabled) Icon(Icons.Rounded.ExpandMore, null, tint = colors.onSurfaceVariant)
    }
}

private fun buildCreateDialogNestedLocalPath(parentPath: String?, name: String): String {
    val child = name
        .split("/")
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .joinToString("/")
    if (child.isBlank()) return ""

    val parent = parentPath
        ?.split("/")
        ?.map { it.trim() }
        ?.filter { it.isNotBlank() }
        ?.joinToString("/")
        .orEmpty()

    return if (parent.isBlank()) child else "$parent/$child"
}
