package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.Budget
import com.jorgelobo.koobe.domain.model.constants.enums.StartOfWeek
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.transaction.Transaction
import com.jorgelobo.koobe.domain.repository.BudgetRepository
import com.jorgelobo.koobe.domain.settings.GetUserSettingsUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetOccurrenceUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.IsBudgetActiveUseCase
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Reconciles budget spending based on transaction changes.
 *
 * Reverses the previous transaction contribution and applies the new one, updating each
 * affected budget only once.
 *
 * Only expense transactions associated with a subcategory contribute to budget spending.
 * All adjustments respect budget activity and recurring period eligibility.
 */
class AdjustBudgetSpendingUseCase @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val updateBudget: UpdateBudgetUseCase,
    private val isBudgetActive: IsBudgetActiveUseCase,
    private val getBudgetOccurrence: GetBudgetOccurrenceUseCase,
    private val getUserSettings: GetUserSettingsUseCase
) {

    /**
     * Reconciles budget spending based on a transaction change.
     *
     * The previous transaction contribution is reversed and the new transaction contribution
     * is applied. Each affected budget is updated only once.
     */
    suspend operator fun invoke(
        previousTransaction: Transaction? = null,
        newTransaction: Transaction? = null
    ) {
        val adjustments = listOfNotNull(
            previousTransaction?.let {
                TransactionAdjustment(it, -it.amount)
            },
            newTransaction?.let {
                TransactionAdjustment(it, it.amount)
            }
        ).filter { adjustment ->
            adjustment.transaction.type == TransactionType.EXPENSE &&
                    adjustment.transaction.subcategoryId != null
        }

        if (adjustments.isEmpty()) return

        val startOfWeek = getUserSettings().first().startOfWeek

        val subcategoryIds = adjustments
            .mapNotNull { it.transaction.subcategoryId }
            .distinct()

        val budgets = subcategoryIds
            .flatMap { budgetRepository.getBudgetsBySubcategoryIdOnce(it) }
            .distinctBy { it.id }

        val budgetsBySubcategoryId = budgets.groupBy { it.subcategoryId }

        val spendingAdjustments = mutableMapOf<Int, Double>()

        adjustments.forEach { adjustment ->
            val transaction = adjustment.transaction
            val subcategoryId = transaction.subcategoryId ?: return@forEach

            val eligibleBudgets = budgetsBySubcategoryId[subcategoryId]
                .orEmpty()
                .filter { budget ->
                    isBudgetEligibleForTransaction(
                        budget = budget,
                        transaction = transaction,
                        startOfWeek = startOfWeek
                    )
                }

            eligibleBudgets.forEach { budget ->
                spendingAdjustments[budget.id] =
                    (spendingAdjustments[budget.id] ?: 0.0) + adjustment.amount
            }
        }

        spendingAdjustments.forEach { (budgetId, amountAdjustment) ->
            if (amountAdjustment == 0.0) return@forEach

            val budget = budgets.firstOrNull { it.id == budgetId } ?: return@forEach

            updateBudget(
                budget.copy(
                    spentAmount = budget.spentAmount + amountAdjustment
                )
            )
        }
    }

    /**
     * Checks whether a budget can receive a transaction contribution.
     *
     * Recurring budgets are eligible only when the transaction belongs to their current occurrence.
     */
    private fun isBudgetEligibleForTransaction(
        budget: Budget,
        transaction: Transaction,
        startOfWeek: StartOfWeek
    ): Boolean {
        if (!isBudgetActive(
                budget = budget,
                date = transaction.date,
                startOfWeek = startOfWeek
            )
        ) {
            return false
        }

        if (!budget.repeat) return true

        val occurrence = getBudgetOccurrence(
            budget = budget,
            date = transaction.date,
            startOfWeek = startOfWeek
        )

        return occurrence.startDate == budget.currentPeriodStartDate
    }

    private data class TransactionAdjustment(
        val transaction: Transaction,
        val amount: Double
    )
}