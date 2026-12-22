package takagi.ru.monica.autofill_ng

import takagi.ru.monica.utils.PasswordWebsiteCodec
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Parses browser authorities locally; never resolves a host or guesses an IPv6 port. */
internal object AutofillHostPolicy {
    fun address(value: String?): HttpUrl? {
        val raw = value?.trim()?.takeIf { it.isNotEmpty() && it.length <= 8192 } ?: return null
        if (raw.any { it.isWhitespace() || it.isISOControl() }) return null
        val authority = raw.substringAfter("://", raw).substringBefore('/').substringBefore('?').substringBefore('#')
        if ('@' in authority) return null
        val parsed = when {
            raw.contains("://") -> raw.toHttpUrlOrNull()
            !raw.startsWith('[') && raw.count { it == ':' } > 1 -> runCatching {
                HttpUrl.Builder().scheme("https").host(raw).build()
            }.getOrNull()
            else -> "https://$raw".toHttpUrlOrNull()
        } ?: return null
        val host = parsed.host.trimEnd('.')
        // Browsers can interpret abbreviated/leading-zero numeric hosts differently.
        // Accept only an unambiguous four-octet decimal IPv4 representation.
        if (host.all { it.isDigit() || it == '.' } && !isIpv4(host)) return null
        return if (host == parsed.host) parsed else runCatching { parsed.newBuilder().host(host).build() }.getOrNull()
    }

    // Parsing a bare authority with an HTTPS default is useful for host normalization
    // but cannot establish that the browser used an encrypted connection.
    fun explicitAddress(value: String?): HttpUrl? {
        val raw = value?.trim() ?: return null
        if (!raw.startsWith("https://", true) && !raw.startsWith("http://", true)) return null
        return address(raw)
    }

    fun allowsBrowserSuggestion(packageName: String, domain: String?, scheme: String?, website: String): Boolean {
        if (!AutofillRequestContextPolicy.isKnownBrowser(packageName)) return true
        if (domain.isNullOrBlank()) return false
        if (scheme.equals("https", true)) return true
        if (!scheme.equals("http", true)) return false
        val target = host(domain) ?: return false
        return PasswordWebsiteCodec.parse(website).any {
            val saved = explicitAddress(it)
            saved?.scheme == "http" && saved.host == target
        }
    }

    fun matchesBrowserCredential(url: HttpUrl, website: String): Boolean =
        PasswordWebsiteCodec.parse(website).any {
            val saved = address(it)
            saved != null && saved.host == url.host && saved.port == url.port && saved.scheme == url.scheme
        }

    fun host(value: String?): String? = address(value)?.host

    // OkHttp ships the Public Suffix List (including private suffixes) in the APK.
    // IP addresses and suffixes themselves have no registrable domain: match them only as hosts.
    fun baseDomain(address: HttpUrl): String = address.topPrivateDomain() ?: address.host

    fun origin(scheme: String, host: String): String =
        "$scheme://${if (':' in host) "[$host]" else host}"

    fun isIp(host: String): Boolean = ':' in host || isIpv4(host)

    private fun isIpv4(host: String): Boolean {
        val parts = host.split('.')
        return parts.size == 4 && parts.all { part ->
            part.isNotEmpty() && part.all { it in '0'..'9' } &&
                (part.length == 1 || !part.startsWith('0')) &&
                part.toIntOrNull()?.let { it in 0..255 } == true
        }
    }
}
