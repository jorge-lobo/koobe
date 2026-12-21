package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.model.budget.Budget
import com.jorgelobo.koobe.domain.model.budget.BudgetPeriod
import com.jorgelobo.koobe.domain.model.constants.enums.AppLanguage
import com.jorgelobo.koobe.domain.model.constants.enums.CurrencyType
import com.jorgelobo.koobe.domain.model.constants.enums.PaymentMethodType
import com.jorgelobo.koobe.domain.model.constants.enums.PeriodType
import com.jorgelobo.koobe.domain.model.constants.enums.StartOfWeek
import com.jorgelobo.koobe.domain.model.constants.enums.ThemeOption
import com.jorgelobo.koobe.domain.model.settings.UserSettings
import com.jorgelobo.koobe.domain.settings.GetUserSettingsUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetOccurrenceUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetPeriodUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.createDate
import com.jorgelobo.koobe.domain.usecase.budget.period.fakeBudget
import com.jorgelobo.koobe.utils.date.DateProvider
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.Date

class SynchronizeBudgetsUseCaseTest {

    private val getAllBudgets = mockk<GetAllBudgetsUseCase>()
    private val deleteBudget = mockk<DeleteBudgetUseCase>()
    private val updateBudget = mockk<UpdateBudgetUseCase>()
    private val calculateBudgetMetrics = mockk<CalculateBudgetMetricsUseCase>()
    private val getUserSettings = mockk<GetUserSettingsUseCase>()

    private val getBudgetPeriod = GetBudgetPeriodUseCase()

    private val getBudgetOccurrence = GetBudgetOccurrenceUseCase(
        getBudgetPeriod = getBudgetPeriod
    )

    private val useCase = SynchronizeBudgetsUseCase(
        getAllBudgets = getAllBudgets,
        deleteBudget = deleteBudget,
        updateBudget = updateBudget,
        getBudgetPeriod = getBudgetPeriod,
        getBudgetOccurrence = getBudgetOccurrence,
        calculateBudgetMetrics = calculateBudgetMetrics,
        getUserSettings = getUserSettings
    )

    private val startOfWeek = StartOfWeek.MONDAY

    private val userSettings = UserSettings(
        theme = ThemeOption.SYSTEM,
        language = AppLanguage.ENGLISH,
        currency = CurrencyType.EUR,
        startOfWeek = startOfWeek,
        paymentMethod = PaymentMethodType.CASH
    )

    @Before
    fun setup() {
        mockkObject(DateProvider)

        every {
            getUserSettings()
        } returns flowOf(userSettings)

        every {
            calculateBudgetMetrics(any(), any(), any())
        } answers {
            firstArg<Budget>()
        }

        coEvery {
            deleteBudget(any())
        } just Runs

        coEvery {
            updateBudget(any())
        } just Runs
    }

    @After
    fun tearDown() {
        unmockkObject(DateProvider)
    }

    private fun setCurrentDate(date: Date) {
        every {
            DateProvider.now
        } returns date
    }

    private fun mockBudgets(vararg budgets: Budget) {
        every {
            getAllBudgets()
        } returns flowOf(budgets.toList())
    }

    @Test
    fun `delete inactive budget`() = runTest {
        val budget = fakeBudget(
            repeat = true,
            isActive = false,
            periodStartDate = createDate(2026, Calendar.MARCH, 15)
        )

        setCurrentDate(createDate(2026, Calendar.MARCH, 20))
        mockBudgets(budget)

        useCase()

        coVerify(exactly = 1) {
            deleteBudget(budget)
        }

        coVerify(exactly = 0) {
            updateBudget(any())
        }

        verify(exactly = 0) {
            calculateBudgetMetrics(any(), any(), any())
        }
    }

    @Test
    fun `delete inactive budget even when its start date is in the future`() = runTest {
        val budget = fakeBudget(
            repeat = true,
            isActive = false,
            periodStartDate = createDate(2026, Calendar.DECEMBER, 15)
        )

        setCurrentDate(createDate(2026, Calendar.DECEMBER, 10))
        mockBudgets(budget)

        useCase()

        coVerify(exactly = 1) {
            deleteBudget(budget)
        }

        coVerify(exactly = 0) {
            updateBudget(any())
        }
    }

    @Test
    fun `delete expired non recurring budget`() = runTest {
        val budget = fakeBudget(
            repeat = false,
            period = PeriodType.MONTHLY,
            periodStartDate = createDate(2026, Calendar.MARCH, 15)
        )

        setCurrentDate(createDate(2026, Calendar.APRIL, 1))
        mockBudgets(budget)

        useCase()

        coVerify(exactly = 1) {
            deleteBudget(budget)
        }

        coVerify(exactly = 0) {
            updateBudget(any())
        }

        verify(exactly = 0) {
            calculateBudgetMetrics(any(), any(), any())
        }
    }

    @Test
    fun `recalculate metrics for non recurring budget while its period is active`() =
        runTest {
            val currentDate = createDate(2026, Calendar.MARCH, 20)

            val budget = fakeBudget(
                repeat = false,
                period = PeriodType.MONTHLY,
                periodStartDate = createDate(2026, Calendar.MARCH, 15),
                spentAmount = 100.0
            )

            val period = BudgetPeriod(
                startDate = createDate(2026, Calendar.MARCH, 1),
                endDate = createDate(2026, Calendar.APRIL, 1)
            )

            setCurrentDate(currentDate)
            mockBudgets(budget)

            useCase()

            verify(exactly = 1) {
                calculateBudgetMetrics(
                    budget = budget,
                    period = period,
                    currentDate = currentDate
                )
            }

            coVerify(exactly = 1) {
                updateBudget(budget)
            }

            coVerify(exactly = 0) {
                deleteBudget(any())
            }
        }

    @Test
    fun `recalculate metrics for non recurring budget created near the end of its calendar period`() =
        runTest {
            val currentDate = createDate(2026, Calendar.MARCH, 31)

            val budget = fakeBudget(
                repeat = false,
                period = PeriodType.MONTHLY,
                periodStartDate = createDate(2026, Calendar.MARCH, 30)
            )

            val period = BudgetPeriod(
                startDate = createDate(2026, Calendar.MARCH, 1),
                endDate = createDate(2026, Calendar.APRIL, 1)
            )

            setCurrentDate(currentDate)
            mockBudgets(budget)

            useCase()

            verify(exactly = 1) {
                calculateBudgetMetrics(
                    budget = budget,
                    period = period,
                    currentDate = currentDate
                )
            }

            coVerify(exactly = 1) {
                updateBudget(budget)
            }

            coVerify(exactly = 0) {
                deleteBudget(any())
            }
        }

    @Test
    fun `recalculate metrics for recurring budget while its current occurrence is active`() =
        runTest {
            val currentDate = createDate(2026, Calendar.MARCH, 20)

            val budget = fakeBudget(
                repeat = true,
                period = PeriodType.MONTHLY,
                periodStartDate = createDate(2026, Calendar.MARCH, 15)
            ).copy(
                currentPeriodStartDate = createDate(2026, Calendar.MARCH, 15),
                spentAmount = 80.0
            )

            val expectedPeriod = BudgetPeriod(
                startDate = createDate(2026, Calendar.MARCH, 15),
                endDate = createDate(2026, Calendar.APRIL, 1)
            )

            setCurrentDate(currentDate)
            mockBudgets(budget)

            useCase()

            verify(exactly = 1) {
                calculateBudgetMetrics(
                    budget = budget,
                    period = expectedPeriod,
                    currentDate = currentDate
                )
            }

            coVerify(exactly = 1) {
                updateBudget(budget)
            }

            coVerify(exactly = 0) {
                deleteBudget(any())
            }
        }

    @Test
    fun `renew recurring budget and recalculate metrics when a new occurrence starts`() =
        runTest {
            val currentDate = createDate(2026, Calendar.APRIL, 1)

            val budget = fakeBudget(
                repeat = true,
                period = PeriodType.MONTHLY,
                periodStartDate = createDate(2026, Calendar.MARCH, 15)
            ).copy(
                currentPeriodStartDate = createDate(2026, Calendar.MARCH, 15),
                spentAmount = 120.0,
                dailyAverage = 4.0,
                projectedAmount = 150.0
            )

            val synchronizedBudget = budget.copy(
                currentPeriodStartDate = createDate(2026, Calendar.APRIL, 1),
                spentAmount = 0.0,
                dailyAverage = 0.0,
                projectedAmount = 0.0
            )

            val expectedPeriod = BudgetPeriod(
                startDate = createDate(2026, Calendar.APRIL, 1),
                endDate = createDate(2026, Calendar.MAY, 1)
            )

            setCurrentDate(currentDate)
            mockBudgets(budget)

            useCase()

            verify(exactly = 1) {
                calculateBudgetMetrics(
                    budget = synchronizedBudget,
                    period = expectedPeriod,
                    currentDate = currentDate
                )
            }

            coVerify(exactly = 1) {
                updateBudget(synchronizedBudget)
            }

            coVerify(exactly = 0) {
                deleteBudget(any())
            }
        }

    @Test
    fun `renew recurring budget directly to current occurrence after multiple missed periods`() =
        runTest {
            val currentDate = createDate(2026, Calendar.JULY, 10)

            val budget = fakeBudget(
                repeat = true,
                period = PeriodType.MONTHLY,
                periodStartDate = createDate(2026, Calendar.MARCH, 15)
            ).copy(
                currentPeriodStartDate = createDate(2026, Calendar.MARCH, 15),
                spentAmount = 120.0,
                dailyAverage = 4.0,
                projectedAmount = 150.0
            )

            val synchronizedBudget = budget.copy(
                currentPeriodStartDate = createDate(2026, Calendar.JULY, 1),
                spentAmount = 0.0,
                dailyAverage = 0.0,
                projectedAmount = 0.0
            )

            val expectedPeriod = BudgetPeriod(
                startDate = createDate(2026, Calendar.JULY, 1),
                endDate = createDate(2026, Calendar.AUGUST, 1)
            )

            setCurrentDate(currentDate)
            mockBudgets(budget)

            useCase()

            verify(exactly = 1) {
                calculateBudgetMetrics(
                    budget = synchronizedBudget,
                    period = expectedPeriod,
                    currentDate = currentDate
                )
            }

            coVerify(exactly = 1) {
                updateBudget(synchronizedBudget)
            }
        }

    @Test
    fun `recalculate metrics when recurring budget current period has already been synchronized`() =
        runTest {
            val currentDate = createDate(2026, Calendar.APRIL, 10)

            val budget = fakeBudget(
                repeat = true,
                period = PeriodType.MONTHLY,
                periodStartDate = createDate(2026, Calendar.MARCH, 15)
            ).copy(
                currentPeriodStartDate = createDate(2026, Calendar.APRIL, 1),
                spentAmount = 80.0,
                dailyAverage = 2.5,
                projectedAmount = 100.0
            )

            val expectedPeriod = BudgetPeriod(
                startDate = createDate(2026, Calendar.APRIL, 1),
                endDate = createDate(2026, Calendar.MAY, 1)
            )

            setCurrentDate(currentDate)
            mockBudgets(budget)

            useCase()

            verify(exactly = 1) {
                calculateBudgetMetrics(
                    budget = budget,
                    period = expectedPeriod,
                    currentDate = currentDate
                )
            }

            coVerify(exactly = 1) {
                updateBudget(budget)
            }

            coVerify(exactly = 0) {
                deleteBudget(any())
            }
        }

    @Test
    fun `keep budget when its start date is in the future`() = runTest {
        val budget = fakeBudget(
            repeat = true,
            period = PeriodType.MONTHLY,
            periodStartDate = createDate(2026, Calendar.APRIL, 15)
        )

        setCurrentDate(createDate(2026, Calendar.APRIL, 10))
        mockBudgets(budget)

        useCase()

        coVerify(exactly = 0) {
            updateBudget(any())
        }

        coVerify(exactly = 0) {
            deleteBudget(any())
        }

        verify(exactly = 0) {
            calculateBudgetMetrics(any(), any(), any())
        }
    }

    @Test
    fun `recalculate metrics again when synchronization runs more than once`() = runTest {
        val currentDate = createDate(2026, Calendar.APRIL, 10)

        val budget = fakeBudget(
            repeat = true,
            period = PeriodType.MONTHLY,
            periodStartDate = createDate(2026, Calendar.MARCH, 15)
        ).copy(
            currentPeriodStartDate = createDate(2026, Calendar.MARCH, 15),
            spentAmount = 120.0,
            dailyAverage = 4.0,
            projectedAmount = 150.0
        )

        val synchronizedBudget = budget.copy(
            currentPeriodStartDate = createDate(2026, Calendar.APRIL, 1),
            spentAmount = 0.0,
            dailyAverage = 0.0,
            projectedAmount = 0.0
        )

        setCurrentDate(currentDate)

        every {
            getAllBudgets()
        } returnsMany listOf(
            flowOf(listOf(budget)),
            flowOf(listOf(synchronizedBudget))
        )

        useCase()
        useCase()

        verify(exactly = 2) {
            calculateBudgetMetrics(
                budget = synchronizedBudget,
                period = BudgetPeriod(
                    startDate = createDate(2026, Calendar.APRIL, 1),
                    endDate = createDate(2026, Calendar.MAY, 1)
                ),
                currentDate = currentDate
            )
        }

        coVerify(exactly = 2) {
            updateBudget(synchronizedBudget)
        }

        coVerify(exactly = 0) {
            deleteBudget(any())
        }
    }
}