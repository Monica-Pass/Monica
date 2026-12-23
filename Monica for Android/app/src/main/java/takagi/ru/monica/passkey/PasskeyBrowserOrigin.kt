package takagi.ru.monica.passkey

import android.content.Context
import androidx.credentials.provider.CallingAppInfo
import takagi.ru.monica.passkey.hardware.HardwareRequestOrigin

/** AndroidX 1.6 requires an explicit signature allowlist for delegated origins. */
object PasskeyBrowserOrigin {

    @Volatile
    private var cachedBuiltInAllowlist: String? = null

    internal fun builtInAllowlistJson(context: Context): String =
        cachedBuiltInAllowlist ?: synchronized(this) {
            cachedBuiltInAllowlist ?: context.applicationContext.assets
                .open("passkey_privileged_apps.json")
                .bufferedReader()
                .use { it.readText() }
                .also { cachedBuiltInAllowlist = it }
        }

    enum class Scope {
        BUILT_IN_ONLY,
        HARDWARE,
        SOFTWARE,
    }

    data class ResolvedDelegatedOrigin(
        val origin: String,
        val userTrusted: Boolean,
    )

    fun read(context: Context, caller: CallingAppInfo?, allowUserTrusted: Boolean = false): String? =
        read(context, caller, if (allowUserTrusted) Scope.HARDWARE else Scope.BUILT_IN_ONLY)

    fun read(context: Context, caller: CallingAppInfo?, scope: Scope): String? =
        resolve(context, caller, scope)?.origin

    fun resolve(context: Context, caller: CallingAppInfo?, scope: Scope): ResolvedDelegatedOrigin? {
        if (caller == null || !caller.isOriginPopulated()) return null
        val builtInAllowlist = runCatching { builtInAllowlistJson(context) }.getOrNull() ?: return null
        val builtInOrigin = runCatching { caller.getOrigin(builtInAllowlist) }
            .getOrNull()?.takeIf { it.isNotBlank() }
        if (builtInOrigin != null) {
            return ResolvedDelegatedOrigin(builtInOrigin, userTrusted = false)
        }
        if (scope == Scope.BUILT_IN_ONLY) return null
        val trustedScope = when (scope) {
            Scope.HARDWARE -> TrustedBrowsers.Scope.HARDWARE
            Scope.SOFTWARE -> TrustedBrowsers.Scope.SOFTWARE
            Scope.BUILT_IN_ONLY -> return null
        }
        val userOrigin = runCatching {
            caller.getOrigin(TrustedBrowsers.allowlistJson(context, trustedScope))
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return ResolvedDelegatedOrigin(userOrigin, userTrusted = true)
    }

    /**
     * Reads a delegated origin for software passkey ceremonies.
     * Built-in privileged callers retain existing behavior; user-trusted callers must
     * pass strict HTTPS + PSL + RP ID validation via [HardwareRequestOrigin.requireWebOrigin].
     */
    fun readVerifiedForSoftware(
        context: Context,
        caller: CallingAppInfo?,
        rpId: String?,
    ): ResolvedDelegatedOrigin? {
        val resolved = resolve(context, caller, Scope.SOFTWARE) ?: return null
        if (!resolved.userTrusted) return resolved
        val validated = validateUserTrustedOrigin(context, resolved.origin, rpId) ?: return null
        return ResolvedDelegatedOrigin(validated, userTrusted = true)
    }

    internal fun validateUserTrustedOrigin(
        context: Context,
        origin: String,
        rpId: String?,
    ): String? {
        val targetRpId = rpId?.trim().takeUnless { it.isNullOrEmpty() } ?: return null
        return runCatching {
            val rules = HardwareRequestOrigin.publicSuffixRules(context)
            HardwareRequestOrigin.requireWebOrigin(targetRpId, origin, rules)
        }.getOrNull()
    }

    internal fun formatCallingAppDisplay(context: Context, packageName: String?): String? {
        val pkg = packageName?.trim().takeUnless { it.isNullOrEmpty() } ?: return null
        val label = runCatching {
            val info = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(info).toString().trim()
        }.getOrNull()?.takeIf { it.isNotEmpty() && it != pkg }
        return if (label != null) "$label\n$pkg" else pkg
    }
}
