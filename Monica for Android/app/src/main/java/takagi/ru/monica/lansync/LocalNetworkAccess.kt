package takagi.ru.monica.lansync

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal fun hasLocalNetworkAccess(context: Context): Boolean = Build.VERSION.SDK_INT < 37 ||
    context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

/** UI hint only. Never look up a server while the user is typing or infer permission from its name. */
internal fun isLocalServer(url: String?): Boolean {
    val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    val host = (if ("://" in raw) raw else "https://$raw").toHttpUrlOrNull()?.host?.trimEnd('.') ?: return false
    if (host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home.arpa")) return true
    // OkHttp validates and normalizes bracketed IPv6 literals, including mapped IPv4.
    if (':' in host) {
        val prefix = host.substringBefore(':').toIntOrNull(16) ?: return false
        return prefix in 0xfc00..0xfdff || prefix in 0xfe80..0xfebf
    }
    val ip = DeviceSyncLocalNetwork.parseLocal(host) ?: return false
    return !ip.isLoopbackAddress
}
