package spending.tracker.android.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import org.koin.core.context.GlobalContext
import spending.tracker.android.data.local.dao.UserDao
import spending.tracker.android.domain.repository.SpendingRepository

/**
 * Фоновая синхронизация через WorkManager: сеть есть, а процесса приложения может не быть
 * (после закрытия/выгрузки процесса, например свайпа из недавних), поэтому очередь уходит
 * без ручного перезапуска. После force-stop Android снимает задания WorkManager —
 * очередь доставится при следующем запуске приложения.
 */
class SyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // WorkManager может начать работу до Koin в Application.onCreate — тогда повторим позже.
        val koin = GlobalContext.getOrNull() ?: return Result.retry()
        val userDao: UserDao = koin.get()
        val repository: SpendingRepository = koin.get()
        val email = userDao.observeCurrentUser().first()?.email ?: return Result.success()
        return repository.refreshSpendings(email).fold(
            onSuccess = { Result.success() },
            onFailure = { Result.retry() },
        )
    }
}
