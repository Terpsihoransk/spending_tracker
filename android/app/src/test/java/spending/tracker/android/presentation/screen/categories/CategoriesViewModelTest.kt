package spending.tracker.android.presentation.screen.categories

import androidx.lifecycle.viewModelScope
import io.ktor.http.HttpStatusCode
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
import spending.tracker.android.data.remote.api.ApiErrorException
import spending.tracker.android.domain.usecase.AddCategoryUseCase
import spending.tracker.android.domain.usecase.AddSubCategoryUseCase
import spending.tracker.android.domain.usecase.DeleteCategoryUseCase
import spending.tracker.android.domain.usecase.DeleteSubCategoryUseCase
import spending.tracker.android.domain.usecase.ObserveCategoriesUseCase
import spending.tracker.android.domain.usecase.ObserveCurrentUserUseCase
import spending.tracker.android.domain.usecase.ObserveSubCategoriesUseCase
import spending.tracker.android.domain.usecase.RefreshCategoriesUseCase
import spending.tracker.android.domain.usecase.RefreshSubCategoriesUseCase
import spending.tracker.android.domain.usecase.UpdateCategoryUseCase
import spending.tracker.android.domain.usecase.UpdateSubCategoryUseCase
import spending.tracker.android.fakes.FakeCategoryRepository
import spending.tracker.android.fakes.FakeUserRepository
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class CategoriesViewModelTest {

    private val email = "categories@example.com"
    private lateinit var userRepo: FakeUserRepository
    private lateinit var categoryRepo: FakeCategoryRepository
    private var viewModel: CategoriesViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        userRepo = FakeUserRepository()
        categoryRepo = FakeCategoryRepository()
    }

    @After
    fun tearDown() {
        viewModel?.viewModelScope?.cancel()
        Dispatchers.resetMain()
    }

    private fun createViewModel(): CategoriesViewModel = CategoriesViewModel(
        observeCurrentUser = ObserveCurrentUserUseCase(userRepo),
        observeCategories = ObserveCategoriesUseCase(categoryRepo),
        refreshCategories = RefreshCategoriesUseCase(categoryRepo),
        observeSubCategories = ObserveSubCategoriesUseCase(categoryRepo),
        refreshSubCategories = RefreshSubCategoriesUseCase(categoryRepo),
        addCategory = AddCategoryUseCase(categoryRepo),
        updateCategory = UpdateCategoryUseCase(categoryRepo),
        deleteCategory = DeleteCategoryUseCase(categoryRepo),
        addSubCategory = AddSubCategoryUseCase(categoryRepo),
        updateSubCategory = UpdateSubCategoryUseCase(categoryRepo),
        deleteSubCategory = DeleteSubCategoryUseCase(categoryRepo),
    ).also { viewModel = it }

    @Test
    fun `network failure shows human readable error instead of raw exception message`() = runTest {
        userRepo.syncUser(email)
        categoryRepo.failRefreshWith =
            IOException("unexpected end of stream on http://10.0.2.2:8081/api/v1/categories")

        val state = createViewModel().state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_no_connection, state.errorMessageRes)
    }

    @Test
    fun `other refresh failure shows generic categories error`() = runTest {
        userRepo.syncUser(email)
        categoryRepo.failRefreshWith = IllegalStateException("boom http://10.0.2.2:8081")

        val state = createViewModel().state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_refresh_categories, state.errorMessageRes)
    }

    @Test
    fun `delete category conflict shows category in use message`() = runTest {
        userRepo.syncUser(email)
        categoryRepo.failDeleteWith =
            ApiErrorException(HttpStatusCode.Conflict, "CATEGORY_IN_USE")
        val vm = createViewModel()

        vm.onDeleteCategory(1L)
        val state = vm.state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_category_in_use, state.errorMessageRes)
    }

    @Test
    fun `delete subcategory conflict shows subcategory in use message`() = runTest {
        userRepo.syncUser(email)
        categoryRepo.failDeleteSubWith =
            ApiErrorException(HttpStatusCode.Conflict, "SUBCATEGORY_IN_USE")
        val vm = createViewModel()

        vm.onDeleteSubCategory(1L)
        val state = vm.state.dropWhile { it.errorMessageRes == null }.first()

        assertEquals(R.string.error_subcategory_in_use, state.errorMessageRes)
    }
}
