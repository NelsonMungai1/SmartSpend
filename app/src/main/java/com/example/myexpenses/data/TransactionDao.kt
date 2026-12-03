package com.example.myexpenses.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

data class CategoryTotal(
    val category: String,
    val total: Double
)

@Dao
interface TransactionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    @Query("SELECT * FROM transactions WHERE userKey = :userKey ORDER BY timestamp DESC")
    suspend fun getAllTransactions(userKey: String): List<TransactionEntity>

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM transactions WHERE userKey = :userKey AND isIncome = 1 AND isSelfTransfer = 0")
    suspend fun getTotalIncome(userKey: String): Double

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM transactions WHERE userKey = :userKey AND isIncome = 0 AND isSelfTransfer = 0")
    suspend fun getTotalExpense(userKey: String): Double

    @Query("SELECT COALESCE(SUM(fee), 0.0) FROM transactions WHERE userKey = :userKey")
    suspend fun getTotalFees(userKey: String): Double

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM transactions WHERE userKey = :userKey AND isIncome = 0 AND isSelfTransfer = 0 AND category = :category")
    suspend fun getTotalSpentForCategory(userKey: String, category: String): Double

    @Query("SELECT category, COALESCE(SUM(amount), 0.0) as total FROM transactions WHERE userKey = :userKey AND isIncome = 0 AND isSelfTransfer = 0 GROUP BY category ORDER BY total DESC")
    suspend fun getExpenseBreakdownByCategory(userKey: String): List<CategoryTotal>

    @Query("SELECT * FROM transactions WHERE userKey = :userKey AND txCode = :code LIMIT 1")
    suspend fun findByTxCode(userKey: String, code: String): TransactionEntity?

    @Query("DELETE FROM transactions WHERE userKey = :userKey")
    suspend fun clearAllForUser(userKey: String)

    @Delete
    suspend fun deleteTransaction(transaction: TransactionEntity)
}