package takagi.ru.monica.keepass

import app.keemobile.kotpass.models.Entry
import app.keemobile.kotpass.models.Group
import java.util.UUID
import java.util.Locale
import takagi.ru.monica.utils.KeePassFieldReferenceResolver

/** A copy cannot carry database-scoped REF targets; a move must also retain their consumers. */
internal object KeePassTransferReferences {
    private val marker = Regex("\\{REF:", RegexOption.IGNORE_CASE)
    private val reference = Regex("\\{REF:([TUPANI])@([TUPANIO]):([^{}]+)\\}", RegexOption.IGNORE_CASE)
    private val fields = mapOf('T' to "Title", 'U' to "UserName", 'P' to "Password", 'A' to "URL", 'N' to "Notes")

    fun requireTransfer(root: Group, selected: Set<UUID>, removeSource: Boolean,
        selectedGroups: Set<UUID> = emptySet()) {
        val groups = buildList {
            fun visit(group: Group) { add(group); group.groups.forEach(::visit) }
            visit(root)
        }
        requireGroupReferencesPortable(groups.filter { it.uuid in selectedGroups }
            .flatMap { listOfNotNull(it.notes, it.defaultAutoTypeSequence) })
        requireTransfer(groups.flatMap { it.entries }, selected, removeSource,
            groups.flatMap { listOfNotNull(it.notes, it.defaultAutoTypeSequence) })
    }

    fun requireTransfer(snapshot: KeePassNativeBrowserSnapshot, selected: Set<UUID>, removeSource: Boolean,
        selectedGroups: Set<UUID> = emptySet()) {
        requireGroupReferencesPortable(snapshot.groups.filter { it.identity.groupUuid in selectedGroups }
            .flatMap { listOfNotNull(it.notes, it.defaultAutoTypeSequence) })
        requireTransfer(snapshot.entries.map { it.nativeEntry }, selected, removeSource,
            snapshot.groups.flatMap { listOfNotNull(it.notes, it.defaultAutoTypeSequence) })
    }

    private fun requireGroupReferencesPortable(values: List<String>) {
        check(values.none(marker::containsMatchIn)) {
            "KeePass group references cannot be preserved by this transfer. Keep the original group in its database."
        }
    }

    internal fun requireTransfer(entries: List<Entry>, selected: Set<UUID>, removeSource: Boolean,
        groupValues: List<String> = emptyList()) {
        if (selected.isEmpty()) return
        val targets = entries.filter { it.uuid in selected }
        check(targets.size == selected.size) { "The KeePass selection changed. Refresh before transferring." }
        val reason = "KeePass references cannot be preserved by this transfer. Keep the original records in their database."
        check(targets.none { values(it).any(marker::containsMatchIn) }) { reason }
        if (!removeSource) return
        val context = KeePassFieldReferenceResolver.buildContext(entries)
        fun refersToSelection(value: String): Boolean {
            if (!marker.containsMatchIn(value)) return false
            val matches = reference.findAll(value).toList()
            // Unknown/dynamic reference syntax cannot prove that source removal is safe.
            if (matches.size != marker.findAll(value).count()) return true
            return matches.any { match ->
                val code = match.groupValues[2].uppercase(Locale.ROOT).single()
                val search = match.groupValues[3]
                targets.any { target ->
                    when (code) {
                        'I' -> target.uuid.toString().replace("-", "").equals(search.trim().replace("-", ""), true)
                        'O' -> target.fields.keys.filterNot { key -> fields.values.any { it.equals(key, true) } }
                            .any { key -> KeePassFieldReferenceResolver.getFieldValue(target, key, context).contains(search, true) }
                        else -> KeePassFieldReferenceResolver.getFieldValue(target, fields.getValue(code), context).contains(search, true)
                    }
                }
            }
        }
        check(entries.none { entry -> values(entry).any(::refersToSelection) } &&
            groupValues.none(::refersToSelection)) { reason }
    }

    private fun values(entry: Entry): Sequence<String> = sequence {
        yieldAll(entry.fields.values.map { it.content })
        yield(entry.overrideUrl)
        entry.autoType?.let { auto ->
            auto.defaultSequence?.let { yield(it) }
            auto.items.forEach { yield(it.window); yield(it.keystrokeSequence) }
        }
        entry.history.forEach { yieldAll(values(it)) }
    }
}
