package takagi.ru.monica.cloud.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

/**
 * Maps a Monica Cloud server object ID to a local Room record.
 *
 * Distinct [objectType] values prevent ID collisions across `password_entries`,
 * `secure_items`, `passkeys`, `categories`, and `attachments`.
 */
@Entity(
    tableName = "monica_cloud_links",
    primaryKeys = ["object_type", "cloud_id"],
    indices = [
        Index(
            value = ["object_type", "local_id"],
            name = "index_monica_cloud_links_object_type_local_id",
        ),
    ],
)
data class MonicaCloudLinkEntity(
    @ColumnInfo(name = "object_type")
    val objectType: String,
    @ColumnInfo(name = "cloud_id")
    val cloudId: String,
    @ColumnInfo(name = "local_id")
    val localId: Long,
    @ColumnInfo(name = "revision")
    val revision: String,
    @ColumnInfo(name = "content_hash")
    val contentHash: String,
    @ColumnInfo(name = "is_trashed")
    val isTrashed: Boolean,
    @ColumnInfo(name = "item_key_enc")
    val itemKeyEnc: String? = null,
) {
    companion object {
        const val TYPE_FOLDER = "folder"
        const val TYPE_PASSWORD = "password"
        const val TYPE_SECURE_ITEM = "secure"
        const val TYPE_PASSKEY = "passkey"
        const val TYPE_ATTACHMENT = "attachment"
    }
}
