package takagi.ru.monica.autofill_ng

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.isUsable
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
    onProgress: suspend (AutofillSaveCandidateScan) -> Unit = {},
    scopes: Set<AutofillScope> = setOf(AutofillScope.All),
): AutofillSaveCandidateScan = scanAutofillSaveCandidates(isAuthorized) {
    // The matching policy cannot suggest an update for these requests. Do not open vaults.
    if (!AutofillSaveMatchPolicy.canMatch(username, packageName, website)) {
        return@scanAutofillSaveCandidates AutofillSaveCandidateScan()
    }
    withContext(Dispatchers.IO) {
        var latest = AutofillSaveCandidateScan(loading = true)
        suspend fun publish(scan: AutofillSaveCandidateScan) {
            coroutineContext.ensureActive()
            if (!isAuthorized()) throw CancellationException("Autofill save request revoked")
            latest = scan
            onProgress(scan)
        }
        try {
            val keepassNames = database.localKeePassDatabaseDao().getAllDatabases().first()
                .filter { scopes.includesKeePass(it.id) }.associate { it.id to it.name }
            val mdbxNames = database.localMdbxDatabaseDao().getAllDatabasesSnapshot().filter { it.isUsable && scopes.includesMdbx(it.id) }
                .associate { it.id to it.name }
            val requestedMdbx = scopes.filterIsInstance<AutofillScope.Mdbx>().mapNotNull { it.databaseId }
            val missingSource = requestedMdbx.any { it !in mdbxNames } ||
                scopes.filterIsInstance<AutofillScope.KeePass>().mapNotNull { it.databaseId }.any { it !in keepassNames } ||
                scopes.filterIsInstance<AutofillScope.Bitwarden>().mapNotNull { it.vaultId }.let { ids ->
                    ids.isNotEmpty() && ids.any { id -> database.bitwardenVaultDao().getVaultById(id) == null }
                }
            val targetMatches = AutofillSaveMatchPolicy.targetMatcher(packageName, website)
            val matches = mutableListOf<AutofillSaveCandidate>()
            val nativeEntries = linkedMapOf<Long, PasswordEntry>()
            fun addMatches(rows: List<PasswordEntry>) {
                rows.forEach { entry ->
                    if (!targetMatches(entry)) return@forEach
                    val account = if (AutofillPasswordSource.isNative(entry)) entry.username
                        else AutofillSecretResolver.decryptPasswordOrNull(security, entry.username)
                    if (!AutofillSaveMatchPolicy.matchesAccount(entry, account, username)) return@forEach
                    matches += AutofillSaveCandidate(entry.id, entry.title, account.orEmpty(), when {
                        entry.bitwardenVaultId != null -> "Bitwarden"
                        entry.keepassDatabaseId != null -> (keepassNames[entry.keepassDatabaseId] ?: "KeePass") + entry.keepassGroupPath?.let { " · $it" }.orEmpty()
                        entry.mdbxDatabaseId != null -> mdbxNames[entry.mdbxDatabaseId] ?: "MDBX"
                        else -> localSourceName
                    })
                    if (AutofillPasswordSource.isMdbx(entry)) nativeEntries[entry.id] = entry
                }
            }
            fun snapshot(checked: Int): AutofillSaveCandidateScan {
                val duplicates = matches.groupBy { Triple(it.title, it.account, it.source) }.values.filter { it.size > 1 }
                    .flatMap { group -> group.mapIndexed { index, item -> item.id to index + 1 } }.toMap()
                return AutofillSaveCandidateScan(
                    failed = missingSource || scopes.isEmpty(),
                    candidates = matches.map { item -> duplicates[item.id]?.let { number ->
                        item.copy(source = "${item.source} · ${credentialLabel(number)}")
                    } ?: item },
                    nativeEntries = nativeEntries.toMap(),
                    unavailableSources = nativeSource.unavailableMdbxDatabaseIds.sorted().map { mdbxNames[it] ?: "MDBX" },
                    loading = checked < mdbxNames.size + 1,
                    checkedSources = checked,
                    totalSources = mdbxNames.size + 1,
                )
            }
            // Room includes the local Bitwarden mirrors; no network or unrelated native KDF first.
            addMatches(repository.getAutofillSaveMatchEntries(scopes,
                packageName.takeIf { website.isBlank() }, website.isNotBlank()))
            publish(snapshot(1))
            mdbxNames.keys.forEachIndexed { index, id ->
                coroutineContext.ensureActive()
                if (!isAuthorized()) throw CancellationException("Autofill save request revoked")
                addMatches(nativeSource.loadSaveMdbxDatabase(id))
                publish(snapshot(index + 2))
            }
            latest
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A later vault failure must not erase already usable results.
            latest.copy(loading = false, failed = true)
        }
    }
}
