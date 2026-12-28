package takagi.ru.monica.ui.timeline

import android.content.res.Resources
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import takagi.ru.monica.R
import takagi.ru.monica.data.LoginTimelineChange
import takagi.ru.monica.data.LoginTimelineRow
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.keepass.KeePassMonicaPasswordStore
import takagi.ru.monica.keepass.KeePassNativeEntryKind

internal enum class EventKind(val filter: Int, val description: Int) {
    NOTE(R.string.tl_notes, R.string.tl_updated),
    EDIT(R.string.tl_ui_kind_edit, R.string.tl_ui_kind_edit),
    PASSWORD(R.string.tl_ui_kind_password, R.string.tl_changed),
    DELETE(R.string.tl_ui_kind_delete, R.string.tl_deleted),
    CREATE(R.string.tl_ui_kind_create, R.string.tl_created),
    RESTORE(R.string.tl_ui_kind_restore, R.string.tl_ui_kind_restore),
    SYNC(R.string.tl_ui_kind_sync, R.string.tl_synced),
}

internal data class TimelineEvent(
    val id: String,
    val day: LocalDate,
    val time: String,
    val itemId: String,
    val title: String,
    val vault: String,
    val source: String,
    val summary: String,
    val kind: EventKind,
    val timestamp: Long,
    val noteId: Long? = null,
    val inTrash: Boolean = false,
    val itemType: Int? = null,
)

internal data class TimelineSource(
    val name: String,
    val lastSync: Long? = null,
    val kind: TimelineSourceKind? = null,
) {
    fun resolvedKind(vaultKey: String): TimelineSourceKind = kind ?: timelineSourceKindForVaultKey(vaultKey)
}

internal fun timelineEvents(
    resources: Resources,
    sources: Map<String, TimelineSource>,
    logins: List<LoginTimelineRow>,
    changes: List<LoginTimelineChange>,
    keepass: Map<Long, KeePassMonicaPasswordStore.Snapshot>,
    mdbx: List<PasswordEntry>,
): List<TimelineEvent> {
    val records = mutableListOf<TimelineEvent>()
    val zone = ZoneId.systemDefault()
    val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    var type: Int? = null
    fun add(vault: String, item: String, title: String, kind: EventKind, timestamp: Long?,
            key: String, noteId: Long? = null, inTrash: Boolean = false) {
        val source = sources[vault] ?: return
        if (timestamp == null || timestamp <= 0L) return
        val local = Instant.ofEpochMilli(timestamp).atZone(zone)
        val label = if (kind == EventKind.RESTORE && noteId != null) R.string.tl_restored else kind.description
        records += TimelineEvent("$vault:$item:$key", local.toLocalDate(), clock.format(local), item,
            title, vault, source.name, resources.getString(label), kind, timestamp, noteId, inTrash, type)
    }

    sources.forEach { (vault, source) ->
        add(vault, "sync", source.name, EventKind.SYNC, source.lastSync, "sync")
    }
    val history = changes.groupBy { it.itemId }
    for (entry in logins) {
        type = timelineType(entry.loginType)
        val vault = entry.bitwardenId?.let { "bitwarden_$it" } ?: "local"
        val item = entry.id.toString()
        val deleted = entry.deletedAt != null
        add(vault, item, entry.title, EventKind.CREATE, entry.createdAt, "created")
        var hasDeletion = false
        for (change in history[entry.id].orEmpty()) {
            if (entry.bitwardenId != null && change.operation != "PASSWORD") continue
            val kind = when (change.operation) {
                "NOTE" -> EventKind.NOTE
                "EDIT" -> EventKind.EDIT
                "RESTORE", "UNDELETE" -> EventKind.RESTORE
                "DELETE" -> EventKind.DELETE
                "PASSWORD" -> EventKind.PASSWORD
                else -> continue
            }
            if (kind == EventKind.DELETE) hasDeletion = true
            val noteId = change.id.takeIf { change.operation == "NOTE" || change.operation == "RESTORE" }
            add(vault, item, entry.title, kind, change.timestamp, "${change.operation}:${change.id}", noteId, deleted)
        }
        if (!hasDeletion) add(vault, item, entry.title, EventKind.DELETE, entry.deletedAt, "deleted", inTrash = true)
        if (entry.bitwardenId != null && entry.updatedAt > entry.createdAt) {
            add(vault, item, entry.title, EventKind.EDIT, entry.updatedAt, "updated")
        }
    }
    // Native KDBX versions are read-only here. Never project protected field values into timeline state.
    for ((id, snapshot) in keepass) {
        val vault = "keepass_$id"
        for (entry in snapshot.browser.entries) {
            type = timelineType(entry.kind.name) ?: continue
            val item = "${entry.identity.entryUuid}:${entry.occurrenceIndex}"
            val created = entry.times?.creationTime?.toEpochMilli()
            add(vault, item, entry.title, EventKind.CREATE, created, "created")
            val modifications = entry.history.mapNotNull { it.times?.lastModificationTime?.toEpochMilli() } +
                listOfNotNull(entry.times?.lastModificationTime?.toEpochMilli())
            modifications.distinct().filter { it != created }.forEach { time ->
                add(vault, item, entry.title, EventKind.EDIT, time, "edit:$time")
            }
        }
    }
    for (entry in mdbx) {
        type = timelineType(entry.loginType) ?: continue
        val vault = "mdbx_${entry.mdbxDatabaseId}"
        val item = entry.id.toString()
        add(vault, item, entry.title, EventKind.CREATE, entry.createdAt.time, "created")
        if (entry.updatedAt.after(entry.createdAt)) add(vault, item, entry.title, EventKind.EDIT, entry.updatedAt.time, "updated")
    }
    return records.sortedByDescending { it.timestamp }
}
