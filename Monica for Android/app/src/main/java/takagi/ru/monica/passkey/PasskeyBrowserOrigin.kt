package takagi.ru.monica.passkey

import android.content.Context
import androidx.credentials.provider.CallingAppInfo

/** AndroidX 1.6 requires an explicit browser signature allowlist for delegated origins. */
object PasskeyBrowserOrigin {
    fun read(context: Context, caller: CallingAppInfo?, allowUserTrusted: Boolean = false): String? {
        if (caller == null || !caller.isOriginPopulated()) return null
        // The user-facing consent explicitly covers physical keys. Other providers retain
        // their shipped certificate policy until they expose equivalent consent of their own.
        return runCatching {
            val allowlist = if (allowUserTrusted) TrustedBrowsers.allowlistJson(context)
                else context.assets.open("passkey_privileged_apps.json").bufferedReader().use { it.readText() }
            caller.getOrigin(allowlist)
        }
            .getOrNull()?.takeIf { it.isNotBlank() }
    }
}
