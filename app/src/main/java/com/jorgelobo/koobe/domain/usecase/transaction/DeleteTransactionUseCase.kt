package com.jorgelobo.koobe.domain.usecase.transaction

import com.jorgelobo.koobe.domain.model.transaction.Transaction
import com.jorgelobo.koobe.domain.repository.TransactionRepository
import com.jorgelobo.koobe.domain.repository.TransactionRunner
import com.jorgelobo.koobe.domain.usecase.budget.AdjustBudgetSpendingUseCase
import javax.inject.Inject

class DeleteTransactionUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val transactionRunner: TransactionRunner,
    private val adjustBudgetSpending: AdjustBudgetSpendingUseCase
) {

    suspend operator fun invoke(transaction: Transaction) {
        transactionRunner.withTransaction {
            adjustBudgetSpending(
                previousTransaction = transaction
            )

            transactionRepository.deleteTransaction(transaction)
        }
    }
}