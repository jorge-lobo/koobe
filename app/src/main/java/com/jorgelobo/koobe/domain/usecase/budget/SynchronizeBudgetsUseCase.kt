package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.Budget
import com.jorgelobo.koobe.domain.model.budget.BudgetPeriod
import com.jorgelobo.koobe.domain.model.constants.enums.StartOfWeek
import com.jorgelobo.koobe.domain.settings.GetUserSettingsUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetOccurrenceUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetPeriodUseCase
import com.jorgelobo.koobe.utils.date.DateUtils
import kotlinx.coroutines.flow.first
import java.util.Date
import javax.inject.Inject

/**
 * Synchronizes budgets according to their active status and configured recurrence.
 *
 * Removes inactive budgets, resets recurring budgets when a new period begins, and deletes
 * non-recurring budgets once their period has expired.
 *
 * Uses the user's configured start-of-week preference when determining budget period boundaries.
 */
class SynchronizeBudgetsUseCase @Inject constructor(
    private val getAllBudgets: GetAllBudgetsUseCase,
    private val deleteBudget: DeleteBudgetUseCase,
    private val updateBudget: UpdateBudgetUseCase,
    private val getBudgetPeriod: GetBudgetPeriodUseCase,
    private val getBudgetOccurrence: GetBudgetOccurrenceUseCase,
    private val calculateBudgetMetrics: CalculateBudgetMetricsUseCase,
    private val getUserSettings: GetUserSettingsUseCase
) {

    suspend operator fun invoke() {
        val budgets = getAllBudgets().first()
        val currentDate = DateUtils.currentDate
        val startOfWeek = getUserSettings().first().startOfWeek

        budgets.forEach { budget ->
            if (!budget.isActive) {
                deleteBudget(budget)
                return@forEach
            }

            if (currentDate.before(budget.periodStartDate)) {
                return@forEach
            }

            val (updatedBudget, period) = if (budget.repeat) {
                synchronizeRecurringBudget(
                    budget = budget,
                    currentDate = currentDate,
                    startOfWeek = startOfWeek
                )
            } else {
                val result = synchronizeNonRecurringBudget(
                    budget = budget,
                    currentDate = currentDate,
                    startOfWeek = startOfWeek
                )

                if (result == null) return@forEach
                result
            }

            val budgetWithMetrics = calculateBudgetMetrics(
                budget = updatedBudget,
                period = period,
                currentDate = currentDate
            )

            updateBudget(budgetWithMetrics)
        }
    }

    /**
     * Resets accumulated spending and projections when a recurring budget enters a new occurrence.
     */
    private fun synchronizeRecurringBudget(
        budget: Budget,
        currentDate: Date,
        startOfWeek: StartOfWeek
    ): Pair<Budget, BudgetPeriod> {
        val occurrence = getBudgetOccurrence(
            budget = budget,
            date = currentDate,
            startOfWeek = startOfWeek
        )

        val updatedBudget = if (occurrence.startDate != budget.currentPeriodStartDate) {
            budget.copy(
                currentPeriodStartDate = occurrence.startDate,
                spentAmount = 0.0,
                dailyAverage = 0.0,
                projectedAmount = 0.0
            )
        } else {
            budget
        }

        return updatedBudget to occurrence
    }

    /**
     * Deletes a non-recurring budget once its configured period has expired.
     */
    private suspend fun synchronizeNonRecurringBudget(
        budget: Budget,
        currentDate: Date,
        startOfWeek: StartOfWeek
    ): Pair<Budget, BudgetPeriod>? {
        val period = getBudgetPeriod(
            date = budget.periodStartDate,
            periodType = budget.period,
            startOfWeek = startOfWeek
        ).let { period ->
            period.copy(
                startDate = maxOf(period.startDate, budget.periodStartDate)
            )
        }

        if (!currentDate.before(period.endDate)) {
            deleteBudget(budget)
            return null
        }

        return budget to period
    }
}