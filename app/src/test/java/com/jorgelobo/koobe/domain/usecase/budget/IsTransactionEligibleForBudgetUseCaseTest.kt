package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.BudgetPeriod
import com.jorgelobo.koobe.domain.model.constants.enums.CurrencyType
import com.jorgelobo.koobe.domain.model.constants.enums.PaymentMethodType
import com.jorgelobo.koobe.domain.model.constants.enums.StartOfWeek
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.transaction.Transaction
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetOccurrenceUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.IsBudgetActiveUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.createDate
import com.jorgelobo.koobe.domain.usecase.budget.period.fakeBudget
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.Date
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IsTransactionEligibleForBudgetUseCaseTest {

    private val isBudgetActive = mockk<IsBudgetActiveUseCase>()
    private val getBudgetOccurrence = mockk<GetBudgetOccurrenceUseCase>()

    private lateinit var useCase: IsTransactionEligibleForBudgetUseCase

    private val startOfWeek = StartOfWeek.SUNDAY
    private val currentPeriodStart = createDate(2026, Calendar.DECEMBER, 1)
    private val nextPeriodStart = createDate(2027, Calendar.JANUARY, 1)
    private val previousPeriodStart = createDate(2026, Calendar.NOVEMBER, 1)

    @Before
    fun setup() {
        useCase = IsTransactionEligibleForBudgetUseCase(
            isBudgetActive = isBudgetActive,
            getBudgetOccurrence = getBudgetOccurrence
        )

        every {
            isBudgetActive(any(), any(), any())
        } returns true
    }

    @Test
    fun `should accept eligible expense transaction`() {
        val budget = fakeBudget(periodStartDate = currentPeriodStart)
        val transaction = fakeTransaction()

        val result = useCase(budget, transaction, startOfWeek)

        assertTrue(result)
    }

    @Test
    fun `should reject income transaction`() {
        val budget = fakeBudget(periodStartDate = currentPeriodStart)
        val transaction = fakeTransaction(type = TransactionType.INCOME)

        val result = useCase(budget, transaction, startOfWeek)

        assertFalse(result)

        verify(exactly = 0) {
            isBudgetActive(any(), any(), any())
        }
    }

    @Test
    fun `should reject transaction from another subcategory`() {
        val budget = fakeBudget(subcategoryId = 10)
        val transaction = fakeTransaction(subcategoryId = 20)

        val result = useCase(budget, transaction, startOfWeek)

        assertFalse(result)
    }

    @Test
    fun `should reject transaction when budget is inactive`() {
        val budget = fakeBudget(isActive = false)
        val transaction = fakeTransaction()

        every {
            isBudgetActive(budget, transaction.date, startOfWeek)
        } returns false

        val result = useCase(budget, transaction, startOfWeek)

        assertFalse(result)
    }

    @Test
    fun `should reject transaction when budget has expired`() {
        val budget = fakeBudget()
        val transaction = fakeTransaction()

        every {
            isBudgetActive(budget, transaction.date, startOfWeek)
        } returns false

        val result = useCase(budget, transaction, startOfWeek)

        assertFalse(result)
    }

    @Test
    fun `should accept transaction within non recurring budget period`() {
        val budget = fakeBudget(
            repeat = false,
            periodStartDate = currentPeriodStart
        )
        val transaction = fakeTransaction(
            date = createDate(2026, Calendar.DECEMBER, 15)
        )

        val result = useCase(budget, transaction, startOfWeek)

        assertTrue(result)

        verify(exactly = 0) {
            getBudgetOccurrence(any(), any(), any())
        }
    }

    @Test
    fun `should reject transaction before budget start date`() {
        val budget = fakeBudget(
            repeat = false,
            periodStartDate = currentPeriodStart
        )
        val transaction = fakeTransaction(
            date = previousPeriodStart
        )

        every {
            isBudgetActive(budget, transaction.date, startOfWeek)
        } returns false

        val result = useCase(budget, transaction, startOfWeek)

        assertFalse(result)
    }

    @Test
    fun `should accept transaction belonging to current recurring occurrence`() {
        val budget = fakeBudget(
            repeat = true,
            periodStartDate = previousPeriodStart,
            currentPeriodStartDate = currentPeriodStart
        )
        val transaction = fakeTransaction()

        every {
            getBudgetOccurrence(budget, transaction.date, startOfWeek)
        } returns BudgetPeriod(
            startDate = currentPeriodStart,
            endDate = nextPeriodStart
        )

        val result = useCase(budget, transaction, startOfWeek)

        assertTrue(result)
    }

    @Test
    fun `should reject transaction belonging to previous recurring occurrence`() {
        val budget = fakeBudget(
            repeat = true,
            periodStartDate = previousPeriodStart,
            currentPeriodStartDate = currentPeriodStart
        )
        val transaction = fakeTransaction(
            date = createDate(2026, Calendar.NOVEMBER, 15)
        )

        every {
            getBudgetOccurrence(budget, transaction.date, startOfWeek)
        } returns BudgetPeriod(
            startDate = previousPeriodStart,
            endDate = currentPeriodStart
        )

        val result = useCase(budget, transaction, startOfWeek)

        assertFalse(result)
    }

    @Test
    fun `should not calculate occurrence when recurring budget is inactive`() {
        val budget = fakeBudget(
            repeat = true,
            isActive = false
        )
        val transaction = fakeTransaction()

        every {
            isBudgetActive(budget, transaction.date, startOfWeek)
        } returns false

        val result = useCase(budget, transaction, startOfWeek)

        assertFalse(result)

        verify(exactly = 0) {
            getBudgetOccurrence(any(), any(), any())
        }
    }

    private fun fakeTransaction(
        type: TransactionType = TransactionType.EXPENSE,
        subcategoryId: Int? = 10,
        date: Date = createDate(2026, Calendar.DECEMBER, 15),
        amount: Double = 25.0
    ) = Transaction(
        date = date,
        description = "Test transaction",
        type = type,
        categoryId = 1,
        subcategoryId = subcategoryId,
        amount = amount,
        paymentMethod = PaymentMethodType.CASH,
        currency = CurrencyType.EUR
    )
}