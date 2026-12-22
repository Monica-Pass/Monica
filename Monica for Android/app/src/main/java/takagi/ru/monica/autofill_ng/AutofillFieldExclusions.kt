package takagi.ru.monica.autofill_ng

import android.view.autofill.AutofillId
import java.security.MessageDigest
import takagi.ru.monica.autofill_ng.EnhancedAutofillStructureParserV2.ParsedItem

internal class AutofillFieldExclusions(
    val signatureKey: String?,
    val ignoredIds: List<AutofillId>,
    val rejectRequest: Boolean,
    private val pendingKeys: Set<String>,
    val editorSignatures: Map<AutofillId, String> = emptyMap(),
) {
    fun newlyBlocked(blocked: Set<String>) = pendingKeys.any { it in blocked }
}

// Keep the existing form key for browser documents, segmented inputs and requests
// without a reliable editor. A native editor can outlive many different form shapes.
internal suspend fun resolveFieldExclusions(
    preferences: AutofillPreferences,
    packageName: String,
    activity: String?,
    nativeFieldKeys: Map<AutofillId, String>,
    targets: List<ParsedItem>,
    requestedId: AutofillId?,
    legacyKey: String?,
    native: Boolean,
): AutofillFieldExclusions {
    val signatures = mutableMapOf<AutofillId, String>()
    if (native && !activity.isNullOrBlank() && targets.none { it.textRule.part >= 0 }) {
        val digest = MessageDigest.getInstance("SHA-256")
        for (item in targets) {
            val editor = nativeFieldKeys[item.id] ?: continue
            val identity = "$packageName|$activity|$editor"
            signatures[item.id] = "native2:" + digest.digest(identity.toByteArray()).toHexString()
        }
    }
    val focus = targets.firstOrNull { it.id == requestedId } ?: targets.singleOrNull { it.isFocused }
        ?: targets.singleOrNull()
    val stable = focus?.let { signatures[it.id] }
    var blocked = preferences.blockedSignatures()
    if (legacyKey != null && legacyKey in blocked && stable != null && targets.size == 1) {
        blocked = preferences.upgradeBlockedSignature(legacyKey, stable)
    }
    if (legacyKey != null && legacyKey in blocked) {
        return AutofillFieldExclusions(legacyKey, targets.map { it.id }, true, emptySet())
    }
    val ignored = signatures.filterValues { it in blocked }.keys.toList()
    val pending = signatures.values.filterNotTo(mutableSetOf()) { it in blocked }
    if (legacyKey != null) pending += legacyKey
    return AutofillFieldExclusions(stable ?: legacyKey, ignored, focus != null && focus.id in ignored, pending, signatures)
}
