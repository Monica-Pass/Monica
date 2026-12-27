package takagi.ru.monica.lansync

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.RouteInfo
import android.os.Build
import androidx.annotation.RequiresApi
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Call
import okhttp3.EventListener
import okio.ByteString.Companion.encodeUtf8

/** Observe the actual connection without changing DNS, routing, authentication or retries. */
internal object LocalServerRoutes : EventListener() {
    private const val MAX_HINTS = 32
    private val hints = MutableStateFlow<Set<String>>(emptySet())
    val localHosts = hints.asStateFlow()
    @Volatile private var manager: ConnectivityManager? = null
    private var currentNetwork: Network? = null
    private var currentRoutes = emptyList<RouteInfo>()

    // Keep only bounded, process-local host fingerprints, never the full request URL.
    fun key(host: String) = host.trimEnd('.').encodeUtf8().sha256().hex()

    @Synchronized
    fun attach(context: Context) {
        if (Build.VERSION.SDK_INT < 37 || manager != null) return
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return
        try {
            connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = resetIfChanged(network, null)
                override fun onLost(network: Network) = resetIfChanged(null, null)
                override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) =
                    resetIfChanged(network, linkProperties.routes)
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    if (!networkCapabilities.isLanTransport()) resetIfChanged(null, null)
                }
            })
            manager = connectivity
        } catch (_: RuntimeException) {
            // Hints are optional when Android cannot supply network changes.
        }
    }

    @Synchronized
    private fun resetIfChanged(network: Network?, routes: List<RouteInfo>?) {
        if (network != currentNetwork || (routes != null && routes != currentRoutes)) {
            currentNetwork = network
            currentRoutes = routes.orEmpty()
            hints.value = emptySet()
        }
    }

    private fun NetworkCapabilities.isLanTransport() = !hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
        (hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))

    override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
        val connectivity = manager ?: return
        if (Build.VERSION.SDK_INT < 37 || proxy.type() != Proxy.Type.DIRECT) return
        val address = inetSocketAddress.address ?: return
        try {
            val network = connectivity.activeNetwork ?: return
            if (connectivity.getNetworkCapabilities(network)?.isLanTransport() != true) return
            val routes = connectivity.getLinkProperties(network)?.routes ?: return
            val host = key(call.request().url.host)
            val local = isOnLink(address, routes)
            synchronized(this) {
                if (network != connectivity.activeNetwork) return
                resetIfChanged(network, routes)
                val previous = hints.value - host
                hints.value = when {
                    !local -> previous
                    previous.size >= MAX_HINTS -> previous.drop(1).toSet() + host
                    else -> previous + host
                }
            }
        } catch (_: RuntimeException) {
            // Losing the network during observation must not change the request outcome.
        }
    }
}

@RequiresApi(33)
internal fun isOnLink(address: InetAddress, routes: List<RouteInfo>): Boolean {
    if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isMulticastAddress) return false
    // A more specific gateway or unreachable route overrides a broad direct prefix.
    val best = routes.filter { it.matches(address) }.maxByOrNull { it.destination.prefixLength } ?: return false
    return best.destination.prefixLength > 0 && best.type == RouteInfo.RTN_UNICAST && !best.hasGateway()
}
