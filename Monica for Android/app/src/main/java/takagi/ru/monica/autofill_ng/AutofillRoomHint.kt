package takagi.ru.monica.autofill_ng

/** A necessary signal only. The normal URI and package matcher still makes the decision. */
internal class AutofillRoomHint private constructor(val needle: String, val byPackage: Boolean, val label: String?) {
    companion object {
        fun forTarget(domain: String?, packageName: String, appLabel: String?): AutofillRoomHint? {
            if (!domain.isNullOrBlank()) {
                val host = AutofillHostPolicy.host(domain)?.removePrefix("www.") ?: return null
                if (AutofillHostPolicy.isIp(host)) return null
                // Parent/child matches may share only the last label. Preserve encoded and IDN URLs in SQL.
                val suffix = host.substringAfterLast('.')
                if (suffix.isEmpty()) return null
                return AutofillRoomHint(suffix, false, null)
            }
            val name = packageName.trim().lowercase()
            if (name.isEmpty() || name.any { !it.isLetterOrDigit() && it != '.' && it != '_' }) return null
            return AutofillRoomHint(name, true, appLabel?.trim()?.lowercase()?.ifEmpty { null })
        }
    }
}
