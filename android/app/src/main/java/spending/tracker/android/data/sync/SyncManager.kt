package spending.tracker.android.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import spending.tracker.android.data.local.dao.SpendingDao
import spending.tracker.android.data.local.dao.UserDao
import spending.tracker.android.domain.repository.SpendingRepository

/**
 * Автосинхронизация расходов: при запуске, при появлении сети и по таймауту,
 * пока сервер недоступен или есть неотправленные записи.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncManager(
    private val context: Context,
    private val userDao: UserDao,
    private val spendingDao: SpendingDao,
    private val spendingRepository: SpendingRepository,
    private val syncStatusStore: SyncStatusStore,
    private val scope: CoroutineScope,
    private val retryIntervalMs: Long = DEFAULT_RETRY_INTERVAL_MS,
) {
    private val refreshMutex = Mutex()
    private var started = false

    @Volatile
    private var currentEmail: String? = null

    fun start() {
        if (started) return
        started = true

        scope.launch {
            userDao.observeCurrentUser()
                .map { it?.email }
                .distinctUntilChanged()
                .collectLatest { email ->
                    currentEmail = email
                    if (email == null) return@collectLatest
                    refresh(email)
                    while (isActive) {
                        delay(retryIntervalMs)
                        val offline = syncStatusStore.serverReachable.value == false
                        val hasPending = spendingDao.getPendingForUser(email).isNotEmpty()
                        if (offline || hasPending) {
                            refresh(email)
                        }
                    }
                }
        }

        registerNetworkCallback()
    }

    private suspend fun refresh(email: String) {
        refreshMutex.withLock {
            spendingRepository.refreshSpendings(email)
        }
    }

    private fun registerNetworkCallback() {
        val connectivityManager = context.getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val email = currentEmail ?: return
                scope.launch { refresh(email) }
            }
        }
        try {
            connectivityManager.registerDefaultNetworkCallback(callback)
        } catch (e: RuntimeException) {
            Log.w(TAG, "registerDefaultNetworkCallback failed", e)
        }
    }

    private companion object {
        const val TAG = "SyncManager"
        const val DEFAULT_RETRY_INTERVAL_MS = 30_000L
    }
}
