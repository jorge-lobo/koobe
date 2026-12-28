package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.Budget
import com.jorgelobo.koobe.domain.model.budget.BudgetPeriod
import com.jorgelobo.koobe.domain.repository.TransactionRepository
import com.jorgelobo.koobe.domain.settings.GetUserSettingsUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetOccurrenceUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetPeriodUseCase
import com.jorgelobo.koobe.utils.date.DateUtils
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.Date
import javax.inject.Inject

/**
 * Initializes a budget's spending based on existing eligible transactions.
 *
 * Considers the budget's current period, applying recurrence and activity rules when determining
 * which transactions contribute to spending.
 * Calculates daily average and projected spending when the budget is within its current period.
 */
class CalculateInitialBudgetSpendingUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val getUserSettings: GetUserSettingsUseCase,
    private val getBudgetPeriod: GetBudgetPeriodUseCase,
    private val getBudgetOccurrence: GetBudgetOccurrenceUseCase,
    private val isTransactionEligibleForBudget: IsTransactionEligibleForBudgetUseCase,
    private val calculateBudgetMetrics: CalculateBudgetMetricsUseCase
) {

    suspend operator fun invoke(budget: Budget): Budget {
        val currentDate = DateUtils.currentDate
        val startOfWeek = getUserSettings().first().startOfWeek

        val period = if (budget.repeat) {
            if (!budget.isActive || currentDate.before(budget.periodStartDate)) {
                return budget.copy(
                    spentAmount = 0.0,
                    projectedAmount = 0.0,
                    dailyAverage = 0.0
                )
            }

            getBudgetOccurrence(
                budget = budget,
                date = currentDate,
                startOfWeek = startOfWeek
            )
        } else {
            val originalPeriod = getBudgetPeriod(
                date = budget.periodStartDate,
                periodType = budget.period,
                startOfWeek = startOfWeek
            )

            BudgetPeriod(
                startDate = maxOf(originalPeriod.startDate, budget.periodStartDate),
                endDate = originalPeriod.endDate
            )
        }

        if (budget.repeat && period.startDate != budget.currentPeriodStartDate) {
            return budget.copy(
                spentAmount = 0.0,
                projectedAmount = 0.0,
                dailyAverage = 0.0
            )
        }

        val queryEndDate = minOf(period.endDate, startOfNextDay(currentDate))

        if (!period.startDate.before(queryEndDate)) {
            return budget.copy(spentAmount = 0.0)
        }

        val transactions = transactionRepository.getTransactionsBySubcategoryIdAndDateRange(
            subcategoryId = budget.subcategoryId,
            startDate = period.startDate.time,
            endDate = queryEndDate.time
        )

        val spentAmount = transactions
            .filter { transaction ->
                isTransactionEligibleForBudget(
                    budget = budget,
                    transaction = transaction,
                    startOfWeek = startOfWeek
                )
            }
            .sumOf { it.amount }

        val initializedBudget = budget.copy(spentAmount = spentAmount)

        return if (
            !currentDate.before(period.startDate) &&
            currentDate.before(period.endDate)
        ) {
            calculateBudgetMetrics(
                budget = initializedBudget,
                period = period,
                currentDate = currentDate
            )
        } else {
            initializedBudget
        }
    }

    private fun startOfNextDay(date: Date): Date =
        DateUtils.withCalendar(date) {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, 1)
            time
        }
}