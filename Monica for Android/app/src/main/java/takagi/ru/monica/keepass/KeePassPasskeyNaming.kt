package takagi.ru.monica.keepass

import android.content.Context

internal object KeePassPasskeyNaming {
    const val DEFAULT_SUFFIX = "(Passkey)"
    const val LEGACY_SUFFIX = " [Passkey]"
    private const val KEY = "passkey_title_suffix"

    // Keep leading spaces as entered. KeePass interprets braces as field references.
    fun valid(suffix: String) = suffix.length <= 64 && suffix.none {
        it.isISOControl() || it == '{' || it == '}' || it == '\u2028' || it == '\u2029'
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences("keepass_entry_settings", Context.MODE_PRIVATE)

    fun read(context: Context): String =
        preferences(context).getString(KEY, null)?.takeIf(::valid) ?: DEFAULT_SUFFIX

    fun save(context: Context, suffix: String) {
        require(valid(suffix))
        preferences(context).edit().putString(KEY, suffix).apply()
    }

    fun siteName(title: String): String = when {
        title.endsWith(DEFAULT_SUFFIX) -> title.removeSuffix(DEFAULT_SUFFIX).trimEnd()
        else -> title.removeSuffix(LEGACY_SUFFIX)
    }

    fun title(site: String, suffix: String): String {
        val name = siteName(site).ifBlank { site }
        return if (suffix.isNotBlank() && name.endsWith(suffix)) name else name + suffix
    }
}
