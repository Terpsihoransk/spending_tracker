package spending.tracker.android

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import spending.tracker.android.data.sync.SyncManager
import spending.tracker.android.data.sync.SyncWorker
import spending.tracker.android.di.appModule
import java.util.concurrent.TimeUnit

class SpendingTrackerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidLogger()
            androidContext(this@SpendingTrackerApp)
            modules(appModule)
        }
        GlobalContext.get().get<SyncManager>().start()
        scheduleBackgroundSync()
    }

    /** Периодическая доставка очереди, когда процесс приложения был остановлен пользователем. */
    private fun scheduleBackgroundSync() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    private companion object {
        const val SYNC_WORK_NAME = "spending-sync"
    }
}
