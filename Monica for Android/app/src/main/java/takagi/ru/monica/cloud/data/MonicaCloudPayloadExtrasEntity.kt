package takagi.ru.monica.cloud.data

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * Stores unknown Monica Cloud payload fields and flags that have no dedicated local column
 * (e.g., passkey favorite/trashed flags, secure item archived state) for lossless round-tripping.
 */
@Entity(
    tableName = "monica_cloud_payload_extras",
    primaryKeys = ["object_type", "local_id"],
)
data class MonicaCloudPayloadExtrasEntity(
    @ColumnInfo(name = "object_type")
    val objectType: String,
    @ColumnInfo(name = "local_id")
    val localId: Long,
    @ColumnInfo(name = "extras_json")
    val extrasJson: String,
)
