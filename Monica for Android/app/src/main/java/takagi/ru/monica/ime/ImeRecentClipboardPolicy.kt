package takagi.ru.monica.ime

import java.security.MessageDigest

internal data class ImeClipboardToken(val copiedAt: Long, val digest: String)

/** UI retains only a bounded preview; the full clip is read again when the user pastes. */
internal data class ImeClipboardSuggestion(val token: ImeClipboardToken, val preview: String?)

internal object ImeRecentClipboardPolicy {
    const val LifetimeMillis = 120_000L
    const val MaxTextLength = 100_000

    fun remainingMillis(copiedAt: Long, now: Long): Long =
        if (copiedAt <= 0 || copiedAt > now || now - copiedAt >= LifetimeMillis) 0
        else LifetimeMillis - (now - copiedAt)

    fun suggestion(text: String, copiedAt: Long, now: Long, sensitive: Boolean): ImeClipboardSuggestion? {
        if (text.isEmpty() || text.length > MaxTextLength || remainingMillis(copiedAt, now) == 0L) return null
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return ImeClipboardSuggestion(
            token = ImeClipboardToken(copiedAt, digest),
            preview = if (sensitive) null else text.take(160).map {
                if (it.isWhitespace() || it.isISOControl()) ' ' else it
            }.joinToString("")
        )
    }
}
