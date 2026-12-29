package spending.tracker.android.presentation.screen.spendings

import androidx.lifecycle.viewModelScope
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
import spending.tracker.android.R
import spending.tracker.android.domain.usecase.DeleteSpendingUseCase
import spending.tracker.android.domain.usecase.ObserveCategoriesUseCase
import spending.tracker.android.domain.usecase.ObserveCurrentUserUseCase
import spending.tracker.android.domain.usecase.ObserveSpendingsUseCase
import spending.tracker.android.domain.usecase.RefreshCategoriesUseCase
import spending.tracker.android.domain.usecase.RefreshSpendingsUseCase
import spending.tracker.android.domain.usecase.RetrySpendingUseCase
import spending.tracker.android.fakes.FakeCategoryRepository
import spending.tracker.android.fakes.FakeSpendingRepository
import spending.tracker.android.fakes.FakeUserRepository
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SpendingsViewModelTest {

    private val email = "spendings@example.com"
    private lateinit var userRepo: FakeUserRepository
    private lateinit var spendingRepo: FakeSpendingRepository
    private lateinit var categoryRepo: FakeCategoryRepository
    private var viewModel: SpendingsViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        userRepo = FakeUserRepository()
        spendingRepo = FakeSpendingRepository()
        categoryRepo = FakeCategoryRepository()
    }

    @After
    fun tearDown() {
        viewModel?.viewModelScope?.cancel()
        Dispatchers.resetMain()
    }

    private fun createViewModel(): SpendingsViewModel = SpendingsViewModel(
        observeCurrentUser = ObserveCurrentUserUseCase(userRepo),
        observeSpendings = ObserveSpendingsUseCase(spendingRepo),
        refreshSpendings = RefreshSpendingsUseCase(spendingRepo),
        observeCategories = ObserveCategoriesUseCase(categoryRepo),
        refreshCategories = RefreshCategoriesUseCase(categoryRepo),
        deleteSpending = DeleteSpendingUseCase(spendingRepo),
        retrySpending = RetrySpendingUseCase(spendingRepo),
    ).also { viewModel = it }

    @Test
    fun `refresh network failure shows human readable message`() = runTest {
        userRepo.syncUser(email)
        spendingRepo.failRefreshWith = IOException(
            "unexpected end of stream on http://10.0.2.2:8081/api/v1/spending",
        )

        val state = createViewModel().state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_no_connection, state.errorMessageRes)
    }

    @Test
    fun `refresh other failure shows generic spendings error`() = runTest {
        userRepo.syncUser(email)
        spendingRepo.failRefreshWith = IllegalStateException("boom http://10.0.2.2:8081")

        val state = createViewModel().state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_refresh_spendings, state.errorMessageRes)
    }

    @Test
    fun `categories refresh failure shows categories error`() = runTest {
        userRepo.syncUser(email)
        categoryRepo.failRefreshWith = IllegalStateException("boom http://10.0.2.2:8081")

        val state = createViewModel().state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_refresh_categories, state.errorMessageRes)
    }

    @Test
    fun `delete network failure shows human readable message`() = runTest {
        userRepo.syncUser(email)
        val vm = createViewModel()
        spendingRepo.failDeleteWith = IOException("Connection refused")

        vm.onDelete(1L)
        val state = vm.state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_no_connection, state.errorMessageRes)
    }

    @Test
    fun `delete other failure shows generic delete error`() = runTest {
        userRepo.syncUser(email)
        val vm = createViewModel()
        spendingRepo.failDeleteWith = IllegalStateException("boom http://10.0.2.2:8081")

        vm.onDelete(1L)
        val state = vm.state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_delete_spending, state.errorMessageRes)
    }

    @Test
    fun `retry failure shows generic retry error`() = runTest {
        userRepo.syncUser(email)
        val vm = createViewModel()
        spendingRepo.failRetryWith = IllegalStateException("boom http://10.0.2.2:8081")

        vm.onRetry(1L)
        val state = vm.state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_retry_spending, state.errorMessageRes)
    }

    @Test
    fun `clearError resets error message`() = runTest {
        userRepo.syncUser(email)
        spendingRepo.failRefreshWith = IOException("Connection refused")
        val vm = createViewModel()
        vm.state.dropWhile { it.errorMessageRes == null }.first()

        vm.clearError()
        val state = vm.state.dropWhile { it.errorMessageRes != null }.first()

        assertEquals(null, state.errorMessageRes)
    }

    @Test
    fun `manual refresh network failure shows human readable message`() = runTest {
        userRepo.syncUser(email)
        val vm = createViewModel()
        spendingRepo.failRefreshWith = IOException("Connection refused")

        vm.onRefresh()
        val state = vm.state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_no_connection, state.errorMessageRes)
    }
}
