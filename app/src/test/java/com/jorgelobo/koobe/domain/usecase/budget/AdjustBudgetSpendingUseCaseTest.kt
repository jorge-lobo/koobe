package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.Budget
import com.jorgelobo.koobe.domain.model.budget.BudgetPeriod
import com.jorgelobo.koobe.domain.model.constants.enums.AppLanguage
import com.jorgelobo.koobe.domain.model.constants.enums.CurrencyType
import com.jorgelobo.koobe.domain.model.constants.enums.PaymentMethodType
import com.jorgelobo.koobe.domain.model.constants.enums.PeriodType
import com.jorgelobo.koobe.domain.model.constants.enums.StartOfWeek
import com.jorgelobo.koobe.domain.model.constants.enums.ThemeOption
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.settings.UserSettings
import com.jorgelobo.koobe.domain.model.transaction.Transaction
import com.jorgelobo.koobe.domain.repository.BudgetRepository
import com.jorgelobo.koobe.domain.settings.GetUserSettingsUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetOccurrenceUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.IsBudgetActiveUseCase
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.Date

class AdjustBudgetSpendingUseCaseTest {

    private val budgetRepository = mockk<BudgetRepository>()
    private val updateBudget = mockk<UpdateBudgetUseCase>()
    private val isBudgetActive = mockk<IsBudgetActiveUseCase>()
    private val getBudgetOccurrence = mockk<GetBudgetOccurrenceUseCase>()
    private val getUserSettings = mockk<GetUserSettingsUseCase>()

    private lateinit var useCase: AdjustBudgetSpendingUseCase

    private val transactionDate = date(2026, Calendar.DECEMBER, 15)

    private val userSettings = UserSettings(
        theme = ThemeOption.SYSTEM,
        language = AppLanguage.ENGLISH,
        currency = CurrencyType.EUR,
        startOfWeek = StartOfWeek.SUNDAY,
        paymentMethod = PaymentMethodType.CASH
    )

    @Before
    fun setup() {
        useCase = AdjustBudgetSpendingUseCase(
            budgetRepository = budgetRepository,
            updateBudget = updateBudget,
            isBudgetActive = isBudgetActive,
            getBudgetOccurrence = getBudgetOccurrence,
            getUserSettings = getUserSettings
        )

        every {
            getUserSettings()
        } returns flowOf(userSettings)

        every {
            isBudgetActive(any(), any(), any())
        } returns true

        coEvery {
            budgetRepository.getBudgetsBySubcategoryIdOnce(any())
        } returns emptyList()

        coEvery {
            updateBudget(any())
        } just Runs
    }

    @Test
    fun `should not track income transactions`() = runTest {
        val transaction = transaction(
            type = TransactionType.INCOME
        )

        useCase(newTransaction = transaction)

        coVerify(exactly = 0) {
            budgetRepository.getBudgetsBySubcategoryIdOnce(any())
        }

        coVerify(exactly = 0) {
            updateBudget(any())
        }
    }

    @Test
    fun `should not track transactions without subcategory`() = runTest {
        val transaction = transaction(
            subcategoryId = null
        )

        useCase(newTransaction = transaction)

        coVerify(exactly = 0) {
            budgetRepository.getBudgetsBySubcategoryIdOnce(any())
        }

        coVerify(exactly = 0) {
            updateBudget(any())
        }
    }

    @Test
    fun `should not update budgets when no budgets exist`() = runTest {
        val transaction = transaction()

        useCase(newTransaction = transaction)

        coVerify(exactly = 1) {
            budgetRepository.getBudgetsBySubcategoryIdOnce(SUBCATEGORY_ID)
        }

        coVerify(exactly = 0) {
            updateBudget(any())
        }
    }

    @Test
    fun `should update all eligible budgets for an expense`() = runTest {
        val transaction = transaction(amount = 25.0)

        val dailyBudget = budget(
            id = 1,
            period = PeriodType.DAILY,
            spentAmount = 10.0
        )

        val weeklyBudget = budget(
            id = 2,
            period = PeriodType.WEEKLY,
            spentAmount = 30.0
        )

        val monthlyBudget = budget(
            id = 3,
            period = PeriodType.MONTHLY,
            spentAmount = 100.0
        )

        coEvery {
            budgetRepository.getBudgetsBySubcategoryIdOnce(SUBCATEGORY_ID)
        } returns listOf(dailyBudget, weeklyBudget, monthlyBudget)

        useCase(newTransaction = transaction)

        coVerify(exactly = 1) {
            updateBudget(dailyBudget.copy(spentAmount = 35.0))
        }

        coVerify(exactly = 1) {
            updateBudget(weeklyBudget.copy(spentAmount = 55.0))
        }

        coVerify(exactly = 1) {
            updateBudget(monthlyBudget.copy(spentAmount = 125.0))
        }

        coVerify(exactly = 3) {
            updateBudget(any())
        }
    }

    @Test
    fun `should ignore inactive budgets`() = runTest {
        val transaction = transaction()
        val budget = budget()

        coEvery {
            budgetRepository.getBudgetsBySubcategoryIdOnce(SUBCATEGORY_ID)
        } returns listOf(budget)

        every {
            isBudgetActive(
                budget,
                transaction.date,
                userSettings.startOfWeek
            )
        } returns false

        useCase(newTransaction = transaction)

        coVerify(exactly = 0) {
            updateBudget(any())
        }
    }

    @Test
    fun `should ignore recurring budget when transaction belongs to previous occurrence`() =
        runTest {
            val transaction = transaction()

            val currentPeriodStart = date(
                2026,
                Calendar.DECEMBER,
                1
            )

            val budget = budget(
                repeat = true,
                currentPeriodStartDate = currentPeriodStart
            )

            val previousOccurrence = BudgetPeriod(
                startDate = date(2026, Calendar.NOVEMBER, 1),
                endDate = currentPeriodStart
            )

            coEvery {
                budgetRepository.getBudgetsBySubcategoryIdOnce(SUBCATEGORY_ID)
            } returns listOf(budget)

            every {
                getBudgetOccurrence(
                    budget,
                    transaction.date,
                    userSettings.startOfWeek
                )
            } returns previousOccurrence

            useCase(newTransaction = transaction)

            coVerify(exactly = 1) {
                getBudgetOccurrence(
                    budget,
                    transaction.date,
                    userSettings.startOfWeek
                )
            }

            coVerify(exactly = 0) {
                updateBudget(any())
            }
        }

    @Test
    fun `should update recurring budget when transaction belongs to current occurrence`() =
        runTest {
            val transaction = transaction(amount = 20.0)

            val currentPeriodStart = date(
                2026,
                Calendar.DECEMBER,
                1
            )

            val budget = budget(
                repeat = true,
                spentAmount = 50.0,
                currentPeriodStartDate = currentPeriodStart
            )

            val currentOccurrence = BudgetPeriod(
                startDate = currentPeriodStart,
                endDate = date(2027, Calendar.JANUARY, 1)
            )

            coEvery {
                budgetRepository.getBudgetsBySubcategoryIdOnce(SUBCATEGORY_ID)
            } returns listOf(budget)

            every {
                getBudgetOccurrence(
                    budget,
                    transaction.date,
                    userSettings.startOfWeek
                )
            } returns currentOccurrence

            useCase(newTransaction = transaction)

            coVerify(exactly = 1) {
                updateBudget(budget.copy(spentAmount = 70.0))
            }
        }

    @Test
    fun `should update non recurring budget without calculating occurrence`() =
        runTest {
            val transaction = transaction()
            val budget = budget(
                repeat = false,
                spentAmount = 50.0
            )

            coEvery {
                budgetRepository.getBudgetsBySubcategoryIdOnce(SUBCATEGORY_ID)
            } returns listOf(budget)

            useCase(newTransaction = transaction)

            verify(exactly = 0) {
                getBudgetOccurrence(any(), any(), any())
            }

            coVerify(exactly = 1) {
                updateBudget(
                    budget.copy(
                        spentAmount = budget.spentAmount + transaction.amount
                    )
                )
            }
        }

    @Test
    fun `should reverse previous transaction contribution`() = runTest {
        val previousTransaction = transaction(amount = 25.0)
        val budget = budget(spentAmount = 100.0)

        coEvery {
            budgetRepository.getBudgetsBySubcategoryIdOnce(SUBCATEGORY_ID)
        } returns listOf(budget)

        useCase(previousTransaction = previousTransaction)

        coVerify(exactly = 1) {
            updateBudget(budget.copy(spentAmount = 75.0))
        }
    }

    @Test
    fun `should apply net adjustment when previous and new transactions affect same budget`() =
        runTest {
            val previousTransaction = transaction(amount = 20.0)
            val newTransaction = transaction(amount = 35.0)

            val budget = budget(spentAmount = 50.0)

            coEvery {
                budgetRepository.getBudgetsBySubcategoryIdOnce(SUBCATEGORY_ID)
            } returns listOf(budget)

            useCase(
                previousTransaction = previousTransaction,
                newTransaction = newTransaction
            )

            coVerify(exactly = 1) {
                updateBudget(budget.copy(spentAmount = 65.0))
            }

            coVerify(exactly = 1) {
                updateBudget(any())
            }

            coVerify(exactly = 1) {
                budgetRepository.getBudgetsBySubcategoryIdOnce(SUBCATEGORY_ID)
            }
        }

    @Test
    fun `should not update budget when net adjustment is zero`() = runTest {
        val previousTransaction = transaction(amount = 25.0)
        val newTransaction = transaction(amount = 25.0)

        val budget = budget(spentAmount = 50.0)

        coEvery {
            budgetRepository.getBudgetsBySubcategoryIdOnce(SUBCATEGORY_ID)
        } returns listOf(budget)

        useCase(
            previousTransaction = previousTransaction,
            newTransaction = newTransaction
        )

        coVerify(exactly = 0) {
            updateBudget(any())
        }
    }

    private fun transaction(
        type: TransactionType = TransactionType.EXPENSE,
        subcategoryId: Int? = SUBCATEGORY_ID,
        amount: Double = 25.0,
        date: Date = transactionDate
    ) = Transaction(
        date = date,
        description = "Test transaction",
        type = type,
        categoryId = CATEGORY_ID,
        subcategoryId = subcategoryId,
        amount = amount,
        paymentMethod = PaymentMethodType.CASH,
        currency = CurrencyType.EUR
    )

    private fun budget(
        id: Int = 1,
        period: PeriodType = PeriodType.MONTHLY,
        repeat: Boolean = false,
        spentAmount: Double = 0.0,
        currentPeriodStartDate: Date = date(
            2026,
            Calendar.DECEMBER,
            1
        )
    ) = Budget(
        id = id,
        categoryId = CATEGORY_ID,
        subcategoryId = SUBCATEGORY_ID,
        period = period,
        periodStartDate = date(2026, Calendar.JANUARY, 1),
        currentPeriodStartDate = currentPeriodStartDate,
        isActive = true,
        repeat = repeat,
        limitAmount = 500.0,
        spentAmount = spentAmount,
        projectedAmount = 0.0,
        dailyAverage = 0.0
    )

    private fun date(
        year: Int,
        month: Int,
        day: Int
    ): Date = Calendar.getInstance().apply {
        clear()
        set(year, month, day, 0, 0, 0)
    }.time

    private companion object {
        const val CATEGORY_ID = 10
        const val SUBCATEGORY_ID = 20
    }
}