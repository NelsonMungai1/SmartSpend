package com.example.myexpenses.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface BudgetDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateBudget(budget: BudgetEntity)

    @Query("SELECT * FROM budgets WHERE userKey = :userKey ORDER BY category ASC")
    suspend fun getAllBudgets(userKey: String): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE userKey = :userKey AND category = :category LIMIT 1")
    suspend fun getBudgetForCategory(userKey: String, category: String): BudgetEntity?

    @Query("DELETE FROM budgets WHERE userKey = :userKey AND category = :category")
    suspend fun deleteBudget(userKey: String, category: String)

    @Query("DELETE FROM budgets WHERE userKey = :userKey")
    suspend fun clearBudgetsForUser(userKey: String)
}