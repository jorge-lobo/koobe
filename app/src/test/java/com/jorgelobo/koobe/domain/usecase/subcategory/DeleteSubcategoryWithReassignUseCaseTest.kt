package com.jorgelobo.koobe.domain.usecase.subcategory

import com.jorgelobo.koobe.domain.model.category.Category
import com.jorgelobo.koobe.domain.model.constants.enums.CurrencyType
import com.jorgelobo.koobe.domain.model.constants.enums.PaymentMethodType
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.subcategory.Subcategory
import com.jorgelobo.koobe.domain.model.transaction.Transaction
import com.jorgelobo.koobe.domain.repository.CategoryRepository
import com.jorgelobo.koobe.domain.repository.TransactionRepository
import com.jorgelobo.koobe.domain.repository.TransactionRunner
import com.jorgelobo.koobe.domain.usecase.budget.AdjustBudgetSpendingUseCase
import com.jorgelobo.koobe.ui.components.model.icons.IconPack
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Date

class DeleteSubcategoryWithReassignUseCaseTest {

    private lateinit var categoryRepository: CategoryRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var deleteSubcategory: DeleteSubcategoryUseCase
    private lateinit var transactionRunner: RecordingTransactionRunner
    private lateinit var adjustBudgetSpending: AdjustBudgetSpendingUseCase

    private lateinit var useCase: DeleteSubcategoryWithReassignUseCase

    @Before
    fun setup() {
        categoryRepository = mockk()
        transactionRepository = mockk()
        deleteSubcategory = mockk()
        transactionRunner = RecordingTransactionRunner()
        adjustBudgetSpending = mockk()

        useCase = DeleteSubcategoryWithReassignUseCase(
            categoryRepository = categoryRepository,
            transactionRepository = transactionRepository,
            deleteSubcategory = deleteSubcategory,
            transactionRunner = transactionRunner,
            adjustBudgetSpending = adjustBudgetSpending
        )
    }

    @Test
    fun `should retrieve transactions before reassignment`() = runTest {
        val category = category()
        val subcategory = subcategory()
        val transactions = listOf(transaction())

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns category

        coEvery {
            transactionRepository.getTransactionsBySubcategoryIdOnce(SUBCATEGORY_ID)
        } returns transactions

        coEvery {
            adjustBudgetSpending(any(), any())
        } just Runs

        coEvery {
            transactionRepository.reassignSubcategory(
                SUBCATEGORY_ID,
                EXPENSE_SUBCATEGORY_ID,
                EXPENSE_CATEGORY_ID
            )
        } just Runs

        coEvery { deleteSubcategory(subcategory) } just Runs

        useCase(subcategory)

        coVerifyOrder {
            transactionRepository.getTransactionsBySubcategoryIdOnce(SUBCATEGORY_ID)

            transactionRepository.reassignSubcategory(
                SUBCATEGORY_ID,
                EXPENSE_SUBCATEGORY_ID,
                EXPENSE_CATEGORY_ID
            )

            deleteSubcategory(subcategory)
        }
    }

    @Test
    fun `should reverse previous and apply new budget contribution for each transaction`() =
        runTest {
            val category = category()
            val subcategory = subcategory()

            val firstTransaction = transaction(id = 1)
            val secondTransaction = transaction(id = 2, amount = 40.0)

            coEvery {
                categoryRepository.getCategoryById(CATEGORY_ID)
            } returns category

            coEvery {
                transactionRepository.getTransactionsBySubcategoryIdOnce(SUBCATEGORY_ID)
            } returns listOf(firstTransaction, secondTransaction)

            coEvery {
                adjustBudgetSpending(any(), any())
            } just Runs

            coEvery {
                transactionRepository.reassignSubcategory(any(), any(), any())
            } just Runs

            coEvery { deleteSubcategory(subcategory) } just Runs

            useCase(subcategory)

            coVerify(exactly = 1) {
                adjustBudgetSpending(
                    firstTransaction,
                    firstTransaction.copy(
                        categoryId = EXPENSE_CATEGORY_ID,
                        subcategoryId = EXPENSE_SUBCATEGORY_ID
                    )
                )
            }

            coVerify(exactly = 1) {
                adjustBudgetSpending(
                    secondTransaction,
                    secondTransaction.copy(
                        categoryId = EXPENSE_CATEGORY_ID,
                        subcategoryId = EXPENSE_SUBCATEGORY_ID
                    )
                )
            }
        }

    @Test
    fun `should reassign transactions after adjusting budget spending`() = runTest {
        val category = category()
        val subcategory = subcategory()
        val transaction = transaction()

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns category

        coEvery {
            transactionRepository.getTransactionsBySubcategoryIdOnce(SUBCATEGORY_ID)
        } returns listOf(transaction)

        coEvery {
            adjustBudgetSpending(any(), any())
        } just Runs

        coEvery {
            transactionRepository.reassignSubcategory(any(), any(), any())
        } just Runs

        coEvery { deleteSubcategory(subcategory) } just Runs

        useCase(subcategory)

        coVerifyOrder {
            adjustBudgetSpending(
                transaction,
                transaction.copy(
                    categoryId = EXPENSE_CATEGORY_ID,
                    subcategoryId = EXPENSE_SUBCATEGORY_ID
                )
            )

            transactionRepository.reassignSubcategory(
                SUBCATEGORY_ID,
                EXPENSE_SUBCATEGORY_ID,
                EXPENSE_CATEGORY_ID
            )

            deleteSubcategory(subcategory)
        }
    }

    @Test
    fun `should reassign and delete subcategory when no transactions exist`() = runTest {
        val category = category()
        val subcategory = subcategory()

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns category

        coEvery {
            transactionRepository.getTransactionsBySubcategoryIdOnce(SUBCATEGORY_ID)
        } returns emptyList()

        coEvery {
            transactionRepository.reassignSubcategory(any(), any(), any())
        } just Runs

        coEvery { deleteSubcategory(subcategory) } just Runs

        useCase(subcategory)

        coVerify(exactly = 0) {
            adjustBudgetSpending(any(), any())
        }

        coVerify(exactly = 1) {
            transactionRepository.reassignSubcategory(
                SUBCATEGORY_ID,
                EXPENSE_SUBCATEGORY_ID,
                EXPENSE_CATEGORY_ID
            )
        }

        coVerify(exactly = 1) {
            deleteSubcategory(subcategory)
        }
    }

    @Test
    fun `should reject reassignment to fallback subcategory`() = runTest {
        val category = category()
        val fallbackSubcategory = subcategory(id = EXPENSE_SUBCATEGORY_ID)

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns category

        val exception = runCatching {
            useCase(fallbackSubcategory)
        }.exceptionOrNull()

        assertTrue(exception is IllegalArgumentException)

        coVerify(exactly = 0) {
            transactionRepository.getTransactionsBySubcategoryIdOnce(any())
        }

        coVerify(exactly = 0) {
            transactionRepository.reassignSubcategory(any(), any(), any())
        }

        coVerify(exactly = 0) {
            deleteSubcategory(any())
        }
    }

    @Test
    fun `should throw exception when category does not exist`() = runTest {
        val subcategory = subcategory()

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns null

        val exception = runCatching {
            useCase(subcategory)
        }.exceptionOrNull()

        assertTrue(exception is IllegalStateException)

        coVerify(exactly = 0) {
            transactionRepository.getTransactionsBySubcategoryIdOnce(any())
        }

        coVerify(exactly = 0) {
            transactionRepository.reassignSubcategory(any(), any(), any())
        }

        coVerify(exactly = 0) {
            deleteSubcategory(any())
        }
    }

    @Test
    fun `should execute operations inside transaction runner`() = runTest {
        val category = category()
        val subcategory = subcategory()

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns category

        coEvery {
            transactionRepository.getTransactionsBySubcategoryIdOnce(SUBCATEGORY_ID)
        } returns emptyList()

        coEvery {
            transactionRepository.reassignSubcategory(any(), any(), any())
        } just Runs

        coEvery { deleteSubcategory(subcategory) } just Runs

        useCase(subcategory)

        assertTrue(transactionRunner.wasExecuted)
    }

    @Test
    fun `should not reassign or delete when budget tracking fails`() = runTest {
        val category = category()
        val subcategory = subcategory()
        val transaction = transaction()

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns category

        coEvery {
            transactionRepository.getTransactionsBySubcategoryIdOnce(SUBCATEGORY_ID)
        } returns listOf(transaction)

        coEvery {
            adjustBudgetSpending(any(), any())
        } throws IllegalStateException("Tracking failed")

        val exception = runCatching {
            useCase(subcategory)
        }.exceptionOrNull()

        assertTrue(exception is IllegalStateException)

        coVerify(exactly = 0) {
            transactionRepository.reassignSubcategory(any(), any(), any())
        }

        coVerify(exactly = 0) {
            deleteSubcategory(any())
        }
    }

    private fun category(
        id: Int = CATEGORY_ID,
        type: TransactionType = TransactionType.EXPENSE
    ) = Category(
        id = id,
        name = "Food",
        icon = IconPack.PLACEHOLDER,
        color = "#FF0000",
        type = type
    )

    private fun subcategory(
        id: Int = SUBCATEGORY_ID,
        categoryId: Int = CATEGORY_ID
    ) = Subcategory(
        id = id,
        categoryId = categoryId,
        name = "Groceries",
        icon = IconPack.PLACEHOLDER
    )

    private fun transaction(
        id: Int = 1,
        amount: Double = 25.0
    ) = Transaction(
        id = id,
        date = Date(1_700_000_000_000),
        description = "Groceries",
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
        const val CATEGORY_ID = 30
        const val SUBCATEGORY_ID = 40

        const val EXPENSE_CATEGORY_ID = 16
        const val EXPENSE_SUBCATEGORY_ID = 79
    }
}