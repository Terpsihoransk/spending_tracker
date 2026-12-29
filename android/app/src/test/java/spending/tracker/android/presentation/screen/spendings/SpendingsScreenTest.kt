package spending.tracker.android.presentation.screen.spendings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsActions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import spending.tracker.android.domain.model.Spending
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
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [33],
    manifest = Config.NONE,
    application = spending.tracker.android.TestApplication::class,
)
class SpendingsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val email = "screen@example.com"
    private lateinit var userRepo: FakeUserRepository
    private lateinit var spendingRepo: FakeSpendingRepository
    private lateinit var categoryRepo: FakeCategoryRepository

    @Before
    fun setUp() {
        userRepo = FakeUserRepository()
        spendingRepo = FakeSpendingRepository()
        categoryRepo = FakeCategoryRepository()
        runBlocking { userRepo.syncUser(email) }
        spendingRepo.seed(
            email,
            listOf(
                Spending(
                    id = 1L,
                    amount = BigDecimal("150.00"),
                    categoryId = 1L,
                    categoryName = "Food",
                    subCategoryId = null,
                    subCategoryName = null,
                    date = LocalDate.now(),
                    description = "Lunch",
                    userEmail = email,
                )
            ),
        )
    }

    private fun createViewModel(): SpendingsViewModel = SpendingsViewModel(
        observeCurrentUser = ObserveCurrentUserUseCase(userRepo),
        observeSpendings = ObserveSpendingsUseCase(spendingRepo),
        refreshSpendings = RefreshSpendingsUseCase(spendingRepo),
        observeCategories = ObserveCategoriesUseCase(categoryRepo),
        refreshCategories = RefreshCategoriesUseCase(categoryRepo),
        deleteSpending = DeleteSpendingUseCase(spendingRepo),
        retrySpending = RetrySpendingUseCase(spendingRepo),
    )

    @Test
    fun `refresh failure is shown in snackbar`() {
        spendingRepo.failRefreshWith = IOException("Connection refused")
        val vm = createViewModel()
        composeRule.setContent { SpendingsScreen(viewModel = vm) }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Нет связи с сервером"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitUntil(5_000) { vm.state.value.errorMessageRes == null }
        composeRule.onNodeWithText("Нет связи с сервером").assertIsDisplayed()
    }

    @Test
    fun `long press action has delete label for accessibility`() {
        composeRule.setContent { SpendingsScreen(viewModel = createViewModel()) }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Lunch", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }

        val node = composeRule.onNodeWithText("Lunch", substring = true).fetchSemanticsNode()
        assertEquals("Удалить расход", node.config[SemanticsActions.OnLongClick].label)
    }

    @Test
    fun `long press asks confirmation and cancel keeps spending`() {
        composeRule.setContent { SpendingsScreen(viewModel = createViewModel()) }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Lunch", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Lunch", substring = true).performTouchInput { longClick() }
        composeRule.onNodeWithText("Удалить расход?").assertIsDisplayed()
        assertEquals(0, spendingRepo.deleteCalls)

        composeRule.onNodeWithText("Отмена").performClick()
        composeRule.onNodeWithText("Удалить расход?").assertDoesNotExist()
        assertEquals(0, spendingRepo.deleteCalls)
    }

    @Test
    fun `long press confirm deletes spending`() {
        composeRule.setContent { SpendingsScreen(viewModel = createViewModel()) }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Lunch", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Lunch", substring = true).performTouchInput { longClick() }
        composeRule.onNodeWithText("Удалить").performClick()

        composeRule.waitUntil(5_000) { spendingRepo.deleteCalls == 1 }
        assertEquals(1, spendingRepo.deleteCalls)
    }
}
