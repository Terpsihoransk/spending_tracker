package spending.tracker.android.domain.model

import java.math.BigDecimal
import java.time.LocalDate

data class Spending(
    val id: Long,
    val amount: BigDecimal,
    val categoryId: Long,
    val categoryName: String,
    val subCategoryId: Long?,
    val subCategoryName: String?,
    val date: LocalDate,
    val description: String?,
    val userEmail: String,
    val remoteId: Long? = null,
    val syncStatus: SpendingSyncStatus = SpendingSyncStatus.SYNCED,
    val lastError: String? = null,
) {
    /** Запись сохранена локально и ещё не подтверждена сервером. */
    val isPending: Boolean
        get() = syncStatus != SpendingSyncStatus.SYNCED
}
