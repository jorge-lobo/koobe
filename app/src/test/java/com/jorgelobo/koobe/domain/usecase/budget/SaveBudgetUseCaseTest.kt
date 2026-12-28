package com.jorgelobo.koobe.domain.usecase.budget

import com.jorgelobo.koobe.domain.usecase.budget.period.fakeBudget
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class SaveBudgetUseCaseTest {

    private val insertBudget = mockk<InsertBudgetUseCase>()
    private val updateBudget = mockk<UpdateBudgetUseCase>()
    private val calculateInitialBudgetSpending = mockk<CalculateInitialBudgetSpendingUseCase>()

    private lateinit var useCase: SaveBudgetUseCase

    @Before
    fun setup() {
        useCase = SaveBudgetUseCase(
            insertBudget = insertBudget,
            updateBudget = updateBudget,
            calculateInitialBudgetSpending = calculateInitialBudgetSpending
        )

        coEvery {
            insertBudget(any())
        } returns Unit

        coEvery {
            updateBudget(any())
        } returns Unit
    }

    @Test
    fun `should calculate initial spending and insert budget when not in editor mode`() =
        runTest {
            val budget = fakeBudget()

            val calculatedBudget = budget.copy(
                spentAmount = 150.0
            )

            coEvery {
                calculateInitialBudgetSpending(budget)
            } returns calculatedBudget

            useCase(
                budget = budget,
                isEditorMode = false
            )

            coVerify(exactly = 1) {
                calculateInitialBudgetSpending(budget)
            }

            coVerify(exactly = 1) {
                insertBudget(calculatedBudget)
            }

            coVerify(exactly = 0) {
                updateBudget(any())
            }
        }

    @Test
    fun `should update budget without calculating initial spending when in editor mode`() =
        runTest {
            val budget = fakeBudget(
                spentAmount = 150.0
            )

            useCase(
                budget = budget,
                isEditorMode = true
            )

            coVerify(exactly = 1) {
                updateBudget(budget)
            }

            coVerify(exactly = 0) {
                calculateInitialBudgetSpending(any())
            }

            coVerify(exactly = 0) {
                insertBudget(any())
            }
        }
}