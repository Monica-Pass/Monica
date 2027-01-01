package takagi.ru.monica.lansync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.WebDavHelper

/** Lives inside the existing encrypted device settings, outside the sync payload. */
internal data class RtcSettings(
    val enabled: Boolean = false,
    val mode: String = "manual",
    val endpoint: String = "",
    val username: String = "",
    val password: String = "",
    val stun: String = "",
    val turn: String = "",
    val turnUser: String = "",
    val turnPassword: String = "",
    val relayOnly: Boolean = false,
    val poll: Int = 5,
    val wifiOnly: Boolean = false,
    val useBackup: Boolean = false
) {
    override fun toString() = "RtcSettings(enabled=$enabled, mode=$mode)"

    fun networkAllowed(context: Context): Boolean {
        if (!wifiOnly) return true
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !network.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    // Probe only the draft ICE configuration, never the signaling login or a vault.
    suspend fun testIce(context: Context): String? = withContext(Dispatchers.IO) {
        fun allowed() = SessionManager.isUnlocked.value && DeviceSyncService.isAppVisible && networkAllowed(context)
        if (!allowed()) return@withContext "rtc_wifi"
        val ice = copy(mode = "manual", endpoint = "", username = "", password = "", stun = stun.trim(), turn = turn.trim())
        val handle = RustLanSync.request(JSONObject().put("operation", "rtc_test_ice").put("rtc", ice.json())).getLong("handle")
        fun control(operation: String) = RustLanSync.request(JSONObject().put("operation", operation).put("handle", handle))
        try {
            var progress = control("progress")
            while (progress.getString("phase") == "rtc_connecting") {
                delay(150)
                if (!allowed()) return@withContext "rtc_wifi"
                progress = control("progress")
            }
            if (progress.getString("phase") == "completed") null else progress.optString("error", "failed")
        } finally {
            withContext(NonCancellable) {
                control("cancel")
                while (control("progress").getString("phase") == "rtc_connecting") delay(100)
                control("release")
            }
        }
    }

    // Resolve the app's current backup login on the coordinator's IO dispatcher.
    // Never copy backup credentials into editable settings or persist a second copy.
    fun transport(context: Context): JSONObject {
        if (mode != "dav" || !useBackup) return json()
        val helper = WebDavHelper(context)
        val backup = helper.getCurrentConfig() ?: throw LanSyncException("rtc_config")
        return json().put("endpoint", backup.serverUrl).put("username", backup.username)
            .put("password", helper.getCurrentPasswordForEdit())
    }

    fun json(): JSONObject = JSONObject().put("mode", mode).put("endpoint", endpoint)
        .put("username", username).put("password", password).put("stun", stun)
        .put("turn", turn).put("turn_user", turnUser).put("turn_password", turnPassword)
        .put("relay_only", relayOnly).put("poll", poll)

    companion object {
        fun from(value: JSONObject?): RtcSettings = value?.let {
            RtcSettings(it.optBoolean("enabled"), it.getString("mode"), it.optString("endpoint"),
                it.optString("username"), it.optString("password"), it.optString("stun"),
                it.optString("turn"), it.optString("turn_user"), it.optString("turn_password"),
                it.optBoolean("relay_only"), it.optInt("poll", 5), it.optBoolean("wifi_only"), it.optBoolean("use_backup"))
        } ?: RtcSettings()
    }
}
