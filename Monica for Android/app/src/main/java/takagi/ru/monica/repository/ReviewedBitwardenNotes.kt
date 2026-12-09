package takagi.ru.monica.repository

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.security.MessageDigest
import java.util.UUID
import takagi.ru.monica.R
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.EmbeddedWalletContent
import takagi.ru.monica.data.model.NoteData
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager

/** One user decision for one destination. Review retains a digest, never a note body.
 * The existing transfer writer and its compatibility field commit together in Room. */
internal class ReviewedBitwardenNotes private constructor(
    private val context: Context, private val vaultId: Long,
    private val entries: Map<Long, Source>, private val accountGeneration: Long,
    private val appGeneration: Long, private val dataGeneration: Long,
) {
    private data class Source(val noteId: Long, val stamp: List<Byte>?)
    val canPreserve get() = entries.values.all { it.stamp != null }
    var preserve = false
        private set
    fun choose(includeNote: Boolean) { check(!includeNote || canPreserve); preserve = includeNote }
    fun covers(id: Long) = id in entries

    private val db = PasswordDatabase.getDatabase(context)
    private fun requireSession() {
        val accounts = BitwardenRepository.getInstance(context)
        check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == appGeneration &&
            SecurityManager.dataReadGeneration.value == dataGeneration && accounts.isVaultUnlocked(vaultId) &&
            accounts.getVaultSessionGeneration(vaultId) == accountGeneration) { context.getString(R.string.exchange_destination_unlock) }
    }

    private suspend fun current(id: Long): EmbeddedWalletContent.Snapshot? {
        requireSession()
        val source = entries.getValue(id)
        val row = db.passwordEntryDao().getPasswordEntryById(id)
        check(row != null && !row.isDeleted && row.isLocalOnlyEntry() && row.boundNoteId == source.noteId &&
            row.ssoRefEntryId == null) { context.getString(R.string.transfer_binding_changed) }
        val snapshot = snapshotFor(context, row)
        check(digest(snapshot) == source.stamp) { context.getString(R.string.transfer_binding_changed) }
        return snapshot
    }

    suspend fun requireCurrent() = withContext(Dispatchers.IO) { entries.keys.forEach { current(it) }; requireSession() }

    suspend fun write(sources: List<PasswordEntry>, target: Long, writer: suspend () -> List<Long>): List<Long> {
        val relevant = sources.filter { covers(it.id) }
        if (relevant.isEmpty()) return writer()
        check(target == vaultId)
        return db.withTransaction {
            val snapshots = relevant.associate { it.id to current(it.id) }
            val ids = writer()
            check(ids.size == sources.size)
            sources.zip(ids).forEach { (source, id) ->
                if (preserve && source.id in snapshots) {
                    val dest = requireNotNull(db.passwordEntryDao().getPasswordEntryById(id))
                    check(dest.bitwardenVaultId == vaultId && dest.bitwardenCipherId.isNullOrBlank() &&
                        dest.boundNoteId == entries.getValue(source.id).noteId)
                    val fields = db.customFieldDao().getFieldsByEntryIdSync(id)
                    check(fields.none { it.title == fieldName })
                    val content = checkNotNull(snapshots[source.id]).raw
                    val payload = JsonObject(content + mapOf("id" to JsonPrimitive(UUID.randomUUID().toString()), marker to JsonPrimitive(true)))
                    db.customFieldDao().insert(CustomField(entryId = id, title = fieldName, value = payload.toString(),
                        isProtected = true, sortOrder = fields.size))
                }
            }
            currentCoroutineContext().ensureActive()
            requireSession()
            ids
        }
    }

    companion object {
        private val fieldName = EmbeddedWalletContent.fieldName(EmbeddedWalletContent.Kind.NOTE)
        private const val marker = "fromBoundNote"
        private const val maxFieldBytes = 5000 // Limit the complete UTF-8 envelope, including its metadata.
        private const val comparisonId = "00000000-0000-4000-8000-000000000000"
        private fun digest(snapshot: EmbeddedWalletContent.Snapshot?) =
            snapshot?.let { MessageDigest.getInstance("SHA-256").digest(it.encode().toByteArray()).toList() }

        private fun localSnapshot(context: Context, row: SecureItem): EmbeddedWalletContent.Snapshot? {
            if (row.itemType != ItemType.NOTE || !row.isLocalOnlyItem() || row.isDeleted) return null
            val security = SecurityManager(context)
            val plain = runCatching { row.copy(itemData = security.decryptDataIfMonicaCiphertext(row.itemData),
                notes = security.decryptDataIfMonicaCiphertext(row.notes),
                imagePaths = security.decryptDataIfMonicaCiphertext(row.imagePaths)) }.getOrNull() ?: return null
            return portableSnapshot(plain)
        }

        private fun portableSnapshot(plain: SecureItem): EmbeddedWalletContent.Snapshot? {
            if (plain.imagePaths.isNotBlank() && runCatching { Json.parseToJsonElement(plain.imagePaths) }.getOrNull() != JsonArray(emptyList())) return null
            // Only known, self-contained note payloads. Never package an attachment handle,
            // a local file reference or an opaque extension by guessing its meaning.
            val note = runCatching { Json.decodeFromString<NoteData>(plain.itemData) }.getOrNull() ?: return null
            if ("monica-image://" in note.content || "monica-image://" in plain.notes) return null
            val snapshot = EmbeddedWalletContent.create(plain, comparisonId)
            val wireSize = JsonObject(snapshot.raw + (marker to JsonPrimitive(true))).toString().toByteArray().size
            return snapshot.takeIf { wireSize <= maxFieldBytes }
        }

        private suspend fun snapshotFor(context: Context, row: PasswordEntry): EmbeddedWalletContent.Snapshot? {
            val db = PasswordDatabase.getDatabase(context)
            if (row.loginType.equals("ssh_key", true) || row.bitwardenCipherType != 1 ||
                db.customFieldDao().getFieldsByEntryIdSync(row.id).any { it.title == fieldName }) return null
            val note = row.boundNoteId?.let { db.secureItemDao().getItemById(it) } ?: return null
            if (AttachmentContainer.facade(context).listBySecureItem(note.id).isNotEmpty()) return null
            return localSnapshot(context, note)
        }

        suspend fun prepare(context: Context, vault: Long, rows: List<PasswordEntry>): ReviewedBitwardenNotes =
            withContext(Dispatchers.IO) {
                val accounts = BitwardenRepository.getInstance(context)
                val generation = accounts.getVaultSessionGeneration(vault)
                val app = SessionManager.lockGeneration.value
                val data = SecurityManager.dataReadGeneration.value
                val owned = rows.associate { row ->
                    check(row.isLocalOnlyEntry() && row.ssoRefEntryId == null && row.boundNoteId != null)
                    row.id to Source(checkNotNull(row.boundNoteId), digest(snapshotFor(context, row)))
                }
                ReviewedBitwardenNotes(context.applicationContext, vault, owned, generation, app, data).also { it.requireSession() }
            }

        /** Only our explicitly marked, complete snapshot can become an independent local note.
         * Never resolve a foreign row ID, merge by title, or overwrite a subsequently edited note. */
        suspend fun restoreReturnedLink(context: Context, destinationId: Long) {
            val db = PasswordDatabase.getDatabase(context)
            db.withTransaction {
                val owner = requireNotNull(db.passwordEntryDao().getPasswordEntryById(destinationId))
                check(owner.isLocalOnlyEntry())
                val field = db.customFieldDao().getFieldsByEntryIdSync(owner.id).singleOrNull { it.title == fieldName }
                    ?.takeIf { it.isProtected && it.value.toByteArray().size <= maxFieldBytes } ?: return@withTransaction
                val snapshot = (EmbeddedWalletContent.read(field.value) as? EmbeddedWalletContent.ReadResult.Available)?.snapshot
                    ?: return@withTransaction
                if (snapshot.kind != EmbeddedWalletContent.Kind.NOTE || snapshot.raw[marker] != JsonPrimitive(true) ||
                    snapshot.assets.isNotEmpty() || snapshot.raw.keys != setOf("version","id","kind","title","notes","favorite","data","assets",marker)) return@withTransaction
                val material = SecureItem(itemType = ItemType.NOTE, title = snapshot.title, notes = snapshot.notes,
                    itemData = snapshot.itemData.toString(), isFavorite = snapshot.raw["favorite"] == JsonPrimitive(true))
                // Unknown versions, malformed data and future fields stay intact on the password.
                val canonical = portableSnapshot(material) ?: return@withTransaction
                if ((snapshot.raw - marker - "id") != (canonical.raw - "id")) return@withTransaction
                val existing = owner.boundNoteId?.let { db.secureItemDao().getItemById(it) }
                if (existing != null && !existing.isDeleted) {
                    if (localSnapshot(context, existing)?.raw != canonical.raw) return@withTransaction
                } else {
                    val newNote = db.secureItemDao().insertItem(material)
                    db.passwordEntryDao().updateBoundNoteId(owner.id, newNote)
                }
                db.customFieldDao().deleteById(field.id)
            }
        }
    }
}
