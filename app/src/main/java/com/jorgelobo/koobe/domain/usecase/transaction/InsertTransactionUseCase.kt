package com.jorgelobo.koobe.domain.usecase.transaction

import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.transaction.Transaction
import com.jorgelobo.koobe.domain.repository.BudgetRepository
import com.jorgelobo.koobe.domain.repository.TransactionRepository
import com.jorgelobo.koobe.domain.repository.TransactionRunner
import com.jorgelobo.koobe.domain.settings.GetUserSettingsUseCase
import com.jorgelobo.koobe.domain.usecase.budget.UpdateBudgetUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.GetBudgetOccurrenceUseCase
import com.jorgelobo.koobe.domain.usecase.budget.period.IsBudgetActiveUseCase
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Inserts a transaction and synchronizes the affected budgets atomically.
 *
 * For expense transactions, updates the spent amount of active budgets associated with the
 * transaction's subcategory, ensuring recurring budgets are updated only within their
 * current occurrence.
 *
 * All operations are executed within a database transaction to ensure data consistency.
 */
class InsertTransactionUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val transactionRunner: TransactionRunner,
    private val updateBudget: UpdateBudgetUseCase,
    private val isBudgetActive: IsBudgetActiveUseCase,
    private val getBudgetOccurrence: GetBudgetOccurrenceUseCase,
    private val getUserSettings: GetUserSettingsUseCase
) {
    suspend operator fun invoke(transaction: Transaction) {
        transactionRunner.withTransaction {
            transactionRepository.insertTransaction(transaction)

            if (transaction.type != TransactionType.EXPENSE) {
                return@withTransaction
            }

            val subcategoryId = transaction.subcategoryId ?: return@withTransaction
            val budgets = budgetRepository.getBudgetsBySubcategoryIdOnce(subcategoryId)

            if (budgets.isEmpty()) {
                return@withTransaction
            }

            val startOfWeek = getUserSettings().first().startOfWeek

            budgets.forEach { budget ->
                if (!isBudgetActive(
                        budget = budget,
                        date = transaction.date,
                        startOfWeek = startOfWeek
                    )
                ) {
                    return@forEach
                }

                if (budget.repeat) {
                    val occurrence = getBudgetOccurrence(
                        budget = budget,
                        date = transaction.date,
                        startOfWeek = startOfWeek
                    )

                    if (occurrence.startDate != budget.currentPeriodStartDate) {
                        return@forEach
                    }
                }

                updateBudget(
                    budget.copy(
                        spentAmount = budget.spentAmount + transaction.amount
                    )
                )
            }
        }
    }
}