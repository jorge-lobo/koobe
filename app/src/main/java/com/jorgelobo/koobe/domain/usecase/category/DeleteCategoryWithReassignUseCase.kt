package com.jorgelobo.koobe.domain.usecase.category

import com.jorgelobo.koobe.domain.model.category.Category
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.transaction.toPlaceholderIds
import com.jorgelobo.koobe.domain.repository.CategoryRepository
import com.jorgelobo.koobe.domain.repository.TransactionRepository
import com.jorgelobo.koobe.domain.repository.TransactionRunner
import com.jorgelobo.koobe.domain.usecase.budget.AdjustBudgetSpendingUseCase
import javax.inject.Inject

/**
 * Deletes a category and reassigns its transactions to the fallback category and subcategory
 * associated with the category's [TransactionType].
 *
 * Before reassignment, adjusts budget spending for each affected transaction, removing its
 * contribution from the previous subcategory and applying it to the fallback subcategory.
 *
 * The operation runs within a transaction to ensure consistency across budget adjustments,
 * transaction reassignment, and category deletion.
 *
 * @throws IllegalStateException if the category no longer exists.
 * @throws IllegalArgumentException if the category is the fallback category.
 */
class DeleteCategoryWithReassignUseCase @Inject constructor(
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val deleteCategory: DeleteCategoryUseCase,
    private val adjustBudgetSpending: AdjustBudgetSpendingUseCase,
    private val transactionRunner: TransactionRunner
) {

    suspend operator fun invoke(category: Category) {

        transactionRunner.withTransaction {

            val currentCategory = categoryRepository.getCategoryById(category.id)
                ?: error("Category not found")

            val (newCategoryId, newSubcategoryId) = currentCategory.type.toPlaceholderIds()

            require(currentCategory.id != newCategoryId) {
                "Cannot delete fallback category"
            }

            val transactions =
                transactionRepository.getTransactionsByCategoryId(currentCategory.id)

            transactions.forEach { transaction ->
                adjustBudgetSpending(
                    previousTransaction = transaction,
                    newTransaction = transaction.copy(
                        categoryId = newCategoryId,
                        subcategoryId = newSubcategoryId
                    )
                )
            }

            transactionRepository.reassignCategoryAndSubcategory(
                currentCategory.id,
                newCategoryId,
                newSubcategoryId
            )

            deleteCategory(currentCategory)
        }
    }
}