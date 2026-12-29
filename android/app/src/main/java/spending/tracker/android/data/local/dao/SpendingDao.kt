package spending.tracker.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import spending.tracker.android.data.local.entity.SpendingEntity
import spending.tracker.android.domain.model.SpendingSyncStatus

@Dao
interface SpendingDao {
    @Query("SELECT * FROM spendings WHERE userEmail = :userEmail ORDER BY date DESC, localId DESC")
    fun observeSpendings(userEmail: String): Flow<List<SpendingEntity>>

    @Query("SELECT * FROM spendings WHERE localId = :localId")
    suspend fun getByLocalId(localId: Long): SpendingEntity?

    @Query("SELECT * FROM spendings WHERE userEmail = :userEmail AND clientId = :clientId LIMIT 1")
    suspend fun getByClientId(userEmail: String, clientId: String): SpendingEntity?

    @Query("SELECT * FROM spendings WHERE userEmail = :userEmail AND remoteId = :remoteId LIMIT 1")
    suspend fun getByRemoteId(userEmail: String, remoteId: Long): SpendingEntity?

    /**
     * Очередь автоматической отправки. ERROR сюда не входит: отклонённую сервером запись
     * не долбим по таймеру, повтор — только по кнопке «Повторить».
     */
    @Query("SELECT * FROM spendings WHERE userEmail = :userEmail AND syncStatus IN ('PENDING', 'SYNCING') ORDER BY localId ASC")
    suspend fun getPendingForUser(userEmail: String): List<SpendingEntity>

    @Query("UPDATE spendings SET syncStatus = :status, lastError = :error WHERE localId = :localId")
    suspend fun updateSyncStatus(localId: Long, status: SpendingSyncStatus, error: String?)

    @Query("UPDATE spendings SET syncStatus = 'PENDING', lastError = NULL WHERE localId = :localId AND userEmail = :userEmail AND syncStatus = 'ERROR'")
    suspend fun markForRetry(localId: Long, userEmail: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSpending(spending: SpendingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSpendings(spendings: List<SpendingEntity>)

    @Query("DELETE FROM spendings WHERE localId = :localId")
    suspend fun deleteSpending(localId: Long)

    @Query("DELETE FROM spendings WHERE userEmail = :userEmail")
    suspend fun deleteAllForUser(userEmail: String)

    @Query("DELETE FROM spendings WHERE userEmail = :userEmail AND syncStatus = 'SYNCED'")
    suspend fun deleteSyncedForUser(userEmail: String)

    /**
     * Удалить синхронизированные записи, которых нет в remote-списке.
     * Локальные несинхронизированные (PENDING/SYNCING/ERROR) записи не трогаем.
     */
    @Query("DELETE FROM spendings WHERE userEmail = :userEmail AND syncStatus = 'SYNCED' AND remoteId IS NOT NULL AND remoteId NOT IN (:keepRemoteIds)")
    suspend fun deleteMissingSyncedForUser(userEmail: String, keepRemoteIds: List<Long>)

    /**
     * Заменить локальную запись ответом сервера после POST, сохранив её localId.
     * Если серверный id уже есть в другой локальной строке — убираем дубликат.
     */
    @Transaction
    suspend fun replaceWithSynced(localId: Long, synced: SpendingEntity) {
        val remoteId = synced.remoteId
        if (remoteId != null) {
            val existing = getByRemoteId(synced.userEmail, remoteId)
            if (existing != null && existing.localId != localId) {
                deleteSpending(existing.localId)
            }
        }
        upsertSpending(synced.copy(localId = localId))
    }

    /**
     * Умный sync: удаляем отсутствующие на сервере synced-записи, затем upsert'им remote.
     * Несинхронизированные локальные записи не удаляются и не перетираются.
     * Не вызывает промежуточного пустого эмита в observe-Flow.
     */
    @Transaction
    suspend fun syncForUser(userEmail: String, remote: List<SpendingEntity>) {
        val remoteIds = remote.mapNotNull { it.remoteId }
        if (remoteIds.isEmpty()) {
            deleteSyncedForUser(userEmail)
        } else {
            deleteMissingSyncedForUser(userEmail, remoteIds)
        }
        remote.forEach { remoteEntity ->
            val byRemote = remoteEntity.remoteId?.let { getByRemoteId(userEmail, it) }
            val byClient = remoteEntity.clientId
                .takeIf { it.isNotBlank() }
                ?.let { getByClientId(userEmail, it) }
            val existing = byRemote ?: byClient
            when {
                existing == null -> upsertSpending(remoteEntity)
                existing.syncStatus != SpendingSyncStatus.SYNCED && byRemote == null -> {
                    // Локальная запись ещё не отправлена — оставляем её как есть.
                }
                else -> upsertSpending(remoteEntity.copy(localId = existing.localId))
            }
        }
    }
}
