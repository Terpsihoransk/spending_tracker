package spending.tracker.android.presentation.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import spending.tracker.android.data.sync.SyncStatusStore

/** Состояние индикатора связи/синхронизации. */
enum class SyncIndicator {
    NONE,
    OFFLINE,
    SYNCING,
}

class SyncStatusViewModel(store: SyncStatusStore) : ViewModel() {
    val indicator: StateFlow<SyncIndicator> = combine(
        store.syncing,
        store.serverReachable,
    ) { syncing, reachable ->
        when {
            syncing -> SyncIndicator.SYNCING
            reachable == false -> SyncIndicator.OFFLINE
            else -> SyncIndicator.NONE
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SyncIndicator.NONE,
    )
}
