package takagi.ru.monica.ui.components

import takagi.ru.monica.repository.MdbxStoredFolderEntry
import takagi.ru.monica.utils.KeePassGroupInfo
import takagi.ru.monica.utils.decodeKeePassPathSegments

/** Presentation metadata only. The callers keep their native target and selection rules. */
internal data class FolderAddress(
    val title: String,
    val parentNames: List<String> = emptyList(),
    val id: String? = null,
    val parentId: String? = null,
    val group: KeePassGroupInfo? = null,
) {
    val path = (parentNames + title).joinToString(" / ")
    val parentLabel = parentNames.joinToString(" / ").ifBlank { null }
}

private val folderSeparator = Regex("""\s*[/›>]\s*""")
private fun String.normalizedFolderQuery() = trim().replace(folderSeparator, "/")

internal fun pathAddress(raw: String, names: List<String> = raw.split('/')): FolderAddress {
    val parts = names.map(String::trim).filter(String::isNotEmpty)
    val key = raw.split('/').map(String::trim).filter(String::isNotEmpty).joinToString("/")
    return FolderAddress(parts.lastOrNull() ?: raw, parts.dropLast(1), key,
        key.substringBeforeLast('/', "").ifEmpty { null })
}

internal fun keepassAddresses(groups: List<KeePassGroupInfo>): List<FolderAddress> {
    val uuids = groups.mapNotNull { it.uuid }.toSet()
    val byPath = groups.groupBy { it.path }
    return groups.map { group ->
        val names = decodeKeePassPathSegments(group.path).ifEmpty { listOf(group.name.ifBlank { group.displayPath }) }
        val address = pathAddress(group.path, names)
        // Paths may repeat. Prefer the native parent UUID, falling back only to a unique path.
        val parent = group.parentUuid?.takeIf { it in uuids }
            ?: address.parentId?.let { byPath[it]?.singleOrNull()?.uuid }
        address.copy(id = group.uuid?.let { "uuid:$it" } ?: "path:${address.id}",
            parentId = parent?.let { "uuid:$it" } ?: address.parentId?.let { "path:$it" }, group = group)
    }
}

internal fun mdbxAddresses(entries: List<MdbxStoredFolderEntry>): List<Pair<String, FolderAddress>> {
    val folders = entries.filter { it.folderId.isNotBlank() }.distinctBy { it.folderId }
    val index = folders.associateBy { it.folderId }
    fun MdbxStoredFolderEntry.parent() = parentFolderId?.trim()?.takeUnless { it.isEmpty() || it.equals("root", true) }
    fun MdbxStoredFolderEntry.title() = name.ifBlank { folderId.take(8) }
    return folders.map { folder ->
        val seen = mutableSetOf(folder.folderId)
        val names = mutableListOf<String>()
        var ancestor = index[folder.parent()]
        while (ancestor != null && seen.add(ancestor.folderId)) {
            names.add(ancestor.title())
            ancestor = index[ancestor.parent()]
        }
        folder.folderId to FolderAddress(folder.title(), names.asReversed(), folder.folderId, folder.parent())
    }.sortedWith(compareBy({ it.second.path.lowercase() }, { it.first }))
}

internal data class TreeEntry<T>(
    val item: T,
    val address: FolderAddress,
    val key: String,
    val rails: List<Boolean>,
    val subtitle: String?,
    val expanded: Boolean?,
    val toggle: () -> Unit,
)

/** Build by position so even two identical native targets remain distinct rows. */
internal fun <T> visibleFolders(
    entries: List<T>,
    keyOf: (T) -> String,
    address: (T) -> FolderAddress,
    isSelected: (T) -> Boolean,
    expansion: MutableMap<String, Boolean>,
    query: String,
): List<TreeEntry<T>> {
    val nodes = entries.map(address)
    val byId = nodes.indices.groupBy { nodes[it].id }
    val parents = nodes.map { node -> node.parentId?.let { byId[it]?.singleOrNull() } }
    val children = nodes.indices.groupBy { parents[it] }
    val open = mutableSetOf<Int>()
    for (index in entries.indices) {
        if (!isSelected(entries[index])) continue
        var parent = parents[index]
        while (parent != null && open.add(parent)) parent = parents[parent]
    }
    val needle = query.normalizedFolderQuery()
    val occurrences = mutableMapOf<String, Int>()
    val keys = entries.map { item ->
        val key = keyOf(item)
        val ordinal = occurrences.getOrDefault(key, 0)
        occurrences[key] = ordinal + 1
        "folder:$key:$ordinal"
    }
    val rows = mutableListOf<TreeEntry<T>>()
    fun append(index: Int, rails: List<Boolean>, flat: Boolean): Boolean {
        val node = nodes[index]
        val key = keys[index]
        val expanded = if (flat || index !in children) null else expansion[key] ?: (index in open)
        val subtitle = if (flat || rails.isEmpty() || rails.size > 3) node.parentLabel else null
        rows += TreeEntry(entries[index], node, key, rails.takeLast(3), subtitle, expanded) {
            if (expanded != null) expansion[key] = !expanded
        }
        return expanded == true
    }
    if (needle.isNotEmpty()) {
        for ((index, node) in nodes.withIndex()) {
            if (node.path.normalizedFolderQuery().contains(needle, ignoreCase = true)) {
                append(index, emptyList(), flat = true)
            }
        }
        return rows
    }
    // A null trail marks hidden descendants. Unreachable nodes belong to a malformed cycle.
    data class Branch(val index: Int, val trail: List<Boolean>?)
    val pending = ArrayDeque<Branch>()
    val reached = BooleanArray(nodes.size)
    children[null].orEmpty().forEach { pending.addLast(Branch(it, emptyList())) }
    while (pending.isNotEmpty()) {
        val (index, trail) = pending.removeFirst()
        reached[index] = true
        val expanded = trail?.takeIf { append(index, it, flat = false) }
        val nested = children[index] ?: continue
        for (position in nested.indices.reversed()) {
            val next = expanded?.takeLast(3)?.plus(position != nested.lastIndex)
            pending.addFirst(Branch(nested[position], next))
        }
    }
    nodes.indices.filterNot { reached[it] }.forEach { append(it, emptyList(), flat = true) }
    return rows
}
