package takagi.ru.monica.ui.screens

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.model.PasswordUrlRules
import takagi.ru.monica.data.model.PasswordUrlRules.Rule

internal data class DetailWebsite(val label: String, val browserUrl: String?)

/** For flat URL lists, use the first browser link, just like the detail header. */
internal fun primaryIconWebsite(raw: String): String {
    if (raw.none { it == ',' || it == '，' || it == '\r' || it == '\n' }) return raw.trim()
    val values = legacyWebsiteValues(raw)
    return values.firstNotNullOfOrNull(::browserWebsite) ?: values.singleOrNull().orEmpty()
}

/** Prefer the same ordered rows as the editor. A valid empty native list is authoritative. */
internal fun detailWebsiteRules(website: String, fields: List<CustomField>): List<Rule> {
    val metadata = fields.filter { it.title == PasswordUrlRules.FIELD }
    if (metadata.isNotEmpty() && metadata.none { it.isProtected }) {
        PasswordUrlRules.readValues(metadata.map { it.value })?.let { return it }
    }
    return legacyWebsiteValues(website).map(::Rule)
}

internal fun detailWebsites(rules: List<Rule>): List<DetailWebsite> = rules.mapNotNull { rule ->
    val value = rule.url.trim().ifEmpty { return@mapNotNull null }
    val target = if (rule.mode == PasswordUrlRules.Mode.REGEX) null else browserWebsite(value)
    DetailWebsite(target ?: value, target)
}.distinct()

internal fun browserWebsite(value: String): String? {
    if (value.any { it.isWhitespace() || it.isISOControl() || it == '\\' } || value.startsWith('/')) return null
    val candidate = when {
        value.startsWith("https://", true) || value.startsWith("http://", true) -> value
        // A scheme-less host can have a numeric port. Never turn an app URI into a browser link.
        nonWebScheme.containsMatchIn(value) -> return null
        else -> "https://$value"
    }
    return candidate.takeIf { it.toHttpUrlOrNull() != null }
}

private val nonWebScheme = Regex("""^[A-Za-z][A-Za-z0-9+.-]*:(?![0-9]+(?:[/#?]|$))""")
private val flatTokens = Regex("""https?://|[,，\r\n/?#]""", RegexOption.IGNORE_CASE)

/** The legacy editor used comma-space; some importers used line breaks. A comma inside a URL
 * path/query is data unless there is an explicit list boundary. Structured rows never come here. */
internal fun legacyWebsiteValues(raw: String): List<String> = buildList {
    var start = 0
    var inPath = false
    var inQueryOrFragment = false
    for (token in flatTokens.findAll(raw)) {
        val i = token.range.first
        when (token.value) {
            "/" -> { inPath = true; continue }
            "?", "#" -> { inQueryOrFragment = true; continue }
            ",", "，" -> {
                val spaced = raw.getOrNull(i - 1)?.isWhitespace() == true || raw.getOrNull(i + 1)?.isWhitespace() == true
                val nextAbsolute = raw.startsWith("https://", i + 1, true) || raw.startsWith("http://", i + 1, true)
                if (!spaced && (inQueryOrFragment || (inPath && !nextAbsolute))) continue
            }
            "\r", "\n" -> Unit
            else -> continue // Skip both slashes of http(s)://.
        }
        raw.substring(start, i).trim().takeIf { it.isNotEmpty() }?.let(::add)
        start = i + 1
        inPath = false
        inQueryOrFragment = false
    }
    raw.substring(start).trim().takeIf { it.isNotEmpty() }?.let(::add)
}
