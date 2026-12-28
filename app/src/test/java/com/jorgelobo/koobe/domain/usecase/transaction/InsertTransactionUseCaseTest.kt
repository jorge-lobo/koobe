package com.jorgelobo.koobe.domain.usecase.transaction

import com.jorgelobo.koobe.domain.model.constants.enums.CurrencyType
import com.jorgelobo.koobe.domain.model.constants.enums.PaymentMethodType
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.transaction.Transaction
import com.jorgelobo.koobe.domain.repository.TransactionRepository
import com.jorgelobo.koobe.domain.repository.TransactionRunner
import com.jorgelobo.koobe.domain.usecase.budget.AdjustBudgetSpendingUseCase
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.util.Date
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InsertTransactionUseCaseTest {

    private val transactionRepository = mockk<TransactionRepository>()
    private val adjustBudgetSpending = mockk<AdjustBudgetSpendingUseCase>()

    private val transactionRunner = RecordingTransactionRunner()

    private lateinit var useCase: InsertTransactionUseCase

    @Before
    fun setup() {
        useCase = InsertTransactionUseCase(
            transactionRepository = transactionRepository,
            transactionRunner = transactionRunner,
            adjustBudgetSpending = adjustBudgetSpending
        )

        coEvery {
            transactionRepository.insertTransaction(any())
        } just Runs

        coEvery {
            adjustBudgetSpending(any(), any())
        } just Runs
    }

    @Test
    fun `should insert transaction`() = runTest {
        val transaction = transaction()

        useCase(transaction)

        coVerify(exactly = 1) {
            transactionRepository.insertTransaction(transaction)
        }
    }

    @Test
    fun `should apply budget tracking after inserting transaction`() = runTest {
        val transaction = transaction()

        useCase(transaction)

        coVerifyOrder {
            transactionRepository.insertTransaction(transaction)

            adjustBudgetSpending(
                previousTransaction = null,
                newTransaction = transaction
            )
        }
    }

    @Test
    fun `should execute operations inside transaction runner`() = runTest {
        val transaction = transaction()

        useCase(transaction)

        assertTrue(transactionRunner.wasExecuted)
    }

    @Test
    fun `should propagate insertion failure`() = runTest {
        val transaction = transaction()
        val exception = IllegalStateException("Insertion failed")

        coEvery {
            transactionRepository.insertTransaction(transaction)
        } throws exception

        val result = runCatching {
            useCase(transaction)
        }

        assertEquals(exception, result.exceptionOrNull())

        coVerify(exactly = 0) {
            adjustBudgetSpending(any(), any())
        }
    }

    private fun transaction(
        type: TransactionType = TransactionType.EXPENSE,
        subcategoryId: Int? = SUBCATEGORY_ID,
        amount: Double = 25.0
    ) = Transaction(
        date = Date(),
        description = "Test transaction",
        type = type,
        categoryId = CATEGORY_ID,
        subcategoryId = subcategoryId,
        amount = amount,
        paymentMethod = PaymentMethodType.CASH,
        currency = CurrencyType.EUR
    )

    private class RecordingTransactionRunner : TransactionRunner {

        var wasExecuted = false
            private set

        override suspend fun <T> withTransaction(
            block: suspend () -> T
        ): T {
            wasExecuted = true
            return block()
        }
    }

    private companion object {
        const val CATEGORY_ID = 10
        const val SUBCATEGORY_ID = 20
    }
}