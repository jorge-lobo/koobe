package com.jorgelobo.koobe.ui.screen.budgets.manager

import com.jorgelobo.koobe.domain.model.constants.enums.CurrencyType
import com.jorgelobo.koobe.ui.screen.budgets.manager.model.PeriodicBudgetsUiModel

/**
 * UI state representing the data displayed on the Budget Manager screen.
 *
 * @property currencyType Currency used to display monetary values.
 * @property balance Current account balance.
 * @property income Total income amount.
 * @property expenses Total expenses amount.
 * @property periodicBudgets Budgets grouped by period type.
 * @property isLoading Whether budget data is currently being loaded.
 * @property errorMessage Error message to display when loading fails, or null if there is no error.
 */
data class BudgetManagerUiState(
    val currencyType: CurrencyType = CurrencyType.EUR,
    val balance: Double = 0.0,
    val income: Double = 0.0,
    val expenses: Double = 0.0,
    val periodicBudgets: List<PeriodicBudgetsUiModel> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)