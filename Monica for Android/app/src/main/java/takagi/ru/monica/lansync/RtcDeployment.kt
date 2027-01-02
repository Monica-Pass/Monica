package takagi.ru.monica.lansync

import java.net.URI

/** Read data only. Never interpret pasted terminal output as shell commands. */
internal fun parseRtcDeployment(text: String, current: RtcSettings): RtcSettings? {
    if (text.length !in 1..32768) return null
    val values = mutableMapOf<String, String>()
    for (raw in text.lineSequence()) {
        val line = raw.trim().removePrefix("\uFEFF").removePrefix("export ").trimStart()
        if ('=' !in line) continue
        val key = when (val name = line.substringBefore('=').trim()) {
            "RTC_ENDPOINT", "RTC_DOMAIN", "RTC_TOKEN", "STUN", "TURN", "TURN_USER", "TURN_PASSWORD" -> name
            "TURN_PASS" -> "TURN_PASSWORD"
            "TURN_USERNAME" -> "TURN_USER"
            else -> continue
        }
        val value = line.substringAfter('=').trim().removeSurrounding("\"").removeSurrounding("'")
        if (values.put(key, value) != null || value.any { it.isISOControl() }) return null
    }
    val domain = values["RTC_DOMAIN"]
    val endpoint = values["RTC_ENDPOINT"] ?: domain?.let { "wss://$it/rtc" } ?: return null
    val url = runCatching { URI(endpoint) }.getOrNull() ?: return null
    if (url.scheme != "wss" || url.host == null || url.userInfo != null || url.query != null ||
        url.fragment != null || endpoint.length > 2048 || url.port !in -1..65535 ||
        (domain != null && !domain.equals(url.authority, ignoreCase = true))) return null
    val token = values["RTC_TOKEN"] ?: return null
    if (token.isBlank() || token.length > 2048 || token.any { it.isWhitespace() }) return null
    val stun = values["STUN"].orEmpty()
    val turn = values["TURN"].orEmpty()
    val user = values["TURN_USER"].orEmpty()
    val password = values["TURN_PASSWORD"].orEmpty()
    if (stun.isNotEmpty() && !stun.startsWith("stun:")) return null
    if (turn.isEmpty()) {
        if (user.isNotEmpty() || password.isNotEmpty()) return null
    } else if (!turn.startsWith("turn:") || user.isBlank() || password.isBlank()) return null

    // Credentials always travel with their endpoint, never with a prior draft's server.
    return current.copy(mode = "ws", useBackup = false, davSource = "", endpoint = endpoint, username = "", password = token,
        stun = stun, turn = turn, turnUser = user, turnPassword = password, relayOnly = false)
}
