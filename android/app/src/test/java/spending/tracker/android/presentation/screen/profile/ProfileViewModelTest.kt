package spending.tracker.android.presentation.screen.profile

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import spending.tracker.android.R
import spending.tracker.android.data.local.prefs.SessionManager
import spending.tracker.android.domain.usecase.ClearUserUseCase
import spending.tracker.android.domain.usecase.ObserveCurrentUserUseCase
import spending.tracker.android.domain.usecase.RefreshCategoriesUseCase
import spending.tracker.android.domain.usecase.RefreshSpendingsUseCase
import spending.tracker.android.domain.usecase.SyncUserUseCase
import spending.tracker.android.fakes.FakeCategoryRepository
import spending.tracker.android.fakes.FakeSpendingRepository
import spending.tracker.android.fakes.FakeUserRepository
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [33],
    manifest = Config.NONE,
    application = spending.tracker.android.TestApplication::class,
)
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    private val email = "profile@example.com"
    private lateinit var context: Context
    private lateinit var sessionManager: SessionManager
    private lateinit var userRepo: FakeUserRepository
    private lateinit var spendingRepo: FakeSpendingRepository
    private lateinit var categoryRepo: FakeCategoryRepository
    private var viewModel: ProfileViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        sessionManager = SessionManager(context)
        userRepo = FakeUserRepository()
        spendingRepo = FakeSpendingRepository()
        categoryRepo = FakeCategoryRepository()
    }

    @After
    fun tearDown() {
        viewModel?.viewModelScope?.cancel()
        Dispatchers.resetMain()
    }

    private fun createViewModel(): ProfileViewModel = ProfileViewModel(
        observeCurrentUser = ObserveCurrentUserUseCase(userRepo),
        clearUser = ClearUserUseCase(userRepo),
        sessionManager = sessionManager,
        syncUser = SyncUserUseCase(userRepo),
        refreshSpendings = RefreshSpendingsUseCase(spendingRepo),
        refreshCategories = RefreshCategoriesUseCase(categoryRepo),
    ).also { viewModel = it }

    @Test
    fun `refresh network failure shows human readable error`() = runTest {
        sessionManager.setEmail(email)
        userRepo.failSyncWith = IOException("Connection refused http://10.0.2.2:8081")
        val vm = createViewModel()

        vm.refresh()
        val state = vm.state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_no_connection, state.errorMessageRes)
    }

    @Test
    fun `refresh other failure shows contextual profile error`() = runTest {
        sessionManager.setEmail(email)
        spendingRepo.failRefreshWith = IllegalStateException("boom http://10.0.2.2:8081")
        val vm = createViewModel()

        vm.refresh()
        val state = vm.state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_refresh_profile, state.errorMessageRes)
    }
}
