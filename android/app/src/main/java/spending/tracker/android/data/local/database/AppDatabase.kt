package spending.tracker.android.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import spending.tracker.android.data.local.dao.CategoryDao
import spending.tracker.android.data.local.dao.SpendingDao
import spending.tracker.android.data.local.dao.UserDao
import spending.tracker.android.data.local.entity.CategoryEntity
import spending.tracker.android.data.local.entity.SpendingEntity
import spending.tracker.android.data.local.entity.SubCategoryEntity
import spending.tracker.android.data.local.entity.UserEntity

@Database(
    entities = [
        UserEntity::class,
        CategoryEntity::class,
        SubCategoryEntity::class,
        SpendingEntity::class
    ],
    version = 5,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun spendingDao(): SpendingDao
    abstract fun categoryDao(): CategoryDao
    abstract fun userDao(): UserDao

    companion object {
        const val DATABASE_NAME = "spending_tracker_db"

        /** 4 → 5: локальный ключ, remoteId, clientId и статус синхронизации без потери данных. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `spendings_new` (
                        `localId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `amount` TEXT NOT NULL,
                        `categoryId` INTEGER NOT NULL,
                        `categoryName` TEXT NOT NULL,
                        `subCategoryId` INTEGER,
                        `subCategoryName` TEXT,
                        `date` TEXT NOT NULL,
                        `description` TEXT,
                        `userEmail` TEXT NOT NULL,
                        `remoteId` INTEGER,
                        `clientId` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `lastError` TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `spendings_new` (
                        `localId`, `amount`, `categoryId`, `categoryName`, `subCategoryId`,
                        `subCategoryName`, `date`, `description`, `userEmail`, `remoteId`,
                        `clientId`, `syncStatus`, `lastError`
                    )
                    SELECT
                        `id`, `amount`, `categoryId`, `categoryName`, `subCategoryId`,
                        `subCategoryName`, `date`, `description`, `userEmail`, `id`,
                        lower(hex(randomblob(16))),
                        CASE WHEN `synced` = 1 THEN 'SYNCED' ELSE 'PENDING' END,
                        NULL
                    FROM `spendings`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `spendings`")
                db.execSQL("ALTER TABLE `spendings_new` RENAME TO `spendings`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_spendings_userEmail` ON `spendings` (`userEmail`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_spendings_categoryId` ON `spendings` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_spendings_subCategoryId` ON `spendings` (`subCategoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_spendings_date` ON `spendings` (`date`)")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_spendings_userEmail_remoteId` " +
                        "ON `spendings` (`userEmail`, `remoteId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_spendings_userEmail_clientId` " +
                        "ON `spendings` (`userEmail`, `clientId`)"
                )
            }
        }
    }
}
