package com.jorgelobo.koobe.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.jorgelobo.koobe.data.local.entity.TransactionEntity
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)

    @Query("SELECT * FROM transactions ORDER BY date DESC")
    fun getAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Int): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE subcategoryId = :subcategoryId")
    fun getBySubcategoryId(subcategoryId: Int): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE type = :type " +
                "AND date BETWEEN :startDate AND :endDate " +
                "ORDER BY date DESC"
    )
    fun getTransactionsByPeriod(
        type: TransactionType,
        startDate: Long,
        endDate: Long
    ): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE date " +
                "BETWEEN :startDate AND :endDate " +
                "ORDER BY date DESC"
    )
    fun getTransactionsByPeriod(
        startDate: Long,
        endDate: Long
    ): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    fun getByIdFlow(id: Int): Flow<TransactionEntity?>

    @Query(
        """
        UPDATE transactions
        SET 
            categoryId = :newCategoryId,
            subcategoryId = :newSubcategoryId
        WHERE categoryId = :oldCategoryId
    """
    )
    suspend fun reassignCategoryAndSubcategory(
        oldCategoryId: Int,
        newCategoryId: Int,
        newSubcategoryId: Int
    )

    @Query(
        """
        UPDATE transactions
        SET
            categoryId = :newCategoryId,
            subcategoryId = :newSubcategoryId            
        WHERE subcategoryId = :oldSubcategoryId
    """
    )
    suspend fun reassignSubcategory(
        oldSubcategoryId: Int,
        newSubcategoryId: Int,
        newCategoryId: Int
    )

    @Query(
        """
        SELECT * FROM transactions
        WHERE subcategoryId = :subcategoryId
        AND date >= :startDate
        AND date < :endDate
        ORDER BY date DESC
    """
    )
    suspend fun getBySubcategoryIdAndDateRange(
        subcategoryId: Int,
        startDate: Long,
        endDate: Long
    ): List<TransactionEntity>

    @Query(
        """
        SELECT * FROM transactions
        WHERE subcategoryId = :subcategoryId
        ORDER BY date DESC
        """
    )
    suspend fun getBySubcategoryIdOnce(
        subcategoryId: Int
    ): List<TransactionEntity>

    @Query(
        """
        SELECT * FROM transactions
        WHERE categoryId = :categoryId
        ORDER BY date DESC
        """
    )
    suspend fun getByCategoryId(
        categoryId: Int
    ): List<TransactionEntity>
}