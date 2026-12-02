package com.jorgelobo.koobe.ui.screen.budgets.manager

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jorgelobo.koobe.domain.model.constants.enums.PeriodType
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.settings.DefaultUserSettings
import com.jorgelobo.koobe.domain.settings.GetUserSettingsUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetActiveBudgetsUseCase
import com.jorgelobo.koobe.domain.usecase.category.GetAllCategoriesUseCase
import com.jorgelobo.koobe.domain.usecase.subcategory.GetAllSubcategoriesUseCase
import com.jorgelobo.koobe.ui.components.model.budget.BudgetUiModel
import com.jorgelobo.koobe.ui.navigation.Route
import com.jorgelobo.koobe.ui.screen.budgets.editor.BudgetEditorConfig
import com.jorgelobo.koobe.ui.screen.budgets.manager.model.PeriodicBudgetsUiModel
import com.jorgelobo.koobe.ui.screen.categories.selector.CategorySelectorConfig
import com.jorgelobo.koobe.ui.screen.categories.selector.CategorySelectorMode
import com.jorgelobo.koobe.ui.screen.categories.selector.CategorySelectorTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel responsible for managing the state and user interactions of the Budget Manager screen.
 *
 * It combines active budgets with category, subcategory, and user settings data to provide budgets
 * grouped by period type ([PeriodicBudgetsUiModel]).
 * It also handles period section expansion, budget navigation, and back navigation.
 *
 * @param getActiveBudgets Use case to retrieve active budgets based on the user's start-of-week setting.
 * @param getAllCategories Use case to retrieve all available categories.
 * @param getAllSubcategories Use case to retrieve all available subcategories.
 * @param getUserSettings Use case to observe user preferences.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BudgetManagerViewModel @Inject constructor(
    getActiveBudgets: GetActiveBudgetsUseCase,
    getAllCategories: GetAllCategoriesUseCase,
    getAllSubcategories: GetAllSubcategoriesUseCase,
    getUserSettings: GetUserSettingsUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(BudgetManagerUiState())

    /**
     * StateFlow exposing the current UI state.
     */
    val uiState: StateFlow<BudgetManagerUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<BudgetManagerEvent>()

    /**
     * SharedFlow emitting one-off UI events such as navigation.
     */
    val events: SharedFlow<BudgetManagerEvent> = _events.asSharedFlow()

    /**
     * StateFlow observing user settings with a default initial value.
     */
    private val userSettings = getUserSettings()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DefaultUserSettings
        )

    /**
     * Flow mapping active budgets into [BudgetUiModel] instances enriched with their
     * associated category and subcategory data.
     */
    private val budgetItemsFlow = userSettings.flatMapLatest { settings ->
        combine(
            getActiveBudgets(settings.startOfWeek),
            getAllCategories(),
            getAllSubcategories()
        ) { budgets, categories, subcategories ->

            val categoriesById = categories.associateBy { it.id }
            val subcategoriesById = subcategories.associateBy { it.id }

            budgets.mapNotNull { budget ->
                val category = categoriesById[budget.categoryId]
                val subcategory = budget.subcategoryId.let(subcategoriesById::get)

                if (category == null) {
                    null
                } else {
                    BudgetUiModel.from(
                        budget = budget,
                        category = category,
                        subcategory = subcategory
                    )
                }
            }
        }
    }

    /**
     * Flow grouping budget items by period type into [PeriodicBudgetsUiModel] instances,
     * including aggregated budget limits and spending totals.
     */
    private val periodicBudgetsFlow = combine(
        budgetItemsFlow,
        userSettings
    ) { budgets, settings ->
        budgets
            .groupBy { it.budget.period }
            .map { (periodType, budgets) ->
                PeriodicBudgetsUiModel(
                    periodType = periodType,
                    currencyType = settings.currency,
                    budgets = budgets,
                    totalLimit = budgets.sumOf { it.budget.limitAmount },
                    totalSpent = budgets.sumOf { it.budget.spentAmount }
                )
            }
            .sortedBy { it.periodType }
    }

    init {
        observeUserSettings()
        observeBudgets()
    }

    /**
     * Observes changes in user settings to keep currency configuration updated in the UI state.
     */
    private fun observeUserSettings() {
        viewModelScope.launch {
            userSettings.collect { settings ->
                updateState { copy(currencyType = settings.currency) }
            }
        }
    }

    /**
     * Observes periodic budget updates and synchronizes them with the UI state.
     *
     * Preserves the expanded/collapsed state of existing period sections when new budget data
     * is received.
     */
    private fun observeBudgets() {
        viewModelScope.launch {
            updateState {
                copy(
                    isLoading = true,
                    errorMessage = null
                )
            }

            periodicBudgetsFlow
                .catch {
                    updateState {
                        copy(
                            isLoading = false,
                            errorMessage = "Unable to load budgets."
                        )
                    }
                }
                .collect { periodicBudgets ->
                    updateState {
                        copy(
                            periodicBudgets = periodicBudgets.map { newPeriod ->
                                newPeriod.copy(
                                    isExpanded = this.periodicBudgets
                                        .firstOrNull {
                                            it.periodType == newPeriod.periodType
                                        }
                                        ?.isExpanded ?: false
                                )
                            },
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
        }
    }

    /**
     * Handles the user action to navigate back.
     */
    fun onBackClick() {
        navigateBack()
    }

    /**
     * Handles the user action to add a new budget.
     * Navigates to the category selector screen configured for budget creation.
     */
    fun onAddBudgetClick() {
        val route = Route.CategorySelector.create(
            CategorySelectorConfig(
                mode = CategorySelectorMode.CREATE_BUDGET,
                target = CategorySelectorTarget.BUDGET_EDITOR,
                initialTransactionType = TransactionType.EXPENSE
            )
        )
        navigateTo(route)
    }

    /**
     * Handles the action to open a budget for editing.
     *
     * @param item The selected budget item.
     */
    fun onBudgetItemClick(item: BudgetUiModel) {
        val route = Route.BudgetEditor.create(
            BudgetEditorConfig.Edit(budgetId = item.budget.id)
        )
        navigateTo(route)
    }

    /**
     * Toggles the expansion state of the specified period section.
     *
     * @param periodType The period type identifying the section.
     */
    fun onPeriodExpandToggle(periodType: PeriodType) {
        _uiState.update { state ->
            state.copy(
                periodicBudgets = state.periodicBudgets.map { periodicBudget ->
                    if (periodicBudget.periodType == periodType) {
                        periodicBudget.copy(
                            isExpanded = !periodicBudget.isExpanded
                        )
                    } else {
                        periodicBudget
                    }
                }
            )
        }
    }

    /**
     * Emits a navigation event to the specified route.
     *
     * @param route The destination route string.
     */
    private fun navigateTo(route: String) {
        emitEvent(BudgetManagerEvent.NavigateTo(route))
    }

    /**
     * Emits a back navigation event.
     */
    private fun navigateBack() {
        emitEvent(BudgetManagerEvent.NavigateBack)
    }

    /**
     * Emits a one-off event to the events flow.
     *
     * @param event The event to emit.
     */
    private fun emitEvent(event: BudgetManagerEvent) {
        viewModelScope.launch {
            _events.emit(event)
        }
    }

    /**
     * Atomically updates the UI state using the provided reducer.
     *
     * @param reducer Function that produces the updated state.
     */
    private fun updateState(reducer: BudgetManagerUiState.() -> BudgetManagerUiState) {
        _uiState.update { it.reducer() }
    }
}