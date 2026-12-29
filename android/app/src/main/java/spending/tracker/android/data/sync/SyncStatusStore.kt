package spending.tracker.android.data.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Общее состояние связи с сервером и выгрузки pending-расходов.
 * Живёт на уровне приложения, чтобы индикатор был одинаков на всех экранах.
 */
class SyncStatusStore {
    private val _serverReachable = MutableStateFlow<Boolean?>(null)
    val serverReachable: StateFlow<Boolean?> = _serverReachable.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    fun setServerReachable(reachable: Boolean) {
        _serverReachable.value = reachable
    }

    fun setSyncing(syncing: Boolean) {
        _syncing.value = syncing
    }
}
