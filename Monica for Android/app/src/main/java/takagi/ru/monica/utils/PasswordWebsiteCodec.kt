package takagi.ru.monica.utils

import java.util.Locale

object PasswordWebsiteCodec {
    fun parse(rawValue: String): List<String> {
        val urls = rawValue
            .split(',', '，')
            .map { it.trim() }
            .filter { it.isNotBlank() }
        return urls.ifEmpty { listOf("") }
    }

    fun encode(urls: List<String>): String {
        return urls
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .joinToString(", ")
    }

    fun normalizeForKey(value: String): String {
        val raw = value.trim()
        if (raw.isEmpty()) return ""
        return raw
            .lowercase(Locale.ROOT)
            .removePrefix("http://")
            .removePrefix("https://")
            .removePrefix("www.")
            .trimEnd('/')
    }

}
