package takagi.ru.monica.security

import android.content.Context
import android.content.SharedPreferences
import java.net.UnknownServiceException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import takagi.ru.monica.bitwarden.api.BitwardenHostTrustManager
import takagi.ru.monica.data.KeePassDatabaseSourceType
import takagi.ru.monica.data.MdbxSourceType
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.utils.WebDavHelper

/** Connection exceptions apply to WebDAV and native self-hosted account traffic only. */
internal object ServerTransport {
    // Reuse F-Droid's existing explicit HTTP decision, including an explicit opt-out.
    private const val HTTP = "allow_insecure_http"
    private const val SELF_SIGNED = "allow_self_signed_https"
    private val migration = Mutex()
    private val revision = MutableStateFlow(0L)
    val changes = revision.asStateFlow()
    @Volatile private var application: Context? = null

    fun attach(context: Context) {
        application = context.applicationContext
    }

    private fun preferences(context: Context) = context.getSharedPreferences("webdav_config", Context.MODE_PRIVATE)

    fun httpAllowed(context: Context): Boolean = preferences(application ?: context).getBoolean(HTTP, false)
    val selfSignedAllowed: Boolean get() = application?.let { preferences(it).getBoolean(SELF_SIGNED, false) } == true

    @Synchronized
    private fun write(prefs: SharedPreferences, key: String, enabled: Boolean) {
        prefs.edit().putBoolean(key, enabled).apply()
        revision.value++
    }

    fun setHttp(context: Context, enabled: Boolean) = write(preferences(context), HTTP, enabled)
    fun setSelfSigned(context: Context, enabled: Boolean) = write(preferences(context), SELF_SIGNED, enabled)

    /** A newly installed app must never infer consent from a later import or failed login. */
    fun firstInstall(context: Context) {
        val prefs = preferences(context)
        // Very old builds can predate the update marker. Preserve their migration path.
        if (!prefs.contains(HTTP) && !context.getDatabasePath("password_database").exists() && prefs.all.isEmpty()) {
            setHttp(context, false)
        }
    }

    suspend fun migrate(context: Context) {
        val prefs = preferences(context)
        if (prefs.contains(HTTP) || !SecureStorageStartup.readyForMaintenance) return
        migration.withLock {
            if (prefs.contains(HTTP)) return
            val enabled = try {
                withContext(Dispatchers.IO) { hasSavedHttpServer(context) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A temporarily unavailable store is not a decision. Retry on next use.
                return
            }
            synchronized(this) {
                if (!prefs.contains(HTTP)) write(prefs, HTTP, enabled)
            }
        }
    }

    private suspend fun hasSavedHttpServer(context: Context): Boolean {
        fun http(raw: String?): Boolean = raw?.trim()?.toHttpUrlOrNull()?.isHttps == false
        if (http(WebDavHelper.savedServerAddress(context))) return true
        val db = PasswordDatabase.getDatabase(context)
        if (db.bitwardenVaultDao().getAllVaults().any { vault ->
                listOf(vault.serverUrl, vault.identityUrl, vault.apiUrl, vault.notificationsUrl).any { raw ->
                    val url = raw?.toHttpUrlOrNull()
                    url != null && !url.isHttps && !BitwardenHostTrustManager.isOfficialHost(url.host)
                }
            }) return true
        val keepassIds = db.localKeePassDatabaseDao().getRemoteDatabases().first()
            .filter { it.sourceType == KeePassDatabaseSourceType.REMOTE_WEBDAV }.mapNotNull { it.sourceId }.toSet()
        if (keepassIds.isNotEmpty() && db.keepassRemoteSourceDao().getAllSourcesSync().any {
                it.id in keepassIds && http(it.baseUrl)
            }) return true
        val mdbxIds = db.localMdbxDatabaseDao().getAllDatabasesSnapshot()
            .filter { it.sourceTypeEnum == MdbxSourceType.REMOTE_WEBDAV }.mapNotNull { it.sourceId }.toSet()
        return mdbxIds.isNotEmpty() && db.mdbxRemoteSourceDao().getAllSources().first().any {
            it.id in mdbxIds && http(it.baseUrl)
        }
    }

    suspend fun webDavApproval(raw: String): ServerApproval? {
        val url = raw.trim().toHttpUrlOrNull() ?: return null
        if (url.isHttps) return null
        val context = application ?: return null
        migrate(context)
        return if (httpAllowed(context)) null else ServerApproval.http(url)
    }

    /** Called on OkHttp threads, including workers that run before the first foreground screen. */
    fun checkHttp(url: HttpUrl, bitwarden: Boolean = false) {
        if (url.isHttps) return
        val context = application
        if (context != null && !(bitwarden && BitwardenHostTrustManager.isOfficialHost(url.host))) {
            if (!preferences(context).contains(HTTP)) runBlocking { migrate(context) }
            if (httpAllowed(context)) return
        }
        throw UnknownServiceException("Cleartext traffic not permitted")
    }
}
