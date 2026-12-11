package takagi.ru.monica.ui

import takagi.ru.monica.bitwarden.displayLabel
import android.content.Context
import takagi.ru.monica.R
import takagi.ru.monica.data.Category
import takagi.ru.monica.data.isMonicaLocalCategory
import takagi.ru.monica.repository.MdbxStoredFolderEntry
import takagi.ru.monica.ui.vaultv2.KeePassFolderHierarchy
import takagi.ru.monica.utils.KeePassGroupInfo
import takagi.ru.monica.utils.decodeKeePassPathForDisplay
import takagi.ru.monica.viewmodel.CategoryFilter

internal data class PasswordQuickFolderNode(
    val category: Category,
    val path: String,
    val parentPath: String?,
    val displayName: String
)

internal data class PasswordQuickFolderShortcut(
    val key: String,
    val title: String,
    val subtitle: String,
    val isBack: Boolean,
    val targetFilter: CategoryFilter,
    val passwordCount: Int?,
    /**
     * Local folder represented by this shortcut. Keeping the source object on the shortcut avoids
     * falling back to normal navigation when the asynchronous menu snapshot and category list are
     * briefly out of sync while edit mode is active.
     */
    val editableCategory: Category? = null,
)

internal fun PasswordQuickFolderShortcut.resolveEditableCategory(
    categories: List<Category>,
): Category? = editableCategory ?: (targetFilter as? CategoryFilter.Custom)
    ?.let { filter -> categories.firstOrNull { category -> category.id == filter.categoryId } }

internal data class PasswordQuickFolderBreadcrumb(
    val key: String,
    val title: String,
    val targetFilter: CategoryFilter,
    val isCurrent: Boolean
)

internal data class MdbxFolderPathSegment(
    val folderId: String,
    val name: String
)

internal fun normalizePasswordQuickFolderPath(path: String): String {
    return path
        .split("/")
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .joinToString("/")
}

internal fun buildLocalQuickFolderPasswordCountByCategoryId(
    entries: List<takagi.ru.monica.data.PasswordEntry>,
    categories: List<Category>
): Map<Long, Int> {
    val localCategories = categories.filter(Category::isMonicaLocalCategory)
    if (entries.isEmpty() || localCategories.isEmpty()) return emptyMap()

    val categoryPathById = localCategories
        .asSequence()
        .mapNotNull { category ->
            val normalizedPath = normalizePasswordQuickFolderPath(category.name)
            if (normalizedPath.isBlank()) {
                null
            } else {
                category.id to normalizedPath
            }
        }
        .toMap()
    if (categoryPathById.isEmpty()) return emptyMap()

    val aggregatedCountByPath = mutableMapOf<String, Int>()
    entries
        .asSequence()
        .filter { entry -> entry.isLocalOnlyEntry() }
        .mapNotNull { entry -> entry.categoryId?.let(categoryPathById::get) }
        .forEach { path ->
            var prefix = ""
            path.split('/').forEach { segment ->
                prefix = if (prefix.isEmpty()) segment else "$prefix/$segment"
                aggregatedCountByPath[prefix] = (aggregatedCountByPath[prefix] ?: 0) + 1
            }
        }
    if (aggregatedCountByPath.isEmpty()) return emptyMap()

    return buildPasswordQuickFolderNodes(localCategories)
        .associate { node ->
            node.category.id to (aggregatedCountByPath[node.path] ?: 0)
        }
}

internal fun passwordQuickFolderParentPath(path: String): String? {
    val normalized = normalizePasswordQuickFolderPath(path)
    if (!normalized.contains('/')) return null
    return normalized.substringBeforeLast('/').ifBlank { null }
}

internal fun buildPasswordQuickFolderNodes(categories: List<Category>): List<PasswordQuickFolderNode> {
    return categories
        .filter(Category::isMonicaLocalCategory)
        .sortedWith(compareBy<Category>({ it.sortOrder }, { it.id }))
        .mapNotNull { category ->
            val normalizedPath = normalizePasswordQuickFolderPath(category.name)
            if (normalizedPath.isBlank()) {
                null
            } else {
                PasswordQuickFolderNode(
                    category = category,
                    path = normalizedPath,
                    parentPath = passwordQuickFolderParentPath(normalizedPath),
                    displayName = normalizedPath.substringAfterLast('/')
                )
            }
        }
        .distinctBy { it.path }
}

internal fun buildQuickFolderShortcuts(
    context: Context,
    quickFoldersEnabledForCurrentFilter: Boolean,
    includeBackNavigation: Boolean,
    currentFilter: CategoryFilter,
    quickFolderStyle: takagi.ru.monica.data.PasswordListQuickFolderStyle,
    quickFolderCurrentPath: String?,
    quickFolderNodes: List<PasswordQuickFolderNode>,
    quickFolderNodeByPath: Map<String, PasswordQuickFolderNode>,
    quickFolderRootFilter: CategoryFilter,
    quickFolderPasswordCountByCategoryId: Map<Long, Int>,
    allPasswords: List<takagi.ru.monica.data.PasswordEntry>,
    searchScopedPasswords: List<takagi.ru.monica.data.PasswordEntry>,
    isSearchActive: Boolean,
    keepassDatabases: List<takagi.ru.monica.data.LocalKeePassDatabase>,
    keepassGroupsForSelectedDb: List<KeePassGroupInfo>,
    bitwardenVaults: List<takagi.ru.monica.data.bitwarden.BitwardenVault>,
    selectedBitwardenFolders: List<takagi.ru.monica.data.bitwarden.BitwardenFolder>,
    selectedMdbxFolders: List<MdbxStoredFolderEntry>,
    categories: List<Category>,
    vaultRemarks: Map<String, String> = emptyMap(),
): List<PasswordQuickFolderShortcut> {
    if (!quickFoldersEnabledForCurrentFilter || !currentFilter.supportsQuickFolders()) {
        return emptyList()
    }

    val shortcuts = mutableListOf<PasswordQuickFolderShortcut>()
    val quickFolderSourceEntries = if (isSearchActive) searchScopedPasswords else allPasswords
    if (includeBackNavigation && currentFilter is CategoryFilter.Custom) {
        val parentPath = quickFolderCurrentPath?.let(::passwordQuickFolderParentPath)
        val parentTarget = if (parentPath != null) {
            quickFolderNodeByPath[parentPath]?.category?.let { CategoryFilter.Custom(it.id) }
                ?: quickFolderRootFilter
        } else {
            quickFolderRootFilter
        }
        shortcuts += PasswordQuickFolderShortcut(
            key = "back_${quickFolderCurrentPath.orEmpty()}",
            title = context.getString(R.string.password_list_quick_folder_back),
            subtitle = context.getString(R.string.password_list_quick_folder_back_subtitle),
            isBack = true,
            targetFilter = parentTarget,
            passwordCount = null
        )
    }

    val shouldShowMonicaFolderShortcuts = when (currentFilter) {
        is CategoryFilter.All,
        is CategoryFilter.Local,
        is CategoryFilter.Starred,
        is CategoryFilter.Uncategorized,
        is CategoryFilter.LocalStarred,
        is CategoryFilter.LocalUncategorized,
        is CategoryFilter.Custom -> true
        else -> false
    }

    if (shouldShowMonicaFolderShortcuts) {
        val targetParentPath = quickFolderCurrentPath
        val children = quickFolderNodes.filter { node -> node.parentPath == targetParentPath }
        children.forEach { node ->
            val passwordCount = quickFolderPasswordCountByCategoryId[node.category.id] ?: 0
            if (isSearchActive && passwordCount <= 0) return@forEach
            shortcuts += PasswordQuickFolderShortcut(
                key = "folder_${node.category.id}_${node.path}",
                title = node.displayName,
                subtitle = "Monica",
                isBack = false,
                targetFilter = CategoryFilter.Custom(node.category.id),
                passwordCount = passwordCount,
                editableCategory = node.category,
            )
        }
    }

    when (val filter = currentFilter) {
        is CategoryFilter.KeePassDatabase -> {
            shortcuts += buildKeePassGroupQuickFolderShortcuts(
                context = context,
                databaseId = filter.databaseId,
                keepassGroups = keepassGroupsForSelectedDb,
                allPasswords = quickFolderSourceEntries,
                isSearchActive = isSearchActive
            )
        }

        is CategoryFilter.KeePassGroupFilter -> {
            val databaseId = filter.databaseId
            val currentPath = filter.groupPath
            if (includeBackNavigation) {
                val backTarget = keepassParentFilter(filter, keepassGroupsForSelectedDb)
                shortcuts += PasswordQuickFolderShortcut(
                    key = "back_keepass_${databaseId}_$currentPath",
                    title = context.getString(R.string.password_list_quick_folder_back),
                    subtitle = context.getString(R.string.password_list_quick_folder_back_subtitle),
                    isBack = true,
                    targetFilter = backTarget,
                    passwordCount = null
                )
            }
            shortcuts += buildKeePassGroupQuickFolderShortcuts(
                context = context,
                databaseId = databaseId,
                currentPath = currentPath,
                currentUuid = filter.groupUuid,
                keepassGroups = keepassGroupsForSelectedDb,
                allPasswords = quickFolderSourceEntries,
                isSearchActive = isSearchActive
            )
        }

        is CategoryFilter.BitwardenVault,
        is CategoryFilter.BitwardenFolderFilter -> {
            val vaultId = when (filter) {
                is CategoryFilter.BitwardenVault -> filter.vaultId
                is CategoryFilter.BitwardenFolderFilter -> filter.vaultId
                else -> error("Unsupported Bitwarden quick-folder filter: $filter")
            }
            val syncedFolderNameById = selectedBitwardenFolders
                .asSequence()
                .map { it.bitwardenFolderId.trim() to it.name.trim() }
                .filter { (folderId, folderName) -> folderId.isNotBlank() && folderName.isNotBlank() }
                .toMap()
            val linkedFolderNameByKey = categories
                .asSequence()
                .mapNotNull { category ->
                    val categoryVaultId = category.bitwardenVaultId
                    val folderId = category.bitwardenFolderId?.trim()?.takeIf { it.isNotBlank() }
                    if (categoryVaultId == vaultId && folderId != null) folderId to category.name else null
                }
                .toMap()
            val folderCountById = quickFolderSourceEntries
                .asSequence()
                .mapNotNull { entry ->
                    val entryVaultId = entry.bitwardenVaultId
                    val folderId = entry.bitwardenFolderId?.trim()?.takeIf { it.isNotBlank() }
                    if (entryVaultId == vaultId && folderId != null) folderId else null
                }
                .groupingBy { it }
                .eachCount()
            val knownFolderIds = if (isSearchActive) {
                folderCountById.keys.sorted()
            } else {
                (folderCountById.keys + linkedFolderNameByKey.keys + syncedFolderNameById.keys)
                    .toSet()
                    .sorted()
            }

            knownFolderIds.forEach { folderId ->
                val folderName = syncedFolderNameById[folderId]
                    ?: linkedFolderNameByKey[folderId]
                    ?: context.getString(R.string.legacy_ui_folder_fallback, folderId.take(8))
                shortcuts += PasswordQuickFolderShortcut(
                    key = "bitwarden_${vaultId}_${folderId}",
                    title = folderName,
                    subtitle = context.getString(R.string.legacy_ui_bitwarden_folder),
                    isBack = false,
                    targetFilter = CategoryFilter.BitwardenFolderFilter(folderId = folderId, vaultId = vaultId),
                    passwordCount = folderCountById[folderId] ?: 0
                )
            }
        }

        is CategoryFilter.MdbxDatabase,
        is CategoryFilter.MdbxFolderFilter -> {
            val databaseId = when (filter) {
                is CategoryFilter.MdbxDatabase -> filter.databaseId
                is CategoryFilter.MdbxFolderFilter -> filter.databaseId
                else -> error("Unsupported MDBX quick-folder filter: $filter")
            }
            val currentFolderId = (filter as? CategoryFilter.MdbxFolderFilter)?.folderId
            if (currentFolderId != null) {
                shortcuts += buildMdbxBackQuickFolderShortcut(
                    context = context,
                    keyPrefix = "back_mdbx",
                    databaseId = databaseId,
                    currentFolderId = currentFolderId,
                    folders = selectedMdbxFolders
                )
            }
            shortcuts += buildMdbxFolderQuickFolderShortcuts(
                context = context,
                databaseId = databaseId,
                currentParentFolderId = currentFolderId,
                folders = selectedMdbxFolders,
                allPasswords = quickFolderSourceEntries,
                isSearchActive = isSearchActive
            )
        }

        else -> Unit
    }

    if (currentFilter is CategoryFilter.All && quickFolderCurrentPath == null) {
        appendRootDatabaseShortcuts(
            vaultRemarks = vaultRemarks,
            context = context,
            shortcuts = shortcuts,
            currentFilter = currentFilter,
            quickFolderSourceEntries = quickFolderSourceEntries,
            isSearchActive = isSearchActive,
            keepassDatabases = keepassDatabases,
            bitwardenVaults = bitwardenVaults,
            categories = categories
        )
    }

    return when (quickFolderStyle) {
        takagi.ru.monica.data.PasswordListQuickFolderStyle.CLASSIC,
        takagi.ru.monica.data.PasswordListQuickFolderStyle.M3_CARD -> shortcuts
    }
}

internal fun buildCategoryMenuFolderShortcuts(
    context: Context,
    currentFilter: CategoryFilter,
    quickFolderCurrentPath: String?,
    quickFolderNodes: List<PasswordQuickFolderNode>,
    quickFolderNodeByPath: Map<String, PasswordQuickFolderNode>,
    quickFolderPasswordCountByCategoryId: Map<Long, Int>,
    allPasswords: List<takagi.ru.monica.data.PasswordEntry>,
    searchScopedPasswords: List<takagi.ru.monica.data.PasswordEntry>,
    isSearchActive: Boolean,
    keepassDatabases: List<takagi.ru.monica.data.LocalKeePassDatabase>,
    keepassGroupsForSelectedDb: List<KeePassGroupInfo>,
    bitwardenVaults: List<takagi.ru.monica.data.bitwarden.BitwardenVault>,
    selectedBitwardenFolders: List<takagi.ru.monica.data.bitwarden.BitwardenFolder>,
    selectedMdbxFolders: List<MdbxStoredFolderEntry>,
    categories: List<Category>,
    vaultRemarks: Map<String, String> = emptyMap(),
): List<PasswordQuickFolderShortcut> {
    if (!currentFilter.supportsQuickFolders()) return emptyList()

    val shortcuts = mutableListOf<PasswordQuickFolderShortcut>()
    val menuSourceEntries = if (isSearchActive) searchScopedPasswords else allPasswords

    if (currentFilter is CategoryFilter.Custom) {
        val parentPath = quickFolderCurrentPath?.let(::passwordQuickFolderParentPath)
        val parentTarget = if (parentPath != null) {
            quickFolderNodeByPath[parentPath]?.category?.let { CategoryFilter.Custom(it.id) }
                ?: CategoryFilter.Local
        } else {
            CategoryFilter.Local
        }
        shortcuts += PasswordQuickFolderShortcut(
            key = "menu_back_${quickFolderCurrentPath.orEmpty()}",
            title = context.getString(R.string.password_list_quick_folder_back),
            subtitle = context.getString(R.string.password_list_quick_folder_back_subtitle),
            isBack = true,
            targetFilter = parentTarget,
            passwordCount = null
        )
    }

    val shouldShowMonicaFolders = when (currentFilter) {
        is CategoryFilter.All,
        is CategoryFilter.Local,
        is CategoryFilter.Starred,
        is CategoryFilter.Uncategorized,
        is CategoryFilter.LocalStarred,
        is CategoryFilter.LocalUncategorized,
        is CategoryFilter.Custom -> true
        else -> false
    }

    if (shouldShowMonicaFolders) {
        val children = quickFolderNodes.filter { node -> node.parentPath == quickFolderCurrentPath }
        children.forEach { node ->
            val passwordCount = quickFolderPasswordCountByCategoryId[node.category.id] ?: 0
            if (isSearchActive && passwordCount <= 0) return@forEach
            shortcuts += PasswordQuickFolderShortcut(
                key = "menu_folder_${node.category.id}_${node.path}",
                title = node.displayName,
                subtitle = "Monica",
                isBack = false,
                targetFilter = CategoryFilter.Custom(node.category.id),
                passwordCount = passwordCount,
                editableCategory = node.category,
            )
        }
    }

    when (val filter = currentFilter) {
        is CategoryFilter.KeePassDatabase -> {
            shortcuts += buildKeePassGroupQuickFolderShortcuts(
                context = context,
                databaseId = filter.databaseId,
                keepassGroups = keepassGroupsForSelectedDb,
                allPasswords = menuSourceEntries,
                isSearchActive = isSearchActive
            )
        }

        is CategoryFilter.KeePassGroupFilter -> {
            val currentPath = filter.groupPath
            val backTarget = keepassParentFilter(filter, keepassGroupsForSelectedDb)
            shortcuts += PasswordQuickFolderShortcut(
                key = "menu_back_keepass_${filter.databaseId}_$currentPath",
                title = context.getString(R.string.password_list_quick_folder_back),
                subtitle = context.getString(R.string.password_list_quick_folder_back_subtitle),
                isBack = true,
                targetFilter = backTarget,
                passwordCount = null
            )
            shortcuts += buildKeePassGroupQuickFolderShortcuts(
                context = context,
                databaseId = filter.databaseId,
                currentPath = currentPath,
                currentUuid = filter.groupUuid,
                keepassGroups = keepassGroupsForSelectedDb,
                allPasswords = menuSourceEntries,
                isSearchActive = isSearchActive
            )
        }

        is CategoryFilter.BitwardenVault,
        is CategoryFilter.BitwardenFolderFilter -> {
            val vaultId = when (filter) {
                is CategoryFilter.BitwardenVault -> filter.vaultId
                is CategoryFilter.BitwardenFolderFilter -> filter.vaultId
                else -> error("Unsupported Bitwarden category-menu filter: $filter")
            }
            val selectedFolderId = (filter as? CategoryFilter.BitwardenFolderFilter)?.folderId
            val syncedFolderNameById = selectedBitwardenFolders
                .asSequence()
                .map { it.bitwardenFolderId.trim() to it.name.trim() }
                .filter { (folderId, folderName) -> folderId.isNotBlank() && folderName.isNotBlank() }
                .toMap()
            val linkedFolderNameById = categories
                .asSequence()
                .mapNotNull { category ->
                    val folderId = category.bitwardenFolderId?.trim()?.takeIf { it.isNotBlank() }
                    if (category.bitwardenVaultId == vaultId && folderId != null) folderId to category.name else null
                }
                .toMap()
            val folderCountById = menuSourceEntries
                .asSequence()
                .mapNotNull { entry ->
                    val entryVaultId = entry.bitwardenVaultId
                    val folderId = entry.bitwardenFolderId?.trim()?.takeIf { it.isNotBlank() }
                    if (entryVaultId == vaultId && folderId != null) folderId else null
                }
                .groupingBy { it }
                .eachCount()
            val knownFolderIds = if (isSearchActive) {
                folderCountById.keys.sorted()
            } else {
                (folderCountById.keys + linkedFolderNameById.keys + syncedFolderNameById.keys)
                    .toSet()
                    .sorted()
            }

            val backTarget = if (filter is CategoryFilter.BitwardenFolderFilter) {
                CategoryFilter.BitwardenVault(vaultId)
            } else {
                null
            }
            if (backTarget != null) {
                shortcuts += PasswordQuickFolderShortcut(
                    key = "menu_back_bitwarden_${vaultId}_${selectedFolderId.orEmpty()}",
                    title = context.getString(R.string.password_list_quick_folder_back),
                    subtitle = context.getString(R.string.password_list_quick_folder_back_subtitle),
                    isBack = true,
                    targetFilter = backTarget,
                    passwordCount = null
                )
            }

            knownFolderIds.forEach { folderId ->
                val folderName = syncedFolderNameById[folderId]
                    ?: linkedFolderNameById[folderId]
                    ?: context.getString(R.string.legacy_ui_folder_fallback, folderId.take(8))
                shortcuts += PasswordQuickFolderShortcut(
                    key = "menu_bitwarden_${vaultId}_${folderId}",
                    title = folderName,
                    subtitle = context.getString(R.string.legacy_ui_bitwarden_folder),
                    isBack = false,
                    targetFilter = CategoryFilter.BitwardenFolderFilter(folderId = folderId, vaultId = vaultId),
                    passwordCount = folderCountById[folderId] ?: 0
                )
            }
        }

        is CategoryFilter.MdbxDatabase,
        is CategoryFilter.MdbxFolderFilter -> {
            val databaseId = when (filter) {
                is CategoryFilter.MdbxDatabase -> filter.databaseId
                is CategoryFilter.MdbxFolderFilter -> filter.databaseId
                else -> error("Unsupported MDBX category-menu filter: $filter")
            }
            val currentFolderId = (filter as? CategoryFilter.MdbxFolderFilter)?.folderId
            if (currentFolderId != null) {
                shortcuts += buildMdbxBackQuickFolderShortcut(
                    context = context,
                    keyPrefix = "menu_back_mdbx",
                    databaseId = databaseId,
                    currentFolderId = currentFolderId,
                    folders = selectedMdbxFolders
                )
            }
            shortcuts += buildMdbxFolderQuickFolderShortcuts(
                context = context,
                databaseId = databaseId,
                currentParentFolderId = currentFolderId,
                folders = selectedMdbxFolders,
                allPasswords = menuSourceEntries,
                isSearchActive = isSearchActive
            )
        }

        else -> Unit
    }

    return shortcuts
}

internal fun buildQuickFolderBreadcrumbs(
    context: Context,
    quickFolderPathBannerEnabledForCurrentFilter: Boolean,
    currentFilter: CategoryFilter,
    quickFolderCurrentPath: String?,
    quickFolderNodeByPath: Map<String, PasswordQuickFolderNode>,
    quickFolderRootFilter: CategoryFilter,
    keepassDatabases: List<takagi.ru.monica.data.LocalKeePassDatabase>,
    mdbxDatabases: List<takagi.ru.monica.data.LocalMdbxDatabase>,
    selectedMdbxFolders: List<MdbxStoredFolderEntry>,
    bitwardenVaults: List<takagi.ru.monica.data.bitwarden.BitwardenVault>,
    selectedBitwardenFolders: List<takagi.ru.monica.data.bitwarden.BitwardenFolder>,
    categories: List<Category>,
    vaultRemarks: Map<String, String> = emptyMap(),
    keepassGroups: List<KeePassGroupInfo> = emptyList(),
): List<PasswordQuickFolderBreadcrumb> {
    if (!quickFolderPathBannerEnabledForCurrentFilter || !currentFilter.supportsQuickFolderBreadcrumbs()) {
        return emptyList()
    }

    val crumbs = mutableListOf<PasswordQuickFolderBreadcrumb>()
    when (val filter = currentFilter) {
        is CategoryFilter.KeePassDatabase -> {
            val databaseName = keepassDatabases.find { it.id == filter.databaseId }?.name ?: "KeePass"
            crumbs += PasswordQuickFolderBreadcrumb("root_keepass_${filter.databaseId}", databaseName, filter, true)
        }

        is CategoryFilter.KeePassGroupFilter -> {
            val databaseName = keepassDatabases.find { it.id == filter.databaseId }?.name ?: "KeePass"
            crumbs += PasswordQuickFolderBreadcrumb(
                key = "root_keepass_${filter.databaseId}",
                title = databaseName,
                targetFilter = CategoryFilter.KeePassDatabase(filter.databaseId),
                isCurrent = false
            )
        }

        is CategoryFilter.BitwardenVault -> {
            val vaultName = bitwardenVaults.find { it.id == filter.vaultId }?.displayLabel(vaultRemarks) ?: "Bitwarden"
            crumbs += PasswordQuickFolderBreadcrumb("root_bitwarden_${filter.vaultId}", vaultName, filter, true)
        }

        is CategoryFilter.BitwardenFolderFilter -> {
            val vaultName = bitwardenVaults.find { it.id == filter.vaultId }?.displayLabel(vaultRemarks) ?: "Bitwarden"
            crumbs += PasswordQuickFolderBreadcrumb(
                key = "root_bitwarden_${filter.vaultId}",
                title = vaultName,
                targetFilter = CategoryFilter.BitwardenVault(filter.vaultId),
                isCurrent = false
            )
        }

        is CategoryFilter.MdbxDatabase -> {
            val databaseName = mdbxDatabases.find { it.id == filter.databaseId }?.name ?: "MDBX"
            crumbs += PasswordQuickFolderBreadcrumb("root_mdbx_${filter.databaseId}", databaseName, filter, true)
        }

        is CategoryFilter.MdbxFolderFilter -> {
            val databaseName = mdbxDatabases.find { it.id == filter.databaseId }?.name ?: "MDBX"
            crumbs += PasswordQuickFolderBreadcrumb(
                key = "root_mdbx_${filter.databaseId}",
                title = databaseName,
                targetFilter = CategoryFilter.MdbxDatabase(filter.databaseId),
                isCurrent = false
            )
        }

        else -> {
            val rootTitle = if (quickFolderRootFilter is CategoryFilter.All) {
                "ALL"
            } else {
                context.getString(R.string.password_list_quick_folder_root_label)
            }
            crumbs += PasswordQuickFolderBreadcrumb("root", rootTitle, quickFolderRootFilter, quickFolderCurrentPath == null)
        }
    }

    when (val filter = currentFilter) {
        is CategoryFilter.Custom -> {
            if (quickFolderRootFilter is CategoryFilter.All) {
                crumbs += PasswordQuickFolderBreadcrumb("source_monica", "Monica", CategoryFilter.Local, quickFolderCurrentPath == null)
            }
            val path = quickFolderCurrentPath
            if (!path.isNullOrBlank()) {
                var cumulative = ""
                val parts = path.split("/").filter { it.isNotBlank() }
                parts.forEachIndexed { index, part ->
                    cumulative = if (cumulative.isBlank()) part else "$cumulative/$part"
                    val targetFilter = quickFolderNodeByPath[cumulative]?.category?.let { CategoryFilter.Custom(it.id) }
                    if (targetFilter != null) {
                        crumbs += PasswordQuickFolderBreadcrumb("path_$cumulative", part, targetFilter, index == parts.lastIndex)
                    }
                }
            }
        }

        is CategoryFilter.KeePassDatabase -> Unit

        is CategoryFilter.KeePassGroupFilter -> {
            val chain = KeePassFolderHierarchy(keepassGroups).lineage(filter.groupPath, filter.groupUuid)
            if (chain.isEmpty()) {
                crumbs += PasswordQuickFolderBreadcrumb("keepass_current_${filter.databaseId}",
                    decodeKeePassPathForDisplay(filter.groupPath), filter, true)
            } else chain.forEachIndexed { index, group ->
                crumbs += PasswordQuickFolderBreadcrumb("keepass_path_${filter.databaseId}_${group.uuid ?: group.path}",
                    group.name, CategoryFilter.KeePassGroupFilter(filter.databaseId, group.path, group.uuid),
                    index == chain.lastIndex)
            }
        }

        is CategoryFilter.BitwardenVault -> Unit

        is CategoryFilter.BitwardenFolderFilter -> {
            val folderName = selectedBitwardenFolders.firstOrNull {
                it.bitwardenFolderId.trim() == filter.folderId
            }?.name?.takeIf { it.isNotBlank() }
                ?: categories.firstOrNull {
                    it.bitwardenVaultId == filter.vaultId && it.bitwardenFolderId?.trim() == filter.folderId
                }?.name
                ?: "Folder ${filter.folderId.take(8)}"
            crumbs += PasswordQuickFolderBreadcrumb(
                key = "bitwarden_folder_${filter.vaultId}_${filter.folderId}",
                title = folderName,
                targetFilter = filter,
                isCurrent = true
            )
        }

        is CategoryFilter.MdbxFolderFilter -> {
            val segments = buildMdbxFolderPathSegments(context, filter.folderId, selectedMdbxFolders)
            segments.forEachIndexed { index, segment ->
                crumbs += PasswordQuickFolderBreadcrumb(
                    key = "mdbx_folder_${filter.databaseId}_${segment.folderId}",
                    title = segment.name,
                    targetFilter = CategoryFilter.MdbxFolderFilter(filter.databaseId, segment.folderId),
                    isCurrent = index == segments.lastIndex
                )
            }
        }

        else -> Unit
    }

    return crumbs
}

private fun appendRootDatabaseShortcuts(
    context: Context,
    shortcuts: MutableList<PasswordQuickFolderShortcut>,
    currentFilter: CategoryFilter,
    quickFolderSourceEntries: List<takagi.ru.monica.data.PasswordEntry>,
    isSearchActive: Boolean,
    keepassDatabases: List<takagi.ru.monica.data.LocalKeePassDatabase>,
    bitwardenVaults: List<takagi.ru.monica.data.bitwarden.BitwardenVault>,
    categories: List<Category>,
    vaultRemarks: Map<String, String> = emptyMap(),
) {
    if (currentFilter !is CategoryFilter.All) return

    val keepassGroups = quickFolderSourceEntries.asSequence()
        .filter { it.keepassDatabaseId != null && !it.keepassGroupPath.isNullOrBlank() }
        .groupBy { row -> row.keepassDatabaseId to (row.keepassGroupUuid?.let { "uuid:$it" } ?: "path:${row.keepassGroupPath}") }
        .values.sortedWith(compareBy({ it.first().keepassDatabaseId }, { it.first().keepassGroupPath }, { it.first().keepassGroupUuid }))

    keepassGroups.forEach { rows ->
        val entry = rows.first()
        val databaseId = requireNotNull(entry.keepassDatabaseId)
        val groupPath = requireNotNull(entry.keepassGroupPath)
        val groupUuid = entry.keepassGroupUuid
        val databaseName = keepassDatabases.find { it.id == databaseId }?.name ?: "KeePass"
        shortcuts += PasswordQuickFolderShortcut(
            key = "keepass_${databaseId}_${groupUuid?.let { "uuid:$it" } ?: "path:$groupPath"}",
            title = decodeKeePassPathForDisplay(groupPath),
            subtitle = context.getString(R.string.legacy_ui_keepass_group_database, databaseName),
            isBack = false,
            targetFilter = CategoryFilter.KeePassGroupFilter(databaseId, groupPath, groupUuid),
            passwordCount = rows.size
        )
    }

    val linkedFolderNameByKey = categories
        .asSequence()
        .mapNotNull { category ->
            val vaultId = category.bitwardenVaultId
            val folderId = category.bitwardenFolderId?.trim()?.takeIf { it.isNotBlank() }
            if (vaultId != null && folderId != null) (vaultId to folderId) to category.name else null
        }
        .toMap()

    val folderCountByKey = quickFolderSourceEntries
        .asSequence()
        .mapNotNull { entry ->
            val vaultId = entry.bitwardenVaultId
            val folderId = entry.bitwardenFolderId?.trim()?.takeIf { it.isNotBlank() }
            if (vaultId != null && folderId != null) vaultId to folderId else null
        }
        .groupingBy { it }
        .eachCount()
    val knownFolderKeys = if (isSearchActive) {
        folderCountByKey.keys.sortedWith(compareBy({ it.first }, { it.second }))
    } else {
        (folderCountByKey.keys + linkedFolderNameByKey.keys)
            .toSet()
            .sortedWith(compareBy({ it.first }, { it.second }))
    }

    knownFolderKeys.forEach { key ->
        val vaultId = key.first
        val folderId = key.second
        val vaultName = bitwardenVaults.find { it.id == vaultId }?.displayLabel(vaultRemarks) ?: "Bitwarden"
        val folderName = linkedFolderNameByKey[key] ?: context.getString(R.string.legacy_ui_folder_fallback, folderId.take(8))
        shortcuts += PasswordQuickFolderShortcut(
            key = "bitwarden_${vaultId}_${folderId}",
            title = folderName,
            subtitle = context.getString(R.string.legacy_ui_bitwarden_folder_vault, vaultName),
            isBack = false,
            targetFilter = CategoryFilter.BitwardenFolderFilter(folderId = folderId, vaultId = vaultId),
            passwordCount = folderCountByKey[key] ?: 0
        )
    }
}

internal fun keepassParentFilter(filter: CategoryFilter.KeePassGroupFilter, groups: List<KeePassGroupInfo>): CategoryFilter {
    val parent = KeePassFolderHierarchy(groups).lineage(filter.groupPath, filter.groupUuid).dropLast(1).lastOrNull()
    return if (parent == null) CategoryFilter.KeePassDatabase(filter.databaseId)
        else CategoryFilter.KeePassGroupFilter(filter.databaseId, parent.path, parent.uuid)
}

internal fun buildKeePassGroupQuickFolderShortcuts(
    context: Context,
    databaseId: Long,
    keepassGroups: List<KeePassGroupInfo>,
    allPasswords: List<takagi.ru.monica.data.PasswordEntry>,
    isSearchActive: Boolean,
    currentPath: String? = null,
    currentUuid: String? = null,
): List<PasswordQuickFolderShortcut> {
    val hierarchy = KeePassFolderHierarchy(keepassGroups)
    val children = hierarchy.children(currentPath, currentUuid).filter { hierarchy.resolve(it.path, it.uuid) == it }
    if (children.isEmpty()) return emptyList()
    val childByGroup = buildMap {
        for (child in children) hierarchy.descendants(child).forEach { put(it, child) }
    }
    val counts = allPasswords.asSequence().filter { it.keepassDatabaseId == databaseId }
        .mapNotNull { row -> childByGroup[hierarchy.resolve(row.keepassGroupPath, row.keepassGroupUuid)] }
        .groupingBy { it }.eachCount()
    return children.sortedBy { it.path }.mapNotNull { child ->
        val count = counts[child] ?: 0
        if (isSearchActive && count == 0) return@mapNotNull null
        PasswordQuickFolderShortcut(
            key = "keepass_${databaseId}_${child.uuid?.let { "uuid:$it" } ?: "path:${child.path}"}",
            title = child.name.ifBlank { decodeKeePassPathForDisplay(child.path) },
            subtitle = context.getString(if (currentPath == null) R.string.legacy_ui_keepass_group else R.string.legacy_ui_keepass_subgroup),
            isBack = false,
            targetFilter = CategoryFilter.KeePassGroupFilter(databaseId, child.path, child.uuid),
            passwordCount = count,
        )
    }
}

internal fun buildMdbxFolderQuickFolderShortcuts(
    context: Context,
    databaseId: Long,
    currentParentFolderId: String? = null,
    folders: List<MdbxStoredFolderEntry>,
    allPasswords: List<takagi.ru.monica.data.PasswordEntry>,
    isSearchActive: Boolean
): List<PasswordQuickFolderShortcut> {
    val folderCountById = folders.associate { folder ->
        folder.folderId to countMdbxFolderPasswords(databaseId, folder.folderId, allPasswords)
    }
    return folders
        .asSequence()
        .filter { it.folderId.isNotBlank() }
        .filter { folder -> folder.isDirectMdbxChildOf(currentParentFolderId) }
        .filter { folder -> !isSearchActive || (folderCountById[folder.folderId] ?: 0) > 0 }
        .sortedWith(compareBy<MdbxStoredFolderEntry>({ it.name }, { it.folderId }))
        .map { folder ->
            PasswordQuickFolderShortcut(
                key = "mdbx_${databaseId}_${folder.folderId}",
                title = folder.name.ifBlank { context.getString(R.string.legacy_ui_folder_fallback, folder.folderId.take(8)) },
                subtitle = context.getString(R.string.legacy_ui_mdbx_folder),
                isBack = false,
                targetFilter = CategoryFilter.MdbxFolderFilter(databaseId, folder.folderId),
                passwordCount = folderCountById[folder.folderId] ?: 0
            )
        }
        .toList()
}

private fun buildMdbxBackQuickFolderShortcut(
    context: Context,
    keyPrefix: String,
    databaseId: Long,
    currentFolderId: String,
    folders: List<MdbxStoredFolderEntry>
): PasswordQuickFolderShortcut {
    val parentFolderId = folders
        .firstOrNull { it.folderId == currentFolderId }
        ?.parentFolderId
        .normalizedMdbxParentId()
    val backTarget = parentFolderId?.let { CategoryFilter.MdbxFolderFilter(databaseId, it) }
        ?: CategoryFilter.MdbxDatabase(databaseId)

    return PasswordQuickFolderShortcut(
        key = "${keyPrefix}_${databaseId}_$currentFolderId",
        title = context.getString(R.string.password_list_quick_folder_back),
        subtitle = context.getString(R.string.password_list_quick_folder_back_subtitle),
        isBack = true,
        targetFilter = backTarget,
        passwordCount = null
    )
}

internal fun MdbxStoredFolderEntry.isDirectMdbxChildOf(parentFolderId: String?): Boolean {
    return parentFolderId.normalizedMdbxParentId() == parentFolderIdForComparison()
}

internal fun String?.normalizedMdbxParentId(): String? {
    val value = this?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return if (value.equals("root", ignoreCase = true)) null else value
}

internal fun buildMdbxFolderPathSegments(
    context: Context,
    folderId: String,
    folders: List<MdbxStoredFolderEntry>
): List<MdbxFolderPathSegment> {
    val folderById = folders
        .filter { it.folderId.isNotBlank() }
        .associateBy { it.folderId }
    val segments = mutableListOf<MdbxFolderPathSegment>()
    var currentId: String? = folderId.trim().takeIf { it.isNotBlank() }
    var guard = 0
    while (currentId != null && guard++ < 32) {
        val folder = folderById[currentId]
        segments += MdbxFolderPathSegment(
            folderId = currentId,
            name = folder?.name?.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.legacy_ui_folder_fallback, currentId.take(8))
        )
        currentId = folder?.parentFolderId.normalizedMdbxParentId()
    }
    return segments.asReversed()
}

internal fun buildMdbxFolderPathLabel(
    context: Context,
    folderId: String,
    folders: List<MdbxStoredFolderEntry>
): String {
    return buildMdbxFolderPathSegments(context, folderId, folders)
        .joinToString("/") { it.name }
        .ifBlank { context.getString(R.string.legacy_ui_folder_fallback, folderId.take(8)) }
}

private fun MdbxStoredFolderEntry.parentFolderIdForComparison(): String? {
    return parentFolderId.normalizedMdbxParentId()
}

internal fun countMdbxFolderPasswords(
    databaseId: Long,
    folderId: String,
    allPasswords: List<takagi.ru.monica.data.PasswordEntry>
): Int {
    val normalizedFolderId = folderId.trim()
    return allPasswords.count { entry ->
        if (entry.mdbxDatabaseId != databaseId) {
            false
        } else {
            val explicitFolderId = entry.mdbxFolderId?.trim().orEmpty()
            when {
                normalizedFolderId.equals("root", ignoreCase = true) ->
                    explicitFolderId.isBlank() && entry.categoryId == null
                explicitFolderId.isNotBlank() -> explicitFolderId == normalizedFolderId
                normalizedFolderId.startsWith("category:") -> {
                    entry.categoryId == normalizedFolderId.removePrefix("category:").toLongOrNull()
                }
                else -> false
            }
        }
    }
}

internal fun CategoryFilter.supportsQuickFolders(): Boolean = when (this) {
    is CategoryFilter.All,
    is CategoryFilter.Local,
    is CategoryFilter.Starred,
    is CategoryFilter.Uncategorized,
    is CategoryFilter.LocalStarred,
    is CategoryFilter.LocalUncategorized,
    is CategoryFilter.Custom,
    is CategoryFilter.KeePassDatabase,
    is CategoryFilter.KeePassGroupFilter,
    is CategoryFilter.BitwardenVault,
    is CategoryFilter.BitwardenFolderFilter,
    is CategoryFilter.MdbxDatabase,
    is CategoryFilter.MdbxFolderFilter -> true
    else -> false
}

internal fun CategoryFilter.supportsQuickFolderBreadcrumbs(): Boolean = when (this) {
    is CategoryFilter.KeePassDatabase,
    is CategoryFilter.KeePassGroupFilter,
    is CategoryFilter.BitwardenVault,
    is CategoryFilter.BitwardenFolderFilter,
    is CategoryFilter.MdbxDatabase,
    is CategoryFilter.MdbxFolderFilter -> true
    else -> supportsQuickFolders()
}
