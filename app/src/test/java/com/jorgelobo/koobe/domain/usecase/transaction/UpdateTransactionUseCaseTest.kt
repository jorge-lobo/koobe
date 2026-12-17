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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpdateTransactionUseCaseTest {

    private val transactionRepository = mockk<TransactionRepository>()
    private val adjustBudgetSpending = mockk<AdjustBudgetSpendingUseCase>()

    private val transactionRunner = RecordingTransactionRunner()

    private lateinit var useCase: UpdateTransactionUseCase

    @Before
    fun setup() {
        useCase = UpdateTransactionUseCase(
            transactionRepository = transactionRepository,
            transactionRunner = transactionRunner,
            adjustBudgetSpending = adjustBudgetSpending
        )

        coEvery {
            adjustBudgetSpending(
                previousTransaction = any(),
                newTransaction = any()
            )
        } just Runs

        coEvery {
            transactionRepository.updateTransaction(any())
        } just Runs
    }

    @Test
    fun `should retrieve previous transaction before updating`() = runTest {
        val previousTransaction = transaction()
        val updatedTransaction = previousTransaction.copy(amount = 40.0)

        coEvery {
            transactionRepository.getTransactionById(TRANSACTION_ID)
        } returns previousTransaction

        useCase(updatedTransaction)

        coVerify(exactly = 1) {
            transactionRepository.getTransactionById(TRANSACTION_ID)
        }

        coVerify(exactly = 1) {
            transactionRepository.updateTransaction(updatedTransaction)
        }
    }

    @Test
    fun `should reconcile budget spending using previous and new transactions`() =
        runTest {
            val previousTransaction = transaction(amount = 25.0)
            val updatedTransaction = previousTransaction.copy(amount = 40.0)

            coEvery {
                transactionRepository.getTransactionById(TRANSACTION_ID)
            } returns previousTransaction

            useCase(updatedTransaction)

            coVerify(exactly = 1) {
                adjustBudgetSpending(
                    previousTransaction = previousTransaction,
                    newTransaction = updatedTransaction
                )
            }
        }

    @Test
    fun `should execute operations in correct order`() = runTest {
        val previousTransaction = transaction()
        val updatedTransaction = previousTransaction.copy(amount = 40.0)

        coEvery {
            transactionRepository.getTransactionById(TRANSACTION_ID)
        } returns previousTransaction

        useCase(updatedTransaction)

        coVerifyOrder {
            transactionRepository.getTransactionById(TRANSACTION_ID)

            adjustBudgetSpending(
                previousTransaction = previousTransaction,
                newTransaction = updatedTransaction
            )

            transactionRepository.updateTransaction(updatedTransaction)
        }
    }

    @Test
    fun `should execute operations inside transaction runner`() = runTest {
        val previousTransaction = transaction()
        val updatedTransaction = previousTransaction.copy(amount = 40.0)

        coEvery {
            transactionRepository.getTransactionById(TRANSACTION_ID)
        } returns previousTransaction

        useCase(updatedTransaction)

        assertTrue(transactionRunner.wasExecuted)
    }

    @Test
    fun `should throw exception when transaction id is null`() = runTest {
        val transaction = transaction(id = null)

        val result = runCatching {
            useCase(transaction)
        }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertFalse(transactionRunner.wasExecuted)

        coVerify(exactly = 0) {
            transactionRepository.getTransactionById(any())
        }

        coVerify(exactly = 0) {
            transactionRepository.updateTransaction(any())
        }
    }

    @Test
    fun `should throw exception when previous transaction does not exist`() =
        runTest {
            val updatedTransaction = transaction()

            coEvery {
                transactionRepository.getTransactionById(TRANSACTION_ID)
            } returns null

            val result = runCatching {
                useCase(updatedTransaction)
            }

            assertTrue(result.exceptionOrNull() is IllegalArgumentException)
            assertTrue(transactionRunner.wasExecuted)

            coVerify(exactly = 0) {
                adjustBudgetSpending(any(), any())
            }

            coVerify(exactly = 0) {
                transactionRepository.updateTransaction(any())
            }
        }

    private fun transaction(
        id: Int? = TRANSACTION_ID,
        amount: Double = 25.0
    ) = Transaction(
        id = id,
        date = Date(),
        description = "Test transaction",
        type = TransactionType.EXPENSE,
        categoryId = CATEGORY_ID,
        subcategoryId = SUBCATEGORY_ID,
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
        const val TRANSACTION_ID = 1
        const val CATEGORY_ID = 10
        const val SUBCATEGORY_ID = 20
    }
}