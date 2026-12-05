package takagi.ru.monica.passkey

import android.content.Context
import androidx.credentials.provider.CallingAppInfo

/** AndroidX 1.6 requires an explicit browser signature allowlist for delegated origins. */
object PasskeyBrowserOrigin {
    fun read(context: Context, caller: CallingAppInfo?): String? {
        if (caller == null || !caller.isOriginPopulated()) return null
        // Built-in allowlist plus browsers the user explicitly trusted in Monica.
        return runCatching { caller.getOrigin(TrustedBrowsers.allowlistJson(context)) }
            .getOrNull()?.takeIf { it.isNotBlank() }
    }
}
