package takagi.ru.monica.steam.data

import androidx.room.Dao
import takagi.ru.monica.data.checkTrashAccess
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SteamAccountDao {
    @Query("SELECT * FROM steam_accounts WHERE trashedAt IS NULL ORDER BY sortOrder ASC, id ASC")
    fun observeAccounts(): Flow<List<SteamAccountEntity>>

    @Query("SELECT * FROM steam_accounts WHERE trashedAt IS NULL ORDER BY sortOrder ASC, id ASC")
    suspend fun getAccounts(): List<SteamAccountEntity>

    @Query("SELECT * FROM steam_accounts WHERE trashedAt IS NULL AND id = :id LIMIT 1")
    suspend fun getById(id: Long): SteamAccountEntity?

    @Query("SELECT * FROM steam_accounts WHERE trashedAt IS NULL AND selected = 1 LIMIT 1")
    suspend fun getSelected(): SteamAccountEntity?

    @Query("SELECT COUNT(*) FROM steam_accounts WHERE trashedAt IS NULL")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM steam_accounts WHERE trashedAt IS NULL")
    suspend fun nextSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(account: SteamAccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCopy(account: SteamAccountEntity): Long

    @Transaction
    suspend fun completeEnrollment(expected: SteamAccountEntity, completed: SteamAccountEntity) {
        check(expected.id == completed.id && getById(expected.id) == expected)
        update(completed)
    }

    @Query("UPDATE steam_accounts SET categoryId = :categoryId WHERE trashedAt IS NULL AND id = :id")
    suspend fun moveToCategory(id: Long, categoryId: Long?)

    @Update
    suspend fun updateActiveRow(account: SteamAccountEntity)

    @Transaction
    suspend fun update(account: SteamAccountEntity) {
        check(account.trashedAt == null && trashedById(account.id) == null)
        updateActiveRow(account)
    }

    @Query("SELECT * FROM steam_accounts WHERE trashedAt IS NOT NULL")
    suspend fun trashed(): List<SteamAccountEntity>

    @Query("SELECT * FROM steam_accounts WHERE id = :id AND trashedAt IS NOT NULL")
    suspend fun trashedById(id: Long): SteamAccountEntity?

    @Query("SELECT COUNT(*) FROM steam_accounts WHERE trashedAt IS NOT NULL")
    fun trashCount(): Flow<Int>

    @Query("UPDATE steam_accounts SET trashedAt = :time, selected = 0 WHERE id = :id AND trashedAt IS NULL")
    suspend fun archiveAccount(id: Long, time: Long): Int

    @Transaction
    suspend fun moveToTrash(expected: SteamAccountEntity, generation: Long) {
        checkTrashAccess(generation)
        check(getById(expected.id) == expected)
        check(archiveAccount(expected.id, System.currentTimeMillis()) == 1)
        if (expected.selected) getAccounts().firstOrNull()?.let { selectAccount(it.id) }
        checkTrashAccess(generation)
    }

    @Query("UPDATE steam_accounts SET trashedAt = NULL WHERE id = :id AND trashedAt = :time")
    suspend fun restore(id: Long, time: Long): Int

    @Query("DELETE FROM steam_accounts WHERE id = :id AND trashedAt = :time")
    suspend fun purge(id: Long, time: Long): Int

    // Match the exact encrypted values read before the network request. An import,
    // rebind or a newer refresh invalidates the update without touching other columns.
    @Query("""UPDATE steam_accounts SET accessToken = :access, refreshToken = :refresh,
        steamLoginSecure = :cookie, updatedAt = :now
        WHERE trashedAt IS NULL AND id = :id AND steam_id = :owner AND accessToken IS :oldAccess AND refreshToken IS :oldRefresh""")
    suspend fun updateSessionIfCurrent(
        id: Long, owner: String, oldAccess: String?, oldRefresh: String?,
        access: String, refresh: String?, cookie: String?, now: Long
    ): Int

    @Transaction
    suspend fun deleteRevoked(expected: SteamAccountEntity, generation: Long) {
        checkTrashAccess(generation)
        check(getById(expected.id) == expected)
        deleteById(expected.id)
        if (expected.selected) getAccounts().firstOrNull()?.let { selectAccount(it.id) }
        checkTrashAccess(generation)
    }

    @Query("DELETE FROM steam_accounts WHERE trashedAt IS NULL AND id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM steam_accounts")
    suspend fun deleteAll()

    @Query("UPDATE steam_accounts SET selected = 0 WHERE trashedAt IS NULL")
    suspend fun clearSelected()

    @Query("UPDATE steam_accounts SET selected = 1 WHERE trashedAt IS NULL AND id = :id")
    suspend fun markSelected(id: Long)

    @Query("UPDATE steam_accounts SET sortOrder = :sortOrder WHERE trashedAt IS NULL AND id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Transaction
    suspend fun updateSortOrders(items: List<Pair<Long, Int>>) {
        items.forEach { (id, sortOrder) ->
            updateSortOrder(id, sortOrder)
        }
    }

    @Transaction
    suspend fun selectAccount(id: Long) {
        if (getById(id) == null) return
        clearSelected()
        markSelected(id)
    }
}
