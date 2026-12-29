package spending.tracker.android.presentation.screen.spendings

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import spending.tracker.android.R
import spending.tracker.android.domain.usecase.AddCategoryUseCase
import spending.tracker.android.domain.usecase.AddSpendingUseCase
import spending.tracker.android.domain.usecase.AddSubCategoryUseCase
import spending.tracker.android.domain.usecase.DeleteSpendingUseCase
import spending.tracker.android.domain.usecase.GetSpendingByIdUseCase
import spending.tracker.android.domain.usecase.ObserveCategoriesUseCase
import spending.tracker.android.domain.usecase.ObserveCurrentUserUseCase
import spending.tracker.android.domain.usecase.ObserveSubCategoriesUseCase
import spending.tracker.android.domain.usecase.RefreshSubCategoriesUseCase
import spending.tracker.android.domain.usecase.UpdateSpendingUseCase
import spending.tracker.android.fakes.FakeCategoryRepository
import spending.tracker.android.fakes.FakeSpendingRepository
import spending.tracker.android.fakes.FakeUserRepository
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AddSpendingViewModelTest {

    private val email = "add-spending@example.com"
    private lateinit var userRepo: FakeUserRepository
    private lateinit var spendingRepo: FakeSpendingRepository
    private lateinit var categoryRepo: FakeCategoryRepository
    private var viewModel: AddSpendingViewModel? = null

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

    private fun createViewModel(): AddSpendingViewModel = AddSpendingViewModel(
        spendingId = null,
        observeCurrentUser = ObserveCurrentUserUseCase(userRepo),
        observeCategories = ObserveCategoriesUseCase(categoryRepo),
        observeSubCategories = ObserveSubCategoriesUseCase(categoryRepo),
        refreshSubCategories = RefreshSubCategoriesUseCase(categoryRepo),
        addSpending = AddSpendingUseCase(spendingRepo),
        updateSpending = UpdateSpendingUseCase(spendingRepo),
        getSpendingById = GetSpendingByIdUseCase(spendingRepo),
        addCategoryUseCase = AddCategoryUseCase(categoryRepo),
        addSubCategoryUseCase = AddSubCategoryUseCase(categoryRepo),
        deleteSpendingUseCase = DeleteSpendingUseCase(spendingRepo),
    ).also { viewModel = it }

    @Test
    fun `submit network failure shows no connection message`() = runTest {
        userRepo.syncUser(email)
        val vm = createViewModel()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.state.collect {}
        }
        runCurrent()
        vm.onAmountChange("10")
        vm.onCategoryChange(1L)
        spendingRepo.failAddWith = IOException("Connection refused")

        vm.submit {}
        val state = vm.state.first { it.errorMessageRes != null }

        assertEquals(R.string.error_no_connection, state.errorMessageRes)
        collector.cancel()
    }

    @Test
    fun `submit empty form shows validation message`() = runTest {
        userRepo.syncUser(email)
        val vm = createViewModel()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.state.collect {}
        }
        runCurrent()

        vm.submit {}
        val state = vm.state.first { it.errorMessageRes != null }

        assertEquals(R.string.error_fill_amount_and_category, state.errorMessageRes)
        collector.cancel()
    }
}
