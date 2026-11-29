package takagi.ru.monica.data

import androidx.room.*

/** Recovery authority is encrypted; the local deletion receipt shares the source's Room transaction. */
@Entity(tableName = "passkey_transfer_states", indices = [Index(value = ["request_key"], unique = true)])
data class PasskeyTransferState(
    @PrimaryKey @ColumnInfo(name = "operation_id") val operationId: String,
    @ColumnInfo(name = "request_key") val requestKey: String,
    @ColumnInfo(name = "target_database_id") val targetDatabaseId: Long,
    // Retained completion is hidden from the recovery UI only after caller acknowledgment.
    @ColumnInfo(name = "completed") val completed: Boolean,
    @ColumnInfo(name = "encrypted_intent") val encryptedIntent: String,
)

@Dao
interface PasskeyTransferStateDao {
    @Query("SELECT * FROM passkey_transfer_states WHERE request_key = :key")
    suspend fun find(key: String): PasskeyTransferState?
    @Query("SELECT * FROM passkey_transfer_states WHERE operation_id = :id")
    suspend fun byOperation(id: String): PasskeyTransferState?
    @Query("SELECT * FROM passkey_transfer_states WHERE target_database_id = :id AND completed = 0")
    suspend fun pending(id: Long): List<PasskeyTransferState>
    @Upsert suspend fun save(state: PasskeyTransferState)
}
