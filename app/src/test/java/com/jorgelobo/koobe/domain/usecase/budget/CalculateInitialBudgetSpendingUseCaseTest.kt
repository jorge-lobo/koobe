package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.Budget
import com.jorgelobo.koobe.domain.model.budget.BudgetPeriod
import com.jorgelobo.koobe.domain.model.constants.enums.AppLanguage
import com.jorgelobo.koobe.domain.model.constants.enums.CurrencyType
import com.jorgelobo.koobe.domain.model.constants.enums.PaymentMethodType
import com.jorgelobo.koobe.domain.model.constants.enums.StartOfWeek
import com.jorgelobo.koobe.domain.model.constants.enums.ThemeOption
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.settings.UserSettings
import com.jorgelobo.koobe.domain.model.transaction.Transaction
import com.jorgelobo.koobe.domain.repository.TransactionRepository
import com.jorgelobo.koobe.domain.settings.GetUserSettingsUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetOccurrenceUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetPeriodUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.fakeBudget
import com.jorgelobo.koobe.utils.date.DateUtils
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.Date
import kotlin.test.assertEquals

class CalculateInitialBudgetSpendingUseCaseTest {

    private val transactionRepository = mockk<TransactionRepository>()
    private val getUserSettings = mockk<GetUserSettingsUseCase>()
    private val getBudgetPeriod = mockk<GetBudgetPeriodUseCase>()
    private val getBudgetOccurrence = mockk<GetBudgetOccurrenceUseCase>()
    private val isTransactionEligibleForBudget = mockk<IsTransactionEligibleForBudgetUseCase>()
    private val calculateBudgetMetrics = mockk<CalculateBudgetMetricsUseCase>()

    private lateinit var useCase: CalculateInitialBudgetSpendingUseCase

    private val currentDate = DateUtils.currentDate
    private val startOfWeek = StartOfWeek.SUNDAY

    private val periodStart = currentDate.startOfMonth()
    private val nextPeriodStart = periodStart.addMonths(1)

    private val currentPeriod = BudgetPeriod(
        startDate = periodStart,
        endDate = nextPeriodStart
    )

    private val userSettings = UserSettings(
        theme = ThemeOption.SYSTEM,
        language = AppLanguage.ENGLISH,
        currency = CurrencyType.EUR,
        startOfWeek = startOfWeek,
        paymentMethod = PaymentMethodType.CASH
    )

    @Before
    fun setup() {
        useCase = CalculateInitialBudgetSpendingUseCase(
            transactionRepository = transactionRepository,
            getUserSettings = getUserSettings,
            getBudgetPeriod = getBudgetPeriod,
            getBudgetOccurrence = getBudgetOccurrence,
            isTransactionEligibleForBudget = isTransactionEligibleForBudget,
            calculateBudgetMetrics = calculateBudgetMetrics
        )

        every { getUserSettings() } returns flowOf(userSettings)

        every {
            getBudgetPeriod(
                any(),
                any(),
                any()
            )
        } returns currentPeriod

        every {
            calculateBudgetMetrics(any(), any(), any())
        } answers {
            firstArg<Budget>()
        }

        every {
            isTransactionEligibleForBudget(any(), any(), any())
        } returns true

        coEvery {
            transactionRepository.getTransactionsBySubcategoryIdAndDateRange(
                any(),
                any(),
                any()
            )
        } returns emptyList()
    }

    @Test
    fun `should initialize spending to zero when no transactions exist`() = runTest {
        val budget = fakeBudget(periodStartDate = periodStart)

        val result = useCase(budget)

        assertEquals(0.0, result.spentAmount, 0.0)
        assertEquals(0.0, result.dailyAverage, 0.0)
        assertEquals(0.0, result.projectedAmount, 0.0)
    }

    @Test
    fun `should sum eligible transactions`() = runTest {
        val budget = fakeBudget(periodStartDate = periodStart)

        val transactions = listOf(
            fakeTransaction(amount = 25.0),
            fakeTransaction(amount = 35.0),
            fakeTransaction(amount = 40.0)
        )

        coEvery {
            transactionRepository.getTransactionsBySubcategoryIdAndDateRange(
                SUBCATEGORY_ID,
                any(),
                any()
            )
        } returns transactions

        val result = useCase(budget)

        assertEquals(100.0, result.spentAmount, 0.0)
    }

    @Test
    fun `should ignore ineligible transactions`() = runTest {
        val budget = fakeBudget(periodStartDate = periodStart)

        val eligibleTransaction = fakeTransaction(amount = 30.0)
        val ineligibleTransaction = fakeTransaction(amount = 50.0)

        coEvery {
            transactionRepository.getTransactionsBySubcategoryIdAndDateRange(
                SUBCATEGORY_ID,
                any(),
                any()
            )
        } returns listOf(eligibleTransaction, ineligibleTransaction)

        every {
            isTransactionEligibleForBudget(
                budget,
                ineligibleTransaction,
                startOfWeek
            )
        } returns false

        val result = useCase(budget)

        assertEquals(30.0, result.spentAmount, 0.0)
    }

    @Test
    fun `should query transactions using budget period and exclusive end date`() = runTest {
        val budget = fakeBudget(periodStartDate = periodStart)

        useCase(budget)

        coVerify(exactly = 1) {
            transactionRepository.getTransactionsBySubcategoryIdAndDateRange(
                subcategoryId = SUBCATEGORY_ID,
                startDate = periodStart.time,
                endDate = match {
                    it == minOf(
                        nextPeriodStart,
                        currentDate.startOfNextDay()
                    ).time
                }
            )
        }
    }

    @Test
    fun `should calculate metrics using initial spending`() = runTest {
        val budget = fakeBudget(periodStartDate = periodStart)
        val transaction = fakeTransaction(amount = 80.0)

        coEvery {
            transactionRepository.getTransactionsBySubcategoryIdAndDateRange(
                any(),
                any(),
                any()
            )
        } returns listOf(transaction)

        val expectedBudget = budget.copy(
            spentAmount = 80.0,
            dailyAverage = 10.0,
            projectedAmount = 100.0
        )

        every {
            calculateBudgetMetrics(
                match { it.spentAmount == 80.0 },
                currentPeriod,
                any()
            )
        } returns expectedBudget

        val result = useCase(budget)

        assertEquals(expectedBudget, result)

        verify(exactly = 1) {
            calculateBudgetMetrics(
                match { it.spentAmount == 80.0 },
                currentPeriod,
                match { DateUtils.isSameDay(it, currentDate) }
            )
        }
    }

    @Test
    fun `should calculate occurrence for recurring budget`() = runTest {
        val budget = fakeBudget(
            repeat = true,
            periodStartDate = periodStart,
            currentPeriodStartDate = periodStart
        )

        every {
            getBudgetOccurrence(
                budget,
                match { DateUtils.isSameDay(it, currentDate) },
                startOfWeek
            )
        } returns currentPeriod

        useCase(budget)

        verify(exactly = 1) {
            getBudgetOccurrence(
                budget,
                match { DateUtils.isSameDay(it, currentDate) },
                startOfWeek
            )
        }

        verify(exactly = 0) {
            getBudgetPeriod(any(), any(), any())
        }
    }

    @Test
    fun `should return zero metrics when recurring occurrence does not match current period`() =
        runTest {
            val budget = fakeBudget(
                repeat = true,
                isActive = true,
                spentAmount = 100.0,
                currentPeriodStartDate = periodStart.addMonths(-1)
            ).copy(
                dailyAverage = 10.0,
                projectedAmount = 150.0
            )

            every {
                getBudgetOccurrence(any(), any(), any())
            } returns currentPeriod

            val result = useCase(budget)

            assertEquals(0.0, result.spentAmount, 0.0)
            assertEquals(0.0, result.dailyAverage, 0.0)
            assertEquals(0.0, result.projectedAmount, 0.0)

            coVerify(exactly = 0) {
                transactionRepository.getTransactionsBySubcategoryIdAndDateRange(
                    any(),
                    any(),
                    any()
                )
            }

            verify(exactly = 0) {
                calculateBudgetMetrics(any(), any(), any())
            }
        }

    @Test
    fun `should return zero metrics when recurring budget is inactive`() = runTest {
        val budget = fakeBudget(
            repeat = true,
            isActive = false,
            spentAmount = 100.0
        ).copy(
            dailyAverage = 10.0,
            projectedAmount = 150.0
        )

        val result = useCase(budget)

        assertEquals(0.0, result.spentAmount, 0.0)
        assertEquals(0.0, result.dailyAverage, 0.0)
        assertEquals(0.0, result.projectedAmount, 0.0)

        verify(exactly = 0) {
            getBudgetOccurrence(any(), any(), any())
        }
    }

    @Test
    fun `should not calculate metrics when current date is outside period`() = runTest {
        val budget = fakeBudget(
            periodStartDate = currentDate.addMonths(1)
        )

        val futurePeriod = BudgetPeriod(
            startDate = budget.periodStartDate,
            endDate = budget.periodStartDate.addMonths(1)
        )

        every {
            getBudgetPeriod(any(), any(), any())
        } returns futurePeriod

        val result = useCase(budget)

        verify(exactly = 0) {
            calculateBudgetMetrics(any(), any(), any())
        }

        assertEquals(0.0, result.spentAmount, 0.0)
        assertEquals(0.0, result.dailyAverage, 0.0)
        assertEquals(0.0, result.projectedAmount, 0.0)
    }

    private fun fakeTransaction(
        amount: Double = 25.0,
        date: Date = currentDate
    ) = Transaction(
        date = date,
        description = "Test transaction",
        type = TransactionType.EXPENSE,
        categoryId = CATEGORY_ID,
        subcategoryId = SUBCATEGORY_ID,
        amount = amount,
        paymentMethod = PaymentMethodType.CASH,
        currency = CurrencyType.EUR
    )

    private fun Date.startOfMonth(): Date =
        DateUtils.withCalendar(this) {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            time
        }

    private fun Date.addMonths(months: Int): Date =
        DateUtils.withCalendar(this) {
            add(Calendar.MONTH, months)
            time
        }

    private fun Date.startOfNextDay(): Date =
        DateUtils.withCalendar(this) {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, 1)
            time
        }

    companion object {
        private const val CATEGORY_ID = 1
        private const val SUBCATEGORY_ID = 10
    }
}