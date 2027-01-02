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
    val useBackup: Boolean = false,
    val davSource: String = ""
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

    val selectedDav: String get() = when {
        mode != "dav" -> ""
        useBackup -> RtcWebDav.BACKUP
        else -> davSource
    }

    fun selectDav(key: String) = copy(mode = "dav", useBackup = key == RtcWebDav.BACKUP,
        davSource = if (key == RtcWebDav.BACKUP) "" else key, endpoint = "", username = "", password = "")

    suspend fun transport(context: Context): JSONObject = if (selectedDav.isEmpty()) json()
        else RtcWebDav.resolve(context, selectedDav, json())

    fun storedJson(): JSONObject = json().put("enabled", enabled).put("wifi_only", wifiOnly)
        .put("use_backup", selectedDav == RtcWebDav.BACKUP)
        .put("dav_source", selectedDav.takeUnless { it == RtcWebDav.BACKUP }.orEmpty())

    fun json(): JSONObject = JSONObject().put("mode", mode)
        .put("endpoint", if (selectedDav.isEmpty()) endpoint else "")
        .put("username", if (selectedDav.isEmpty()) username else "")
        .put("password", if (selectedDav.isEmpty()) password else "").put("stun", stun)
        .put("turn", turn).put("turn_user", turnUser).put("turn_password", turnPassword)
        .put("relay_only", relayOnly).put("poll", poll)

    companion object {
        fun from(value: JSONObject?): RtcSettings = value?.let {
            RtcSettings(it.optBoolean("enabled"), it.getString("mode"), it.optString("endpoint"),
                it.optString("username"), it.optString("password"), it.optString("stun"),
                it.optString("turn"), it.optString("turn_user"), it.optString("turn_password"),
                it.optBoolean("relay_only"), it.optInt("poll", 5), it.optBoolean("wifi_only"), it.optBoolean("use_backup"),
                it.optString("dav_source")).let { config ->
                if (config.selectedDav.isEmpty()) config else config.selectDav(config.selectedDav)
            }
        } ?: RtcSettings()
    }
}
