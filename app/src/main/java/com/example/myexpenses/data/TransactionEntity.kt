package com.example.myexpenses.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val userKey: String,
    val txCode: String,
    val amount: Double,
    val fee: Double,
    val party: String,              // Sender or Recipient name (e.g. "JOHN KAMAU", "NAIVAS")
    val provider: String,           // "M-PESA", "EQUITY BANK", "KCB BANK", etc.
    val transactionDate: String,    // e.g. "14/04/2026"
    val transactionTime: String,    // e.g. "18:25"
    val timestamp: Long = System.currentTimeMillis(),
    val isIncome: Boolean,          // true = Money In, false = Money Out
    val isSelfTransfer: Boolean,    // true = M-Pesa to Bank, Bank to M-Pesa
    val category: String,           // "Food & Groceries", "Transport", "Salary", etc.
    val reason: String              // User description (e.g. "Bought cement")
)