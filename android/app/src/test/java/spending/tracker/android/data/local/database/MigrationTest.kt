package spending.tracker.android.data.local.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import spending.tracker.android.domain.model.SpendingSyncStatus

/** Проверяет миграцию Room 4 → 5 без потери локальных расходов. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [33],
    manifest = Config.NONE,
    application = spending.tracker.android.TestApplication::class,
)
@OptIn(ExperimentalCoroutinesApi::class)
class MigrationTest {

    private val dbName = "migration-test.db"
    private lateinit var context: Context
    private var db: AppDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        db?.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `migration 4 to 5 keeps spending rows`() = runTest {
        val file = context.getDatabasePath(dbName)
        file.parentFile?.mkdirs()
        val old = SQLiteDatabase.openOrCreateDatabase(file, null)
        old.execSQL("CREATE TABLE `users` (`id` INTEGER NOT NULL, `email` TEXT NOT NULL, PRIMARY KEY(`id`))")
        old.execSQL(
            "CREATE TABLE `categories` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `userEmail` TEXT NOT NULL, PRIMARY KEY(`id`))"
        )
        old.execSQL("CREATE INDEX `index_categories_userEmail` ON `categories` (`userEmail`)")
        old.execSQL(
            "CREATE TABLE `subcategories` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `categoryId` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
        old.execSQL("CREATE INDEX `index_subcategories_categoryId` ON `subcategories` (`categoryId`)")
        old.execSQL(
            """
            CREATE TABLE `spendings` (
                `id` INTEGER NOT NULL,
                `amount` TEXT NOT NULL,
                `categoryId` INTEGER NOT NULL,
                `categoryName` TEXT NOT NULL,
                `subCategoryId` INTEGER,
                `subCategoryName` TEXT,
                `date` TEXT NOT NULL,
                `description` TEXT,
                `userEmail` TEXT NOT NULL,
                `synced` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        old.execSQL("CREATE INDEX `index_spendings_userEmail` ON `spendings` (`userEmail`)")
        old.execSQL("CREATE INDEX `index_spendings_categoryId` ON `spendings` (`categoryId`)")
        old.execSQL("CREATE INDEX `index_spendings_subCategoryId` ON `spendings` (`subCategoryId`)")
        old.execSQL("CREATE INDEX `index_spendings_date` ON `spendings` (`date`)")
        old.execSQL(
            "INSERT INTO `spendings` VALUES (42, '150.0', 1, 'Food', NULL, NULL, '2025-02-03', 'lunch', 'u@x.y', 1)"
        )
        old.execSQL(
            "INSERT INTO `spendings` VALUES (43, '20.0', 1, 'Food', NULL, NULL, '2025-02-04', 'coffee', 'u@x.y', 0)"
        )
        old.version = 4
        old.close()

        val opened = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()
        db = opened

        val synced = opened.spendingDao().getByLocalId(42)
        assertNotNull(synced)
        assertEquals(42L, synced!!.remoteId)
        assertEquals("150.0", synced.amount)
        assertEquals(SpendingSyncStatus.SYNCED, synced.syncStatus)
        assertEquals(false, synced.clientId.isBlank())

        val pending = opened.spendingDao().getByLocalId(43)
        assertNotNull(pending)
        assertEquals(43L, pending!!.remoteId)
        assertEquals(SpendingSyncStatus.PENDING, pending.syncStatus)
    }
}
