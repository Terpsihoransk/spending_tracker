package spending.tracker.android.presentation.screen.categories

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import spending.tracker.android.R
import spending.tracker.android.domain.model.Category
import spending.tracker.android.domain.model.SubCategory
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
import java.io.IOException

/** Пара «категория → её подкатегории» для UI. */
data class CategoryWithSubs(
    val category: Category,
    val subCategories: List<SubCategory>,
)

data class CategoriesUiState(
    val items: List<CategoryWithSubs> = emptyList(),
    val expandedIds: Set<Long> = emptySet(),
    @StringRes val errorMessageRes: Int? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CategoriesViewModel(
    private val observeCurrentUser: ObserveCurrentUserUseCase,
    private val observeCategories: ObserveCategoriesUseCase,
    private val refreshCategories: RefreshCategoriesUseCase,
    private val observeSubCategories: ObserveSubCategoriesUseCase,
    private val refreshSubCategories: RefreshSubCategoriesUseCase,
    private val addCategory: AddCategoryUseCase,
    private val updateCategory: UpdateCategoryUseCase,
    private val deleteCategory: DeleteCategoryUseCase,
    private val addSubCategory: AddSubCategoryUseCase,
    private val updateSubCategory: UpdateSubCategoryUseCase,
    private val deleteSubCategory: DeleteSubCategoryUseCase,
) : ViewModel() {

    private val expanded = MutableStateFlow<Set<Long>>(emptySet())
    private val error = MutableStateFlow<Int?>(null)
    private val isLoading = MutableStateFlow(false)
    private val isRefreshing = MutableStateFlow(false)

    private val userEmail: StateFlow<String?> = observeCurrentUser()
        .map { it?.email }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val categoriesFlow = userEmail.flatMapLatest { email ->
        if (email == null) flowOf(emptyList()) else observeCategories(email)
    }

    val state: StateFlow<CategoriesUiState> = combine(
        categoriesFlow,
        expanded,
        error,
        isLoading,
        isRefreshing,
    ) { cats, exp, err, loading, refreshing ->
        CategoriesUiState(
            items = cats.map { CategoryWithSubs(it, emptyList()) },
            expandedIds = exp,
            errorMessageRes = err,
            isLoading = loading,
            isRefreshing = refreshing,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CategoriesUiState(),
    )

    init {
        viewModelScope.launch {
            userEmail.collect { email ->
                if (email != null) {
                    isLoading.value = true
                    refreshCategories(email)
                        .onFailure { error.value = it.toUserMessage(R.string.error_refresh_categories) }
                    isLoading.value = false
                }
            }
        }
    }

    /** Подписка на подкатегории раскрытой карточки (вызывается из UI по требованию). */
    fun subCategoriesFlow(categoryId: Long) = observeSubCategories(categoryId)

    fun toggle(categoryId: Long) {
        expanded.value = if (expanded.value.contains(categoryId)) {
            expanded.value - categoryId
        } else {
            val email = userEmail.value
            if (email != null) {
                viewModelScope.launch {
                    refreshSubCategories(email, categoryId)
                        .onFailure { error.value = it.toUserMessage(R.string.error_refresh_subcategories) }
                }
            }
            expanded.value + categoryId
        }
    }

    // ---- CRUD Category ----

    fun onAddCategory(name: String) {
        val email = userEmail.value ?: return
        viewModelScope.launch {
            addCategory(email, name)
                .onFailure { error.value = it.toUserMessage(R.string.error_save_category) }
        }
    }

    fun onUpdateCategory(id: Long, name: String) {
        val email = userEmail.value ?: return
        viewModelScope.launch {
            updateCategory(email, id, name)
                .onFailure { error.value = it.toUserMessage(R.string.error_save_category) }
        }
    }

    fun onDeleteCategory(id: Long) {
        val email = userEmail.value ?: return
        viewModelScope.launch {
            deleteCategory(email, id).onFailure { e ->
                error.value = if (e.message?.contains("409") == true) {
                    R.string.error_category_in_use
                } else {
                    e.toUserMessage(R.string.error_delete_category)
                }
            }
        }
    }

    // ---- CRUD SubCategory ----

    fun onAddSubCategory(categoryId: Long, name: String) {
        val email = userEmail.value ?: return
        viewModelScope.launch {
            addSubCategory(email, categoryId, name)
                .onFailure { error.value = it.toUserMessage(R.string.error_save_subcategory) }
        }
    }

    fun onUpdateSubCategory(id: Long, categoryId: Long, name: String) {
        val email = userEmail.value ?: return
        viewModelScope.launch {
            updateSubCategory(email, id, categoryId, name)
                .onFailure { error.value = it.toUserMessage(R.string.error_save_subcategory) }
        }
    }

    fun onDeleteSubCategory(id: Long) {
        val email = userEmail.value ?: return
        viewModelScope.launch {
            deleteSubCategory(email, id).onFailure { e ->
                error.value = if (e.message?.contains("409") == true) {
                    R.string.error_subcategory_in_use
                } else {
                    e.toUserMessage(R.string.error_delete_subcategory)
                }
            }
        }
    }

    fun clearError() {
        error.value = null
    }

    fun refresh() {
        val email = userEmail.value
        if (email == null) {
            isRefreshing.value = false
            return
        }
        viewModelScope.launch {
            isRefreshing.value = true
            try {
                refreshCategories(email).getOrThrow()
            } catch (e: Exception) {
                error.value = e.toUserMessage(R.string.error_refresh_categories)
            } finally {
                isRefreshing.value = false
            }
        }
    }

    /** Сетевые сбои и таймауты — без технических деталей (URL, стек OkHttp/Ktor). */
    @StringRes
    private fun Throwable.toUserMessage(@StringRes fallback: Int): Int =
        if (this is IOException) R.string.error_no_connection else fallback
}
