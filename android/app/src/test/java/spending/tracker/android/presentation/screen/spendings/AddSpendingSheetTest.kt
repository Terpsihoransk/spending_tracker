package spending.tracker.android.presentation.screen.spendings

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import spending.tracker.android.domain.model.Spending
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
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [33],
    manifest = Config.NONE,
    application = spending.tracker.android.TestApplication::class,
)
class AddSpendingSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val email = "edit-sheet@example.com"
    private lateinit var userRepo: FakeUserRepository
    private lateinit var spendingRepo: FakeSpendingRepository
    private lateinit var categoryRepo: FakeCategoryRepository

    @Before
    fun setUp() {
        userRepo = FakeUserRepository()
        spendingRepo = FakeSpendingRepository()
        categoryRepo = FakeCategoryRepository()
        runBlocking {
            userRepo.syncUser(email)
            categoryRepo.addCategory(email, "Food")
        }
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

    private fun createViewModel(): AddSpendingViewModel = AddSpendingViewModel(
        spendingId = 1L,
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
    )

    @Test
    fun `delete button in edit sheet asks confirmation`() {
        val vm = createViewModel()
        composeRule.setContent {
            AddSpendingSheet(
                onDismiss = {},
                spendingId = 1L,
                viewModel = vm,
            )
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Удалить"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Удалить")
            .performSemanticsAction(SemanticsActions.OnClick)

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Удалить расход?"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Удалить расход?").assertExists()
        assertEquals(0, spendingRepo.deleteCalls)
    }

    @Test
    fun `confirm delete in edit sheet deletes spending and dismisses`() {
        val vm = createViewModel()
        var dismissed = false
        composeRule.setContent {
            AddSpendingSheet(
                onDismiss = { dismissed = true },
                spendingId = 1L,
                viewModel = vm,
            )
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Удалить"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Удалить")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Удалить расход?"))
                .fetchSemanticsNodes().isNotEmpty()
        }

        // «Удалить» есть и в шите, и в диалоге подтверждения; подтверждаем именно в диалоге.
        composeRule.onNode(
            hasText("Удалить") and
                hasAnyAncestor(isDialog()) and
                hasAnyAncestor(hasAnyDescendant(hasText("Удалить расход?")))
        ).performSemanticsAction(SemanticsActions.OnClick)

        composeRule.waitUntil(5_000) { spendingRepo.deleteCalls == 1 }
        assertEquals(1, spendingRepo.deleteCalls)
        composeRule.waitUntil(5_000) { dismissed }
        assertTrue(dismissed)
    }
}
