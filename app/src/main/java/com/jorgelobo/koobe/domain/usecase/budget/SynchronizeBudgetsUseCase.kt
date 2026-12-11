package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.Budget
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

            if (budget.repeat) {
                synchronizeRecurringBudget(
                    budget = budget,
                    currentDate = currentDate,
                    startOfWeek = startOfWeek
                )
            } else {
                synchronizeNonRecurringBudget(
                    budget = budget,
                    currentDate = currentDate,
                    startOfWeek = startOfWeek
                )
            }
        }
    }

    /**
     * Resets accumulated spending and projections when a recurring budget enters a new occurrence.
     */
    private suspend fun synchronizeRecurringBudget(
        budget: Budget,
        currentDate: Date,
        startOfWeek: StartOfWeek
    ) {
        val occurrence = getBudgetOccurrence(
            budget = budget,
            date = currentDate,
            startOfWeek = startOfWeek
        )

        if (occurrence.startDate != budget.currentPeriodStartDate) {
            updateBudget(
                budget.copy(
                    currentPeriodStartDate = occurrence.startDate,
                    spentAmount = 0.0,
                    dailyAverage = 0.0,
                    projectedAmount = 0.0
                )
            )
        }
    }

    /**
     * Deletes a non-recurring budget once its configured period has expired.
     */
    private suspend fun synchronizeNonRecurringBudget(
        budget: Budget,
        currentDate: Date,
        startOfWeek: StartOfWeek
    ) {
        val period = getBudgetPeriod(
            date = budget.periodStartDate,
            periodType = budget.period,
            startOfWeek = startOfWeek
        )

        if (!currentDate.before(period.endDate)) {
            deleteBudget(budget)
        }
    }
}