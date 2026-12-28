package takagi.ru.monica.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    /** Include hidden/unavailable mirrors when checking local folder ownership. */
    @Query("""
        SELECT EXISTS(SELECT 1 FROM password_entries WHERE categoryId = :categoryId AND
            (keepassDatabaseId IS NOT NULL OR mdbx_database_id IS NOT NULL OR bitwarden_vault_id IS NOT NULL))
        OR EXISTS(SELECT 1 FROM secure_items WHERE categoryId = :categoryId AND
            (keepass_database_id IS NOT NULL OR mdbx_database_id IS NOT NULL OR bitwarden_vault_id IS NOT NULL))
        OR EXISTS(SELECT 1 FROM passkeys WHERE trashedAt IS NULL AND category_id = :categoryId AND
            (keepass_database_id IS NOT NULL OR mdbx_database_id IS NOT NULL OR bitwarden_vault_id IS NOT NULL))
    """)
    suspend fun hasExternalEntries(categoryId: Long): Boolean

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC")
    suspend fun getDeviceSyncCategories(): List<Category>
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC")
    fun getAllCategories(): Flow<List<Category>>

    @Query("SELECT * FROM categories WHERE name = :name ORDER BY sortOrder DESC, id DESC LIMIT 2")
    suspend fun findByNameForRestore(name: String): List<Category>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(category: Category): Long

    @Update
    suspend fun update(category: Category)

    @Delete
    suspend fun delete(category: Category)
    
    @Query("UPDATE categories SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)
    
    // =============== Bitwarden 文件夹关联相关方法 ===============
    
    /**
     * 获取关联了 Bitwarden 的分类
     */
    @Query("SELECT * FROM categories WHERE bitwarden_vault_id = :vaultId ORDER BY sortOrder ASC")
    fun getCategoriesByVault(vaultId: Long): Flow<List<Category>>

    @Query("SELECT * FROM categories WHERE mdbx_database_id = :databaseId ORDER BY sortOrder ASC")
    fun getCategoriesByMdbxDatabase(databaseId: Long): Flow<List<Category>>
    
    /**
     * 获取关联了特定 Bitwarden Folder 的分类
     */
    @Query("SELECT * FROM categories WHERE bitwarden_folder_id = :folderId LIMIT 1")
    suspend fun getCategoryByBitwardenFolderId(folderId: String): Category?
    
    /**
     * 获取所有关联了 Bitwarden 的分类（同步版本）
     */
    @Query("SELECT * FROM categories WHERE bitwarden_vault_id IS NOT NULL ORDER BY sortOrder ASC")
    suspend fun getBitwardenLinkedCategoriesSync(): List<Category>
    
    /**
     * 关联分类到 Bitwarden Folder
     */
    @Query("UPDATE categories SET bitwarden_vault_id = :vaultId, bitwarden_folder_id = :folderId, sync_item_types = :syncTypes WHERE id = :categoryId")
    suspend fun linkToBitwarden(categoryId: Long, vaultId: Long, folderId: String, syncTypes: String?)

    @Query("UPDATE categories SET mdbx_database_id = :databaseId WHERE id = :categoryId")
    suspend fun linkToMdbx(categoryId: Long, databaseId: Long)
    
    /**
     * 解除 Bitwarden 关联
     */
    @Query("UPDATE categories SET bitwarden_vault_id = NULL, bitwarden_folder_id = NULL, sync_item_types = NULL WHERE id = :categoryId")
    suspend fun unlinkFromBitwarden(categoryId: Long)

    @Query("UPDATE categories SET mdbx_database_id = NULL WHERE id = :categoryId")
    suspend fun unlinkFromMdbx(categoryId: Long)
    
    /**
     * 解除关联到特定文件夹的所有分类
     */
    @Query("UPDATE categories SET bitwarden_vault_id = NULL, bitwarden_folder_id = NULL, sync_item_types = NULL WHERE bitwarden_folder_id = :folderId")
    suspend fun unlinkByFolderId(folderId: String)

    @Query("UPDATE categories SET bitwarden_vault_id = NULL, bitwarden_folder_id = NULL, sync_item_types = NULL WHERE bitwarden_vault_id = :vaultId")
    suspend fun unlinkByVaultId(vaultId: Long)

    /**
     * 更新同步类型
     */
    @Query("UPDATE categories SET sync_item_types = :syncTypes WHERE id = :categoryId")
    suspend fun updateSyncTypes(categoryId: Long, syncTypes: String?)
    
    /**
     * 根据 ID 获取分类
     */
    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getCategoryById(id: Long): Category?
}
