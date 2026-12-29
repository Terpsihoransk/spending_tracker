package spending.tracker.android.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import spending.tracker.android.domain.model.SpendingSyncStatus

@Entity(
    tableName = "spendings",
    indices = [
        Index("userEmail"),
        Index("categoryId"),
        Index("subCategoryId"),
        Index("date"),
        Index(value = ["userEmail", "remoteId"], unique = true),
        Index(value = ["userEmail", "clientId"])
    ]
)
data class SpendingEntity(
    /** Локальный ключ: autoGenerate для новых записей, стабильный для UI и повторов. */
    @PrimaryKey(autoGenerate = true) val localId: Long = 0,
    /** Хранится как String (BigDecimal.toPlainString()) для точного представления денег. */
    val amount: String,
    val categoryId: Long,
    val categoryName: String,
    val subCategoryId: Long?,
    val subCategoryName: String?,
    val date: String, // ISO-8601 (LocalDate.toString())
    val description: String?,
    val userEmail: String,
    /** Серверный id, появляется после успешного POST/GET. */
    val remoteId: Long? = null,
    /** Стабильный клиентский UUID для идемпотентной повторной отправки. */
    val clientId: String = "",
    val syncStatus: SpendingSyncStatus = SpendingSyncStatus.SYNCED,
    val lastError: String? = null,
)
