package com.jorgelobo.koobe.domain.usecase.subcategory

import com.jorgelobo.koobe.domain.model.subcategory.Subcategory
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.transaction.toPlaceholderIds
import com.jorgelobo.koobe.domain.repository.CategoryRepository
import com.jorgelobo.koobe.domain.repository.TransactionRepository
import com.jorgelobo.koobe.domain.repository.TransactionRunner
import com.jorgelobo.koobe.domain.usecase.budget.AdjustBudgetSpendingUseCase
import javax.inject.Inject

/**
 * Deletes a subcategory and reassigns its transactions to the fallback subcategory associated
 * with the parent category's [TransactionType].
 *
 * Before reassignment, adjusts budget spending for each affected transaction, removing its
 * contribution from the previous subcategory and applying it to the fallback subcategory.
 *
 * The operation runs within a transaction to ensure consistency across budget adjustments,
 * transaction reassignment, and subcategory deletion.
 *
 * @throws IllegalStateException if the parent category no longer exists.
 * @throws IllegalArgumentException if the subcategory is the fallback subcategory.
 */
class DeleteSubcategoryWithReassignUseCase @Inject constructor(
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val deleteSubcategory: DeleteSubcategoryUseCase,
    private val adjustBudgetSpending: AdjustBudgetSpendingUseCase,
    private val transactionRunner: TransactionRunner
) {

    suspend operator fun invoke(subcategory: Subcategory) {

        transactionRunner.withTransaction {

            val currentCategory = categoryRepository.getCategoryById(subcategory.categoryId)
                ?: error("Category not found")

            val (newCategoryId, newSubcategoryId) = currentCategory.type.toPlaceholderIds()

            require(subcategory.id != newSubcategoryId) {
                "Cannot delete fallback subcategory"
            }

            val transactions =
                transactionRepository.getTransactionsBySubcategoryIdOnce(subcategory.id)

            transactions.forEach { transaction ->
                adjustBudgetSpending(
                    previousTransaction = transaction,
                    newTransaction = transaction.copy(
                        categoryId = newCategoryId,
                        subcategoryId = newSubcategoryId
                    )
                )
            }

            transactionRepository.reassignSubcategory(
                oldSubcategoryId = subcategory.id,
                newSubcategoryId = newSubcategoryId,
                newCategoryId = newCategoryId
            )

            deleteSubcategory(subcategory)
        }
    }
}