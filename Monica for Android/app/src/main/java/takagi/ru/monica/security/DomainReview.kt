package takagi.ru.monica.security

import java.net.IDN
import java.net.URI
import java.util.Locale
import takagi.ru.monica.utils.PasswordWebsiteCodec

data class DomainReview(val saved: String, val similar: String, val encoded: String) {
    override fun toString() = "DomainReview(redacted)"
}

private val lookalikes = "аеорсхуіјѕкмтвнαεορχικτυν".zip("aeopcxyijskmtbhaeopxiktuv").toMap()

internal fun reviewWebsites(value: String) = PasswordWebsiteCodec.parse(value).mapNotNull(::reviewDomain).distinct()

internal fun reviewDomain(value: String): DomainReview? {
    if (value.all { it.code < 128 } && !value.contains("xn--", ignoreCase = true)) return null
    val authority = try {
        val uri = URI(if ("://" in value) value else "https://" + value.removePrefix("//"))
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("https", "http")) return null
        uri.rawAuthority ?: return null
    } catch (_: java.net.URISyntaxException) { return null }
    val host = authority.substringAfterLast('@').substringBefore(':').trimEnd('.').lowercase(Locale.ROOT)
    if (host.isBlank() || host.length > 253) return null
    val encoded = try { IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES) } catch (_: IllegalArgumentException) { return null }
    val saved = IDN.toUnicode(encoded)
    val similar = saved.split('.').joinToString(".") { label ->
        if (label.none { it in 'a'..'z' }) label else buildString {
            label.forEach { letter -> append(lookalikes[letter] ?: letter) }
        }
    }
    return if (saved == similar) null else DomainReview(saved, similar, encoded)
}
