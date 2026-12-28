package com.jorgelobo.koobe.domain.usecase.transaction

import com.jorgelobo.koobe.domain.model.transaction.Transaction
import com.jorgelobo.koobe.domain.repository.TransactionRepository
import com.jorgelobo.koobe.domain.repository.TransactionRunner
import com.jorgelobo.koobe.domain.usecase.budget.AdjustBudgetSpendingUseCase
import javax.inject.Inject

class UpdateTransactionUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val transactionRunner: TransactionRunner,
    private val adjustBudgetSpending: AdjustBudgetSpendingUseCase
) {

    suspend operator fun invoke(transaction: Transaction) {
        val transactionId = requireNotNull(transaction.id) {
            "Transaction ID must not be null when updating a transaction."
        }

        transactionRunner.withTransaction {
            val previousTransaction = requireNotNull(
                transactionRepository.getTransactionById(transactionId)
            ) {
                "Transaction with ID $transactionId was not found."
            }

            adjustBudgetSpending(
                previousTransaction = previousTransaction,
                newTransaction = transaction
            )

            transactionRepository.updateTransaction(transaction)
        }
    }
}