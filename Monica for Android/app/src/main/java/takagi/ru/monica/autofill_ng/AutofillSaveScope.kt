package takagi.ru.monica.autofill_ng

/** Stable source keys only; never persist vault names or account data here. */
data class AutofillSaveScope(val followDefault: Boolean = true, val sources: Set<String> = emptySet()) {
    fun resolve(default: AutofillScope): Set<AutofillScope> =
        if (followDefault) setOf(default) else sources.mapNotNull(::decode).toSet()

    companion object {
        fun decode(key: String): AutofillScope? {
            if (key == "local") return AutofillScope.Local
            val parts = key.split(':')
            if (parts.size != 2) return null
            val id = parts[1].toLongOrNull()?.takeIf { it > 0 } ?: return null
            return when (parts[0]) {
                "keepass" -> AutofillScope.KeePass(id)
                "bitwarden" -> AutofillScope.Bitwarden(id)
                "mdbx" -> AutofillScope.Mdbx(id)
                else -> null
            }
        }
    }
}

internal fun Set<AutofillScope>.includesMdbx(id: Long) = any {
    it == AutofillScope.All || it is AutofillScope.Mdbx && (it.databaseId == null || it.databaseId == id)
}

internal fun Set<AutofillScope>.includesKeePass(id: Long) = any {
    it == AutofillScope.All || it is AutofillScope.KeePass && (it.databaseId == null || it.databaseId == id)
}
