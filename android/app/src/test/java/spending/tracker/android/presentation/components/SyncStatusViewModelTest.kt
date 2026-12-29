package spending.tracker.android.presentation.components

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import spending.tracker.android.data.sync.SyncStatusStore

@OptIn(ExperimentalCoroutinesApi::class)
class SyncStatusViewModelTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `indicator prefers offline over syncing when server unreachable`() = runTest {
        val store = SyncStatusStore()
        val viewModel = SyncStatusViewModel(store)
        assertEquals(SyncIndicator.NONE, viewModel.indicator.value)

        store.setServerReachable(false)
        assertEquals(SyncIndicator.OFFLINE, viewModel.indicator.value)

        // Недоступность не маскируется под синхронизацию.
        store.setSyncing(true)
        assertEquals(SyncIndicator.OFFLINE, viewModel.indicator.value)

        store.setSyncing(false)
        assertEquals(SyncIndicator.OFFLINE, viewModel.indicator.value)

        store.setServerReachable(true)
        assertEquals(SyncIndicator.NONE, viewModel.indicator.value)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `syncing is shown only after server reachability is confirmed`() = runTest {
        val store = SyncStatusStore()
        val viewModel = SyncStatusViewModel(store)

        store.setSyncing(true)
        assertEquals(SyncIndicator.NONE, viewModel.indicator.value)

        store.setServerReachable(true)
        assertEquals(SyncIndicator.SYNCING, viewModel.indicator.value)

        store.setSyncing(false)
        assertEquals(SyncIndicator.NONE, viewModel.indicator.value)
        viewModel.viewModelScope.cancel()
    }
}
