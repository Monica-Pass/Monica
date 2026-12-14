package takagi.ru.monica.lansync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkAccessTest {
    @Test fun localAddressHintsUseOnlyTheParsedHost() {
        listOf("192.168.1.50:8080/dav", "https://172.16.0.1", "http://172.31.255.255",
            "https://10.0.0.2", "https://169.254.1.1", "https://[fd00::42]", "http://[fe80::1]:80",
            "https://nas.LOCAL./dav", "https://vault.lan", "nas.home.arpa").forEach {
            assertTrue(it, isLocalServer(it))
        }
    }

    @Test fun publicServersMalformedInputAndLoopbackDoNotSuggestNearbyPermission() {
        listOf(null, "", "https://", "https://vault.bitwarden.eu", "https://dav.jianguoyun.com/dav/",
            "https://nas.local@example.org/192.168.1.1", "https://example.org/nas.local", "https://nas.local.example.org",
            "https://172.32.0.1", "https://192.168.1.999", "https://[2001:db8::1]", "https://localhost",
            "https://127.0.0.1:3443", "https://[::1]").forEach { assertFalse(it, isLocalServer(it)) }
    }
}
