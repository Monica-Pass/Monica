package takagi.ru.monica.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.first
import kotlinx.serialization.decodeFromString
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager

private val Context.passwordHistoryDataStore: DataStore<Preferences> by preferencesDataStore(name = "password_history")

/**
 * 密码生成历史管理器
 * 使用 DataStore 存储密码生成历史记录
 */
class PasswordHistoryManager(context: Context) {

    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    // PasswordViewModel creates this manager during the initial password screen.
    // Android Keystore is only needed once history is actually decoded/encoded,
    // so keep SecurityManager out of the cold-start constructor path.
    private val securityManager: SecurityManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SecurityManager(appContext)
    }

    companion object {
        private val HISTORY_KEY = stringPreferencesKey("password_generation_history")
    }

    val historyFlow: Flow<List<PasswordGenerationHistory>> = appContext.passwordHistoryDataStore.data
        .onStart { migrateLegacyHistoryIfNeeded() }
        .map { preferences ->
            decodeHistoryPayload(preferences[HISTORY_KEY])
        }
        .flowOn(Dispatchers.IO)

    suspend fun addHistory(
        password: String,
        packageName: String = "",
        domain: String = "",
        username: String = "",
        type: String = "AUTOFILL"
    ) = withContext(Dispatchers.IO) {
        if (password.isBlank()) return@withContext
        appContext.passwordHistoryDataStore.edit { preferences ->
            // Never replace an unreadable history with an apparently empty one.
            val currentHistory = decodeHistoryPayloadOrThrow(preferences[HISTORY_KEY])
            val latest = currentHistory.firstOrNull()
            if (latest?.password == password && latest.type == type &&
                latest.packageName == packageName && latest.domain == domain && latest.username == username) {
                return@edit
            }
            val newRecord = PasswordGenerationHistory(
                password = password,
                timestamp = maxOf(System.currentTimeMillis(), (currentHistory.maxOfOrNull { it.timestamp } ?: 0L) + 1L),
                packageName = packageName,
                domain = domain,
                username = username,
                type = type,
                id = java.util.UUID.randomUUID().toString(),
                usage = if (type == "AUTOFILL") "USED" else "COPIED"
            )
            val updatedHistory = GeneratorHistoryRecords.retain(listOf(newRecord) + currentHistory)
            preferences[HISTORY_KEY] = encodeHistoryPayload(updatedHistory)
        }
    }

    /** One ID per generated result; copying that result promotes it without adding another row. */
    suspend fun recordGeneration(id: String, password: String, domain: String, type: String,
        usage: String = "GENERATED",
        expectedGeneration: Long = SessionManager.lockGeneration.value) = withContext(Dispatchers.IO) {
        require(id.isNotBlank() && type in setOf("SYMBOL", "PASSWORD", "PASSPHRASE", "PIN"))
        require(usage in setOf("GENERATED", "COPIED", "USED"))
        if (password.isEmpty()) return@withContext
        val generation = expectedGeneration
        check(SessionManager.isUnlocked.value) { "History session is locked" }
        appContext.passwordHistoryDataStore.edit { preferences ->
            val current = decodeHistoryPayloadOrThrow(preferences[HISTORY_KEY])
            val matches = current.filter { it.id == id }
            require(matches.size <= 1) { "History identity is ambiguous" }
            val existing = matches.singleOrNull()
            val updated = if (existing != null) {
                require(existing.password == password && existing.type == type) { "History identity changed" }
                promote(current, current.indexOf(existing), usage)
            } else {
                listOf(PasswordGenerationHistory(password,
                    maxOf(System.currentTimeMillis(), (current.maxOfOrNull { it.timestamp } ?: 0L) + 1L),
                    packageName = "generator", domain = domain, type = type, id = id, usage = usage)) + current
            }
            val encoded = encodeHistoryPayload(GeneratorHistoryRecords.retain(updated))
            check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation) { "History session changed" }
            preferences[HISTORY_KEY] = encoded
        }
    }

    suspend fun markHistoryUsage(record: PasswordGenerationHistory, usage: String,
        expectedGeneration: Long = SessionManager.lockGeneration.value) =
        updateUsage(usage, expectedGeneration) { GeneratorHistoryRecords.sameRecord(it, record) }

    suspend fun markHistoryUsage(id: String, usage: String,
        expectedGeneration: Long = SessionManager.lockGeneration.value) =
        updateUsage(usage, expectedGeneration) { id.isNotBlank() && it.id == id }

    private suspend fun updateUsage(usage: String,
        expectedGeneration: Long = SessionManager.lockGeneration.value,
        matches: (PasswordGenerationHistory) -> Boolean) = withContext(Dispatchers.IO) {
        require(usage in setOf("COPIED", "USED"))
        val generation = expectedGeneration
        check(SessionManager.isUnlocked.value) { "History session is locked" }
        appContext.passwordHistoryDataStore.edit { preferences ->
            val current = decodeHistoryPayloadOrThrow(preferences[HISTORY_KEY])
            val index = current.indexOfFirst(matches)
            if (index == -1) return@edit // Closing a menu or a late save cannot recreate a deleted row.
            val updated = promote(current, index, usage)
            val encoded = encodeHistoryPayload(GeneratorHistoryRecords.retain(updated))
            check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation) { "History session changed" }
            preferences[HISTORY_KEY] = encoded
        }
    }

    private fun promote(records: List<PasswordGenerationHistory>, index: Int, usage: String): List<PasswordGenerationHistory> {
        val original = records[index]
        val promoted = original.copy(usage = GeneratorHistoryRecords.promotedUsage(original.usage, usage))
        if (original == promoted) return records
        // An older generated result just copied/used must survive a full retained-history quota.
        return listOf(promoted) + records.filterIndexed { i, _ -> i != index }
    }

    suspend fun clearHistory() {
        appContext.passwordHistoryDataStore.edit { preferences ->
            preferences.remove(HISTORY_KEY)
        }
    }

    suspend fun exportHistoryJson(): String {
        // An unreadable history must not be exported as a successful empty history.
        // UI decoding remains tolerant; backups need an explicit failure to preserve old copies.
        val raw = appContext.passwordHistoryDataStore.data.first()[HISTORY_KEY]
        if (raw.isNullOrBlank()) return "[]"
        val plain = if (securityManager.looksLikeMonicaCiphertext(raw)) securityManager.decryptData(raw) else raw
        return json.encodeToString(json.decodeFromString<List<PasswordGenerationHistory>>(plain))
    }

    suspend fun importHistory(history: List<PasswordGenerationHistory>) {
        appContext.passwordHistoryDataStore.edit { preferences ->
            preferences[HISTORY_KEY] = encodeHistoryPayload(GeneratorHistoryRecords.retain(history))
        }
    }

    suspend fun deleteHistory(timestamp: Long) {
        appContext.passwordHistoryDataStore.edit { preferences ->
            val currentHistory = decodeHistoryPayloadOrThrow(preferences[HISTORY_KEY])
            val updatedHistory = currentHistory.filter { it.timestamp != timestamp }
            preferences[HISTORY_KEY] = encodeHistoryPayload(updatedHistory)
        }
    }

    suspend fun deleteHistory(record: PasswordGenerationHistory,
        expectedGeneration: Long = SessionManager.lockGeneration.value) = withContext(Dispatchers.IO) {
        check(SessionManager.isUnlocked.value) { "History session is locked" }
        appContext.passwordHistoryDataStore.edit { preferences ->
            val current = decodeHistoryPayloadOrThrow(preferences[HISTORY_KEY])
            val index = current.indexOfFirst { GeneratorHistoryRecords.sameRecord(it, record) }
            if (index >= 0) {
                val encoded = encodeHistoryPayload(current.filterIndexed { i, _ -> i != index })
                check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == expectedGeneration) { "History session changed" }
                preferences[HISTORY_KEY] = encoded
            }
        }
    }

    private suspend fun migrateLegacyHistoryIfNeeded() {
        appContext.passwordHistoryDataStore.edit { preferences ->
            val raw = preferences[HISTORY_KEY] ?: return@edit
            if (raw.isBlank() || raw.startsWith("MDK|")) {
                return@edit
            }
            val decoded = runCatching {
                val plain = if (securityManager.looksLikeMonicaCiphertext(raw)) securityManager.decryptData(raw) else raw
                json.decodeFromString<List<PasswordGenerationHistory>>(plain)
            }.getOrNull() ?: return@edit
            val encrypted = encodeHistoryPayload(decoded)
            check(json.decodeFromString<List<PasswordGenerationHistory>>(securityManager.decryptData(encrypted)) == decoded)
            preferences[HISTORY_KEY] = encrypted
        }
    }

    private fun decodeHistoryPayload(raw: String?): List<PasswordGenerationHistory> {
        return runCatching { decodeHistoryPayloadOrThrow(raw) }.getOrDefault(emptyList())
    }

    private fun decodeHistoryPayloadOrThrow(raw: String?): List<PasswordGenerationHistory> {
        if (raw.isNullOrBlank()) return emptyList()
        val historyJson = if (securityManager.looksLikeMonicaCiphertext(raw)) securityManager.decryptData(raw) else raw
        return json.decodeFromString<List<PasswordGenerationHistory>>(historyJson)
    }

    private fun encodeHistoryPayload(history: List<PasswordGenerationHistory>): String {
        return securityManager.encryptDataLegacyCompat(json.encodeToString(history))
    }
}
