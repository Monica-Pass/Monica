package takagi.ru.monica.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

// HOTP usage changes updatedAt. Authenticator positions follow saved ranks and
// stable creation/ID keys; other item types retain modification-time ordering.
private const val SECURE_ITEM_TYPED_DISPLAY_ORDER =
    "isFavorite DESC, sortOrder ASC, " +
    "CASE WHEN itemType = 'TOTP' THEN createdAt ELSE updatedAt END DESC, " +
    "CASE WHEN itemType = 'TOTP' THEN id ELSE 0 END ASC"

/**
 * Data Access Object for secure items (TOTP, Bank Cards, Documents)
 */
@Dao
interface SecureItemDao {
    /** Only local visibility metadata, never a source of native wallet values. */
    @Query("""
        SELECT CASE
            WHEN mdbx_native_ref IS NOT NULL AND replica_group_id IS NOT NULL THEN replica_group_id
            WHEN itemType = 'BANK_CARD' THEN CASE WHEN replica_group_id GLOB 'card:*' AND LENGTH(replica_group_id) > 5 THEN replica_group_id ELSE 'card:' || id END
            WHEN itemType = 'DOCUMENT' THEN CASE WHEN replica_group_id GLOB 'document-ref:*' AND LENGTH(replica_group_id) > 13 THEN replica_group_id ELSE 'document-ref:' || id END
            WHEN itemType = 'BILLING_ADDRESS' THEN CASE WHEN replica_group_id GLOB 'billing-address:*' AND LENGTH(replica_group_id) > 16 THEN replica_group_id ELSE 'billing-address:' || id END
            ELSE '' END
        FROM secure_items WHERE mdbx_database_id = :databaseId AND (isDeleted = 1 OR isArchived = 1)
    """)
    suspend fun getSuppressedMdbxAutofillObjectIds(databaseId: Long): List<String>

    @Query("SELECT * FROM secure_items WHERE mdbx_database_id IS NULL AND bitwarden_vault_id IS NULL AND keepass_database_id IS NULL ORDER BY id")
    suspend fun getDeviceSyncLocalItems(): List<SecureItem>
    
    // 获取所有项目（排除已删除）
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND (isDeleted = 0 AND isArchived = 0) ORDER BY updatedAt DESC")
    fun getAllItems(): Flow<List<SecureItem>>

    /** Data operations must include archived rows; getAllItems is the active display feed. */
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND isDeleted = 0 ORDER BY updatedAt DESC")
    fun getAllItemsIncludingArchived(): Flow<List<SecureItem>>

    @Query("""
        SELECT id, itemType, keepass_database_id, keepass_entry_uuid, keepass_group_uuid,
               keepass_group_path, bitwarden_vault_id, bitwarden_cipher_id,
               bitwarden_revision_date, bitwarden_folder_id, bitwarden_local_modified,
               sync_status, mdbx_database_id
        FROM secure_items
        WHERE isDeleted = 0 AND itemType != 'PASSWORD'
          AND (:itemType IS NULL OR itemType = :itemType)
        ORDER BY id
    """)
    suspend fun getBackupItemMetadata(itemType: ItemType? = null): List<SecureItemBackupMetadata>

    /** Keep selection and payload reads in one snapshot; archived local rows are backed up too. */
    @Transaction
    suspend fun getLocalItemsIncludingArchived(types: Set<ItemType>? = null): List<SecureItem> {
        if (types?.isEmpty() == true) return emptyList()
        val ids = getBackupItemMetadata(types?.singleOrNull())
            .filter { (types == null || it.itemType in types) && it.isLocalOnlyItem() }.map { it.id }
        // Stay below SQLite's bind limit even on older Android versions.
        return ids.chunked(900).flatMap { getItemsByIds(it) }.sortedBy { it.id }
    }

    @Query("SELECT * FROM secure_items WHERE isDeleted = 0 AND isArchived = 1 AND keepass_database_id IS NULL AND mdbx_database_id IS NULL ORDER BY archivedAt DESC, updatedAt DESC")
    fun getArchivedItems(): Flow<List<SecureItem>>

    /** Lightweight invalidation key for cached authenticator and card projections. */
    @Query("SELECT COUNT(*) || ':' || COALESCE(MAX(updatedAt), '') FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND (isDeleted = 0 AND isArchived = 0) ")
    fun observeActiveItemRevision(): Flow<String>
    
    // 根据类型获取项目（排除已删除）
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND (isDeleted = 0 AND isArchived = 0 AND itemType = :type) ORDER BY $SECURE_ITEM_TYPED_DISPLAY_ORDER")
    fun getItemsByType(type: ItemType): Flow<List<SecureItem>>

    @Query("UPDATE secure_items SET categoryId = NULL WHERE categoryId = :categoryId")
    suspend fun removeCategoryFromItems(categoryId: Long)
    
    // 搜索项目（排除已删除）
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND (isDeleted = 0 AND isArchived = 0 AND (title LIKE '%' || :query || '%' OR notes LIKE '%' || :query || '%')) ORDER BY updatedAt DESC")
    fun searchItems(query: String): Flow<List<SecureItem>>
    
    // 根据类型搜索（排除已删除）
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND (isDeleted = 0 AND isArchived = 0 AND itemType = :type AND (title LIKE '%' || :query || '%' OR notes LIKE '%' || :query || '%')) ORDER BY isFavorite DESC, updatedAt DESC")
    fun searchItemsByType(type: ItemType, query: String): Flow<List<SecureItem>>
    
    // 获取收藏项目（排除已删除）
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND (isDeleted = 0 AND isArchived = 0 AND isFavorite = 1) ORDER BY updatedAt DESC")
    fun getFavoriteItems(): Flow<List<SecureItem>>
    
    // 根据ID获取项目
    @Query("SELECT * FROM secure_items WHERE id = :id")
    suspend fun getItemById(id: Long): SecureItem?

    @Query("SELECT * FROM secure_items WHERE id IN (:ids)")
    suspend fun getItemsByIds(ids: List<Long>): List<SecureItem>

    @Query(
        """
        SELECT * FROM secure_items
        WHERE id > :afterId
          AND itemType = :itemType
          AND itemData != '' AND length(itemData) <= 1048576
          AND substr(ltrim(itemData), 1, 4) != 'MDK|'
          AND substr(ltrim(itemData), 1, 3) NOT IN ('C2|', 'V2|')
          AND keepass_database_id IS NULL AND mdbx_database_id IS NULL AND bitwarden_vault_id IS NULL
        ORDER BY id ASC
        LIMIT :limit
        """
    )
    suspend fun getItemDataMigrationBatch(
        itemType: ItemType,
        afterId: Long,
        limit: Int
    ): List<SecureItem>

    @Query("UPDATE secure_items SET itemData = :itemData WHERE id = :id")
    suspend fun updateItemData(id: Long, itemData: String)

    @Query("UPDATE secure_items SET itemData = :replacement WHERE id = :id AND itemData = :expected")
    suspend fun compareAndSetItemData(id: Long, expected: String, replacement: String): Int

    /** Synchronous methods are used only inside the migration's IO transaction. */
    @Query("SELECT * FROM secure_items WHERE id = :id")
    fun getItemForSensitiveMigration(id: Long): SecureItem?

    @Query("UPDATE secure_items SET itemData = :replacement WHERE id = :id AND itemData = :expected")
    fun compareAndSetItemDataForSensitiveMigration(id: Long, expected: String, replacement: String): Int


    @Query(
        """
        SELECT * FROM secure_items
        WHERE itemType = 'NOTE'
          AND (instr(itemData, 'MDK|') > 0 OR instr(itemData, 'C2|') > 0 OR instr(itemData, 'V2|') > 0)
        """
    )
    suspend fun getNotesContainingCiphertext(): List<SecureItem>

    @Query(
        """
        UPDATE secure_items SET itemData = :itemData, notes = :notes
        WHERE id = :id AND itemData = :expectedItemData AND notes = :expectedNotes
        """
    )
    suspend fun compareAndSetNoteData(
        id: Long,
        expectedItemData: String,
        expectedNotes: String,
        itemData: String,
        notes: String
    ): Int

    @Query(
        """
        SELECT * FROM secure_items
        WHERE keepass_database_id = :databaseId
          AND keepass_entry_uuid = :entryUuid
        LIMIT 1
        """
    )
    suspend fun findByKeePassEntryUuid(databaseId: Long, entryUuid: String): SecureItem?

    // 监听指定ID的项目变化
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND (id = :id) ")
    fun observeItemById(id: Long): Flow<SecureItem?>
    
    // 插入项目
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: SecureItem): Long

    @Transaction
    suspend fun insertItems(items: List<SecureItem>): List<SecureItem> {
        val persistedItems = items.zip(items.map { insertItem(it) }).map { (item, id) ->
            item.withPersistedMdbxIdentity(id)
        }
        val itemsWithGeneratedReplicaIds = persistedItems.filterIndexed { index, item ->
            item.replicaGroupId != items[index].replicaGroupId
        }
        if (itemsWithGeneratedReplicaIds.isNotEmpty()) {
            updateItems(itemsWithGeneratedReplicaIds)
        }
        return persistedItems
    }

    private fun SecureItem.withPersistedMdbxIdentity(id: Long): SecureItem {
        if (mdbxDatabaseId == null) return copy(id = id)
        val prefix = when (itemType) {
            ItemType.NOTE -> "note"
            ItemType.TOTP -> "totp"
            ItemType.BANK_CARD -> "card"
            ItemType.DOCUMENT -> "document-ref"
            ItemType.BILLING_ADDRESS -> "billing-address"
            ItemType.PAYMENT_ACCOUNT -> "payment-account"
            ItemType.PASSWORD -> "password"
        }
        return copy(
            id = id,
            replicaGroupId = replicaGroupId
                ?.takeIf { it.startsWith("$prefix:") }
                ?: "$prefix:$id"
        )
    }
    
    // 更新项目
    @Update
    suspend fun updateItem(item: SecureItem)

    @Transaction
    suspend fun updateItems(items: List<SecureItem>) {
        items.forEach { updateItem(it) }
    }
    
    // 删除项目
    @Delete
    suspend fun deleteItem(item: SecureItem)
    
    // 根据ID删除
    @Query("DELETE FROM secure_items WHERE id = :id")
    suspend fun deleteItemById(id: Long)

    @Query("DELETE FROM secure_items WHERE id IN (:ids)")
    suspend fun deleteItemsByIds(ids: List<Long>)
    
    // 切换收藏状态
    @Query("UPDATE secure_items SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateFavoriteStatus(id: Long, isFavorite: Boolean)
    
    // 更新排序顺序
    @Query("UPDATE secure_items SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)
    
    // 批量更新排序顺序
    @Transaction
    suspend fun updateSortOrders(items: List<Pair<Long, Int>>) {
        items.forEach { (id, sortOrder) ->
            updateSortOrder(id, sortOrder)
        }
    }
    
    /**
     * 检查是否存在相同的安全项(根据itemType和title匹配)
     */
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND itemType = :itemType AND title = :title LIMIT 1")
    suspend fun findDuplicateItem(itemType: ItemType, title: String): SecureItem?
    
    /**
     * 获取指定类型的所有未删除项目（同步版本，用于智能重复检测）
     */
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND (itemType = :itemType AND isDeleted = 0 AND isArchived = 0) ")
    suspend fun getActiveItemsByTypeSync(itemType: ItemType): List<SecureItem>

    @Query("SELECT * FROM secure_items WHERE isDeleted = 0 AND isArchived = 0 AND keepass_database_id = :databaseId ORDER BY updatedAt DESC")
    suspend fun getByKeePassDatabaseIdSync(databaseId: Long): List<SecureItem>

    @Query(
      """
      UPDATE secure_items
      SET keepass_database_id = NULL,
        keepass_group_path = NULL,
        keepass_entry_uuid = NULL,
        keepass_group_uuid = NULL
      WHERE keepass_database_id = :databaseId
      """
    )
    suspend fun clearKeePassBindingForDatabase(databaseId: Long)

    @Query("DELETE FROM secure_items WHERE keepass_database_id = :databaseId")
    suspend fun deleteByKeePassDatabaseId(databaseId: Long)

    @Query(
        """
        UPDATE secure_items
        SET keepass_database_id = NULL,
            keepass_group_path = NULL,
            keepass_entry_uuid = NULL,
            keepass_group_uuid = NULL
        WHERE id IN (:ids)
        """
    )
    suspend fun clearKeePassBindingForIds(ids: List<Long>)

    @Query("""
        SELECT * FROM secure_items
        WHERE itemType = :itemType
          AND isDeleted = 0 AND isArchived = 0
          AND bitwarden_vault_id IS NULL
          AND keepass_database_id IS NULL
          AND mdbx_database_id IS NULL
    """)
    suspend fun getActiveLocalItemsByTypeSync(itemType: ItemType): List<SecureItem>

    @Query("""
        SELECT * FROM secure_items
        WHERE itemType = :type AND title = :title AND categoryId IS :categoryId
          AND isDeleted = 0 AND isArchived = 0
          AND bitwarden_vault_id IS NULL AND keepass_database_id IS NULL AND mdbx_database_id IS NULL
    """)
    suspend fun findLocalRestoreCandidates(type: ItemType, title: String, categoryId: Long?): List<SecureItem>

    /** Same local ownership and archive/deletion scope as the actual backup input. */
    suspend fun getLocalItemCountByType(itemType: ItemType): Int =
        getBackupItemMetadata(itemType).count { it.isLocalOnlyItem() }

    /**
     * 获取本地已删除项目数量（排除 Bitwarden、KeePass 和 MDBX 的数据）
     */
    @Query("""
        SELECT COUNT(*) FROM secure_items
        WHERE isDeleted = 1
          AND bitwarden_vault_id IS NULL
          AND keepass_database_id IS NULL
          AND mdbx_database_id IS NULL
    """)
    suspend fun getLocalDeletedItemCount(): Int
    
    /**
     * 删除指定类型的所有项目
     */
    @Query("DELETE FROM secure_items WHERE itemType = :type")
    suspend fun deleteAllItemsByType(type: ItemType)

    @Query(
        """
        DELETE FROM secure_items
        WHERE itemType = :type
          AND bitwarden_vault_id IS NULL
          AND keepass_database_id IS NULL
        """
    )
    suspend fun deleteAllLocalItemsByType(type: ItemType)

    @Query("DELETE FROM secure_items WHERE mdbx_database_id = :databaseId")
    suspend fun deleteAllByMdbxDatabaseId(databaseId: Long)

    @Query("SELECT * FROM secure_items WHERE mdbx_database_id = :databaseId")
    suspend fun getByMdbxDatabaseIdSync(databaseId: Long): List<SecureItem>
    
    /**
     * 删除所有安全项目
     */
    @Query("DELETE FROM secure_items")
    suspend fun deleteAllItems()
    
    // =============== 回收站相关方法 ===============
    
    /**
     * 获取所有已删除的项目（回收站）
     */
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND (isDeleted = 1) ORDER BY deletedAt DESC")
    fun getDeletedItems(): Flow<List<SecureItem>>
    
    /**
     * 获取所有已删除的项目（同步版本，用于备份）
     */
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND (isDeleted = 1) ORDER BY deletedAt DESC")
    suspend fun getDeletedItemsSync(): List<SecureItem>
    
    /**
     * 获取所有未删除的项目（正常项目）
     */
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND (isDeleted = 0 AND isArchived = 0) ORDER BY isFavorite DESC, sortOrder ASC, updatedAt DESC")
    fun getActiveItems(): Flow<List<SecureItem>>
    
    /**
     * 根据类型获取未删除的项目
     */
    @Query("SELECT * FROM secure_items WHERE $MDBX_AVAILABLE_ENTRY_FILTER AND (itemType = :type AND isDeleted = 0 AND isArchived = 0) ORDER BY $SECURE_ITEM_TYPED_DISPLAY_ORDER")
    fun getActiveItemsByType(type: ItemType): Flow<List<SecureItem>>
    
    /**
     * 软删除项目（移动到回收站）
     */
    @Query("UPDATE secure_items SET isDeleted = 1, deletedAt = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long = System.currentTimeMillis())
    
    /**
     * 恢复已删除的项目
     */
    @Query("UPDATE secure_items SET isDeleted = 0, deletedAt = NULL WHERE id = :id")
    suspend fun restore(id: Long)
    
    /**
     * 永久删除所有回收站中的项目
     */
    @Query("DELETE FROM secure_items WHERE isDeleted = 1")
    suspend fun permanentlyDeleteAll()
    
    /**
     * 删除过期的回收站项目（超过指定天数）
     */
    @Query("DELETE FROM secure_items WHERE isDeleted = 1 AND deletedAt < :cutoffDate")
    suspend fun deleteExpiredItems(cutoffDate: java.util.Date)
    
    /**
     * 获取回收站项目数量
     */
    @Query("SELECT COUNT(*) FROM secure_items WHERE isDeleted = 1")
    suspend fun getDeletedCount(): Int
    
    /**
     * 更新项目（用于恢复等操作）
     */
    @Update
    suspend fun update(item: SecureItem)

    /**
     * 批量更新项目（用于回收站批量恢复等场景）
     */
    @Update
    suspend fun updateAll(items: List<SecureItem>)
    
    /**
     * 删除项目
     */
    @Delete
    suspend fun delete(item: SecureItem)
    
    /**
     * 插入项目
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SecureItem): Long
    
    // =============== Bitwarden 同步相关方法 ===============
    
    /**
     * 根据 Bitwarden Cipher ID 获取项目
     */
    @Query("SELECT * FROM secure_items WHERE bitwarden_cipher_id = :cipherId LIMIT 1")
    suspend fun getByBitwardenCipherId(cipherId: String): SecureItem?

    @Query(
        """
        SELECT * FROM secure_items
        WHERE bitwarden_vault_id = :vaultId
          AND bitwarden_cipher_id = :cipherId
        LIMIT 1
        """
    )
    suspend fun getByBitwardenCipherIdInVault(vaultId: Long, cipherId: String): SecureItem?
    
    /**
     * 获取指定 Vault 的所有项目
     */
    @Query("SELECT * FROM secure_items WHERE bitwarden_vault_id = :vaultId AND isDeleted = 0")
    suspend fun getByBitwardenVaultId(vaultId: Long): List<SecureItem>
    
    /**
     * 获取待上传到 Bitwarden 的项目（有 vaultId 但没有 cipherId）
     */
    @Query("SELECT * FROM secure_items WHERE bitwarden_vault_id = :vaultId AND bitwarden_cipher_id IS NULL AND isDeleted = 0")
    suspend fun getLocalEntriesPendingUpload(vaultId: Long): List<SecureItem>

    /**
     * 标记所有未关联 Bitwarden 的项目为指定 Vault
     */
    @Query("UPDATE secure_items SET bitwarden_vault_id = :vaultId WHERE bitwarden_vault_id IS NULL AND isDeleted = 0")
    suspend fun markAllForBitwarden(vaultId: Long)
    
    /**
     * 获取有本地修改需要同步的项目
     */
    @Query("SELECT * FROM secure_items WHERE bitwarden_vault_id = :vaultId AND bitwarden_local_modified = 1 AND isDeleted = 0")
    suspend fun getLocalModifiedEntries(vaultId: Long): List<SecureItem>
    
    /**
     * 获取指定 Vault 的项目数量
     */
    @Query("SELECT COUNT(*) FROM secure_items WHERE bitwarden_vault_id = :vaultId AND isDeleted = 0")
    suspend fun getBitwardenEntriesCount(vaultId: Long): Int

    @Query("DELETE FROM secure_items WHERE bitwarden_vault_id = :vaultId")
    suspend fun deleteAllByBitwardenVaultId(vaultId: Long)

    /**
     * 删除指定 Vault 下所有已同步的 Bitwarden 安全项。
     * 仅删除未进入回收站的条目，避免覆盖本地删除墓碑。
     */
    @Query("""
        DELETE FROM secure_items
        WHERE bitwarden_vault_id = :vaultId
          AND bitwarden_cipher_id IS NOT NULL
          AND isDeleted = 0
    """)
    suspend fun deleteAllSyncedBitwardenEntries(vaultId: Long)

    /**
     * 清理服务器不存在的 Bitwarden 安全项（delete-wins）。
     */
    @Query("""
        DELETE FROM secure_items
        WHERE bitwarden_vault_id = :vaultId
          AND bitwarden_cipher_id IS NOT NULL
          AND isDeleted = 0
          AND bitwarden_cipher_id IN (:removedIds)
          AND NOT EXISTS (
              SELECT 1
              FROM bitwarden_pending_operations op
              WHERE op.vault_id = :vaultId
                AND op.bitwarden_cipher_id = secure_items.bitwarden_cipher_id
                AND op.operation_type = 'RESTORE'
                AND op.status IN ('PENDING', 'IN_PROGRESS', 'FAILED')
          )
    """)
    suspend fun deleteBitwardenEntriesIn(vaultId: Long, removedIds: List<String>)
    
    /**
     * 标记项目为已同步
     */
    @Query("UPDATE secure_items SET sync_status = 'SYNCED', bitwarden_local_modified = 0, bitwarden_revision_date = :revisionDate WHERE id = :id")
    suspend fun markSynced(id: Long, revisionDate: String)
    
    /**
     * 标记项目有本地修改
     */
    @Query("UPDATE secure_items SET bitwarden_local_modified = 1, sync_status = 'PENDING' WHERE id = :id")
    suspend fun markLocalModified(id: Long)
}
