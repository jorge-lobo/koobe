package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.Budget
import com.jorgelobo.koobe.domain.model.constants.enums.StartOfWeek
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.transaction.Transaction
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetOccurrenceUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.IsBudgetActiveUseCase
import javax.inject.Inject

/**
 * Determines whether a transaction contributes to a budget's spending.
 *
 * Only expense transactions assigned to the budget's subcategory are eligible.
 * The budget must be active on the transaction date, and recurring budgets only accept transactions
 * belonging to their current occurrence.
 */
class IsTransactionEligibleForBudgetUseCase @Inject constructor(
    private val isBudgetActive: IsBudgetActiveUseCase,
    private val getBudgetOccurrence: GetBudgetOccurrenceUseCase
) {

    operator fun invoke(
        budget: Budget,
        transaction: Transaction,
        startOfWeek: StartOfWeek
    ): Boolean {
        if (transaction.type != TransactionType.EXPENSE) return false

        if (transaction.subcategoryId != budget.subcategoryId) return false

        if (!isBudgetActive(
                budget = budget,
                date = transaction.date,
                startOfWeek = startOfWeek
            )
        ) {
            return false
        }

        if (!budget.repeat) return true

        return getBudgetOccurrence(
            budget = budget,
            date = transaction.date,
            startOfWeek = startOfWeek
        ).startDate == budget.currentPeriodStartDate
    }
}