package takagi.ru.monica.lansync

import android.net.IpPrefix
import android.net.RouteInfo
import java.net.InetAddress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, manifest = Config.NONE)
class LocalServerRoutesTest {
    // RouteInfo constructors are hidden in the public SDK. Use the framework implementation in Robolectric.
    private fun route(prefix: String, bits: Int, gateway: String? = null, type: Int = RouteInfo.RTN_UNICAST): RouteInfo =
        RouteInfo::class.java.getConstructor(
            IpPrefix::class.java, InetAddress::class.java, String::class.java, Int::class.javaPrimitiveType
        ).newInstance(IpPrefix(InetAddress.getByName(prefix), bits), gateway?.let(InetAddress::getByName), "wlan0", type)

    @Test fun globalIpv6UsesTheMostSpecificRouteAndItsActualPrefixLength() {
        val local = InetAddress.getByName("2001:db8:1234:abcd::42")
        val adjacent = InetAddress.getByName("2001:db8:1234:abce::42")
        val lan = route("2001:db8:1234:abcd::", 64)
        val fallback = route("::", 0, "fe80::1")
        assertTrue(isOnLink(local, listOf(fallback, lan)))
        assertFalse(isOnLink(adjacent, listOf(lan, fallback)))
        assertTrue(isOnLink(adjacent, listOf(route("2001:db8:1234:ab00::", 56))))
        assertFalse(isOnLink(local, listOf(lan, route("2001:db8:1234:abcd::", 80, "fe80::1"))))
        assertFalse(isOnLink(local, listOf(route("2001:db8:1234:abcd::", 80, type = RouteInfo.RTN_UNREACHABLE), lan)))
        assertFalse(isOnLink(local, listOf(route("::", 0))))
        assertFalse(isOnLink(local, emptyList()))
    }

    @Test fun nonServerAddressesAndOtherFamiliesAreExcluded() {
        val routes = listOf(route("192.0.2.0", 24), route("127.0.0.0", 8), route("ff00::", 8), route("::", 64))
        assertTrue(isOnLink(InetAddress.getByName("192.0.2.8"), routes))
        for (address in listOf("127.0.0.1", "::1", "::", "ff02::1", "192.0.3.1", "2001:db8::1")) {
            assertFalse(address, isOnLink(InetAddress.getByName(address), routes))
        }
    }
}
