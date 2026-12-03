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

    lateinit var btnBack: View
    lateinit var navWallet: View
    lateinit var btnSetBudget: Button
    lateinit var btnImportCsv: Button
    lateinit var heroTotalBudgetText: TextView
    lateinit var heroTotalSpentText: TextView
    lateinit var heroRemainingText: TextView
    lateinit var unbudgetedCard: LinearLayout
    lateinit var unbudgetedSummaryText: TextView
    lateinit var budgetsContainer: LinearLayout
    lateinit var breakdownContainer: LinearLayout
    lateinit var pieChart: PieChartView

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
        navWallet = findViewById(R.id.nav_wallet_from_analytics)
        btnSetBudget = findViewById(R.id.btn_set_budget)
        btnImportCsv = findViewById(R.id.btn_import_csv)
        heroTotalBudgetText = findViewById(R.id.hero_total_budget_text)
        heroTotalSpentText = findViewById(R.id.hero_total_spent_text)
        heroRemainingText = findViewById(R.id.hero_remaining_text)
        unbudgetedCard = findViewById(R.id.unbudgeted_card)
        unbudgetedSummaryText = findViewById(R.id.unbudgeted_summary_text)
        budgetsContainer = findViewById(R.id.budgets_container)
        breakdownContainer = findViewById(R.id.breakdown_container)
        pieChart = findViewById(R.id.expense_pie_chart)

        btnBack.setOnClickListener { finish() }
        navWallet.setOnClickListener { finish() }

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

    private fun showSetBudgetDialog(preselectedCategory: String? = null, existingLimit: Double? = null) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 30, 50, 10)
        }

        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, categories)
        if (preselectedCategory != null) {
            val idx = categories.indexOf(preselectedCategory)
            if (idx >= 0) spinner.setSelection(idx)
        }

        val amountInput = EditText(this).apply {
            hint = "Monthly Limit (e.g., 15000)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            if (existingLimit != null) setText(existingLimit.toInt().toString())
        }

        layout.addView(TextView(this).apply { text = "Select Category:" })
        layout.addView(spinner)
        layout.addView(TextView(this).apply {
            text = "Monthly Budget (Ksh):"
            setPadding(0, 24, 0, 0)
        })
        layout.addView(amountInput)

        AlertDialog.Builder(this)
            .setTitle(if (existingLimit != null) "Update Budget" else "Set Category Budget")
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

            val totalBudgeted = budgets.sumOf { it.monthlyLimit }
            val remaining = totalBudgeted - totalExpense

            heroTotalBudgetText.text = "Ksh ${formatMoney(totalBudgeted)}"
            heroTotalSpentText.text = "Ksh ${formatMoney(totalExpense)}"
            heroRemainingText.text = "Ksh ${formatMoney(remaining)}"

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

            // 2. Render Clean White Pretium-Style Budget Cards
            budgetsContainer.removeAllViews()
            if (budgets.isEmpty()) {
                budgetsContainer.addView(TextView(this@AnalyticsActivity).apply {
                    text = "No budgets set yet. Tap '+ Set Budget' above to start tracking!"
                    setTextColor(Color.parseColor("#6B7280"))
                    setBackgroundResource(R.drawable.pretium_white_card)
                    setPadding(40, 40, 40, 40)
                })
            } else {
                for (budget in budgets) {
                    val spent = spentByCategory[budget.category] ?: 0.0
                    val percent = ((spent / budget.monthlyLimit) * 100).toInt().coerceAtMost(100)
                    val rawPercent = ((spent / budget.monthlyLimit) * 100).toInt()

                    val card = LinearLayout(this@AnalyticsActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        setBackgroundResource(R.drawable.pretium_white_card)
                        setPadding(36, 28, 36, 28)
                        val params = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                        params.bottomMargin = 20
                        layoutParams = params
                        setOnClickListener {
                            showBudgetOptionsDialog(budget)
                        }
                    }

                    val statusBadge = when {
                        rawPercent >= 100 -> "🚨 OVER ($rawPercent%)"
                        rawPercent >= 85 -> "🔴 NEARING END ($rawPercent%)"
                        rawPercent >= 50 -> "🟡 HALFWAY ($rawPercent%)"
                        else -> "🟢 ON TRACK ($rawPercent%)"
                    }

                    val titleRow = LinearLayout(this@AnalyticsActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }

                    val titleText = TextView(this@AnalyticsActivity).apply {
                        text = budget.category
                        setTextColor(Color.parseColor("#111827"))
                        textSize = 15f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }

                    val badgeText = TextView(this@AnalyticsActivity).apply {
                        text = statusBadge
                        setTextColor(Color.parseColor("#0E5A4E"))
                        textSize = 12f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                    }

                    titleRow.addView(titleText)
                    titleRow.addView(badgeText)

                    val amountText = TextView(this@AnalyticsActivity).apply {
                        text = "Spent Ksh ${formatMoney(spent)} of Ksh ${formatMoney(budget.monthlyLimit)}"
                        setTextColor(Color.parseColor("#6B7280"))
                        textSize = 13f
                        setPadding(0, 8, 0, 14)
                    }

                    val progressBar = ProgressBar(this@AnalyticsActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                        max = 100
                        progress = percent
                        val barColor = when {
                            rawPercent >= 100 -> Color.parseColor("#DC2626")
                            rawPercent >= 85 -> Color.parseColor("#EA580C")
                            rawPercent >= 50 -> Color.parseColor("#D97706")
                            else -> Color.parseColor("#0E5A4E")
                        }
                        progressTintList = ColorStateList.valueOf(barColor)
                    }

                    card.addView(titleRow)
                    card.addView(amountText)
                    card.addView(progressBar)
                    budgetsContainer.addView(card)
                }
            }

            // 3. Render Pie Chart & Color Legend
            breakdownContainer.removeAllViews()
            val palette = listOf(
                Color.parseColor("#0E5A4E"), // Deep Teal
                Color.parseColor("#10B981"), // Emerald
                Color.parseColor("#3B82F6"), // Blue
                Color.parseColor("#F59E0B"), // Amber
                Color.parseColor("#EF4444"), // Red
                Color.parseColor("#8B5CF6"), // Purple
                Color.parseColor("#EC4899"), // Pink
                Color.parseColor("#14B8A6")  // Cyan
            )

            if (breakdown.isEmpty()) {
                pieChart.setData(emptyList())
                breakdownContainer.addView(TextView(this@AnalyticsActivity).apply {
                    text = "No expenses recorded yet."
                    setTextColor(Color.parseColor("#6B7280"))
                })
            } else {
                val slices = breakdown.mapIndexed { index, item ->
                    PieChartView.Slice(
                        label = item.category,
                        value = item.total,
                        color = palette[index % palette.size]
                    )
                }
                pieChart.setData(slices)

                breakdown.forEachIndexed { index, item ->
                    val share = if (totalExpense > 0) ((item.total / totalExpense) * 100).toInt() else 0
                    val isUnbudgeted = item.category !in budgetedCategoryNames
                    val tag = if (isUnbudgeted) " [Unbudgeted]" else ""
                    val dotColor = palette[index % palette.size]

                    val row = LinearLayout(this@AnalyticsActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        setPadding(8, 10, 8, 10)
                    }

                    val dot = View(this@AnalyticsActivity).apply {
                        layoutParams = LinearLayout.LayoutParams(24, 24).apply {
                            marginEnd = 16
                        }
                        background = android.graphics.drawable.GradientDrawable().apply {
                            shape = android.graphics.drawable.GradientDrawable.OVAL
                            setColor(dotColor)
                        }
                    }

                    val labelView = TextView(this@AnalyticsActivity).apply {
                        text = "${item.category}$tag"
                        setTextColor(if (isUnbudgeted) Color.parseColor("#DC2626") else Color.parseColor("#111827"))
                        textSize = 14f
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }

                    val valView = TextView(this@AnalyticsActivity).apply {
                        text = "Ksh ${formatMoney(item.total)} ($share%)"
                        setTextColor(Color.parseColor("#6B7280"))
                        textSize = 13f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                    }

                    row.addView(dot)
                    row.addView(labelView)
                    row.addView(valView)
                    breakdownContainer.addView(row)
                }
            }
        }
    }

    private fun showBudgetOptionsDialog(budget: BudgetEntity) {
        AlertDialog.Builder(this)
            .setTitle(budget.category)
            .setMessage("Monthly Budget: Ksh ${formatMoney(budget.monthlyLimit)}")
            .setPositiveButton("Edit Limit") { _, _ ->
                showSetBudgetDialog(budget.category, budget.monthlyLimit)
            }
            .setNegativeButton("Delete") { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        AppDatabase.getDatabase(this@AnalyticsActivity)
                            .budgetDao()
                            .deleteBudget(currentUserKey, budget.category)
                    }
                    Toast.makeText(this@AnalyticsActivity, "Deleted ${budget.category} budget", Toast.LENGTH_SHORT).show()
                    loadAnalytics()
                }
            }
            .setNeutralButton("Close", null)
            .show()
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