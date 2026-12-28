package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.Budget
import com.jorgelobo.koobe.domain.model.budget.BudgetPeriod
import com.jorgelobo.koobe.domain.model.constants.enums.StartOfWeek
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.transaction.Transaction
import com.jorgelobo.koobe.domain.repository.BudgetRepository
import com.jorgelobo.koobe.domain.settings.GetUserSettingsUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetOccurrenceUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetPeriodUseCase
import com.jorgelobo.koobe.utils.date.DateUtils
import kotlinx.coroutines.flow.first
import java.util.Date
import javax.inject.Inject

/**
 * Reconciles budget spending and progress metrics based on transaction changes.
 *
 * Reverses the previous transaction contribution and applies the new one, updating each affected
 * budget only once.
 *
 * Only expense transactions associated with a subcategory contribute to budget spending.
 * All adjustments respect budget activity and recurring period eligibility.
 *
 * Recalculates spending metrics only for budgets within their current period.
 */
class AdjustBudgetSpendingUseCase @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val updateBudget: UpdateBudgetUseCase,
    private val getBudgetOccurrence: GetBudgetOccurrenceUseCase,
    private val getBudgetPeriod: GetBudgetPeriodUseCase,
    private val calculateBudgetMetrics: CalculateBudgetMetricsUseCase,
    private val getUserSettings: GetUserSettingsUseCase,
    private val isTransactionEligibleForBudget: IsTransactionEligibleForBudgetUseCase
) {

    /**
     * Reconciles budget spending and recalculates progress metrics after a transaction change.
     *
     * Reverses the previous transaction contribution and applies the new one, aggregating
     * adjustments to ensure each affected budget is updated only once.
     *
     * Recalculates daily average and projected spending when the budget is within its
     * current period.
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

        val currentDate = DateUtils.currentDate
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
                    isTransactionEligibleForBudget(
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

            val updatedBudget = budget.copy(
                spentAmount = budget.spentAmount + amountAdjustment
            )

            val period = getCurrentBudgetPeriod(
                budget = updatedBudget,
                currentDate = currentDate,
                startOfWeek = startOfWeek
            )

            val budgetWithMetrics = if (period != null) {
                calculateBudgetMetrics(
                    budget = updatedBudget,
                    period = period,
                    currentDate = currentDate
                )
            } else {
                updatedBudget
            }

            updateBudget(budgetWithMetrics)
        }
    }

    /**
     * Returns the current budget period if the budget is within its configured period.
     *
     * For recurring budgets, only returns the occurrence matching the budget's current period.
     * For non-recurring budgets, respects the configured start date.
     *
     * Returns null if the budget has not started, its current occurrence is outdated, or the
     * current date falls outside the period boundaries.
     */
    private fun getCurrentBudgetPeriod(
        budget: Budget,
        currentDate: Date,
        startOfWeek: StartOfWeek
    ): BudgetPeriod? {
        if (currentDate.before(budget.periodStartDate)) return null

        val period = if (budget.repeat) {
            getBudgetOccurrence(
                budget = budget,
                date = currentDate,
                startOfWeek = startOfWeek
            )
        } else {
            getBudgetPeriod(
                date = budget.periodStartDate,
                periodType = budget.period,
                startOfWeek = startOfWeek
            ).let { period ->
                period.copy(
                    startDate = maxOf(period.startDate, budget.periodStartDate)
                )
            }
        }

        if (budget.repeat && period.startDate != budget.currentPeriodStartDate) {
            return null
        }

        return period.takeIf {
            !currentDate.before(it.startDate) && currentDate.before(it.endDate)
        }
    }

    private data class TransactionAdjustment(
        val transaction: Transaction,
        val amount: Double
    )
}