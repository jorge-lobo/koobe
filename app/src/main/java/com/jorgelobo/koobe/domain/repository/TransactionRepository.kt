package com.jorgelobo.koobe.domain.repository

import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.domain.model.transaction.Transaction
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {
    fun getAllTransactions(): Flow<List<Transaction>>
    fun getTransactionsBySubcategoryId(subcategoryId: Int): Flow<List<Transaction>>
    suspend fun getTransactionById(id: Int): Transaction?
    suspend fun insertTransaction(transaction: Transaction)
    suspend fun updateTransaction(transaction: Transaction)
    suspend fun deleteTransaction(transaction: Transaction)
    fun getTransactionsByPeriod(
        type: TransactionType,
        startDate: Long,
        endDate: Long
    ): Flow<List<Transaction>>

    fun getTransactionsByPeriod(
        startDate: Long,
        endDate: Long
    ): Flow<List<Transaction>>

    fun getTransactionByIdFlow(id: Int): Flow<Transaction?>

    suspend fun reassignSubcategory(
        oldSubcategoryId: Int,
        newSubcategoryId: Int,
        newCategoryId: Int
    )

    suspend fun reassignCategoryAndSubcategory(
        oldCategoryId: Int,
        newCategoryId: Int,
        newSubcategoryId: Int
    )

    suspend fun getTransactionsBySubcategoryIdAndDateRange(
        subcategoryId: Int,
        startDate: Long,
        endDate: Long
    ): List<Transaction>

    suspend fun getTransactionsBySubcategoryIdOnce(
        subcategoryId: Int
    ): List<Transaction>

    suspend fun getTransactionsByCategoryId(
        categoryId: Int
    ): List<Transaction>
}