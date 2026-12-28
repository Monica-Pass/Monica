package takagi.ru.monica.ui

import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.bitwarden.displayLabel
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Storage
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.writeOperationAvailability
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.ui.components.DatabaseFilterChipItem
import takagi.ru.monica.viewmodel.CategoryFilter

internal data class PasswordDatabaseFiltersSectionParams(
    val currentFilter: CategoryFilter,
    val keepassDatabases: List<LocalKeePassDatabase>,
    val mdbxDatabases: List<LocalMdbxDatabase>,
    val bitwardenVaults: List<BitwardenVault>,
    val onSelectFilter: (CategoryFilter) -> Unit
)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun PasswordDatabaseFiltersSection(
    params: PasswordDatabaseFiltersSectionParams,
    modifier: Modifier = Modifier
) {
    val (items, isSelected) = passwordDatabaseChoices(params)
    takagi.ru.monica.ui.components.FilterMenuDatabaseSection(
        items = items, isSelected = isSelected, onSelect = params.onSelectFilter, modifier = modifier,
    )
}

@Composable
internal fun passwordDatabaseChoices(params: PasswordDatabaseFiltersSectionParams):
    Pair<List<DatabaseFilterChipItem<CategoryFilter>>, (CategoryFilter) -> Boolean> {
    val vaultRemarks = rememberBitwardenVaultRemarks()
    val allLabel = stringResource(R.string.category_all)
    val localLabel = stringResource(R.string.category_selection_menu_local_database)
    val items = remember(vaultRemarks, params.keepassDatabases, params.mdbxDatabases, params.bitwardenVaults, allLabel, localLabel) {
        buildList<DatabaseFilterChipItem<CategoryFilter>> {
            add(DatabaseFilterChipItem("all", allLabel, Icons.Default.List, CategoryFilter.All))
            add(DatabaseFilterChipItem("local", localLabel, Icons.Default.Smartphone, CategoryFilter.Local))
            params.keepassDatabases.forEach { database ->
                add(DatabaseFilterChipItem(
                    "keepass:${database.id}", database.name, Icons.Default.Key,
                    CategoryFilter.KeePassDatabase(database.id),
                    if (database.writeOperationAvailability().canOperate) StorageHealthyGreen else null,
                ))
            }
            params.mdbxDatabases.forEach { database ->
                add(DatabaseFilterChipItem(
                    "mdbx:${database.id}", database.name, Icons.Default.Storage,
                    CategoryFilter.MdbxDatabase(database.id),
                ))
            }
            params.bitwardenVaults.forEach { vault ->
                add(DatabaseFilterChipItem(
                    "bitwarden:${vault.id}", vault.displayLabel(vaultRemarks), Icons.Default.CloudSync,
                    CategoryFilter.BitwardenVault(vault.id),
                    if (vault.hasHealthyConnection()) StorageHealthyGreen else null,
                ))
            }
        }
    }
    val isSelected: (CategoryFilter) -> Boolean = { filter ->
            when (filter) {
                CategoryFilter.All -> params.currentFilter is CategoryFilter.All
                CategoryFilter.Local -> params.currentFilter.isMonicaDatabaseFilter()
                is CategoryFilter.KeePassDatabase -> params.currentFilter.isKeePassDatabaseFilter(filter.databaseId)
                is CategoryFilter.MdbxDatabase -> params.currentFilter.isMdbxDatabaseFilter(filter.databaseId)
                is CategoryFilter.BitwardenVault -> params.currentFilter.isBitwardenVaultFilter(filter.vaultId)
                else -> false
            }
    }
    return items to isSelected
}

private val StorageHealthyGreen = Color(0xFF22C55E)

private fun BitwardenVault.hasHealthyConnection(): Boolean =
    isConnected && !encryptedRefreshToken.isNullOrBlank()
