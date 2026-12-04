package com.jorgelobo.koobe.features.budgets.manager

import app.cash.turbine.test
import com.jorgelobo.koobe.domain.model.budget.Budget
import com.jorgelobo.koobe.domain.model.category.Category
import com.jorgelobo.koobe.domain.model.constants.enums.CurrencyType
import com.jorgelobo.koobe.domain.model.constants.enums.PeriodType
import com.jorgelobo.koobe.domain.model.constants.enums.StartOfWeek
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.settings.DefaultUserSettings
import com.jorgelobo.koobe.domain.model.settings.UserSettings
import com.jorgelobo.koobe.domain.model.subcategory.Subcategory
import com.jorgelobo.koobe.domain.settings.GetUserSettingsUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetActiveBudgetsUseCase
import com.jorgelobo.koobe.domain.usecase.category.GetAllCategoriesUseCase
import com.jorgelobo.koobe.domain.usecase.subcategory.GetAllSubcategoriesUseCase
import com.jorgelobo.koobe.ui.components.model.icons.IconPack
import com.jorgelobo.koobe.ui.navigation.Route
import com.jorgelobo.koobe.ui.screen.budgets.manager.BudgetManagerEvent
import com.jorgelobo.koobe.ui.screen.budgets.manager.BudgetManagerViewModel
import com.jorgelobo.koobe.ui.screen.categories.selector.CategorySelectorConfig
import com.jorgelobo.koobe.ui.screen.categories.selector.CategorySelectorMode
import com.jorgelobo.koobe.ui.screen.categories.selector.CategorySelectorTarget
import com.jorgelobo.koobe.utils.date.DateUtils
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetManagerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val getActiveBudgets = mockk<GetActiveBudgetsUseCase>()
    private val getAllCategories = mockk<GetAllCategoriesUseCase>()
    private val getAllSubcategories = mockk<GetAllSubcategoriesUseCase>()
    private val getUserSettings = mockk<GetUserSettingsUseCase>()

    private val currentDate = DateUtils.currentDate

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state has default values`() = runTest {
        stubFlows()

        val viewModel = createViewModel()
        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertEquals(emptyList(), state.periodicBudgets)
        assertEquals(CurrencyType.EUR, state.currencyType)
    }

    @Test
    fun `loads periodic budgets`() = runTest {
        val category = fakeCategory()
        val subcategory = fakeSubcategory()

        stubFlows(
            budgets = listOf(fakeBudget1()),
            categories = listOf(category),
            subcategories = listOf(subcategory)
        )

        val viewModel = createViewModel()

        runCurrent()
        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertEquals(1, state.periodicBudgets.size)

        val periodicBudget = state.periodicBudgets.single()

        assertEquals(PeriodType.MONTHLY, periodicBudget.periodType)
        assertEquals(CurrencyType.EUR, periodicBudget.currencyType)
        assertEquals(1, periodicBudget.budgetsCount)
        assertEquals(500.0, periodicBudget.totalLimit)
        assertEquals(200.0, periodicBudget.totalSpent)
    }

    @Test
    fun `groups budgets by period`() = runTest {
        val category = fakeCategory()

        val budgets = listOf(
            fakeBudget1(),
            fakeBudget2(),
            fakeBudget3()
        )

        stubFlows(
            budgets = budgets,
            categories = listOf(category)
        )

        val viewModel = createViewModel()

        runCurrent()
        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertEquals(2, state.periodicBudgets.size)

        val monthly = state.periodicBudgets
            .first { it.periodType == PeriodType.MONTHLY }

        assertEquals(2, monthly.budgetsCount)
        assertEquals(800.0, monthly.totalLimit)
        assertEquals(300.0, monthly.totalSpent)

        val weekly = state.periodicBudgets
            .first { it.periodType == PeriodType.WEEKLY }

        assertEquals(1, weekly.budgetsCount)
        assertEquals(100.0, weekly.totalLimit)
        assertEquals(40.0, weekly.totalSpent)
    }

    @Test
    fun `ignores budgets when category does not exist`() = runTest {
        val budgets = listOf(
            fakeBudget(
                id = 1,
                categoryId = 999,
                subcategoryId = 999,
                period = PeriodType.MONTHLY
            )
        )

        stubFlows(
            budgets = budgets,
            categories = emptyList()
        )

        val viewModel = createViewModel()

        runCurrent()
        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertTrue(state.periodicBudgets.isEmpty())
    }

    @Test
    fun `uses nullable subcategory when subcategory does not exist`() = runTest {
        val category = fakeCategory()

        stubFlows(
            budgets = listOf(fakeBudget2()),
            categories = listOf(category),
            subcategories = emptyList()
        )

        val viewModel = createViewModel()

        runCurrent()
        val state = viewModel.uiState.value

        val budgetItem = state.periodicBudgets
            .single()
            .budgets
            .single()

        assertEquals(null, budgetItem.subcategory)
        assertEquals(category, budgetItem.category)
    }

    @Test
    fun `sets error state when loading budgets fails`() = runTest {
        stubFlows()

        every { getActiveBudgets(any()) } returns flow {
            throw IllegalStateException("Failed to load budgets")
        }

        val viewModel = createViewModel()

        runCurrent()
        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertEquals("Unable to load budgets.", state.errorMessage)
    }

    @Test
    fun `reloads active budgets when start of week changes`() = runTest {
        val settingsFlow = MutableStateFlow(DefaultUserSettings)
        val requestedStartOfWeeks = mutableListOf<StartOfWeek>()

        stubFlows(
            userSettings = settingsFlow
        )

        every { getActiveBudgets(any()) } answers {
            requestedStartOfWeeks.add(firstArg())
            flowOf(emptyList())
        }

        val viewModel = createViewModel()

        runCurrent()
        assertEquals(
            listOf(StartOfWeek.SUNDAY),
            requestedStartOfWeeks
        )

        settingsFlow.value = DefaultUserSettings.copy(
            startOfWeek = StartOfWeek.MONDAY
        )

        runCurrent()
        assertEquals(
            listOf(StartOfWeek.SUNDAY, StartOfWeek.MONDAY),
            requestedStartOfWeeks
        )

        assertTrue(viewModel.uiState.value.periodicBudgets.isEmpty())
    }

    @Test
    fun `updates currency when user settings change`() = runTest {
        val settingsFlow = MutableStateFlow(
            DefaultUserSettings.copy(currency = CurrencyType.EUR)
        )

        stubFlows(
            userSettings = settingsFlow
        )

        val viewModel = createViewModel()

        advanceUntilIdle()
        assertEquals(CurrencyType.EUR, viewModel.uiState.value.currencyType)

        settingsFlow.value = DefaultUserSettings.copy(
            currency = CurrencyType.USD
        )

        advanceUntilIdle()
        assertEquals(CurrencyType.USD, viewModel.uiState.value.currencyType)
    }

    @Test
    fun `periodic budgets use current user currency`() = runTest {
        val settingsFlow = MutableStateFlow(
            DefaultUserSettings.copy(currency = CurrencyType.EUR)
        )

        stubFlows(
            budgets = listOf(fakeBudget1()),
            categories = listOf(fakeCategory()),
            userSettings = settingsFlow
        )

        val viewModel = createViewModel()

        advanceUntilIdle()
        assertEquals(
            CurrencyType.EUR,
            viewModel.uiState.value.periodicBudgets.single().currencyType
        )

        settingsFlow.value = DefaultUserSettings.copy(
            currency = CurrencyType.USD
        )

        advanceUntilIdle()
        assertEquals(
            CurrencyType.USD,
            viewModel.uiState.value.periodicBudgets.single().currencyType
        )
    }

    @Test
    fun `onBackClick emits NavigateBack event`() = runTest {
        stubFlows()

        val viewModel = createViewModel()

        viewModel.events.test {
            viewModel.onBackClick()

            assertEquals(BudgetManagerEvent.NavigateBack, awaitItem())
        }
    }

    @Test
    fun `onAddBudgetClick navigates to budget category selector`() = runTest {
        stubFlows()

        val viewModel = createViewModel()

        viewModel.events.test {
            viewModel.onAddBudgetClick()

            val event = awaitItem()

            assertTrue(event is BudgetManagerEvent.NavigateTo)

            val route = event.route

            assertEquals(
                Route.CategorySelector.create(
                    CategorySelectorConfig(
                        mode = CategorySelectorMode.CREATE_BUDGET,
                        target = CategorySelectorTarget.BUDGET_EDITOR,
                        initialTransactionType = TransactionType.EXPENSE
                    )
                ),
                route
            )
        }
    }

    @Test
    fun `onPeriodExpandToggle toggles specified period expansion`() = runTest {
        stubFlows(
            budgets = listOf(
                fakeBudget1(),
                fakeBudget3()
            ),
            categories = listOf(fakeCategory())
        )

        val viewModel = createViewModel()

        runCurrent()
        val initialState = viewModel.uiState.value

        assertFalse(
            initialState.periodicBudgets
                .first { it.periodType == PeriodType.MONTHLY }
                .isExpanded
        )

        assertFalse(
            initialState.periodicBudgets
                .first { it.periodType == PeriodType.WEEKLY }
                .isExpanded
        )

        viewModel.onPeriodExpandToggle(PeriodType.MONTHLY)

        val updatedState = viewModel.uiState.value

        assertTrue(
            updatedState.periodicBudgets
                .first { it.periodType == PeriodType.MONTHLY }
                .isExpanded
        )

        assertFalse(
            updatedState.periodicBudgets
                .first { it.periodType == PeriodType.WEEKLY }
                .isExpanded
        )
    }

    @Test
    fun `preserves period expansion state when budgets update`() = runTest {
        val budgetsFlow = MutableStateFlow(
            listOf(fakeBudget1())
        )

        every { getActiveBudgets(any()) } returns budgetsFlow
        every { getAllCategories() } returns flowOf(listOf(fakeCategory()))
        every { getAllSubcategories() } returns flowOf(emptyList())
        every { getUserSettings() } returns flowOf(DefaultUserSettings)

        val viewModel = createViewModel()

        runCurrent()

        // Expand the existing monthly section.
        viewModel.onPeriodExpandToggle(PeriodType.MONTHLY)

        assertTrue(
            viewModel.uiState.value.periodicBudgets
                .single()
                .isExpanded
        )

        // Emit updated budgets, introducing a new weekly section.
        budgetsFlow.value = listOf(
            fakeBudget1(),
            fakeBudget3()
        )

        runCurrent()
        val updatedBudgets = viewModel.uiState.value.periodicBudgets

        val monthly = updatedBudgets.first { it.periodType == PeriodType.MONTHLY }
        val weekly = updatedBudgets.first { it.periodType == PeriodType.WEEKLY }

        // Existing section preserves its expansion state.
        assertTrue(monthly.isExpanded)

        // Newly introduced section starts collapsed.
        assertFalse(weekly.isExpanded)
    }

    private fun createViewModel(): BudgetManagerViewModel {
        return BudgetManagerViewModel(
            getActiveBudgets = getActiveBudgets,
            getAllCategories = getAllCategories,
            getAllSubcategories = getAllSubcategories,
            getUserSettings = getUserSettings
        )
    }

    private fun stubFlows(
        budgets: List<Budget> = emptyList(),
        categories: List<Category> = emptyList(),
        subcategories: List<Subcategory> = emptyList(),
        userSettings: Flow<UserSettings> =
            flowOf(DefaultUserSettings)
    ) {
        every { getActiveBudgets(any()) } returns flowOf(budgets)
        every { getAllCategories() } returns flowOf(categories)
        every { getAllSubcategories() } returns flowOf(subcategories)
        every { getUserSettings() } returns userSettings
    }

    private fun fakeBudget(
        id: Int = 1,
        categoryId: Int = 1,
        subcategoryId: Int,
        period: PeriodType = PeriodType.MONTHLY,
        limitAmount: Double = 500.0,
        spentAmount: Double = 100.0
    ) = Budget(
        id = id,
        categoryId = categoryId,
        subcategoryId = subcategoryId,
        period = period,
        periodStartDate = currentDate,
        currentPeriodStartDate = currentDate,
        isActive = true,
        repeat = false,
        limitAmount = limitAmount,
        spentAmount = spentAmount,
        projectedAmount = spentAmount,
        dailyAverage = 10.0
    )

    private fun fakeCategory() = Category(
        id = 1,
        name = "Category name",
        icon = IconPack.PLACEHOLDER,
        color = "#FFFFFF",
        type = TransactionType.EXPENSE
    )

    private fun fakeSubcategory() = Subcategory(
        id = 10,
        categoryId = 1,
        name = "Subcategory name",
        icon = IconPack.PLACEHOLDER
    )

    private fun fakeBudget1() = Budget(
        id = 1,
        categoryId = 1,
        period = PeriodType.MONTHLY,
        periodStartDate = currentDate,
        currentPeriodStartDate = currentDate,
        isActive = true,
        limitAmount = 500.0,
        spentAmount = 200.0,
        subcategoryId = 10,
        repeat = false,
        projectedAmount = 450.0,
        dailyAverage = 15.0
    )

    private fun fakeBudget2() = Budget(
        id = 2,
        categoryId = 1,
        period = PeriodType.MONTHLY,
        periodStartDate = currentDate,
        currentPeriodStartDate = currentDate,
        isActive = true,
        limitAmount = 300.0,
        spentAmount = 100.0,
        subcategoryId = 2,
        repeat = false,
        projectedAmount = 275.0,
        dailyAverage = 15.0
    )

    private fun fakeBudget3() = Budget(
        id = 3,
        categoryId = 1,
        period = PeriodType.WEEKLY,
        periodStartDate = currentDate,
        currentPeriodStartDate = currentDate,
        isActive = true,
        limitAmount = 100.0,
        spentAmount = 40.0,
        subcategoryId = 3,
        repeat = false,
        projectedAmount = 95.0,
        dailyAverage = 12.0
    )
}