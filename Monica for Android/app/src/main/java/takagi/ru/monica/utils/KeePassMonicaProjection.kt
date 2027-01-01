package takagi.ru.monica.utils

import java.util.UUID
import takagi.ru.monica.keepass.KeePassNativeBrowserSnapshot

/** A null workspace means the exact cached browser instance is still current. */
internal class KeePassMonicaWorkspaceRead(
    val sourceBrowser: KeePassNativeBrowserSnapshot,
    val workspace: KeePassWorkspaceSnapshot?,
    val passwordProjection: KeePassMonicaPasswordProjection? = null,
)

/** Retain indexes and converted passwords, never the session or its credentials. */
internal class KeePassMonicaPasswordProjection(bundle: KeePassNativeProjectionBundle, workspace: KeePassWorkspaceSnapshot) {
    val databaseId = bundle.session.databaseId
    val hasRecycleBinMeta = bundle.hasRecycleBinMeta
    val hasReferences = bundle.resolutionContext != null
    val contexts = bundle.entries.associateBy { it.entry.uuid }
    val unique = contexts.size == bundle.entries.size
    val passwords = workspace.passwords
    val byUuid = passwords.associateBy { it.entryUuid }
    val supplemental = buildSet {
        workspace.secureItems.mapNotNullTo(this) { it.item.keepassEntryUuid }
        workspace.passkeys.mapTo(this) { it.first.toString() }
    }
}

/** Object identity is meaningful only inside one immutable native database lineage.
 * A password may simultaneously own an OTP or Passkey. Skip the other projections
 * only when the previous complete workspace proved there were none.
 */
internal class KeePassProjectionPlan private constructor(
    private val entries: List<EntryTraversalContext>,
    val changed: List<EntryTraversalContext>,
    private val reused: Map<UUID, KeePassEntryData>,
    val passwordOnly: Set<UUID>,
) {
    fun inFileOrder(converted: List<KeePassEntryData>): List<KeePassEntryData> {
        if (reused.isEmpty()) return converted
        val updates = converted.associateBy { it.entryUuid }
        return entries.mapNotNull { reused[it.entry.uuid] ?: updates[it.entry.uuid.toString()] }
    }

    companion object {
        fun forRevision(bundle: KeePassNativeProjectionBundle, previous: KeePassMonicaPasswordProjection?): KeePassProjectionPlan {
            val entries = bundle.entries
            fun rebuild() = KeePassProjectionPlan(entries, entries, emptyMap(), emptySet())
            // REF may target any field. Even deleting the last REF needs a fresh projection.
            if (previous == null || previous.databaseId != bundle.session.databaseId || !previous.unique ||
                previous.hasReferences || bundle.resolutionContext != null ||
                previous.hasRecycleBinMeta != bundle.hasRecycleBinMeta) return rebuild()
            val seen = HashSet<UUID>()
            val reused = HashMap<UUID, KeePassEntryData>()
            val passwordOnly = HashSet<UUID>()
            val changed = mutableListOf<EntryTraversalContext>()
            for (current in entries) {
                val uuid = current.entry.uuid
                if (!seen.add(uuid)) return rebuild()
                val old = previous.contexts[uuid]
                val password = previous.byUuid[uuid.toString()]
                if (old != null && password != null && old.entry === current.entry &&
                    old.groupPath == current.groupPath && old.groupUuid == current.groupUuid &&
                    old.isInRecycleBinByMeta == current.isInRecycleBinByMeta) {
                    reused[uuid] = password
                    if (password.entryUuid !in previous.supplemental) passwordOnly += uuid
                } else {
                    changed += current
                }
            }
            return KeePassProjectionPlan(entries, changed, reused, passwordOnly)
        }
    }
}
