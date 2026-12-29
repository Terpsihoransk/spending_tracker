package spending.tracker.android.data.repository

import android.content.Context
import android.util.Log
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import spending.tracker.android.R
import spending.tracker.android.data.local.dao.SpendingDao
import spending.tracker.android.data.local.entity.SpendingEntity
import spending.tracker.android.data.remote.api.ApiErrorException
import spending.tracker.android.data.remote.api.SpendingApi
import spending.tracker.android.data.remote.dto.SpendingRequest
import spending.tracker.android.data.sync.SyncStatusStore
import spending.tracker.android.domain.model.Spending
import spending.tracker.android.domain.model.SpendingSyncStatus
import spending.tracker.android.domain.repository.SpendingRepository
import spending.tracker.android.util.toDomain
import spending.tracker.android.util.toEntity
import spending.tracker.android.util.toIsoString
import spending.tracker.android.util.toLocalDate
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

class SpendingRepositoryImpl(
    private val dao: SpendingDao,
    private val api: SpendingApi,
    private val syncStatusStore: SyncStatusStore,
    private val backgroundScope: CoroutineScope,
    private val context: Context,
) : SpendingRepository {

    private val refreshMutex = Mutex()
    private val uploadMutex = Mutex()

    override fun observeSpendings(userEmail: String): Flow<List<Spending>> =
        dao.observeSpendings(userEmail).map { list ->
            list.map { it.toDomain() }
        }

    override suspend fun refreshSpendings(userEmail: String): Result<Unit> = refreshMutex.withLock {
        val result = runCatching {
            val remote = api.getSpendings(userEmail)
            val entities = remote.map { it.toEntity() }
            dao.syncForUser(userEmail, entities)
        }
        result.onSuccess {
            syncStatusStore.setServerReachable(true)
            // Обновление списка также отправляет накопленные локальные расходы.
            syncPendingSpendings(userEmail)
        }.onFailure { e ->
            if (e is CancellationException) throw e
            Log.w(TAG, "refreshSpendings failed", e)
            recordFailure(e)
        }
        result
    }

    override suspend fun getSpendingById(userEmail: String, id: Long): Result<Spending> = runCatching {
        val local = dao.getByLocalId(id)
            ?: throw NoSuchElementException("Spending $id not found")
        val remoteId = local.remoteId
        if (remoteId == null) {
            local.toDomain()
        } else {
            val remote = api.getSpending(userEmail, remoteId)
            val updated = remote.toEntity(
                localId = local.localId,
                syncStatus = SpendingSyncStatus.SYNCED,
                clientId = remote.clientId ?: local.clientId,
            )
            dao.upsertSpending(updated)
            updated.toDomain()
        }
    }.onSuccess {
        syncStatusStore.setServerReachable(true)
    }.onFailure { e ->
        if (e is CancellationException) throw e
        Log.w(TAG, "getSpendingById(id=$id) failed", e)
        recordFailure(e)
    }

    override suspend fun addSpending(
        userEmail: String,
        amount: BigDecimal,
        categoryId: Long,
        subCategoryId: Long?,
        description: String?,
    ): Result<Spending> = runCatching {
        val local = SpendingEntity(
            localId = 0,
            amount = amount.toPlainString(),
            categoryId = categoryId,
            categoryName = "",
            subCategoryId = subCategoryId,
            subCategoryName = null,
            date = LocalDate.now().toIsoString(),
            description = description,
            userEmail = userEmail,
            remoteId = null,
            clientId = UUID.randomUUID().toString(),
            syncStatus = SpendingSyncStatus.PENDING,
        )
        val localId = dao.upsertSpending(local)
        val saved = local.copy(localId = localId)
        // Форма закрывается сразу; отправка идёт в фоне, при ошибке запись остаётся pending.
        backgroundScope.launch { syncPendingSpendings(userEmail) }
        saved.toDomain()
    }.onFailure { e ->
        if (e is CancellationException) throw e
        Log.w(TAG, "addSpending failed", e)
    }

    override suspend fun updateSpending(
        userEmail: String,
        id: Long,
        amount: BigDecimal,
        categoryId: Long,
        subCategoryId: Long?,
        description: String?,
        date: LocalDate,
    ): Result<Spending> = runCatching {
        val local = dao.getByLocalId(id)
            ?: throw NoSuchElementException("Spending $id not found")
        val remoteId = local.remoteId
        if (remoteId == null) {
            val updated = local.copy(
                amount = amount.toPlainString(),
                categoryId = categoryId,
                subCategoryId = subCategoryId,
                description = description,
                date = date.toIsoString(),
                syncStatus = SpendingSyncStatus.PENDING,
                lastError = null,
            )
            dao.upsertSpending(updated)
            backgroundScope.launch { syncPendingSpendings(userEmail) }
            updated.toDomain()
        } else {
            val request = SpendingRequest(
                amount = amount.toPlainString(),
                categoryId = categoryId,
                subcategoryId = subCategoryId,
                description = description,
                date = date,
            )
            val remote = api.updateSpending(userEmail, remoteId, request)
            val updated = remote.toEntity(
                localId = local.localId,
                syncStatus = SpendingSyncStatus.SYNCED,
                clientId = remote.clientId ?: local.clientId,
            )
            dao.upsertSpending(updated)
            updated.toDomain()
        }
    }.onSuccess {
        syncStatusStore.setServerReachable(true)
    }.onFailure { e ->
        if (e is CancellationException) throw e
        Log.w(TAG, "updateSpending(id=$id) failed", e)
        recordFailure(e)
    }

    override suspend fun deleteSpending(userEmail: String, id: Long): Result<Unit> = runCatching {
        val local = dao.getByLocalId(id)
            ?: throw NoSuchElementException("Spending $id not found")
        val remoteId = local.remoteId
        if (remoteId == null) {
            dao.deleteSpending(id)
        } else {
            api.deleteSpending(userEmail, remoteId)
            dao.deleteSpending(id)
        }
    }.onSuccess {
        syncStatusStore.setServerReachable(true)
    }.onFailure { e ->
        if (e is CancellationException) throw e
        Log.w(TAG, "deleteSpending(id=$id) failed", e)
        recordFailure(e)
    }

    override suspend fun syncPendingSpendings(userEmail: String): Result<Unit> = uploadMutex.withLock {
        val pending = dao.getPendingForUser(userEmail)
        if (pending.isEmpty()) {
            syncStatusStore.setSyncing(false)
            return@withLock Result.success(Unit)
        }
        syncStatusStore.setSyncing(true)
        try {
            for (local in pending) {
                // Пока связь не подтверждена, не показываем на карточке «Синхронизируется…»,
                // иначе оно противоречит баннеру «Нет связи с сервером» на время запроса.
                if (syncStatusStore.serverReachable.value != false) {
                    dao.updateSyncStatus(local.localId, SpendingSyncStatus.SYNCING, local.lastError)
                }
                val request = SpendingRequest(
                    amount = local.amount,
                    categoryId = local.categoryId,
                    subcategoryId = local.subCategoryId,
                    description = local.description,
                    date = local.date.toLocalDate(),
                    clientId = local.clientId.ifBlank { null },
                )
                try {
                    val remote = api.createSpending(userEmail, request)
                    syncStatusStore.setServerReachable(true)
                    val stillExists = dao.getByLocalId(local.localId) != null
                    if (!stillExists) {
                        // Запись удалили, пока шёл POST — убираем её и с сервера.
                        runCatching { api.deleteSpending(userEmail, remote.id) }
                        continue
                    }
                    val synced = remote.toEntity(
                        localId = local.localId,
                        syncStatus = SpendingSyncStatus.SYNCED,
                        clientId = remote.clientId ?: local.clientId,
                    )
                    dao.replaceWithSynced(local.localId, synced)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (e.isServerUnavailable()) {
                        // Сеть/сервер недоступны: запись остаётся pending до следующего ретрая.
                        dao.updateSyncStatus(
                            local.localId,
                            SpendingSyncStatus.PENDING,
                            context.getString(R.string.error_no_connection),
                        )
                        syncStatusStore.setServerReachable(false)
                        Log.w(TAG, "syncPending network failed localId=${local.localId}", e)
                        return@withLock Result.failure(e)
                    }
                    // Ответ сервера с ошибкой (4xx/5xx) или иной несетевой сбой: сохраняем
                    // короткую причину для карточки, идём дальше по очереди; повтор только вручную.
                    dao.updateSyncStatus(
                        local.localId,
                        SpendingSyncStatus.ERROR,
                        e.toUserMessage(),
                    )
                    syncStatusStore.setServerReachable(true)
                    Log.w(TAG, "syncPending failed localId=${local.localId}", e)
                }
            }
            Result.success(Unit)
        } finally {
            syncStatusStore.setSyncing(false)
        }
    }

    override suspend fun retrySpending(userEmail: String, localId: Long): Result<Unit> = runCatching {
        dao.markForRetry(localId, userEmail)
        backgroundScope.launch { syncPendingSpendings(userEmail) }
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        Log.w(TAG, "retrySpending(localId=$localId) failed", e)
    }

    private fun recordFailure(e: Throwable) {
        syncStatusStore.setServerReachable(!e.isServerUnavailable())
    }

    /**
     * Недоступность сервера — только сетевые сбои и таймауты ([IOException]).
     * HTTP-ответ (даже ошибочный), ошибки сериализации и прочие сбои означают,
     * что сервер отвечал или проблема не в связи.
     */
    private fun Throwable.isServerUnavailable(): Boolean = this is IOException

    /**
     * Короткая человекочитаемая причина для карточки вместо технического текста Ktor.
     * Полный `e.message` остаётся в логе (`Log.w`). Сетевые сбои сюда не попадают:
     * они остаются `PENDING` и обрабатываются до вызова этого метода.
     */
    private fun Throwable.toUserMessage(): String = when (this) {
        is ApiErrorException -> when {
            status == HttpStatusCode.NotFound && errorCode == CATEGORY_NOT_FOUND ->
                context.getString(R.string.spending_error_category_unavailable)
            status.value in 400..499 -> context.getString(R.string.spending_error_rejected)
            else -> context.getString(R.string.spending_error_server)
        }
        is ClientRequestException -> context.getString(R.string.spending_error_rejected)
        is ServerResponseException -> context.getString(R.string.spending_error_server)
        else -> context.getString(R.string.spending_error_server)
    }

    private companion object {
        const val TAG = "SpendingRepository"
        const val CATEGORY_NOT_FOUND = "CATEGORY_NOT_FOUND"
    }
}
