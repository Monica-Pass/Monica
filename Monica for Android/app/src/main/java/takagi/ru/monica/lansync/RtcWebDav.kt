package takagi.ru.monica.lansync

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import takagi.ru.monica.data.*
import takagi.ru.monica.security.LocalCipherEnvelope
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.WebDavHelper

/** Only this projection reaches Compose. No file path, vault password or WebDAV login. */
internal data class RtcDavChoice(val key: String, val label: String, val host: String)

internal object RtcWebDav {
    const val BACKUP = "backup"

    private fun host(endpoint: String?): String? {
        val url = endpoint?.toHttpUrlOrNull() ?: return null
        if (!url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty() ||
            url.query != null || url.fragment != null || endpoint.length > 2048) return null
        return if (url.port == 443) url.host else url.host + ":" + url.port
    }

    // IDs belong to different tables. A recreated source must not inherit an old selection.
    private class Connection(val choice: RtcDavChoice, val endpoint: String, val user: String, val password: String)

    private suspend fun sources(db: PasswordDatabase, kind: String? = null): List<Connection> = db.withTransaction {
        val result = mutableListOf<Connection>()
        fun add(type: String, id: Long, created: Long, name: String, url: String?, user: String?, password: String?) {
            val server = host(url) ?: return
            if (user == null || password == null || url == null) return
            val key = type + ":" + id + ":" + created
            result += Connection(RtcDavChoice(key, type + " · " + name, server), url, user, password)
        }
        if (kind == null || kind == "KDBX") {
            db.localKeePassDatabaseDao().getAllDatabasesSync().forEach { database ->
                if (database.sourceType != KeePassDatabaseSourceType.REMOTE_WEBDAV) return@forEach
                val source = db.keepassRemoteSourceDao().getSourceById(database.sourceId ?: return@forEach) ?: return@forEach
                if (source.providerType != KeePassRemoteProviderType.WEBDAV) return@forEach
                add("KDBX", source.id, source.createdAt, database.name, source.baseUrl, source.usernameEncrypted, source.passwordEncrypted)
            }
        }
        if (kind == null || kind == "MDBX") {
            db.localMdbxDatabaseDao().getAllDatabasesSnapshot().forEach { database ->
                if (database.sourceType != MdbxSourceType.REMOTE_WEBDAV.name) return@forEach
                val source = db.mdbxRemoteSourceDao().getSourceById(database.sourceId ?: return@forEach) ?: return@forEach
                add("MDBX", source.id, source.createdAt, database.name, source.baseUrl, source.usernameEncrypted, source.passwordEncrypted)
            }
        }
        result.distinctBy { it.choice.key }
    }

    suspend fun choices(context: Context): List<RtcDavChoice> {
        val generation = SessionManager.lockGeneration.value
        if (!SessionManager.isUnlocked.value) return emptyList()
        val result = mutableListOf<RtcDavChoice>()
        try {
            host(WebDavHelper.savedServerAddress(context))?.let { result += RtcDavChoice(BACKUP, "", it) }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Backup not available. */ }
        try {
            result += sources(PasswordDatabase.getDatabase(context)).map { it.choice }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Manual setup remains available. */ }
        return if (current(generation)) result else emptyList()
    }

    private fun current(generation: Long) = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation

    suspend fun resolve(context: Context, key: String, config: JSONObject): JSONObject {
        val generation = SessionManager.lockGeneration.value
        try {
            check(current(generation))
            if (key == BACKUP) {
                val helper = WebDavHelper(context)
                val backup = requireNotNull(helper.getCurrentConfig())
                requireNotNull(host(backup.serverUrl))
                config.put("endpoint", backup.serverUrl).put("username", backup.username)
                    .put("password", helper.getCurrentPasswordForEdit())
            } else {
                val source = sources(PasswordDatabase.getDatabase(context), key.substringBefore(':'))
                    .single { it.choice.key == key }
                check(current(generation))
                val security = SecurityManager(context)
                fun read(value: String): String {
                    require(LocalCipherEnvelope.format(value) != null)
                    return security.decryptData(value)
                }
                config.put("endpoint", source.endpoint).put("username", read(source.user)).put("password", read(source.password))
            }
            check(current(generation))
            return config
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { throw LanSyncException("rtc_config") }
    }
}
