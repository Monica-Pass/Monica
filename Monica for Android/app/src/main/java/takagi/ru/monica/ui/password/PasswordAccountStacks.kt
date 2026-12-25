package takagi.ru.monica.ui

import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.password.StackCardMode
import takagi.ru.monica.ui.password.getPasswordInfoKey
import java.util.Locale

private val accountEmail = Regex("""[^\s@|]+@[^\s@|.]+(?:\.[^\s@|.]+)++""")
private val accountPhone = Regex("""\+?[0-9]{7,15}""")

private fun emailKey(value: String): String? = value.trim()
    .takeIf { accountEmail.matches(it) }
    ?.lowercase(Locale.ROOT)

private fun phoneKey(value: String): String? = value
    .filterNot { it.isWhitespace() || it in "-()." }
    .takeIf { accountPhone.matches(it) }

private class AccountMatches {
    val projects = mutableSetOf<Long>()
    val logins = mutableSetOf<Long>()
}

/** A stack must share one identifier. A second contact must never bridge unrelated stacks. */
internal fun PasswordGroupingConfig.accountStackKeys(entries: List<PasswordEntry>): Map<Long, String> {
    if (effectiveGroupMode != "account" || effectiveStackCardMode == StackCardMode.ALWAYS_EXPANDED) {
        return emptyMap()
    }
    val projects = entries.asSequence()
        .filterNot { it.id in effectiveNoStackEntryIds || it.id in effectiveManualStackGroupByEntryId }
        .groupBy(::getPasswordInfoKey)
    val matches = mutableMapOf<String, AccountMatches>()
    val projectByEntry = mutableMapOf<Long, Long>()
    for (members in projects.values) {
        val project = members.minOf { it.id }
        fun register(key: String?, login: Boolean = false) {
            if (key == null) return
            val match = matches.getOrPut(key) { AccountMatches() }
            match.projects.add(project)
            if (login) match.logins.add(project)
        }
        for (entry in members) {
            projectByEntry[entry.id] = project
            register(emailKey(entry.username) ?: phoneKey(entry.username), login = true)
            if (entry.email.isNotBlank()) entry.email.splitToSequence('|').forEach { register(emailKey(it)) }
            if (entry.phone.isNotBlank()) entry.phone.splitToSequence('|').forEach { register(phoneKey(it)) }
        }
    }

    // Resolve overlaps independently of list order. Keep contact details out of saved list keys.
    val candidates = matches.entries.filter { it.value.projects.size > 1 }.sortedWith(
        compareByDescending<Map.Entry<String, AccountMatches>> { it.value.logins.size }
            .thenByDescending { it.value.projects.size }
            .thenBy { it.key }
    )
    val assigned = mutableMapOf<Long, String>()
    for ((_, match) in candidates) {
        val available = match.projects.filterNot { it in assigned }
        if (available.size < 2) continue
        val key = "account:${available.min()}"
        for (project in available) assigned[project] = key
    }
    return buildMap {
        for ((id, project) in projectByEntry) assigned[project]?.let { put(id, it) }
    }
}
