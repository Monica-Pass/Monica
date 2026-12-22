package takagi.ru.monica.data

enum class DockEntry {
    VAULT_V2, PASSWORDS, AUTHENTICATOR, CARD_WALLET, GENERATOR, NOTES, SEND, PASSKEY, STEAM,
    TOP, RECENT, SEARCH, STEAM_REFRESH;

    val action get() = this == TOP || this == RECENT || this == SEARCH || this == STEAM_REFRESH
    fun acceptsAction(item: DockEntry) = when (item) {
        TOP, RECENT -> this == PASSWORDS || this == VAULT_V2
        STEAM_REFRESH -> this == STEAM
        SEARCH -> !action && this != GENERATOR
        else -> false
    }

    val tab get() = BottomNavContentTab.valueOf(name)

    companion object {
        val pages = entries.filterNot { it.action }
        val actions = entries.filter { it.action }
    }
}

private val defaultSlots = mapOf(
    DockEntry.PASSWORDS to listOf(DockEntry.TOP, DockEntry.RECENT),
    DockEntry.VAULT_V2 to listOf(DockEntry.TOP, DockEntry.RECENT),
)
private val emptySlots = listOf(null, null)

data class DockLayout(
    val dock: List<DockEntry> = QuickSetupPreset.PAGED.tabs.map { DockEntry.valueOf(it.name) },
    val saved: Map<DockEntry, List<DockEntry?>> = defaultSlots,
    val autoHide: Boolean = false,
) {
    init {
        require(dock.isNotEmpty() && dock.distinct() == dock && dock.none { it.action })
    }

    fun slots(page: DockEntry) = if (page in dock) saved[page] ?: emptySlots else emptySlots
    fun owner(item: DockEntry) = dock.firstOrNull { item in slots(it) }
    val unused get() = DockEntry.pages.filter { it !in dock && owner(it) == null }

    fun add(page: DockEntry): DockLayout {
        if (page !in unused) return this
        val restored = saved[page]?.map { it?.takeIf { child -> child.action || child in unused } }
        return copy(dock = dock + page, saved = if (restored == null) saved else saved + (page to restored))
    }

    fun hide(page: DockEntry) = if (dock.size == 1) this else copy(dock = dock - page)

    fun assign(page: DockEntry, index: Int, item: DockEntry?): DockLayout {
        require(page in dock && page != item && item != DockEntry.VAULT_V2)
        require(item?.action != true || page.acceptsAction(item))
        val next = slots(page).toMutableList()
        if (item != null && next[1 - index] == item) next.reverse() else next[index] = item
        val previous = item?.takeUnless { it.action }?.let(::owner)
        val updated = if (previous == null) saved else saved + (previous to slots(previous).map { it.takeUnless { it == item } })
        return copy(dock = dock.filterNot { it == item }, saved = updated + (page to next))
    }

    // Keep empty positions and inactive pages so a later promotion can restore their shortcuts.
    fun encodeSlots() = saved.entries.joinToString(";") { (page, pair) ->
        page.name + ":" + pair.joinToString(",") { it?.name.orEmpty() }
    }

    companion object {
        fun restore(tabs: List<BottomNavContentTab>, encoded: String?, autoHide: Boolean): DockLayout {
            val dock = tabs.distinct().map { DockEntry.valueOf(it.name) }.ifEmpty { listOf(DockEntry.PASSWORDS) }
            val saved = defaultSlots.toMutableMap<DockEntry, List<DockEntry?>>()
            if (encoded == null) {
                saved[DockEntry.AUTHENTICATOR] = listOf(null, DockEntry.PASSKEY)
            } else {
                for (record in encoded.split(';')) {
                    val page = DockEntry.pages.find { it.name == record.substringBefore(':') } ?: continue
                    val names = record.substringAfter(':', "").split(',')
                    if (names.size != 2) continue
                    saved[page] = names.map { name -> DockEntry.entries.find { it.name == name } }
                }
            }
            // A visible page takes priority over shortcuts, then the first active owner wins.
            val occupied = dock.toMutableSet()
            for (page in (dock + saved.keys).distinct()) {
                val pair = saved[page] ?: continue
                val seen = mutableSetOf<DockEntry>()
                saved[page] = pair.map { item ->
                    when {
                        item == null || item == page || item == DockEntry.VAULT_V2 || !seen.add(item) -> null
                        item.action -> item.takeIf { page.acceptsAction(item) }
                        page in dock && !occupied.add(item) -> null
                        else -> item
                    }
                }
            }
            return DockLayout(dock, saved, autoHide)
        }
    }
}

fun AppSettings.dockLayout() = DockLayout.restore(quickSetupVisibleTabs(), dockShortcuts, autoHideBottomNavWhenSingleTab)
