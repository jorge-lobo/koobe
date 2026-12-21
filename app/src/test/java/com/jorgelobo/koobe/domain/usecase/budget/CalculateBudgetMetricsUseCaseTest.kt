package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.Budget
import com.jorgelobo.koobe.domain.model.budget.BudgetPeriod
import com.jorgelobo.koobe.domain.model.constants.enums.PeriodType
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.Calendar
import java.util.Date
import kotlin.test.assertEquals

class CalculateBudgetMetricsUseCaseTest {

    private val useCase = CalculateBudgetMetricsUseCase()

    private val periodStart = date(2026, Calendar.DECEMBER, 1)
    private val periodEnd = date(2027, Calendar.JANUARY, 1)

    @Test
    fun `should calculate daily average and projection on first day`() {
        val budget = budget(spentAmount = 20.0)

        val result = useCase(
            budget = budget,
            period = period(),
            currentDate = date(2026, Calendar.DECEMBER, 1)
        )

        assertEquals(20.0, result.dailyAverage, DELTA)
        assertEquals(620.0, result.projectedAmount, DELTA)
    }

    @Test
    fun `should calculate daily average and projection on an intermediate day`() {
        val budget = budget(spentAmount = 60.0)

        val result = useCase(
            budget = budget,
            period = period(),
            currentDate = date(2026, Calendar.DECEMBER, 10)
        )

        assertEquals(6.0, result.dailyAverage, DELTA)
        assertEquals(186.0, result.projectedAmount, DELTA)
    }

    @Test
    fun `should calculate zero remaining days on last day of period`() {
        val budget = budget(spentAmount = 310.0)

        val result = useCase(
            budget = budget,
            period = period(),
            currentDate = date(2026, Calendar.DECEMBER, 31)
        )

        assertEquals(10.0, result.dailyAverage, DELTA)
        assertEquals(310.0, result.projectedAmount, DELTA)
    }

    @Test
    fun `should preserve budget spending and other properties`() {
        val budget = budget(
            spentAmount = 60.0,
            limitAmount = 500.0,
            dailyAverage = 2.0,
            projectedAmount = 100.0
        )

        val result = useCase(
            budget = budget,
            period = period(),
            currentDate = date(2026, Calendar.DECEMBER, 10)
        )

        assertEquals(budget.spentAmount, result.spentAmount, DELTA)
        assertEquals(budget.limitAmount, result.limitAmount, DELTA)
        assertEquals(budget.id, result.id)
        assertEquals(budget.categoryId, result.categoryId)
        assertEquals(budget.subcategoryId, result.subcategoryId)
        assertEquals(budget.period, result.period)
        assertEquals(budget.periodStartDate, result.periodStartDate)
        assertEquals(budget.currentPeriodStartDate, result.currentPeriodStartDate)
        assertEquals(budget.isActive, result.isActive)
        assertEquals(budget.repeat, result.repeat)
    }

    @Test
    fun `should normalize dates to start of day`() {
        val budget = budget(spentAmount = 60.0)

        val result = useCase(
            budget = budget,
            period = BudgetPeriod(
                startDate = date(2026, Calendar.DECEMBER, 1, 15, 30),
                endDate = date(2027, Calendar.JANUARY, 1, 18, 45)
            ),
            currentDate = date(2026, Calendar.DECEMBER, 10, 20, 15)
        )

        assertEquals(6.0, result.dailyAverage, DELTA)
        assertEquals(186.0, result.projectedAmount, DELTA)
    }

    @Test
    fun `should throw when period start is not before period end`() {
        val budget = budget()

        val invalidPeriod = BudgetPeriod(
            startDate = periodStart,
            endDate = periodStart
        )

        assertThrows(IllegalArgumentException::class.java) {
            useCase(
                budget = budget,
                period = invalidPeriod,
                currentDate = periodStart
            )
        }
    }

    @Test
    fun `should throw when period end is before period start`() {
        val budget = budget()

        val invalidPeriod = BudgetPeriod(
            startDate = periodEnd,
            endDate = periodStart
        )

        assertThrows(IllegalArgumentException::class.java) {
            useCase(
                budget = budget,
                period = invalidPeriod,
                currentDate = periodStart
            )
        }
    }

    @Test
    fun `should throw when current date is before period`() {
        val budget = budget()

        assertThrows(IllegalArgumentException::class.java) {
            useCase(
                budget = budget,
                period = period(),
                currentDate = date(2026, Calendar.NOVEMBER, 30)
            )
        }
    }

    @Test
    fun `should throw when current date is equal to period end`() {
        val budget = budget()

        assertThrows(IllegalArgumentException::class.java) {
            useCase(
                budget = budget,
                period = period(),
                currentDate = periodEnd
            )
        }
    }

    private fun period() = BudgetPeriod(
        startDate = periodStart,
        endDate = periodEnd
    )

    private fun budget(
        spentAmount: Double = 0.0,
        limitAmount: Double = 500.0,
        dailyAverage: Double = 0.0,
        projectedAmount: Double = 0.0
    ) = Budget(
        id = 1,
        categoryId = 10,
        subcategoryId = 20,
        period = PeriodType.MONTHLY,
        periodStartDate = periodStart,
        currentPeriodStartDate = periodStart,
        isActive = true,
        repeat = false,
        limitAmount = limitAmount,
        spentAmount = spentAmount,
        projectedAmount = projectedAmount,
        dailyAverage = dailyAverage
    )

    private fun date(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0
    ): Date =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day, hour, minute, 0)
        }.time

    private companion object {
        const val DELTA = 0.0001
    }
}