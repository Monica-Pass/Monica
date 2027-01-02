package takagi.ru.monica.lansync

import org.junit.Assert.*
import org.junit.Test

class RtcDeploymentTest {
    private val original = RtcSettings(mode = "dav", useBackup = true, wifiOnly = true, poll = 26)
    private val server = "RTC_ENDPOINT=wss://rtc.example.org/rtc\nRTC_TOKEN=demo-only"

    @Test fun terminalOutputFillsAllFieldsWithoutSavingOrEnabling() {
        val pasted = """
            shell output
            export RTC_ENDPOINT = "wss://rtc.example.org/rtc"
            RTC_TOKEN='sample=with=padding'
            STUN=stun:stun.example.org:3478
            TURN=turn:turn.example.org:3478?transport=udp
            TURN_USER=demo
            TURN_PASSWORD=example=value
        """.trimIndent().replace("\n", "\r\n")
        val config = requireNotNull(parseRtcDeployment(pasted, original))
        assertEquals(original.copy(mode = "ws", useBackup = false, endpoint = "wss://rtc.example.org/rtc",
            password = "sample=with=padding", stun = "stun:stun.example.org:3478",
            turn = "turn:turn.example.org:3478?transport=udp", turnUser = "demo", turnPassword = "example=value"), config)
        assertFalse(config.toString().contains("sample"))
    }

    @Test fun composeEnvAndShortTurnPasswordKey() {
        val config = requireNotNull(parseRtcDeployment("RTC_DOMAIN=rtc.example.org\nRTC_TOKEN=demo-only", original))
        assertEquals("wss://rtc.example.org/rtc", config.endpoint)
        val relay = requireNotNull(parseRtcDeployment("$server\nTURN=turn:turn.example.org:3478\nTURN_USER=test\nTURN_PASS=demo", config))
        assertEquals("demo", relay.turnPassword)
        assertEquals(config, parseRtcDeployment(server, relay))
    }

    @Test fun rejectAmbiguousOrIncompleteInputAsAWhole() {
        for (bad in listOf("", "RTC_TOKEN=only", server.replace("wss:", "ws:"),
            server.replace("rtc.example", "admin@rtc.example"), "$server\nRTC_TOKEN=duplicate",
            "$server\nRTC_DOMAIN=different.example.org", "$server\nTURN=turn:turn.example.org:3478",
            "$server\nTURN_PASSWORD=orphan", "$server\nSTUN=https://example.org", "$server\n" + "x".repeat(32768))) {
            assertNull(parseRtcDeployment(bad, original))
        }
    }
}
