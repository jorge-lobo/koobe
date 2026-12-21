package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.Budget
import com.jorgelobo.koobe.domain.model.budget.BudgetPeriod
import com.jorgelobo.koobe.utils.date.DateUtils
import java.util.Calendar
import java.util.Date
import javax.inject.Inject

class CalculateBudgetMetricsUseCase @Inject constructor() {

    operator fun invoke(
        budget: Budget,
        period: BudgetPeriod,
        currentDate: Date
    ): Budget {
        val startDate = startOfDay(period.startDate)
        val endDate = startOfDay(period.endDate)
        val today = startOfDay(currentDate)

        require(startDate.before(endDate)) {
            "Budget period end date must be after its start date."
        }

        require(!today.before(startDate) && today.before(endDate)) {
            "Current date must be within the budget period."
        }

        val elapsedDays = countCalendarDays(startDate, today).plus(1)
        val remainingDays = countCalendarDays(
            startDate = addDays(today),
            endDate = endDate
        )

        val dailyAverage = budget.spentAmount / elapsedDays
        val projectedAmount = budget.spentAmount + dailyAverage * remainingDays

        return budget.copy(
            dailyAverage = dailyAverage,
            projectedAmount = projectedAmount
        )
    }

    private fun countCalendarDays(
        startDate: Date,
        endDate: Date
    ): Int {
        var days = 0
        var currentDate = startDate

        while (currentDate.before(endDate)) {
            days++
            currentDate = addDays(currentDate)
        }

        return days
    }

    private fun addDays(date: Date): Date =
        DateUtils.withCalendar(date) {
            add(Calendar.DAY_OF_MONTH, 1)
            time
        }

    private fun startOfDay(date: Date): Date =
        DateUtils.withCalendar(date) {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            time
        }
}