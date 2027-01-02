package takagi.ru.monica.autofill_ng

import java.security.MessageDigest
import takagi.ru.monica.data.PasswordEntry

/** Only permutes already matched rows. No URL, username or credential value is stored here. */
internal object AccountOrder {
    private const val LIFETIME = 90L * 24 * 60 * 60 * 1000
    private const val LIMIT = 256
    private data class Use(val target: String, val id: Long, val time: Long, val count: Int, val preferred: Boolean)

    fun target(app: String?, domain: String?, scheme: String?): String? {
        val key = if (!domain.isNullOrBlank()) {
            val protocol = scheme?.lowercase()?.takeIf { it == "http" || it == "https" } ?: return null
            val url = AutofillHostPolicy.address(protocol + "://" + domain) ?: return null
            "web:" + url.scheme + ":" + url.host + ":" + url.port
        } else "app:" + (app?.trim()?.takeIf { it.isNotEmpty() && !AutofillRequestContextPolicy.isKnownBrowser(it) } ?: return null)
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(key.toByteArray()))
    }

    private fun read(raw: String, now: Long) = raw.lineSequence().take(LIMIT).mapNotNull { line ->
        val parts = line.split(':')
        if (parts.size != 5) return@mapNotNull null
        val time = parts[2].toLongOrNull() ?: return@mapNotNull null
        val pinned = parts[4] == "1"
        if (!pinned && (time <= 0 || time > now || now - time > LIFETIME)) return@mapNotNull null
        Use(parts[0], parts[1].toLongOrNull() ?: return@mapNotNull null, time,
            parts[3].toIntOrNull()?.coerceIn(0, 10000) ?: return@mapNotNull null, pinned)
    }.toList()

    fun update(raw: String, key: String, id: Long, now: Long, pin: Boolean? = null): String {
        val all = read(raw, now)
        val old = all.firstOrNull { it.target == key && it.id == id }
        val next = if (pin != null) Use(key, id, old?.time ?: 0, old?.count ?: 0, pin)
            else Use(key, id, now, ((old?.count ?: 0) + 1).coerceAtMost(10000), old?.preferred == true)
        val rest = all.filterNot { it.target == key && it.id == id }.map {
            if (pin == true && it.target == key) it.copy(preferred = false) else it
        }
        return (listOf(next) + rest).filter { it.preferred || it.count > 0 }.sortedByDescending { it.preferred }
            .take(LIMIT).joinToString("\n") { listOf(it.target, it.id, it.time, it.count, if (it.preferred) 1 else 0).joinToString(":") }
    }

    fun preferred(raw: String, key: String, now: Long) = read(raw, now).firstOrNull { it.target == key && it.preferred }?.id

    fun rank(raw: String, key: String, entries: List<PasswordEntry>, app: String?, domain: String?, scheme: String?, now: Long): List<PasswordEntry> {
        val usage = read(raw, now).filter { it.target == key }.associateBy { it.id }
        if (usage.isEmpty()) return entries
        val last = usage.values.filter { it.time > 0 && it.time <= now && now - it.time <= LIFETIME }.maxByOrNull { it.time }?.id
        val url = if (domain.isNullOrBlank()) null else AutofillHostPolicy.address(scheme + "://" + domain)
        fun bound(row: PasswordEntry) = if (url != null) AutofillHostPolicy.matchesBrowserCredential(url, row.website)
            else app != null && row.appPackageName.split(',', ';', '|', ' ').any { it == app }
        val boundIds = entries.filter(::bound).mapTo(hashSetOf()) { it.id }
        return entries.sortedWith(compareByDescending<PasswordEntry> { usage[it.id]?.preferred == true }
            .thenByDescending { it.id == last }.thenByDescending { it.id in boundIds }
            .thenByDescending { usage[it.id]?.count ?: 0 })
    }
}
