package takagi.ru.monica.security

import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordOwnership
import takagi.ru.monica.data.resolveOwnership
import java.net.URI
import java.security.MessageDigest

/** Same lowercase SHA-256 key used by the duplicate and breach indexes. */
internal fun analysisPasswordHash(password: String): String {
    val bytes = password.toByteArray()
    return try {
        MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
    } finally {
        bytes.fill(0)
    }
}

private data class AccountIdentity(
    val username: String,
    val website: String,
    val appPackage: String,
    val replicaId: String?,
)

private fun PasswordEntry.analysisVault(): String? = when (val owner = resolveOwnership()) {
    PasswordOwnership.MonicaLocal -> "local"
    is PasswordOwnership.Bitwarden -> "bitwarden:${owner.vaultId}"
    is PasswordOwnership.KeePass -> "keepass:${owner.databaseId}"
    is PasswordOwnership.Mdbx -> "mdbx:${owner.databaseId}"
    is PasswordOwnership.Conflict -> null
}

// Only the host is case insensitive. Paths and queries can distinguish tenants.
private fun loginSite(value: String): String {
    val raw = value.trim()
    if (raw.isEmpty()) return ""
    val url = try {
        URI(if ("://" in raw) raw else "https://$raw")
    } catch (_: java.net.URISyntaxException) {
        return raw
    }
    if (url.rawUserInfo != null || url.host == null) return raw
    if (!url.scheme.equals("http", true) && !url.scheme.equals("https", true)) return raw
    return buildString {
        append(url.host.lowercase())
        if (url.port != -1) append(":${url.port}")
        append(url.rawPath.removeSuffix("/"))
        url.rawQuery?.let { append("?$it") }
        url.rawFragment?.let { append("#$it") }
    }
}

private fun PasswordEntry.accountIdentity(): AccountIdentity? {
    if (!loginType.equals("PASSWORD", ignoreCase = true)) return null
    val user = username
    val site = loginSite(website)
    val app = appPackageName.trim()
    // A replica ID can span several usernames in a multi-account project. Keep the
    // account fields in the key even when a shared ID supplies missing identity.
    val replica = if (user.isBlank() || (site.isBlank() && app.isBlank())) {
        replicaGroupId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    } else null
    return AccountIdentity(user, site, app, replica)
}

/** Input is one exact password hash bucket, already filtered to the selected vaults. */
internal fun crossVaultPasswordCopyIds(entries: List<PasswordEntry>): Set<Long> = buildSet {
    for ((identity, matches) in entries.groupBy { it.accountIdentity() }) {
        if (identity == null || matches.size < 2) continue
        val byVault = matches.groupBy { it.analysisVault() }.filterKeys { it != null }
        if (byVault.size < 2) continue
        // Keep the largest set of same-vault siblings, preferring local rows on ties.
        val retained = byVault.entries.maxWith(
            compareBy<Map.Entry<String?, List<PasswordEntry>>> { it.value.size }
                .thenBy { it.key == "local" }
                .thenBy { it.key }
        )
        for ((vault, rows) in byVault) {
            if (vault != retained.key) rows.mapTo(this) { it.id }
        }
    }
}
