package takagi.ru.monica.autofill_ng

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.security.SecurityManager

internal suspend fun loadAutofillSaveCandidates(
    database: PasswordDatabase,
    repository: PasswordRepository,
    security: SecurityManager,
    nativeSource: AutofillPasswordSource,
    username: String,
    packageName: String,
    website: String,
    localSourceName: String,
    credentialLabel: (Int) -> String,
    isAuthorized: () -> Boolean,
): AutofillSaveCandidateScan = scanAutofillSaveCandidates(isAuthorized) {
    withContext(Dispatchers.IO) {
        val keepassNames = database.localKeePassDatabaseDao().getAllDatabases().first().associate { it.id to it.name }
        val mdbxNames = database.localMdbxDatabaseDao().getAllDatabasesSnapshot().associate { it.id to it.name }
        val native = nativeSource.load(AutofillScope.Mdbx())
        val unavailable = nativeSource.unavailableMdbxDatabaseIds.sorted().map { mdbxNames[it] ?: "MDBX" }
        val rows = repository.getAutofillSaveMatchEntries() + native
        val matches = rows.sortedBy { it.id }.mapNotNull { entry ->
            if (!AutofillSaveMatchPolicy.matchesTarget(entry, packageName, website)) return@mapNotNull null
            val account = if (AutofillPasswordSource.isNative(entry)) entry.username
                else AutofillSecretResolver.decryptPasswordOrNull(security, entry.username)
            if (!AutofillSaveMatchPolicy.matches(entry, account, username, packageName, website)) return@mapNotNull null
            AutofillSaveCandidate(entry.id, entry.title, account.orEmpty(), when {
                entry.bitwardenVaultId != null -> "Bitwarden"
                entry.keepassDatabaseId != null -> (keepassNames[entry.keepassDatabaseId] ?: "KeePass") + entry.keepassGroupPath?.let { " · $it" }.orEmpty()
                entry.mdbxDatabaseId != null -> mdbxNames[entry.mdbxDatabaseId] ?: "MDBX"
                else -> localSourceName
            })
        }
        val duplicates = matches.groupBy { Triple(it.title, it.account, it.source) }.values.filter { it.size > 1 }
            .flatMap { group -> group.mapIndexed { index, item -> item.id to index + 1 } }.toMap()
        AutofillSaveCandidateScan(
            candidates = matches.map { item -> duplicates[item.id]?.let { number ->
                item.copy(source = "${item.source} · ${credentialLabel(number)}")
            } ?: item },
            nativeEntries = native.associateBy { it.id },
            unavailableSources = unavailable,
        )
    }
}
