package com.example.myexpenses

import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.myexpenses.data.AppDatabase
import com.example.myexpenses.data.BudgetEntity
import com.example.myexpenses.data.TransactionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

class AnalyticsActivity : AppCompatActivity() {

    lateinit var btnBack: Button
    lateinit var btnSetBudget: Button
    lateinit var btnImportCsv: Button
    lateinit var unbudgetedCard: LinearLayout
    lateinit var unbudgetedSummaryText: TextView
    lateinit var budgetsContainer: LinearLayout
    lateinit var breakdownContainer: LinearLayout

    private var currentUserKey: String = ""

    private val categories = listOf(
        "Tithe & Giving",
        "Rent & Housing",
        "Food & Groceries",
        "Transport",
        "Savings & Emergency",
        "Utilities & Bills",
        "Health",
        "General Expense",
        "Building & Hardware",
        "Education & Fees"
    )

    // File picker for importing Bank CSV statements
    private val csvPickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            importBankCsv(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_analytics)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.analytics_main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val prefs = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        currentUserKey = prefs.getString("current_logged_in_user", "") ?: ""

        btnBack = findViewById(R.id.btn_back_home)
        btnSetBudget = findViewById(R.id.btn_set_budget)
        btnImportCsv = findViewById(R.id.btn_import_csv)
        unbudgetedCard = findViewById(R.id.unbudgeted_card)
        unbudgetedSummaryText = findViewById(R.id.unbudgeted_summary_text)
        budgetsContainer = findViewById(R.id.budgets_container)
        breakdownContainer = findViewById(R.id.breakdown_container)

        btnBack.setOnClickListener { finish() }

        btnSetBudget.setOnClickListener { showSetBudgetDialog() }

        btnImportCsv.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Import Bank Statement (CSV)")
                .setMessage("Select a .csv bank statement exported from Equity, KCB, Co-op, or NCBA.\n\nExpected columns: Date, Description, Debit (Money Out), Credit (Money In)")
                .setPositiveButton("Select CSV File") { _, _ ->
                    csvPickerLauncher.launch("text/*")
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        loadAnalytics()
    }

    private fun showSetBudgetDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 30, 50, 10)
        }

        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, categories)

        val amountInput = EditText(this).apply {
            hint = "Monthly Limit (e.g., 15000)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }

        layout.addView(TextView(this).apply { text = "Select Category:" })
        layout.addView(spinner)
        layout.addView(TextView(this).apply {
            text = "Monthly Budget (Ksh):"
            setPadding(0, 24, 0, 0)
        })
        layout.addView(amountInput)

        AlertDialog.Builder(this)
            .setTitle("Set Category Budget")
            .setView(layout)
            .setPositiveButton("Save Budget") { _, _ ->
                val selectedCategory = spinner.selectedItem.toString()
                val limit = amountInput.text.toString().toDoubleOrNull()
                if (limit == null || limit <= 0.0) {
                    Toast.makeText(this, "Enter a valid budget amount", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        val dao = AppDatabase.getDatabase(this@AnalyticsActivity).budgetDao()
                        val existing = dao.getBudgetForCategory(currentUserKey, selectedCategory)
                        val entity = if (existing != null) {
                            existing.copy(monthlyLimit = limit)
                        } else {
                            BudgetEntity(
                                userKey = currentUserKey,
                                category = selectedCategory,
                                monthlyLimit = limit
                            )
                        }
                        dao.insertOrUpdateBudget(entity)
                    }
                    Toast.makeText(this@AnalyticsActivity, "Budget saved for $selectedCategory!", Toast.LENGTH_SHORT).show()
                    loadAnalytics()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun loadAnalytics() {
        lifecycleScope.launch {
            val db = AppDatabase.getDatabase(this@AnalyticsActivity)

            val (budgets, breakdown, totalExpense) = withContext(Dispatchers.IO) {
                val b = db.budgetDao().getAllBudgets(currentUserKey)
                val br = db.transactionDao().getExpenseBreakdownByCategory(currentUserKey)
                val tot = db.transactionDao().getTotalExpense(currentUserKey)
                Triple(b, br, tot)
            }

            val spentByCategory = breakdown.associate { it.category to it.total }
            val budgetedCategoryNames = budgets.map { it.category }.toSet()

            // 1. Check for Unbudgeted Spending
            val unbudgetedCategories = breakdown.filter { it.category !in budgetedCategoryNames }
            val unbudgetedTotal = unbudgetedCategories.sumOf { it.total }

            if (unbudgetedTotal > 0.0) {
                unbudgetedCard.visibility = View.VISIBLE
                val names = unbudgetedCategories.joinToString(", ") { "${it.category} (Ksh ${formatMoney(it.total)})" }
                unbudgetedSummaryText.text = "Ksh ${formatMoney(unbudgetedTotal)} spent without a budget:\n$names"
            } else {
                unbudgetedCard.visibility = View.GONE
            }

            // 2. Render Budgets vs Actual Progress Bars
            budgetsContainer.removeAllViews()
            if (budgets.isEmpty()) {
                budgetsContainer.addView(TextView(this@AnalyticsActivity).apply {
                    text = "No budgets set yet. Tap '+ Set Budget' above to start tracking!"
                    setTextColor(Color.parseColor("#B0BEC5"))
                    setPadding(8, 8, 8, 8)
                })
            } else {
                for (budget in budgets) {
                    val spent = spentByCategory[budget.category] ?: 0.0
                    val percent = ((spent / budget.monthlyLimit) * 100).toInt().coerceAtMost(100)
                    val rawPercent = ((spent / budget.monthlyLimit) * 100).toInt()

                    val card = LinearLayout(this@AnalyticsActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        setBackgroundResource(R.drawable.rounded_corner)
                        backgroundTintList = ColorStateList.valueOf(Color.parseColor("#263238"))
                        setPadding(32, 24, 32, 24)
                        val params = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                        params.bottomMargin = 20
                        layoutParams = params
                    }

                    val statusBadge = when {
                        rawPercent >= 100 -> "🚨 OVER BUDGET ($rawPercent%)"
                        rawPercent >= 85 -> "🔴 NEARING END ($rawPercent%)"
                        rawPercent >= 50 -> "🟡 HALFWAY ($rawPercent%)"
                        else -> "🟢 ON TRACK ($rawPercent%)"
                    }

                    val titleText = TextView(this@AnalyticsActivity).apply {
                        text = "${budget.category}  •  $statusBadge"
                        setTextColor(Color.WHITE)
                        textSize = 15f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                    }

                    val amountText = TextView(this@AnalyticsActivity).apply {
                        text = "Spent: Ksh ${formatMoney(spent)} / Budget: Ksh ${formatMoney(budget.monthlyLimit)}"
                        setTextColor(Color.parseColor("#B0BEC5"))
                        textSize = 13f
                        setPadding(0, 6, 0, 12)
                    }

                    val progressBar = ProgressBar(this@AnalyticsActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                        max = 100
                        progress = percent
                        val barColor = when {
                            rawPercent >= 100 -> Color.parseColor("#EF5350")
                            rawPercent >= 85 -> Color.parseColor("#FF7043")
                            rawPercent >= 50 -> Color.parseColor("#FFA000")
                            else -> Color.parseColor("#4CAF50")
                        }
                        progressTintList = ColorStateList.valueOf(barColor)
                    }

                    card.addView(titleText)
                    card.addView(amountText)
                    card.addView(progressBar)
                    budgetsContainer.addView(card)
                }
            }

            // 3. Render Expense Breakdown (%)
            breakdownContainer.removeAllViews()
            if (breakdown.isEmpty()) {
                breakdownContainer.addView(TextView(this@AnalyticsActivity).apply {
                    text = "No expenses recorded yet."
                    setTextColor(Color.parseColor("#B0BEC5"))
                })
            } else {
                for (item in breakdown) {
                    val share = if (totalExpense > 0) ((item.total / totalExpense) * 100).toInt() else 0
                    val isUnbudgeted = item.category !in budgetedCategoryNames
                    val tag = if (isUnbudgeted) " [Unbudgeted]" else ""

                    val row = TextView(this@AnalyticsActivity).apply {
                        text = "• ${item.category}$tag: Ksh ${formatMoney(item.total)} ($share%)"
                        setTextColor(if (isUnbudgeted) Color.parseColor("#FFAB91") else Color.WHITE)
                        textSize = 15f
                        setPadding(16, 12, 16, 12)
                    }
                    breakdownContainer.addView(row)
                }
            }
        }
    }

    private fun importBankCsv(uri: Uri) {
        lifecycleScope.launch {
            var importedCount = 0
            withContext(Dispatchers.IO) {
                val dao = AppDatabase.getDatabase(this@AnalyticsActivity).transactionDao()
                contentResolver.openInputStream(uri)?.use { inputStream ->
                    val reader = BufferedReader(InputStreamReader(inputStream))
                    var line: String?
                    var isHeader = true
                    while (reader.readLine().also { line = it } != null) {
                        val rowText = line?.trim() ?: continue
                        if (isHeader) {
                            isHeader = false
                            if (rowText.contains("Date", ignoreCase = true) || rowText.contains("Description", ignoreCase = true)) {
                                continue
                            }
                        }

                        // Basic CSV split handling Date, Description, Debit, Credit
                        val cols = rowText.split(",")
                        if (cols.size >= 3) {
                            val dateStr = cols[0].replace("\"", "").trim()
                            val desc = cols[1].replace("\"", "").trim()
                            val debit = cols[2].replace("\"", "").replace("KES", "").trim().toDoubleOrNull() ?: 0.0
                            val credit = if (cols.size >= 4) {
                                cols[3].replace("\"", "").replace("KES", "").trim().toDoubleOrNull() ?: 0.0
                            } else 0.0

                            val amount = if (credit > 0) credit else debit
                            val isIncome = credit > 0

                            if (amount > 0.0) {
                                val txCode = "CSV_${dateStr}_${amount}_${desc.take(5)}".hashCode().toString()
                                if (dao.findByTxCode(currentUserKey, txCode) == null) {
                                    dao.insertTransaction(
                                        TransactionEntity(
                                            userKey = currentUserKey,
                                            txCode = txCode,
                                            amount = amount,
                                            fee = 0.0,
                                            party = desc,
                                            provider = "BANK CSV",
                                            transactionDate = dateStr,
                                            transactionTime = "",
                                            isIncome = isIncome,
                                            isSelfTransfer = false,
                                            category = if (isIncome) "Bank Credit" else "Bank Statement Expense",
                                            reason = desc
                                        )
                                    )
                                    importedCount++
                                }
                            }
                        }
                    }
                }
            }
            Toast.makeText(this@AnalyticsActivity, "Imported $importedCount transactions from CSV!", Toast.LENGTH_LONG).show()
            loadAnalytics()
        }
    }

    private fun formatMoney(amount: Double): String {
        return String.format(Locale.US, "%,.2f", amount)
    }
}