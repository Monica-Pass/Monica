package takagi.ru.monica.ui.timeline

import android.content.res.Resources
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import java.util.Locale
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.displayLabel
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.bitwarden.BitwardenVault

internal enum class TimelineSourceKind(
    val icon: ImageVector,
    val labelRes: Int,
) {
    LOCAL(Icons.Rounded.Smartphone, R.string.v2_source_local),
    KEEPASS(Icons.Rounded.Key, R.string.filter_keepass),
    MDBX(Icons.Rounded.Storage, R.string.filter_mdbx),
    BITWARDEN(Icons.Rounded.CloudSync, R.string.filter_bitwarden),
}

@Immutable
internal data class TimelineVaultOption(
    val key: String,
    val label: String,
    val kind: TimelineSourceKind,
)

internal fun timelineSourceKindForVaultKey(vaultKey: String): TimelineSourceKind = when {
    vaultKey.startsWith("keepass_") -> TimelineSourceKind.KEEPASS
    vaultKey.startsWith("mdbx_") -> TimelineSourceKind.MDBX
    vaultKey.startsWith("bitwarden_") -> TimelineSourceKind.BITWARDEN
    else -> TimelineSourceKind.LOCAL
}

private data class TimelineSourceCandidate(
    val key: String,
    val kind: TimelineSourceKind,
    val baseName: String,
    val disambiguationHint: String?,
    val lastSync: Long?,
)

internal fun buildTimelineSources(
    resources: Resources,
    bitwardenVaults: List<BitwardenVault>,
    bitwardenRemarks: Map<String, String> = emptyMap(),
    keepassDatabases: List<LocalKeePassDatabase>,
    mdbxDatabases: List<LocalMdbxDatabase>,
): Map<String, TimelineSource> {
    val candidates = buildList {
        add(
            TimelineSourceCandidate(
                key = "local",
                kind = TimelineSourceKind.LOCAL,
                baseName = resources.getString(R.string.filter_monica),
                disambiguationHint = null,
                lastSync = null,
            )
        )
        keepassDatabases.forEach { db ->
            val baseName = db.name.trim().ifBlank { resources.getString(R.string.filter_keepass) }
            add(
                TimelineSourceCandidate(
                    key = "keepass_${db.id}",
                    kind = TimelineSourceKind.KEEPASS,
                    baseName = baseName,
                    disambiguationHint = extractShortVaultFileName(db.filePath)
                        ?.takeUnless { it.equals(baseName, ignoreCase = true) },
                    lastSync = db.lastSyncedAt,
                )
            )
        }
        mdbxDatabases.forEach { db ->
            val baseName = db.name.trim().ifBlank { resources.getString(R.string.filter_mdbx) }
            val hint = db.description?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals(baseName, ignoreCase = true) }
                ?: extractShortVaultFileName(db.filePath)
                    ?.takeUnless { it.equals(baseName, ignoreCase = true) }
            add(
                TimelineSourceCandidate(
                    key = "mdbx_${db.id}",
                    kind = TimelineSourceKind.MDBX,
                    baseName = baseName,
                    disambiguationHint = hint,
                    lastSync = db.lastSyncedAt,
                )
            )
        }
        bitwardenVaults.forEach { vault ->
            val baseName = vault.displayLabel(bitwardenRemarks).trim()
                .ifBlank { resources.getString(R.string.filter_bitwarden) }
            add(
                TimelineSourceCandidate(
                    key = "bitwarden_${vault.id}",
                    kind = TimelineSourceKind.BITWARDEN,
                    baseName = baseName,
                    disambiguationHint = vault.email.trim()
                        .takeIf { it.isNotBlank() && !it.equals(baseName, ignoreCase = true) },
                    lastSync = vault.lastSyncAt,
                )
            )
        }
    }

    val resolvedNames = disambiguateCandidateNames(candidates)
    return buildMap(candidates.size) {
        candidates.forEach { candidate ->
            put(
                candidate.key,
                TimelineSource(
                    name = resolvedNames.getValue(candidate.key),
                    lastSync = candidate.lastSync,
                    kind = candidate.kind,
                )
            )
        }
    }
}

internal fun resolveTimelineVaultOptions(
    sources: Map<String, TimelineSource>,
): List<TimelineVaultOption> {
    val raw = sources.entries.map { (key, source) ->
        TimelineVaultOption(
            key = key,
            label = source.name.trim().ifEmpty { key },
            kind = source.resolvedKind(key),
        )
    }
    val duplicatesByGroup = raw.groupBy { it.kind to it.label.lowercase(Locale.ROOT) }
    val seenPerGroup = mutableMapOf<Pair<TimelineSourceKind, String>, Int>()
    return raw.map { option ->
        val groupKey = option.kind to option.label.lowercase(Locale.ROOT)
        if ((duplicatesByGroup[groupKey]?.size ?: 0) <= 1) {
            option
        } else {
            val ordinal = (seenPerGroup[groupKey] ?: 0) + 1
            seenPerGroup[groupKey] = ordinal
            option.copy(label = "${option.label} ($ordinal)")
        }
    }
}

private fun disambiguateCandidateNames(
    candidates: List<TimelineSourceCandidate>,
): Map<String, String> {
    val result = LinkedHashMap<String, String>(candidates.size)
    val groups = candidates.groupBy { it.kind to it.baseName.lowercase(Locale.ROOT) }
    groups.values.forEach { group ->
        if (group.size == 1) {
            val single = group.single()
            result[single.key] = single.baseName
        } else {
            val hints = group.map { it.disambiguationHint }
            val allDistinctHints = hints.all { !it.isNullOrBlank() } &&
                hints.map { it!!.lowercase(Locale.ROOT) }.distinct().size == group.size
            group.forEachIndexed { index, candidate ->
                result[candidate.key] = if (allDistinctHints) {
                    "${candidate.baseName} · ${candidate.disambiguationHint}"
                } else {
                    "${candidate.baseName} (${index + 1})"
                }
            }
        }
    }
    return result
}

private fun extractShortVaultFileName(rawPath: String): String? {
    val trimmed = rawPath.trim()
    if (trimmed.isEmpty()) return null
    val decoded = trimmed
        .replace("%2F", "/", ignoreCase = true)
        .replace("%5C", "\\", ignoreCase = true)
        .replace("%3A", ":", ignoreCase = true)
        .replace("%20", " ", ignoreCase = true)
    val leaf = decoded
        .substringBefore('?')
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .substringAfterLast(':')
        .trim()
    return leaf.takeIf { it.isNotEmpty() }
}
