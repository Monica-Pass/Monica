package takagi.ru.monica.ui.screens

import androidx.annotation.StringRes
import takagi.ru.monica.R
import java.text.Normalizer
import java.util.Locale

internal enum class SettingsSearchCategory(@get:StringRes val titleRes: Int) {
    SECURITY(R.string.security),
    DATA_MANAGEMENT(R.string.data_management),
    APPEARANCE(R.string.theme),
    ABOUT(R.string.about),
    DEVELOPER(R.string.developer_settings),
    TOP_ENTRY(R.string.settings_title),
}

internal data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val summary: String,
    val path: String,
    val route: String,
    val focusTitleRes: Int = 0,
    val keywords: String = "",
    val setting: Setting? = null,
    val category: SettingsSearchCategory = SettingsSearchCategory.TOP_ENTRY,
    val shortLocation: String = "",
)

internal data class GroupedSettingsSearchResults(
    val category: SettingsSearchCategory,
    val items: List<SettingsSearchEntry>,
)

internal fun normalizeSettingsQuery(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase(Locale.ROOT).trim()

internal fun searchSettings(entries: List<SettingsSearchEntry>, query: String): List<SettingsSearchEntry> {
    val normalized = normalizeSettingsQuery(query)
    if (normalized.isEmpty()) return emptyList()
    val words = normalized.split(Regex("\\s+")).filter(String::isNotBlank)
    return entries.mapNotNull { entry ->
        val title = normalizeSettingsQuery(entry.title)
        val aliases = normalizeSettingsQuery(entry.keywords)
        val summary = normalizeSettingsQuery(entry.summary)
        val path = normalizeSettingsQuery(entry.path)
        val fields = listOf(title, aliases, summary, path)
        if (!words.all { word -> fields.any { word in it } }) return@mapNotNull null
        val rank = when {
            title == normalized -> 0
            title.startsWith(normalized) -> 1
            normalized in title -> 2
            words.all { it in title } -> 3
            words.all { it in title || it in aliases } -> 4
            words.all { it in title || it in summary || it in aliases } -> 5
            else -> 6
        }
        entry to rank
    }.sortedBy { it.second }.map { it.first }.distinctBy { it.id }
}

internal fun groupSettingsSearchResults(
    results: List<SettingsSearchEntry>,
): List<GroupedSettingsSearchResults> {
    if (results.isEmpty()) return emptyList()
    val byCategory = results.groupBy { it.category }
    return SettingsSearchCategory.entries.mapNotNull { category ->
        val items = byCategory[category]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        GroupedSettingsSearchResults(category = category, items = items)
    }
}
