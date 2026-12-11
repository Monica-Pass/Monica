package takagi.ru.monica.keepass

import java.net.URLDecoder

/** Old overview rows used unescaped names. A spelling is usable only if it names one native group. */
internal fun <T : Any> uniqueKeePassFolderReadPaths(groups: List<T>, pathOf: (T) -> String?): Map<String, T?> =
    buildMap {
        fun register(path: String, group: T) {
            put(path, if (containsKey(path)) null else group)
        }
        for (group in groups) {
            val path = pathOf(group)?.takeIf { it.isNotBlank() } ?: continue
            register(path, group)
            if ('%' !in path) continue
            val old = try { URLDecoder.decode(path.replace("+", "%2B"), "UTF-8") }
                catch (_: IllegalArgumentException) { continue }
            if (old != path) register(old, group)
        }
    }
