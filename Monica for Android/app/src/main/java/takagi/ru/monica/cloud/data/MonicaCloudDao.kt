package takagi.ru.monica.cloud.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface MonicaCloudDao {
    @Query("SELECT * FROM monica_cloud_links WHERE object_type = :objectType AND cloud_id = :cloudId LIMIT 1")
    suspend fun getLinkByCloudId(objectType: String, cloudId: String): MonicaCloudLinkEntity?

    @Query("SELECT * FROM monica_cloud_links WHERE object_type = :objectType AND local_id = :localId LIMIT 1")
    suspend fun getLinkByLocalId(objectType: String, localId: Long): MonicaCloudLinkEntity?

    @Query("SELECT * FROM monica_cloud_links WHERE object_type = :objectType")
    suspend fun getLinksByType(objectType: String): List<MonicaCloudLinkEntity>

    @Query("SELECT * FROM monica_cloud_links")
    suspend fun getAllLinks(): List<MonicaCloudLinkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLink(link: MonicaCloudLinkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLinks(links: List<MonicaCloudLinkEntity>)

    @Query("DELETE FROM monica_cloud_links WHERE object_type = :objectType AND cloud_id = :cloudId")
    suspend fun deleteLinkByCloudId(objectType: String, cloudId: String)

    @Query("DELETE FROM monica_cloud_links WHERE object_type = :objectType AND local_id = :localId")
    suspend fun deleteLinkByLocalId(objectType: String, localId: Long)

    @Query("DELETE FROM monica_cloud_links")
    suspend fun clearLinks()

    @Query("SELECT * FROM monica_cloud_payload_extras WHERE object_type = :objectType AND local_id = :localId LIMIT 1")
    suspend fun getExtras(objectType: String, localId: Long): MonicaCloudPayloadExtrasEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExtras(extras: MonicaCloudPayloadExtrasEntity)

    @Query("DELETE FROM monica_cloud_payload_extras WHERE object_type = :objectType AND local_id = :localId")
    suspend fun deleteExtras(objectType: String, localId: Long)

    @Query("DELETE FROM monica_cloud_payload_extras")
    suspend fun clearExtras()
}
