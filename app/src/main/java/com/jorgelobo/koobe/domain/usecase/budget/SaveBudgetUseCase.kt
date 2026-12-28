package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.Budget
import javax.inject.Inject

/**
 * Saves a budget by inserting a new one or updating an existing one.
 *
 * When creating a budget, calculates its initial spending based on existing transactions before
 * insertion. When editing, updates the budget without recalculating its initial spending.
 */
class SaveBudgetUseCase @Inject constructor(
    private val insertBudget: InsertBudgetUseCase,
    private val updateBudget: UpdateBudgetUseCase,
    private val calculateInitialBudgetSpending: CalculateInitialBudgetSpendingUseCase
) {

    suspend operator fun invoke(
        budget: Budget,
        isEditorMode: Boolean
    ) {
        if (isEditorMode) {
            updateBudget(budget)
        } else {
            insertBudget(
                calculateInitialBudgetSpending(budget)
            )
        }
    }
}