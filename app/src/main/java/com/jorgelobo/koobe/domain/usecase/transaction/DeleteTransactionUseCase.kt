package com.jorgelobo.koobe.domain.usecase.transaction

import com.jorgelobo.koobe.domain.model.transaction.Transaction
import com.jorgelobo.koobe.domain.repository.TransactionRepository
import com.jorgelobo.koobe.domain.repository.TransactionRunner
import com.jorgelobo.koobe.domain.usecase.budget.AdjustBudgetSpendingUseCase
import javax.inject.Inject

/**
 * Deletes a transaction and reconciles the affected budgets.
 *
 * Reverses the transaction's contribution to budget spending before deletion, ensuring both
 * operations are completed atomically.
 *
 * Requires the transaction to have a valid ID and exist in the database.
 */
class DeleteTransactionUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val transactionRunner: TransactionRunner,
    private val adjustBudgetSpending: AdjustBudgetSpendingUseCase
) {

    suspend operator fun invoke(transaction: Transaction) {
        val transactionId = requireNotNull(transaction.id) {
            "Transaction ID must not be null when deleting a transaction."
        }

        transactionRunner.withTransaction {
            val existingTransaction = requireNotNull(
                transactionRepository.getTransactionById(transactionId)
            ) {
                "Transaction with ID $transactionId was not found."
            }

            adjustBudgetSpending(
                previousTransaction = existingTransaction
            )

            transactionRepository.deleteTransaction(existingTransaction)
        }
    }
}