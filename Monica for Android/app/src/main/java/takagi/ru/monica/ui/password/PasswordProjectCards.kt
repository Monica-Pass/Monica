package takagi.ru.monica.ui

import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.password.StackCardMode
import takagi.ru.monica.ui.password.WebsiteStackMatchMode
import takagi.ru.monica.ui.password.getGroupKeyForMode
import takagi.ru.monica.ui.password.getPasswordInfoKey

/** With one entry per outer group the only scores are favorite and regular.
 * Keep the full worker path for ambiguous groups and expensive normalization. */
internal fun tryGroupExpandedProjects(
    entries: List<PasswordEntry>,
    config: PasswordGroupingConfig,
): Map<String, List<PasswordEntry>>? {
    if (!config.canExpandProjects()) return null
    return groupExpandedProjects(entries, config.websiteStackMatchMode)
}

private fun PasswordGroupingConfig.canExpandProjects() =
    !isLocalOnlyView && effectiveStackCardMode == StackCardMode.ALWAYS_EXPANDED &&
        effectiveGroupMode == "none" && effectiveManualStackGroupByEntryId.isEmpty() &&
        effectiveNoStackEntryIds.isEmpty()

internal fun prepareRootProjects(entries: List<PasswordEntry>, websiteStackMatchMode: String) =
    groupExpandedProjects(entries, websiteStackMatchMode)

internal fun PasswordGroupingConfig.acceptsRootProjects() =
    canExpandProjects() && WebsiteStackMatchMode.entries.any { it.storageValue == websiteStackMatchMode }

private fun groupExpandedProjects(
    entries: List<PasswordEntry>,
    websiteStackMatchMode: String,
): Map<String, List<PasswordEntry>>? {
    if (entries.size !in 9..384) return null
    val keys = HashSet<String>(entries.size)
    var remaining = 32_768L
    for (entry in entries) {
        remaining -= entry.notes.length.toLong() + entry.title.length + entry.website.length +
            entry.appName.length + entry.appPackageName.length + entry.passwordGroupId.orEmpty().length +
            entry.replicaGroupId.orEmpty().length
        if (remaining < 0 || entry.website.length > 256) return null
        if (!keys.add(getGroupKeyForMode(entry, "none", websiteStackMatchMode))) return null
    }
    val ordered = entries.sortedWith(compareByDescending<PasswordEntry> { it.isFavorite }.thenBy { it.sortOrder })
    return buildUnstackedPasswordProjectGroups(ordered)
}

/** Only run bounded grouping in composition when it requires no URI parsing or note scans. */
internal fun immediateExpandedProjects(
    entries: List<PasswordEntry>,
    config: PasswordGroupingConfig,
): Map<String, List<PasswordEntry>>? {
    if (entries.size !in 9..384 || entries.any { it.website.isNotEmpty() || it.notes.isNotEmpty() }) return null
    return tryGroupExpandedProjects(entries, config)
}

/** Unstack projects, never the password rows within an explicitly identified project.
 * Keep the existing first-occurrence order and singleton keys; matching content is not identity.
 */
internal fun buildUnstackedPasswordProjectGroups(
    entries: List<PasswordEntry>,
): Map<String, List<PasswordEntry>> = entries
    .groupBy(::getPasswordInfoKey)
    .values
    .associate { project -> "entry_${project.first().id}" to project }
