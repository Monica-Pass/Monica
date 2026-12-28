package takagi.ru.monica.ui.password

import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.data.isUsable
import takagi.ru.monica.data.model.PasswordTags
import takagi.ru.monica.data.passwordProjectKey
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.viewmodel.PasswordViewModel

internal val LocalPasswordTags = compositionLocalOf { emptyMap<Long, List<String>>() }

internal class PasswordTagMenu(options: Sequence<String>, val selection: MutableState<Set<String>>) {
    val tags = (options + selection.value.asSequence()).distinct().sortedWith(String.CASE_INSENSITIVE_ORDER).toList()

    @Composable
    fun Render() {
        PasswordTagFilterSection(tags, selection.value) { selection.value = it }
    }
}

internal data class PasswordTagFilter(
    val byId: Map<Long, List<String>>,
    val selection: MutableState<Set<String>>,
)

@Composable
internal fun rememberPasswordTagFilter(
    model: PasswordViewModel,
    entries: List<PasswordEntry>,
    read: KeePassListRead,
    databases: List<LocalMdbxDatabase>,
    vaults: List<BitwardenVault>,
    repository: BitwardenRepository,
    mdbxId: Long?,
    bitwardenId: Long?,
    enabled: Boolean,
): PasswordTagFilter {
    val active = enabled && read.visible && !read.locked
    val dataGeneration by SecurityManager.dataReadGeneration.collectAsState()
    val sessions = vaults.map { vault ->
        val generation by repository.getVaultSessionGenerationFlow(vault.id).collectAsState()
        Triple(vault.id, generation, !vault.isLocked && repository.isVaultUnlocked(vault.id))
    }
    val usable = remember(databases) { databases.filter { it.isUsable }.mapTo(hashSetOf()) { it.id } }
    // Drop the selection and any late query results together on authorization changes.
    return key(active, read.generation, dataGeneration, read.versions, sessions, usable, read.databaseId, mdbxId, bitwardenId) {
        val selection = remember { mutableStateOf(emptySet<String>()) }
        val tags = when {
            !active -> emptyMap()
            read.databaseId != null -> read.snapshot?.tagsById.orEmpty()
            else -> {
                val fields by model.passwordTagFields.collectAsState(initial = emptyList())
                val revisions by KeePassKdbxService.nativeIconVersions.collectAsState()
                val unlocked = remember(sessions) { sessions.filter { it.third }.mapTo(hashSetOf()) { it.first } }
                val index by produceState(emptyMap<Long, List<String>>(), entries, fields, revisions) {
                    value = withContext(Dispatchers.Default) {
                        val rows = fields.groupBy { it.entryId }
                        passwordProjectTags(entries, usable, unlocked) { id ->
                            rows[id]?.let(PasswordTags::read).orEmpty()
                        }
                    }
                }
                index
            }
        }
        PasswordTagFilter(tags, selection)
    }
}

/** Shared content is stored on the owner of an explicit multi-account project. */
internal fun passwordProjectTags(
    entries: List<PasswordEntry>,
    usableDatabases: Set<Long>,
    unlockedVaults: Set<Long>,
    readTags: (Long) -> List<String>,
): Map<Long, List<String>> {
    val projects = mutableMapOf<String, MutableSet<String>>()
    for (entry in entries) {
        if (entry.bitwardenVaultId != null && entry.bitwardenVaultId !in unlockedVaults) continue
        if (entry.mdbxDatabaseId != null && entry.mdbxDatabaseId !in usableDatabases) continue
        val tags = if (entry.keepassDatabaseId != null) {
            KeePassKdbxService.cachedNativeTags(entry.keepassDatabaseId, entry.keepassEntryUuid, null)
        } else readTags(entry.id)
        if (tags.isNotEmpty()) projects.getOrPut(entry.passwordProjectKey()) { linkedSetOf() }.addAll(tags)
    }
    if (projects.isEmpty()) return emptyMap()
    return buildMap {
        for (entry in entries) {
            projects[entry.passwordProjectKey()]?.let { put(entry.id, it.toList()) }
        }
    }
}
