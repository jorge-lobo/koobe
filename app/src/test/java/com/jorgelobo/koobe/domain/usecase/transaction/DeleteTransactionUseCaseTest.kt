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
import org.junit.Test
import java.util.Date
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DeleteTransactionUseCaseTest {

    private val transactionRepository = mockk<TransactionRepository>()
    private val adjustBudgetSpending = mockk<AdjustBudgetSpendingUseCase>()
    private val transactionRunner = RecordingTransactionRunner()

    private val useCase = DeleteTransactionUseCase(
        transactionRepository = transactionRepository,
        transactionRunner = transactionRunner,
        adjustBudgetSpending = adjustBudgetSpending
    )

    @Test
    fun `delete transaction retrieves persisted transaction and adjusts budget before deletion`() =
        runTest {
            val requestedTransaction = transaction(amount = 50.0)
            val existingTransaction = transaction(amount = 25.0)

            coEvery {
                transactionRepository.getTransactionById(TRANSACTION_ID)
            } returns existingTransaction

            coEvery {
                adjustBudgetSpending(
                    previousTransaction = existingTransaction
                )
            } just Runs

            coEvery {
                transactionRepository.deleteTransaction(existingTransaction)
            } just Runs

            useCase(requestedTransaction)

            coVerify(exactly = 1) {
                transactionRepository.getTransactionById(TRANSACTION_ID)
            }

            coVerify(exactly = 1) {
                adjustBudgetSpending(
                    previousTransaction = existingTransaction
                )
            }

            coVerify(exactly = 1) {
                transactionRepository.deleteTransaction(existingTransaction)
            }
        }

    @Test
    fun `delete transaction executes operations in correct order`() = runTest {
        val transaction = transaction()
        val existingTransaction = transaction()

        coEvery {
            transactionRepository.getTransactionById(TRANSACTION_ID)
        } returns existingTransaction

        coEvery {
            adjustBudgetSpending(
                previousTransaction = existingTransaction
            )
        } just Runs

        coEvery {
            transactionRepository.deleteTransaction(existingTransaction)
        } just Runs

        useCase(transaction)

        coVerifyOrder {
            transactionRepository.getTransactionById(TRANSACTION_ID)

            adjustBudgetSpending(
                previousTransaction = existingTransaction
            )

            transactionRepository.deleteTransaction(existingTransaction)
        }
    }

    @Test
    fun `delete transaction executes operations inside transaction runner`() =
        runTest {
            val transaction = transaction()
            val existingTransaction = transaction()

            coEvery {
                transactionRepository.getTransactionById(TRANSACTION_ID)
            } returns existingTransaction

            coEvery {
                adjustBudgetSpending(
                    previousTransaction = existingTransaction
                )
            } just Runs

            coEvery {
                transactionRepository.deleteTransaction(existingTransaction)
            } just Runs

            useCase(transaction)

            assertTrue(transactionRunner.wasExecuted)
        }

    @Test
    fun `delete transaction with null id throws exception before starting transaction`() =
        runTest {
            val transaction = transaction(id = null)

            assertFailsWith<IllegalArgumentException> {
                useCase(transaction)
            }

            assertTrue(!transactionRunner.wasExecuted)

            coVerify(exactly = 0) {
                transactionRepository.getTransactionById(any())
            }

            coVerify(exactly = 0) {
                adjustBudgetSpending(any(), any())
            }

            coVerify(exactly = 0) {
                transactionRepository.deleteTransaction(any())
            }
        }

    @Test
    fun `delete transaction when persisted transaction does not exist throws exception`() =
        runTest {
            val transaction = transaction()

            coEvery {
                transactionRepository.getTransactionById(TRANSACTION_ID)
            } returns null

            assertFailsWith<IllegalArgumentException> {
                useCase(transaction)
            }

            coVerify(exactly = 1) {
                transactionRepository.getTransactionById(TRANSACTION_ID)
            }

            coVerify(exactly = 0) {
                adjustBudgetSpending(any(), any())
            }

            coVerify(exactly = 0) {
                transactionRepository.deleteTransaction(any())
            }
        }

    @Test
    fun `delete transaction when budget adjustment fails does not delete transaction`() =
        runTest {
            val transaction = transaction()
            val existingTransaction = transaction()

            coEvery {
                transactionRepository.getTransactionById(TRANSACTION_ID)
            } returns existingTransaction

            coEvery {
                adjustBudgetSpending(
                    previousTransaction = existingTransaction
                )
            } throws IllegalStateException("Budget adjustment failed")

            assertFailsWith<IllegalStateException> {
                useCase(transaction)
            }

            coVerify(exactly = 1) {
                transactionRepository.getTransactionById(TRANSACTION_ID)
            }

            coVerify(exactly = 1) {
                adjustBudgetSpending(
                    previousTransaction = existingTransaction
                )
            }

            coVerify(exactly = 0) {
                transactionRepository.deleteTransaction(any())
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