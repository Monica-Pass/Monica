package takagi.ru.monica.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.common.state.ListEmptyState
import takagi.ru.monica.ui.common.state.resolveListEmptyState
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.viewmodel.CategoryFilter

internal fun CategoryFilter.isMonicaDatabaseFilter(): Boolean = when (this) {
    is CategoryFilter.Local,
    is CategoryFilter.Starred,
    is CategoryFilter.Uncategorized,
    is CategoryFilter.LocalStarred,
    is CategoryFilter.LocalUncategorized,
    is CategoryFilter.Custom -> true
    else -> false
}

internal fun CategoryFilter.isKeePassDatabaseFilter(databaseId: Long): Boolean = when (this) {
    is CategoryFilter.KeePassDatabase -> this.databaseId == databaseId
    is CategoryFilter.KeePassGroupFilter -> this.databaseId == databaseId
    is CategoryFilter.KeePassDatabaseStarred -> this.databaseId == databaseId
    is CategoryFilter.KeePassDatabaseUncategorized -> this.databaseId == databaseId
    else -> false
}

internal fun CategoryFilter.isBitwardenVaultFilter(vaultId: Long): Boolean = when (this) {
    is CategoryFilter.BitwardenVault -> this.vaultId == vaultId
    is CategoryFilter.BitwardenFolderFilter -> this.vaultId == vaultId
    is CategoryFilter.BitwardenVaultStarred -> this.vaultId == vaultId
    is CategoryFilter.BitwardenVaultUncategorized -> this.vaultId == vaultId
    else -> false
}

internal fun CategoryFilter.isMdbxDatabaseFilter(databaseId: Long): Boolean = when (this) {
    is CategoryFilter.MdbxDatabase -> this.databaseId == databaseId
    is CategoryFilter.MdbxFolderFilter -> this.databaseId == databaseId
    else -> false
}

internal const val QUICK_FOLDER_ROOT_ALL = "all"
internal const val QUICK_FOLDER_ROOT_LOCAL = "local"
internal const val QUICK_FOLDER_ROOT_STARRED = "starred"
internal const val QUICK_FOLDER_ROOT_UNCATEGORIZED = "uncategorized"
internal const val QUICK_FOLDER_ROOT_LOCAL_STARRED = "local_starred"
internal const val QUICK_FOLDER_ROOT_LOCAL_UNCATEGORIZED = "local_uncategorized"

internal data class PasswordListEmptyStateMessage(
    val titleRes: Int,
    val subtitleRes: Int? = null
)

@Composable
internal fun PasswordListEmptyState(message: PasswordListEmptyStateMessage) {
    Column(
        modifier = Modifier.padding(32.dp).testTag("password-list-empty-state"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            if (message.titleRes == R.string.no_results) Icons.Default.Search else Icons.Default.Lock,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(message.titleRes),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        message.subtitleRes?.let { subtitleRes ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(subtitleRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

internal fun resolvePasswordListEmptyStateMessage(
    currentFilter: CategoryFilter,
    searchQuery: String,
    hasAdditionalFilters: Boolean,
    quickFoldersEnabledForCurrentFilter: Boolean,
    hasQuickFolderShortcuts: Boolean
): PasswordListEmptyStateMessage {
    val isQuickFolderRootDatabaseView = quickFoldersEnabledForCurrentFilter && when (currentFilter) {
        is CategoryFilter.Local,
        is CategoryFilter.KeePassDatabase,
        is CategoryFilter.BitwardenVault,
        is CategoryFilter.MdbxDatabase,
        is CategoryFilter.MdbxFolderFilter -> true
        else -> false
    }

    val filtered = hasAdditionalFilters ||
        (currentFilter != CategoryFilter.All && currentFilter !is CategoryFilter.Archived && !isQuickFolderRootDatabaseView)
    when (resolveListEmptyState(searchQuery, filtered)) {
        ListEmptyState.Search -> return PasswordListEmptyStateMessage(R.string.no_results, R.string.passkey_no_search_results_hint)
        ListEmptyState.Filtered -> return PasswordListEmptyStateMessage(R.string.no_results, null)
        ListEmptyState.Empty -> Unit
    }
    if (currentFilter is CategoryFilter.Archived) {
        return PasswordListEmptyStateMessage(R.string.archive_empty_hint, null)
    }
    return if (isQuickFolderRootDatabaseView) {
        PasswordListEmptyStateMessage(
            titleRes = R.string.password_list_quick_folder_root_empty,
            subtitleRes = if (hasQuickFolderShortcuts) {
                R.string.password_list_quick_folder_root_empty_hint
            } else {
                null
            }
        )
    } else {
        PasswordListEmptyStateMessage(
            titleRes = R.string.no_passwords_saved,
            subtitleRes = R.string.no_passwords_description
        )
    }
}

internal fun applyQuickFolderRootVisibility(
    entries: List<PasswordEntry>,
    currentFilter: CategoryFilter
): List<PasswordEntry> = when (currentFilter) {
    is CategoryFilter.Local -> {
        entries.filter { entry ->
            entry.keepassDatabaseId == null &&
                entry.bitwardenVaultId == null &&
                entry.mdbxDatabaseId == null &&
                entry.categoryId == null
        }
    }

    is CategoryFilter.KeePassDatabase -> {
        entries.filter { entry ->
            entry.keepassDatabaseId == currentFilter.databaseId &&
                entry.keepassGroupPath?.trim().isNullOrBlank()
        }
    }

    is CategoryFilter.BitwardenVault -> {
        entries.filter { entry ->
            entry.bitwardenVaultId == currentFilter.vaultId &&
                entry.bitwardenFolderId?.trim().isNullOrBlank()
        }
    }

    is CategoryFilter.MdbxDatabase -> {
        entries.filter { entry ->
            entry.mdbxDatabaseId == currentFilter.databaseId
        }
    }

    is CategoryFilter.MdbxFolderFilter -> {
        entries.filter { entry ->
            entry.matchesMdbxFolder(currentFilter.databaseId, currentFilter.folderId)
        }
    }

    else -> entries
}

internal fun PasswordEntry.matchesPasswordCategoryFilter(filter: CategoryFilter): Boolean = when (filter) {
    is CategoryFilter.All -> !isDeleted && !isArchived
    is CategoryFilter.Archived -> !isDeleted && isArchived
    is CategoryFilter.Local -> !isDeleted && !isArchived && isLocalOnlyEntry()
    is CategoryFilter.LocalOnly -> !isDeleted && !isArchived && isLocalOnlyEntry()
    is CategoryFilter.Starred -> !isDeleted && !isArchived && isFavorite
    is CategoryFilter.Uncategorized -> !isDeleted && !isArchived && categoryId == null
    is CategoryFilter.LocalStarred -> !isDeleted && !isArchived && isLocalOnlyEntry() && isFavorite
    is CategoryFilter.LocalUncategorized -> !isDeleted && !isArchived && isLocalOnlyEntry() && categoryId == null
    is CategoryFilter.Custom -> !isDeleted && !isArchived && categoryId == filter.categoryId
    is CategoryFilter.KeePassDatabase -> !isDeleted && !isArchived && keepassDatabaseId == filter.databaseId
    is CategoryFilter.KeePassGroupFilter -> {
        !isDeleted && !isArchived &&
            keepassDatabaseId == filter.databaseId &&
            keepassGroupPath == filter.groupPath
    }
    is CategoryFilter.KeePassDatabaseStarred -> {
        !isDeleted && !isArchived &&
            keepassDatabaseId == filter.databaseId &&
            isFavorite
    }
    is CategoryFilter.KeePassDatabaseUncategorized -> {
        !isDeleted && !isArchived &&
            keepassDatabaseId == filter.databaseId &&
            keepassGroupPath.isNullOrBlank()
    }
    is CategoryFilter.BitwardenVault -> !isDeleted && !isArchived && bitwardenVaultId == filter.vaultId
    is CategoryFilter.BitwardenFolderFilter -> {
        !isDeleted && !isArchived &&
            bitwardenVaultId == filter.vaultId &&
            bitwardenFolderId == filter.folderId
    }
    is CategoryFilter.BitwardenVaultStarred -> {
        !isDeleted && !isArchived &&
            bitwardenVaultId == filter.vaultId &&
            isFavorite
    }
    is CategoryFilter.BitwardenVaultUncategorized -> {
        !isDeleted && !isArchived &&
            bitwardenVaultId == filter.vaultId &&
            bitwardenFolderId == null
    }
    is CategoryFilter.MdbxDatabase -> !isDeleted && !isArchived && mdbxDatabaseId == filter.databaseId
    is CategoryFilter.MdbxFolderFilter -> {
        !isDeleted && !isArchived && matchesMdbxFolder(filter.databaseId, filter.folderId)
    }
}

internal fun PasswordEntry.matchesCurrentPasswordListView(
    currentFilter: CategoryFilter,
    quickFoldersEnabledForCurrentFilter: Boolean
): Boolean {
    if (!matchesPasswordCategoryFilter(currentFilter)) return false
    if (!quickFoldersEnabledForCurrentFilter) return true
    return applyQuickFolderRootVisibility(listOf(this), currentFilter).isNotEmpty()
}

internal fun CategoryFilter.toQuickFolderRootKeyOrNull(): String? = when (this) {
    is CategoryFilter.All -> QUICK_FOLDER_ROOT_ALL
    is CategoryFilter.Archived -> null
    is CategoryFilter.Custom -> QUICK_FOLDER_ROOT_LOCAL
    is CategoryFilter.Local -> QUICK_FOLDER_ROOT_LOCAL
    is CategoryFilter.Starred -> QUICK_FOLDER_ROOT_STARRED
    is CategoryFilter.Uncategorized -> QUICK_FOLDER_ROOT_UNCATEGORIZED
    is CategoryFilter.LocalStarred -> QUICK_FOLDER_ROOT_LOCAL_STARRED
    is CategoryFilter.LocalUncategorized -> QUICK_FOLDER_ROOT_LOCAL_UNCATEGORIZED
    is CategoryFilter.KeePassDatabase,
    is CategoryFilter.KeePassGroupFilter,
    is CategoryFilter.BitwardenVault,
    is CategoryFilter.BitwardenFolderFilter,
    is CategoryFilter.MdbxDatabase,
    is CategoryFilter.MdbxFolderFilter -> QUICK_FOLDER_ROOT_ALL
    else -> null
}

internal fun String.toQuickFolderRootFilter(): CategoryFilter = when (this) {
    QUICK_FOLDER_ROOT_LOCAL -> CategoryFilter.Local
    QUICK_FOLDER_ROOT_STARRED -> CategoryFilter.Starred
    QUICK_FOLDER_ROOT_UNCATEGORIZED -> CategoryFilter.Uncategorized
    QUICK_FOLDER_ROOT_LOCAL_STARRED -> CategoryFilter.LocalStarred
    QUICK_FOLDER_ROOT_LOCAL_UNCATEGORIZED -> CategoryFilter.LocalUncategorized
    else -> CategoryFilter.All
}

private fun PasswordEntry.matchesMdbxFolder(databaseId: Long, folderId: String): Boolean {
    if (mdbxDatabaseId != databaseId) return false
    val normalizedFolderId = folderId.trim()
    val explicitFolderId = mdbxFolderId?.trim().orEmpty()
    if (normalizedFolderId.equals("root", ignoreCase = true)) {
        return explicitFolderId.isBlank() && categoryId == null
    }
    if (explicitFolderId.isNotBlank()) {
        return explicitFolderId == normalizedFolderId
    }
    val categoryIdFromFolder = normalizedFolderId
        .removePrefix("category:")
        .takeIf { it != normalizedFolderId }
        ?.toLongOrNull()
    return categoryIdFromFolder != null && categoryId == categoryIdFromFolder
}
