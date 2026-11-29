package takagi.ru.monica.autofill_ng

import java.net.URI
import java.util.Locale
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.utils.PasswordWebsiteCodec

/** Suggestions only; an explicit choice and the ordinary editor are still required. */
internal object AutofillSaveMatchPolicy {
    fun canMatch(username: String, packageName: String, website: String): Boolean =
        username.isNotBlank() && if (website.isNotBlank()) host(website) != null else packageName.isNotBlank()

    fun matches(entry: PasswordEntry, account: String?, username: String, packageName: String, website: String): Boolean =
        matchesAccount(entry, account, username) && matchesTarget(entry, packageName, website)

    fun matchesAccount(entry: PasswordEntry, account: String?, username: String): Boolean =
        !entry.isDeleted && !entry.isArchived && !entry.hasOwnershipConflict() &&
            entry.loginType.equals("PASSWORD", ignoreCase = true) && username.isNotBlank() && account == username

    fun matchesTarget(entry: PasswordEntry, packageName: String, website: String): Boolean =
        targetMatcher(packageName, website)(entry)

    /** Parse the request once and reuse URL results only for this scan. */
    fun targetMatcher(packageName: String, website: String): (PasswordEntry) -> Boolean {
        if (website.isBlank()) return { packageName.isNotBlank() && it.appPackageName == packageName }
        // A browser package is never evidence that two websites belong to the same account.
        val requestedHost = host(website) ?: return { false }
        val websites = mutableMapOf<String, Boolean>()
        return { entry -> websites.getOrPut(entry.website) {
            PasswordWebsiteCodec.parse(entry.website).any { host(it) == requestedHost }
        } }
    }

    private fun host(value: String): String? = runCatching {
        val uri = URI(if (value.contains("://")) value else "https://$value")
        if (uri.scheme.lowercase(Locale.ROOT) !in setOf("http", "https") || uri.userInfo != null) null
        else uri.host?.lowercase(Locale.ROOT)?.trimEnd('.')
    }.getOrNull()
}
