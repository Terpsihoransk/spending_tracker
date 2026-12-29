package spending.tracker.android.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import spending.tracker.android.data.local.dao.SpendingDao
import spending.tracker.android.data.local.database.AppDatabase
import spending.tracker.android.data.local.entity.SpendingEntity
import spending.tracker.android.data.remote.api.ApiErrorException
import spending.tracker.android.data.remote.api.SpendingApi
import spending.tracker.android.data.sync.SyncStatusStore
import spending.tracker.android.domain.model.SpendingSyncStatus
import spending.tracker.android.util.StringProvider
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [33],
    manifest = Config.NONE,
    application = spending.tracker.android.TestApplication::class,
)
@OptIn(ExperimentalCoroutinesApi::class)
class SpendingRepositoryImplTest {

    private lateinit var context: Context
    private lateinit var strings: StringProvider
    private lateinit var db: AppDatabase
    private lateinit var dao: SpendingDao
    private lateinit var store: SyncStatusStore
    private val email = "offline@example.com"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        strings = StringProvider(context::getString)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.spendingDao()
        store = SyncStatusStore()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun createRepo(handler: (Int) -> Pair<HttpStatusCode, String>, scope: CoroutineScope): SpendingRepositoryImpl {
        var calls = 0
        val engine = MockEngine { request ->
            val status = handler(++calls)
            when (status.first) {
                HttpStatusCode.OK -> respond(
                    content = status.second,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
                else -> respond(
                    content = status.second,
                    status = status.first,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        }
        val client = HttpClient(engine) {
            expectSuccess = true
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true })
            }
            defaultRequest {
                url("http://localhost/api/v1/")
                contentType(ContentType.Application.Json)
            }
        }
        return SpendingRepositoryImpl(dao, SpendingApi(client), store, scope, strings)
    }

    private fun successResponse(id: Long, clientId: String? = null): String {
        val clientPart = if (clientId != null) ""","clientId":"$clientId"""" else ""
        return """{"id":$id,"amount":"150.0","categoryId":1,"categoryName":"Food","date":"2025-02-03","description":"lunch","userEmail":"$email"$clientPart}"""
    }

    @Test
    fun `addSpending offline saves pending locally and returns success`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val repo = createRepo({ _ -> throw IOException("Connection refused") }, scope)

        val result = repo.addSpending(email, BigDecimal("150.0"), 1, null, "lunch")
        assertTrue(result.isSuccess)
        val created = result.getOrThrow()
        assertTrue(created.id > 0)
        assertTrue(created.isPending)
        assertNull(created.remoteId)

        val rows = dao.observeSpendings(email).first()
        assertEquals(1, rows.size)
        assertEquals(SpendingSyncStatus.PENDING, rows[0].syncStatus)
        assertNull(rows[0].remoteId)
        assertNotNull(rows[0].clientId)
        assertTrue(rows[0].clientId.isNotBlank())
        assertTrue(dao.getPendingForUser(email).isNotEmpty())

        // Попытка отправки без сети: запись остаётся pending, связь помечена недоступной.
        val sync = repo.syncPendingSpendings(email)
        assertTrue(sync.isFailure)
        val failed = dao.getByLocalId(created.id)!!
        assertEquals(SpendingSyncStatus.PENDING, failed.syncStatus)
        assertEquals("Нет связи с сервером", failed.lastError)
        assertEquals(false, store.serverReachable.value)
    }

    @Test
    fun `syncPending after network recovery replaces pending with server id`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val repo = createRepo(
            handler = { _ -> HttpStatusCode.OK to successResponse(777) },
            scope = scope,
        )

        repo.addSpending(email, BigDecimal("150.0"), 1, null, "lunch")
        assertEquals(1, dao.getPendingForUser(email).size)

        val sync = repo.syncPendingSpendings(email)

        assertTrue("sync failed: ${sync.exceptionOrNull()}", sync.isSuccess)
        val rows = dao.observeSpendings(email).first()
        assertEquals(1, rows.size)
        assertEquals(777L, rows[0].remoteId)
        assertEquals(SpendingSyncStatus.SYNCED, rows[0].syncStatus)
        assertTrue(dao.getPendingForUser(email).isEmpty())
        assertTrue(store.serverReachable.value ?: false)
    }

    @Test
    fun `repeated sync does not create duplicates or resend synced records`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        var calls = 0
        val repo = createRepo(
            handler = { _ ->
                calls++
                HttpStatusCode.OK to successResponse(900)
            },
            scope = scope,
        )

        val created = repo.addSpending(email, BigDecimal("10"), 1, null, null).getOrThrow()
        assertEquals(0, calls)

        val firstSync = repo.syncPendingSpendings(email)
        val secondSync = repo.syncPendingSpendings(email)

        assertTrue("first sync failed: ${firstSync.exceptionOrNull()}", firstSync.isSuccess)
        assertTrue("second sync failed: ${secondSync.exceptionOrNull()}", secondSync.isSuccess)
        // Повторный запуск не должен слать POST: запись уже synced.
        assertEquals(1, calls)
        val rows = dao.observeSpendings(email).first()
        assertEquals(1, rows.size)
        assertEquals(created.id, rows[0].localId)
        assertEquals(900L, rows[0].remoteId)
    }

    @Test
    fun `syncPending network failure keeps record pending`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        var calls = 0
        val repo = createRepo(
            handler = { _ ->
                calls++
                if (calls <= 2) throw IOException("timeout")
                HttpStatusCode.OK to successResponse(321)
            },
            scope = scope,
        )
        repo.addSpending(email, BigDecimal("10"), 1, null, null)

        val failed = repo.syncPendingSpendings(email)
        assertTrue(failed.isFailure)
        val stillPending = dao.observeSpendings(email).first()
        assertEquals(1, stillPending.size)
        assertEquals(SpendingSyncStatus.PENDING, stillPending[0].syncStatus)

        // Процесс «перезапустился»: ещё одна попытка, снова сеть недоступна.
        assertTrue(repo.syncPendingSpendings(email).isFailure)

        val ok = repo.syncPendingSpendings(email)
        assertTrue("sync failed: ${ok.exceptionOrNull()}", ok.isSuccess)
        val synced = dao.observeSpendings(email).first()
        assertEquals(1, synced.size)
        assertEquals(321L, synced[0].remoteId)
        assertEquals(SpendingSyncStatus.SYNCED, synced[0].syncStatus)
    }

    @Test
    fun `refreshSpendings keeps unsynced local record`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val pendingId = dao.upsertSpending(
            SpendingEntity(
                localId = 0,
                amount = "55",
                categoryId = 1,
                categoryName = "",
                subCategoryId = null,
                subCategoryName = null,
                date = "2025-02-02",
                description = "offline",
                userEmail = email,
                clientId = "local-client",
                syncStatus = SpendingSyncStatus.PENDING,
            )
        )
        val repo = createRepo(
            handler = { call ->
                if (call == 1) {
                    HttpStatusCode.OK to "[${successResponse(10)}]"
                } else {
                    throw IOException("network down")
                }
            },
            scope = scope,
        )

        val result = repo.refreshSpendings(email)
        assertTrue(result.isSuccess)

        val rows = dao.observeSpendings(email).first()
        assertEquals(2, rows.size)
        val pending = rows.first { it.localId == pendingId }
        assertEquals(SpendingSyncStatus.PENDING, pending.syncStatus)
        assertEquals("55", pending.amount)
        assertEquals("local-client", pending.clientId)
        assertTrue(rows.any { it.remoteId == 10L && it.syncStatus == SpendingSyncStatus.SYNCED })
    }

    @Test
    fun `syncPending 4xx marks error and continues queue`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val firstId = dao.upsertSpending(
            SpendingEntity(
                localId = 0, amount = "10", categoryId = 1, categoryName = "",
                subCategoryId = null, subCategoryName = null, date = "2025-01-01",
                description = null, userEmail = email, clientId = "c1",
                syncStatus = SpendingSyncStatus.PENDING,
            )
        )
        val secondId = dao.upsertSpending(
            SpendingEntity(
                localId = 0, amount = "20", categoryId = 1, categoryName = "",
                subCategoryId = null, subCategoryName = null, date = "2025-01-02",
                description = null, userEmail = email, clientId = "c2",
                syncStatus = SpendingSyncStatus.PENDING,
            )
        )
        val repo = createRepo(
            handler = { call ->
                if (call == 1) HttpStatusCode.BadRequest to """{"message":"bad"}"""
                else HttpStatusCode.OK to successResponse(55)
            },
            scope = scope,
        )

        val result = repo.syncPendingSpendings(email)
        assertTrue("sync failed: ${result.exceptionOrNull()}", result.isSuccess)

        val first = dao.getByLocalId(firstId)!!
        val second = dao.getByLocalId(secondId)!!
        assertEquals(SpendingSyncStatus.ERROR, first.syncStatus)
        assertEquals("Сервер отклонил расход", first.lastError)
        assertEquals(SpendingSyncStatus.SYNCED, second.syncStatus)
        assertEquals(55L, second.remoteId)
        // Отклонённая запись не попадает в автоочередь повтора.
        assertTrue(dao.getPendingForUser(email).isEmpty())
    }

    @Test
    fun `syncPending sends clientId in POST body`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val bodies = mutableListOf<String>()
        val engine = MockEngine { request ->
            bodies += (request.body as TextContent).text
            respond(
                content = successResponse(123),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = HttpClient(engine) {
            expectSuccess = true
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true })
            }
            defaultRequest {
                url("http://localhost/api/v1/")
                contentType(ContentType.Application.Json)
            }
        }
        val repo = SpendingRepositoryImpl(dao, SpendingApi(client), store, scope, strings)

        val created = repo.addSpending(email, BigDecimal("150.0"), 1, null, "lunch").getOrThrow()
        val storedClientId = dao.getByLocalId(created.id)!!.clientId
        assertTrue(storedClientId.isNotBlank())

        val sync = repo.syncPendingSpendings(email)
        assertTrue("sync failed: ${sync.exceptionOrNull()}", sync.isSuccess)
        assertEquals(1, bodies.size)

        val body = Json.parseToJsonElement(bodies.first()).jsonObject
        assertEquals(storedClientId, body["clientId"]?.jsonPrimitive?.content)
    }

    @Test
    fun `syncPending error is retried only manually`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val localId = dao.upsertSpending(
            SpendingEntity(
                localId = 0, amount = "10", categoryId = 1, categoryName = "",
                subCategoryId = null, subCategoryName = null, date = "2025-01-01",
                description = null, userEmail = email, clientId = "retry-client",
                syncStatus = SpendingSyncStatus.PENDING,
            )
        )
        var calls = 0
        val repo = createRepo(
            handler = { _ ->
                calls++
                if (calls == 1) HttpStatusCode.BadRequest to """{"message":"deleted category"}"""
                else HttpStatusCode.OK to successResponse(88, "retry-client")
            },
            scope = scope,
        )

        assertTrue(repo.syncPendingSpendings(email).isSuccess)
        assertEquals(1, calls)
        val failed = dao.getByLocalId(localId)!!
        assertEquals(SpendingSyncStatus.ERROR, failed.syncStatus)
        assertEquals("Сервер отклонил расход", failed.lastError)

        // Автоматическая синхронизация не шлёт POST для ERROR.
        assertTrue(repo.syncPendingSpendings(email).isSuccess)
        assertEquals(1, calls)

        // Ручной повтор возвращает запись в очередь и очищает причину.
        assertTrue(repo.retrySpending(email, localId).isSuccess)
        val requeued = dao.getByLocalId(localId)!!
        assertEquals(SpendingSyncStatus.PENDING, requeued.syncStatus)
        assertNull(requeued.lastError)

        assertTrue(repo.syncPendingSpendings(email).isSuccess)
        assertEquals(2, calls)
        val synced = dao.getByLocalId(localId)!!
        assertEquals(SpendingSyncStatus.SYNCED, synced.syncStatus)
        assertEquals(88L, synced.remoteId)
    }

    @Test
    fun `syncPending non-network failure marks error and keeps server reachable`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val localId = dao.upsertSpending(
            SpendingEntity(
                localId = 0, amount = "10", categoryId = 1, categoryName = "",
                subCategoryId = null, subCategoryName = null, date = "2025-01-01",
                description = null, userEmail = email, clientId = "broken-client",
                syncStatus = SpendingSyncStatus.PENDING,
            )
        )
        val repo = createRepo(
            handler = { throw SerializationException("bad json") },
            scope = scope,
        )

        val result = repo.syncPendingSpendings(email)
        assertTrue("sync failed: ${result.exceptionOrNull()}", result.isSuccess)
        val row = dao.getByLocalId(localId)!!
        assertEquals(SpendingSyncStatus.ERROR, row.syncStatus)
        assertEquals("Ошибка ответа сервера", row.lastError)
        // Сбой не сетевой: сервер считаем доступным, запись уходит в ERROR.
        assertTrue(store.serverReachable.value ?: false)
    }

    @Test
    fun `syncPending missing category shows human readable error`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val localId = dao.upsertSpending(
            SpendingEntity(
                localId = 0, amount = "10", categoryId = 99, categoryName = "",
                subCategoryId = null, subCategoryName = null, date = "2025-01-01",
                description = null, userEmail = email, clientId = "category-client",
                syncStatus = SpendingSyncStatus.PENDING,
            )
        )
        val repo = createRepo(
            handler = {
                HttpStatusCode.NotFound to
                    """{"status":404,"error":"CATEGORY_NOT_FOUND","message":"Category not found with id: '99'"}"""
            },
            scope = scope,
        )

        assertTrue(repo.syncPendingSpendings(email).isSuccess)
        val row = dao.getByLocalId(localId)!!
        assertEquals(SpendingSyncStatus.ERROR, row.syncStatus)
        assertEquals("Категория удалена или недоступна", row.lastError)
    }

    @Test
    fun `syncPending 404 without category error code is generic rejection`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val localId = dao.upsertSpending(
            SpendingEntity(
                localId = 0, amount = "10", categoryId = 1, categoryName = "",
                subCategoryId = null, subCategoryName = null, date = "2025-01-01",
                description = null, userEmail = email, clientId = "subcategory-client",
                syncStatus = SpendingSyncStatus.PENDING,
            )
        )
        val repo = createRepo(
            handler = {
                HttpStatusCode.NotFound to
                    """{"status":404,"error":"RESOURCE_NOT_FOUND","message":"Category not found with id: '1'"}"""
            },
            scope = scope,
        )

        assertTrue(repo.syncPendingSpendings(email).isSuccess)
        val row = dao.getByLocalId(localId)!!
        assertEquals(SpendingSyncStatus.ERROR, row.syncStatus)
        assertEquals("Сервер отклонил расход", row.lastError)
    }

    @Test
    fun `syncPending keeps PENDING while server unreachable during retry`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val localId = dao.upsertSpending(
            SpendingEntity(
                localId = 0, amount = "10", categoryId = 1, categoryName = "",
                subCategoryId = null, subCategoryName = null, date = "2025-01-01",
                description = null, userEmail = email, clientId = "offline-retry",
                syncStatus = SpendingSyncStatus.PENDING,
            )
        )
        store.setServerReachable(false)
        var statusDuringRequest: SpendingSyncStatus? = null
        val engine = MockEngine {
            statusDuringRequest = dao.getByLocalId(localId)?.syncStatus
            throw IOException("timeout")
        }
        val client = HttpClient(engine) {
            expectSuccess = true
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true })
            }
            defaultRequest {
                url("http://localhost/api/v1/")
                contentType(ContentType.Application.Json)
            }
        }
        val repo = SpendingRepositoryImpl(dao, SpendingApi(client), store, scope, strings)

        val result = repo.syncPendingSpendings(email)

        assertTrue(result.isFailure)
        // Пока связи нет, карточка не должна показывать «Синхронизируется…»
        // одновременно с баннером «Нет связи с сервером».
        assertEquals(SpendingSyncStatus.PENDING, statusDuringRequest)
        assertEquals(SpendingSyncStatus.PENDING, dao.getByLocalId(localId)!!.syncStatus)
        assertEquals(false, store.serverReachable.value)
    }

    @Test
    fun `lost response retries with same clientId and syncs single record`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val bodies = mutableListOf<String>()
        var calls = 0
        val engine = MockEngine { request ->
            val body = (request.body as TextContent).text
            bodies += body
            calls++
            if (calls == 1) {
                // Сервер принял POST, но ответ потерян по таймауту.
                throw IOException("request timeout")
            }
            val clientId = Json.parseToJsonElement(body)
                .jsonObject["clientId"]?.jsonPrimitive?.content
            respond(
                content = successResponse(555, clientId),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = HttpClient(engine) {
            expectSuccess = true
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true })
            }
            defaultRequest {
                url("http://localhost/api/v1/")
                contentType(ContentType.Application.Json)
            }
        }
        val repo = SpendingRepositoryImpl(dao, SpendingApi(client), store, scope, strings)

        val created = repo.addSpending(email, BigDecimal("150.0"), 1, null, "lunch").getOrThrow()
        val storedClientId = dao.getByLocalId(created.id)!!.clientId

        // Первая отправка не получила ответ: запись остаётся pending с тем же clientId.
        assertTrue(repo.syncPendingSpendings(email).isFailure)
        val afterLostResponse = dao.getByLocalId(created.id)!!
        assertEquals(SpendingSyncStatus.PENDING, afterLostResponse.syncStatus)
        assertEquals(storedClientId, afterLostResponse.clientId)
        assertNull(afterLostResponse.remoteId)
        assertEquals(false, store.serverReachable.value)

        // Повторная отправка с тем же clientId получает уже созданную запись.
        assertTrue(repo.syncPendingSpendings(email).isSuccess)
        val synced = dao.getByLocalId(created.id)!!
        assertEquals(SpendingSyncStatus.SYNCED, synced.syncStatus)
        assertEquals(555L, synced.remoteId)
        assertEquals(storedClientId, synced.clientId)
        assertEquals(1, dao.observeSpendings(email).first().size)

        assertEquals(2, bodies.size)
        bodies.forEach { body ->
            val sentClientId = Json.parseToJsonElement(body)
                .jsonObject["clientId"]?.jsonPrimitive?.content
            assertEquals(storedClientId, sentClientId)
        }
    }

    @Test
    fun `updateSpending exposes structured category error`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val localId = dao.upsertSpending(
            SpendingEntity(
                localId = 0, amount = "10", categoryId = 1, categoryName = "Food",
                subCategoryId = null, subCategoryName = null, date = "2025-01-01",
                description = null, userEmail = email, remoteId = 77, clientId = "c",
                syncStatus = SpendingSyncStatus.SYNCED,
            )
        )
        val repo = createRepo(
            handler = {
                HttpStatusCode.NotFound to
                    """{"status":404,"error":"CATEGORY_NOT_FOUND","message":"Category not found with id: '99'"}"""
            },
            scope = scope,
        )

        val result = repo.updateSpending(
            email, localId, BigDecimal("20"), 99, null, "lunch", LocalDate.of(2025, 1, 2)
        )

        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertTrue(error is ApiErrorException)
        error as ApiErrorException
        assertEquals(HttpStatusCode.NotFound, error.status)
        assertEquals("CATEGORY_NOT_FOUND", error.errorCode)
        assertTrue(store.serverReachable.value ?: false)
    }

    @Test
    fun `deleteSpending exposes structured error`() = runTest {
        val scope = CoroutineScope(SupervisorJob()).also { it.cancel() }
        val localId = dao.upsertSpending(
            SpendingEntity(
                localId = 0, amount = "10", categoryId = 1, categoryName = "Food",
                subCategoryId = null, subCategoryName = null, date = "2025-01-01",
                description = null, userEmail = email, remoteId = 77, clientId = "c",
                syncStatus = SpendingSyncStatus.SYNCED,
            )
        )
        val repo = createRepo(
            handler = {
                HttpStatusCode.Conflict to
                    """{"status":409,"error":"CATEGORY_IN_USE","message":"Category in use"}"""
            },
            scope = scope,
        )

        val result = repo.deleteSpending(email, localId)

        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertTrue(error is ApiErrorException)
        error as ApiErrorException
        assertEquals(HttpStatusCode.Conflict, error.status)
        assertEquals("CATEGORY_IN_USE", error.errorCode)
        assertTrue(store.serverReachable.value ?: false)
    }
}
