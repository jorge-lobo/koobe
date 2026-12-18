package com.jorgelobo.koobe.domain.usecase.category

import com.jorgelobo.koobe.domain.model.category.Category
import com.jorgelobo.koobe.domain.model.constants.enums.CurrencyType
import com.jorgelobo.koobe.domain.model.constants.enums.PaymentMethodType
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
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

class DeleteCategoryWithReassignUseCaseTest {

    private lateinit var categoryRepository: CategoryRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var deleteCategory: DeleteCategoryUseCase
    private lateinit var transactionRunner: RecordingTransactionRunner
    private lateinit var adjustBudgetSpending: AdjustBudgetSpendingUseCase

    private lateinit var useCase: DeleteCategoryWithReassignUseCase

    @Before
    fun setup() {
        categoryRepository = mockk()
        transactionRepository = mockk()
        deleteCategory = mockk()
        transactionRunner = RecordingTransactionRunner()
        adjustBudgetSpending = mockk()

        useCase = DeleteCategoryWithReassignUseCase(
            categoryRepository = categoryRepository,
            transactionRepository = transactionRepository,
            deleteCategory = deleteCategory,
            transactionRunner = transactionRunner,
            adjustBudgetSpending = adjustBudgetSpending
        )
    }

    @Test
    fun `should retrieve transactions before reassignment`() = runTest {
        val category = category()
        val transactions = listOf(transaction())

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns category

        coEvery {
            transactionRepository.getTransactionsByCategoryId(CATEGORY_ID)
        } returns transactions

        coEvery {
            adjustBudgetSpending(any(), any())
        } just Runs

        coEvery {
            transactionRepository.reassignCategoryAndSubcategory(
                CATEGORY_ID,
                EXPENSE_CATEGORY_ID,
                EXPENSE_SUBCATEGORY_ID
            )
        } just Runs

        coEvery { deleteCategory(category) } just Runs

        useCase(category)

        coVerifyOrder {
            transactionRepository.getTransactionsByCategoryId(CATEGORY_ID)

            transactionRepository.reassignCategoryAndSubcategory(
                CATEGORY_ID,
                EXPENSE_CATEGORY_ID,
                EXPENSE_SUBCATEGORY_ID
            )

            deleteCategory(category)
        }
    }

    @Test
    fun `should reverse previous and apply new budget contribution for each transaction`() =
        runTest {
            val category = category()

            val firstTransaction = transaction(id = 1)
            val secondTransaction = transaction(
                id = 2,
                subcategoryId = 41,
                amount = 40.0
            )

            coEvery {
                categoryRepository.getCategoryById(CATEGORY_ID)
            } returns category

            coEvery {
                transactionRepository.getTransactionsByCategoryId(CATEGORY_ID)
            } returns listOf(firstTransaction, secondTransaction)

            coEvery {
                adjustBudgetSpending(any(), any())
            } just Runs

            coEvery {
                transactionRepository.reassignCategoryAndSubcategory(any(), any(), any())
            } just Runs

            coEvery { deleteCategory(category) } just Runs

            useCase(category)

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
        val transaction = transaction()

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns category

        coEvery {
            transactionRepository.getTransactionsByCategoryId(CATEGORY_ID)
        } returns listOf(transaction)

        coEvery {
            adjustBudgetSpending(any(), any())
        } just Runs

        coEvery {
            transactionRepository.reassignCategoryAndSubcategory(any(), any(), any())
        } just Runs

        coEvery { deleteCategory(category) } just Runs

        useCase(category)

        coVerifyOrder {
            adjustBudgetSpending(
                transaction,
                transaction.copy(
                    categoryId = EXPENSE_CATEGORY_ID,
                    subcategoryId = EXPENSE_SUBCATEGORY_ID
                )
            )

            transactionRepository.reassignCategoryAndSubcategory(
                CATEGORY_ID,
                EXPENSE_CATEGORY_ID,
                EXPENSE_SUBCATEGORY_ID
            )

            deleteCategory(category)
        }
    }

    @Test
    fun `should reassign and delete category when no transactions exist`() = runTest {
        val category = category()

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns category

        coEvery {
            transactionRepository.getTransactionsByCategoryId(CATEGORY_ID)
        } returns emptyList()

        coEvery {
            transactionRepository.reassignCategoryAndSubcategory(any(), any(), any())
        } just Runs

        coEvery { deleteCategory(category) } just Runs

        useCase(category)

        coVerify(exactly = 0) {
            adjustBudgetSpending(any(), any())
        }

        coVerify(exactly = 1) {
            transactionRepository.reassignCategoryAndSubcategory(
                CATEGORY_ID,
                EXPENSE_CATEGORY_ID,
                EXPENSE_SUBCATEGORY_ID
            )
        }

        coVerify(exactly = 1) {
            deleteCategory(category)
        }
    }

    @Test
    fun `should reject reassignment of fallback category`() = runTest {
        val fallbackCategory = category(id = EXPENSE_CATEGORY_ID)

        coEvery {
            categoryRepository.getCategoryById(EXPENSE_CATEGORY_ID)
        } returns fallbackCategory

        val exception = runCatching {
            useCase(fallbackCategory)
        }.exceptionOrNull()

        assertTrue(exception is IllegalArgumentException)

        coVerify(exactly = 0) {
            transactionRepository.getTransactionsByCategoryId(any())
        }

        coVerify(exactly = 0) {
            transactionRepository.reassignCategoryAndSubcategory(any(), any(), any())
        }

        coVerify(exactly = 0) {
            deleteCategory(any())
        }
    }

    @Test
    fun `should throw exception when category does not exist`() = runTest {
        val category = category()

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns null

        val exception = runCatching {
            useCase(category)
        }.exceptionOrNull()

        assertTrue(exception is IllegalStateException)

        coVerify(exactly = 0) {
            transactionRepository.getTransactionsByCategoryId(any())
        }

        coVerify(exactly = 0) {
            transactionRepository.reassignCategoryAndSubcategory(any(), any(), any())
        }

        coVerify(exactly = 0) {
            deleteCategory(any())
        }
    }

    @Test
    fun `should execute operations inside transaction runner`() = runTest {
        val category = category()

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns category

        coEvery {
            transactionRepository.getTransactionsByCategoryId(CATEGORY_ID)
        } returns emptyList()

        coEvery {
            transactionRepository.reassignCategoryAndSubcategory(any(), any(), any())
        } just Runs

        coEvery { deleteCategory(category) } just Runs

        useCase(category)

        assertTrue(transactionRunner.wasExecuted)
    }

    @Test
    fun `should not reassign or delete when budget tracking fails`() = runTest {
        val category = category()
        val transaction = transaction()

        coEvery {
            categoryRepository.getCategoryById(CATEGORY_ID)
        } returns category

        coEvery {
            transactionRepository.getTransactionsByCategoryId(CATEGORY_ID)
        } returns listOf(transaction)

        coEvery {
            adjustBudgetSpending(any(), any())
        } throws IllegalStateException("Tracking failed")

        val exception = runCatching {
            useCase(category)
        }.exceptionOrNull()

        assertTrue(exception is IllegalStateException)

        coVerify(exactly = 0) {
            transactionRepository.reassignCategoryAndSubcategory(any(), any(), any())
        }

        coVerify(exactly = 0) {
            deleteCategory(any())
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

    private fun transaction(
        id: Int = 1,
        subcategoryId: Int = SUBCATEGORY_ID,
        amount: Double = 25.0
    ) = Transaction(
        id = id,
        date = Date(1_700_000_000_000),
        description = "Groceries",
        type = TransactionType.EXPENSE,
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
        const val CATEGORY_ID = 30
        const val SUBCATEGORY_ID = 40

        const val EXPENSE_CATEGORY_ID = 16
        const val EXPENSE_SUBCATEGORY_ID = 79
    }
}