package spending.tracker.android.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
import spending.tracker.android.data.local.database.AppDatabase
import spending.tracker.android.data.local.entity.CategoryEntity
import spending.tracker.android.data.local.entity.SpendingEntity
import spending.tracker.android.data.local.entity.SubCategoryEntity
import spending.tracker.android.data.local.entity.UserEntity
import spending.tracker.android.domain.model.SpendingSyncStatus

/**
 * Интеграционные тесты Room-DAO через in-memory БД на JVM (Robolectric).
 *
 * Покрывают:
 *  - `UserDao`: upsert / replaceCurrentUser / clearUsers / observeCurrentUser
 *  - `CategoryDao`: CRUD, sync, FK-согласованность для SubCategory
 *  - `SpendingDao`: CRUD, syncForUser, сортировка
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [33],
    manifest = Config.NONE,
    application = spending.tracker.android.TestApplication::class,
)
@OptIn(ExperimentalCoroutinesApi::class)
class DaoTest {

    private lateinit var db: AppDatabase
    private lateinit var spendingDao: SpendingDao
    private lateinit var categoryDao: CategoryDao
    private lateinit var userDao: UserDao

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        spendingDao = db.spendingDao()
        categoryDao = db.categoryDao()
        userDao = db.userDao()
    }

    @After
    fun closeDb() {
        db.close()
    }

    // ---------- UserDao ----------

    @Test
    fun userDao_upsertAndObserve() = runTest {
        assertNull(userDao.observeCurrentUser().first())
        val user = UserEntity(id = 1, email = "a@b.c")
        userDao.upsertUser(user)
        assertEquals(user, userDao.observeCurrentUser().first())
        assertEquals(user, userDao.getUserByEmail("a@b.c"))
        assertNull(userDao.getUserByEmail("none@x.y"))
    }

    @Test
    fun userDao_replaceCurrentUser_keepsOnlyOneRow() = runTest {
        userDao.upsertUser(UserEntity(1, "a@b.c"))
        userDao.replaceCurrentUser(UserEntity(2, "b@c.d"))
        val current = userDao.observeCurrentUser().first()
        assertNotNull(current)
        assertEquals("b@c.d", current!!.email)
        // только один ряд
        assertNull(userDao.getUserByEmail("a@b.c"))
    }

    @Test
    fun userDao_clearUsers_removesAll() = runTest {
        userDao.upsertUser(UserEntity(1, "a@b.c"))
        userDao.clearUsers()
        assertNull(userDao.observeCurrentUser().first())
    }

    // ---------- CategoryDao ----------

    @Test
    fun categoryDao_upsertAndObserve() = runTest {
        val email = "u@x.y"
        categoryDao.upsertCategory(CategoryEntity(id = 1, name = "B", userEmail = email))
        categoryDao.upsertCategory(CategoryEntity(id = 2, name = "A", userEmail = email))

        val list = categoryDao.observeCategories(email).first()
        assertEquals(2, list.size)
        // По ORDER BY name ASC — сначала "A", потом "B".
        assertEquals("A", list[0].name)
        assertEquals("B", list[1].name)
    }

    @Test
    fun categoryDao_syncCategoriesForUser_clearsOldAndInsertsNew() = runTest {
        val email = "u@x.y"
        categoryDao.upsertCategory(CategoryEntity(1, "Old", email))
        categoryDao.syncCategoriesForUser(
            email,
            listOf(
                CategoryEntity(10, "Fresh-1", email),
                CategoryEntity(11, "Fresh-2", email),
            ),
        )
        val after = categoryDao.observeCategories(email).first()
        assertEquals(2, after.size)
        assertTrue(after.all { it.name.startsWith("Fresh") })
    }

    @Test
    fun categoryDao_subCategoriesFilteredByCategoryId() = runTest {
        val email = "u@x.y"
        categoryDao.upsertCategory(CategoryEntity(1, "Food", email))
        categoryDao.upsertCategory(CategoryEntity(2, "Transport", email))
        categoryDao.upsertSubCategory(SubCategoryEntity(10, "Pizza", 1))
        categoryDao.upsertSubCategory(SubCategoryEntity(11, "Taxi", 2))
        categoryDao.upsertSubCategory(SubCategoryEntity(12, "Bus", 2))

        val foodSubs = categoryDao.observeSubCategories(1).first()
        assertEquals(listOf("Pizza"), foodSubs.map { it.name })

        val transportSubs = categoryDao.observeSubCategories(2).first()
        assertEquals(2, transportSubs.size)
    }

    @Test
    fun categoryDao_deleteCategory_removesOnlyThatOne() = runTest {
        val email = "u@x.y"
        categoryDao.upsertCategories(
            listOf(
                CategoryEntity(1, "A", email),
                CategoryEntity(2, "B", email),
            ),
        )
        categoryDao.deleteCategory(1)
        val left = categoryDao.observeCategories(email).first()
        assertEquals(listOf(2L), left.map { it.id })
    }

    // ---------- SpendingDao ----------

    private fun syncedSpending(
        localId: Long,
        email: String = "u@x.y",
        amount: String = "100",
        date: String = "2025-01-01",
        remoteId: Long? = localId,
    ) = SpendingEntity(
        localId = localId,
        amount = amount,
        categoryId = 1,
        categoryName = "Food",
        subCategoryId = null,
        subCategoryName = null,
        date = date,
        description = null,
        userEmail = email,
        remoteId = remoteId,
        clientId = "c-$localId",
        syncStatus = SpendingSyncStatus.SYNCED,
    )

    @Test
    fun spendingDao_syncForUser_keepsPendingAndRemovesMissingSynced() = runTest {
        val email = "u@x.y"
        val pending = SpendingEntity(
            localId = 0, amount = "50", categoryId = 1, categoryName = "", subCategoryId = null,
            subCategoryName = null, date = "2025-02-02", description = null, userEmail = email,
            clientId = "pending-2", syncStatus = SpendingSyncStatus.PENDING,
        )
        val pendingId = spendingDao.upsertSpending(pending)
        spendingDao.upsertSpending(syncedSpending(100, email))
        spendingDao.syncForUser(email, emptyList())
        val left = spendingDao.observeSpendings(email).first()
        assertEquals(1, left.size)
        assertEquals(pendingId, left[0].localId)
        assertEquals(SpendingSyncStatus.PENDING, left[0].syncStatus)
    }

    @Test
    fun spendingDao_upsertAndObserve_ordersByDateDesc() = runTest {
        val email = "u@x.y"
        spendingDao.upsertSpending(syncedSpending(1, email, "100", "2025-01-01"))
        spendingDao.upsertSpending(syncedSpending(2, email, "200", "2025-02-01"))
        val list = spendingDao.observeSpendings(email).first()
        // Более новая дата 2025-02-01 должна идти первой.
        assertEquals(2L, list[0].localId)
        assertEquals(1L, list[1].localId)
    }

    @Test
    fun spendingDao_syncForUser_removesOldSpendings() = runTest {
        val email = "u@x.y"
        spendingDao.upsertSpending(syncedSpending(1, email, date = "2025-01-01"))
        spendingDao.syncForUser(
            email,
            listOf(syncedSpending(99, email, amount = "10", date = "2025-03-01")),
        )
        val list = spendingDao.observeSpendings(email).first()
        assertEquals(1, list.size)
        assertEquals(99L, list[0].remoteId)
    }

    @Test
    fun spendingDao_syncForUser_keepsPendingSpendings() = runTest {
        val email = "u@x.y"
        val pending = SpendingEntity(
            localId = 0,
            amount = "50",
            categoryId = 1,
            categoryName = "Food",
            subCategoryId = null,
            subCategoryName = null,
            date = "2025-02-02",
            description = "offline",
            userEmail = email,
            remoteId = null,
            clientId = "pending-1",
            syncStatus = SpendingSyncStatus.PENDING,
        )
        val pendingId = spendingDao.upsertSpending(pending)
        spendingDao.upsertSpending(syncedSpending(100, email))

        spendingDao.syncForUser(
            email,
            listOf(syncedSpending(99, email, amount = "10", date = "2025-03-01")),
        )

        val list = spendingDao.observeSpendings(email).first()
        assertEquals(2, list.size)
        val keptPending = list.first { it.localId == pendingId }
        assertEquals(SpendingSyncStatus.PENDING, keptPending.syncStatus)
        assertEquals("50", keptPending.amount)
        assertEquals("pending-1", keptPending.clientId)
        // старый synced удалён, новый synced добавлен
        assertEquals(listOf(99L), list.filter { it.syncStatus == SpendingSyncStatus.SYNCED }.map { it.remoteId })
    }

    @Test
    fun spendingDao_syncForUser_doesNotOverwritePendingByClientId() = runTest {
        val email = "u@x.y"
        val pendingId = spendingDao.upsertSpending(
            SpendingEntity(
                localId = 0,
                amount = "50",
                categoryId = 1,
                categoryName = "",
                subCategoryId = null,
                subCategoryName = null,
                date = "2025-02-02",
                description = null,
                userEmail = email,
                clientId = "same-client",
                syncStatus = SpendingSyncStatus.PENDING,
            )
        )
        spendingDao.syncForUser(
            email,
            listOf(
                SpendingEntity(
                    localId = 0,
                    amount = "999",
                    categoryId = 1,
                    categoryName = "Food",
                    subCategoryId = null,
                    subCategoryName = null,
                    date = "2025-03-01",
                    description = null,
                    userEmail = email,
                    remoteId = 77,
                    clientId = "same-client",
                    syncStatus = SpendingSyncStatus.SYNCED,
                )
            ),
        )
        val local = spendingDao.getByLocalId(pendingId)!!
        assertEquals(SpendingSyncStatus.PENDING, local.syncStatus)
        assertEquals("50", local.amount)
    }

    @Test
    fun spendingDao_pendingQueueOrderAndReplaceWithSynced() = runTest {
        val email = "u@x.y"
        val localId = spendingDao.upsertSpending(
            SpendingEntity(
                localId = 0,
                amount = "50",
                categoryId = 1,
                categoryName = "",
                subCategoryId = null,
                subCategoryName = null,
                date = "2025-02-02",
                description = null,
                userEmail = email,
                clientId = "client-1",
                syncStatus = SpendingSyncStatus.PENDING,
            )
        )
        assertEquals(listOf(localId), spendingDao.getPendingForUser(email).map { it.localId })
        spendingDao.replaceWithSynced(
            localId,
            SpendingEntity(
                localId = 0,
                amount = "50",
                categoryId = 1,
                categoryName = "Food",
                subCategoryId = null,
                subCategoryName = null,
                date = "2025-02-02",
                description = null,
                userEmail = email,
                remoteId = 500,
                clientId = "client-1",
                syncStatus = SpendingSyncStatus.SYNCED,
            ),
        )
        val list = spendingDao.observeSpendings(email).first()
        assertEquals(1, list.size)
        assertEquals(localId, list[0].localId)
        assertEquals(500L, list[0].remoteId)
        assertEquals(SpendingSyncStatus.SYNCED, list[0].syncStatus)
        assertTrue(spendingDao.getPendingForUser(email).isEmpty())
    }

    @Test
    fun spendingDao_pendingQueueExcludesErrorUntilRetry() = runTest {
        val email = "u@x.y"
        val pendingId = spendingDao.upsertSpending(
            SpendingEntity(
                localId = 0, amount = "10", categoryId = 1, categoryName = "", subCategoryId = null,
                subCategoryName = null, date = "2025-01-01", description = null, userEmail = email,
                clientId = "pending-1", syncStatus = SpendingSyncStatus.PENDING,
            )
        )
        val errorId = spendingDao.upsertSpending(
            SpendingEntity(
                localId = 0, amount = "20", categoryId = 1, categoryName = "", subCategoryId = null,
                subCategoryName = null, date = "2025-01-02", description = null, userEmail = email,
                clientId = "error-1", syncStatus = SpendingSyncStatus.ERROR, lastError = "bad request",
            )
        )

        assertEquals(listOf(pendingId), spendingDao.getPendingForUser(email).map { it.localId })

        spendingDao.markForRetry(errorId, email)

        assertEquals(listOf(pendingId, errorId), spendingDao.getPendingForUser(email).map { it.localId })
        assertNull(spendingDao.getByLocalId(errorId)!!.lastError)
        assertEquals(SpendingSyncStatus.PENDING, spendingDao.getByLocalId(errorId)!!.syncStatus)
    }

    @Test
    fun spendingDao_isolatedByUserEmail() = runTest {
        spendingDao.upsertSpending(syncedSpending(1, "a@a", "1", remoteId = 1))
        spendingDao.upsertSpending(syncedSpending(2, "b@b", "2", remoteId = 2))
        assertEquals(1, spendingDao.observeSpendings("a@a").first().size)
        assertEquals(1, spendingDao.observeSpendings("b@b").first().size)
        assertEquals(0, spendingDao.observeSpendings("c@c").first().size)
    }

    @Test
    fun spendingDao_deleteSpending() = runTest {
        val email = "u@x.y"
        spendingDao.upsertSpending(syncedSpending(1, email, "10"))
        spendingDao.deleteSpending(1)
        assertTrue(spendingDao.observeSpendings(email).first().isEmpty())
    }

    @Test
    fun clearAllTables_removesAllDataFromAllTables() = runTest {
        val email = "logout-test@x.y"

        // Раскладываем данные во все 4 таблицы
        userDao.upsertUser(UserEntity(1, email))
        categoryDao.upsertCategory(CategoryEntity(1, "Food", email))
        categoryDao.upsertSubCategory(SubCategoryEntity(10, "Pizza", 1))
        spendingDao.upsertSpending(
            SpendingEntity(
                localId = 1, amount = "50", categoryId = 1, categoryName = "Food",
                subCategoryId = 10, subCategoryName = "Pizza",
                date = "2025-01-01", description = "Lunch", userEmail = email,
                remoteId = 1, clientId = "c-1",
            ),
        )

        // Убеждаемся что данные есть
        assertNotNull(userDao.observeCurrentUser().first())
        assertEquals(1, categoryDao.observeCategories(email).first().size)
        assertEquals(1, categoryDao.observeSubCategories(1).first().size)
        assertEquals(1, spendingDao.observeSpendings(email).first().size)

        // clearAllTables() — имитирует logout
        db.clearAllTables()

        // Все таблицы пусты
        assertNull(userDao.observeCurrentUser().first())
        assertTrue(categoryDao.observeCategories(email).first().isEmpty())
        assertTrue(categoryDao.observeSubCategories(1).first().isEmpty())
        assertTrue(spendingDao.observeSpendings(email).first().isEmpty())
    }
}
