package com.example.myexpenses

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.myexpenses.data.AppDatabase
import com.example.myexpenses.data.TransactionAdapter
import com.example.myexpenses.data.TransactionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class Home : AppCompatActivity() {

    private val SMS_PERMISSION_CODE = 101

    lateinit var welcomeText: TextView
    lateinit var logoutBtn: Button
    lateinit var netBalanceText: TextView
    lateinit var totalIncomeText: TextView
    lateinit var totalExpenseText: TextView
    lateinit var totalFeesText: TextView
    lateinit var simulateSmsBtn: android.view.View
    lateinit var analyticsBtn: android.view.View
    lateinit var clearDataBtn: android.view.View
    lateinit var importCsvShortcut: android.view.View
    lateinit var navCenterAction: android.view.View
    lateinit var navBudgets: android.view.View
    lateinit var emptyTransactionsText: TextView
    lateinit var recyclerView: RecyclerView

    private lateinit var adapter: TransactionAdapter
    private var currentUserKey: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sharedPreferences = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        val isLoggedIn = sharedPreferences.getBoolean("is_logged_in", false)
        currentUserKey = sharedPreferences.getString("current_logged_in_user", "") ?: ""

        if (!isLoggedIn || currentUserKey.isEmpty()) {
            val intent = Intent(this, MainActivity::class.java)
            startActivity(intent)
            finish()
            return
        }

        enableEdgeToEdge()
        setContentView(R.layout.activity_home)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val userAvatarText: TextView = findViewById(R.id.user_avatar_text)
        welcomeText = findViewById(R.id.welcome_text)
        logoutBtn = findViewById(R.id.logout_button)
        netBalanceText = findViewById(R.id.net_balance_text)
        totalIncomeText = findViewById(R.id.total_income_text)
        totalExpenseText = findViewById(R.id.total_expense_text)
        totalFeesText = findViewById(R.id.total_fees_text)
        simulateSmsBtn = findViewById(R.id.simulate_sms_button)
        analyticsBtn = findViewById(R.id.analytics_button)
        clearDataBtn = findViewById(R.id.clear_data_button)
        importCsvShortcut = findViewById(R.id.import_csv_shortcut)
        navCenterAction = findViewById(R.id.nav_center_action)
        navBudgets = findViewById(R.id.nav_budgets)
        emptyTransactionsText = findViewById(R.id.empty_transactions_text)
        recyclerView = findViewById(R.id.transactions_recycler_view)

        // Setup RecyclerView with LinearLayoutManager
        recyclerView.layoutManager = LinearLayoutManager(this)
        adapter = TransactionAdapter { item ->
            showDeleteDialog(item)
        }
        recyclerView.adapter = adapter

        val displayName = sharedPreferences.getString("user_${currentUserKey}_username", currentUserKey) ?: "User"
        welcomeText.text = "Hello, $displayName"
        userAvatarText.text = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "U"

        loadDashboardDataFromDatabase()

        checkSmsPermission()
        checkOverlayPermission()
        checkQueuedTransactions()

        handleIncomingSmsIntent(intent)

        simulateSmsBtn.setOnClickListener {
            showPasteSmsDialog()
        }

        navCenterAction.setOnClickListener {
            showPasteSmsDialog()
        }

        analyticsBtn.setOnClickListener {
            startActivity(Intent(this, AnalyticsActivity::class.java))
        }

        importCsvShortcut.setOnClickListener {
            startActivity(Intent(this, AnalyticsActivity::class.java))
        }

        navBudgets.setOnClickListener {
            startActivity(Intent(this, AnalyticsActivity::class.java))
        }

        clearDataBtn.setOnClickListener {
            showClearDataConfirmation()
        }

        logoutBtn.setOnClickListener {
            sharedPreferences.edit()
                .putBoolean("is_logged_in", false)
                .remove("current_logged_in_user")
                .apply()

            Toast.makeText(this, "Logged out successfully", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, MainActivity::class.java)
            startActivity(intent)
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        loadDashboardDataFromDatabase()
        checkQueuedTransactions()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingSmsIntent(intent)
    }

    private fun handleIncomingSmsIntent(intent: Intent?) {
        val sms = intent?.getStringExtra("NEW_MPESA_SMS")
        if (!sms.isNullOrEmpty()) {
            val promptIntent = Intent(this, MpesaPromptActivity::class.java).apply {
                putExtra("NEW_MPESA_SMS", sms)
                putExtra("TRANSACTION_PROVIDER", "M-PESA")
            }
            startActivity(promptIntent)
            intent.removeExtra("NEW_MPESA_SMS")
        }
    }

    private fun loadDashboardDataFromDatabase() {
        lifecycleScope.launch {
            val dao = AppDatabase.getDatabase(this@Home).transactionDao()

            val (income, expense, fees, list) = withContext(Dispatchers.IO) {
                val inc = dao.getTotalIncome(currentUserKey)
                val exp = dao.getTotalExpense(currentUserKey)
                val f = dao.getTotalFees(currentUserKey)
                val txs = dao.getAllTransactions(currentUserKey)
                Quadruple(inc, exp, f, txs)
            }

            val netBalance = income - expense - fees
            netBalanceText.text = "Ksh ${formatMoney(netBalance)}"
            totalIncomeText.text = "Ksh ${formatMoney(income)}"
            totalExpenseText.text = "Ksh ${formatMoney(expense)}"
            totalFeesText.text = "Ksh ${formatMoney(fees)}"

            if (list.isEmpty()) {
                emptyTransactionsText.visibility = View.VISIBLE
                recyclerView.visibility = View.GONE
            } else {
                emptyTransactionsText.visibility = View.GONE
                recyclerView.visibility = View.VISIBLE
                adapter.updateList(list)
            }
        }
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private fun showDeleteDialog(item: TransactionEntity) {
        AlertDialog.Builder(this)
            .setTitle("Transaction Details")
            .setMessage(
                "Reason: ${item.reason}\n" +
                "Amount: Ksh ${formatMoney(item.amount)}\n" +
                "Party: ${item.party}\n" +
                "Date: ${item.transactionDate} ${item.transactionTime}\n" +
                "Fee: Ksh ${formatMoney(item.fee)}\n" +
                "Ref: ${item.txCode}\n\n" +
                "Would you like to delete this transaction?"
            )
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        AppDatabase.getDatabase(this@Home).transactionDao().deleteTransaction(item)
                    }
                    Toast.makeText(this@Home, "Transaction deleted", Toast.LENGTH_SHORT).show()
                    loadDashboardDataFromDatabase()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun checkQueuedTransactions() {
        val prefs = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        val queue = prefs.getString("pending_sms_queue", "") ?: ""
        if (queue.isNotEmpty()) {
            val items = queue.split("###---###")
            val firstItem = items[0]
            val parts = firstItem.split(":::", limit = 2)
            val provider = if (parts.size > 1) parts[0] else "M-PESA"
            val smsText = if (parts.size > 1) parts[1] else parts[0]

            val remainingQueue = if (items.size > 1) items.drop(1).joinToString("###---###") else ""
            prefs.edit().putString("pending_sms_queue", remainingQueue).apply()

            AlertDialog.Builder(this)
                .setTitle("Transaction While Logged Out")
                .setMessage("You received a $provider transaction while logged out. Would you like to categorize it now?")
                .setPositiveButton("Categorize") { _, _ ->
                    val promptIntent = Intent(this, MpesaPromptActivity::class.java).apply {
                        putExtra("NEW_MPESA_SMS", smsText)
                        putExtra("TRANSACTION_PROVIDER", provider)
                    }
                    startActivity(promptIntent)
                }
                .setNegativeButton("Ignore", null)
                .show()
        }
    }

    private fun checkSmsPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECEIVE_SMS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS),
                SMS_PERMISSION_CODE
            )
        }
    }

    private fun checkOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.canDrawOverlays(this)) {
                AlertDialog.Builder(this)
                    .setTitle("Allow Floating M-Pesa Alerts")
                    .setMessage("To automatically show the 'What was this for?' popup over other apps when an M-Pesa arrives, please allow 'Display over other apps'.")
                    .setPositiveButton("Open Settings") { _, _ ->
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                        startActivity(intent)
                    }
                    .setNegativeButton("Later", null)
                    .show()
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == SMS_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "M-Pesa SMS tracking enabled!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "SMS permission needed to automatically track M-Pesa", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showPasteSmsDialog() {
        val sampleSms = "SCD45XYZ12 Confirmed. Ksh1,500.00 sent to JOHN DOE 0712345678 on 14/4/26 at 2:15 PM. New M-PESA balance is Ksh4,200.00. Transaction cost, Ksh23.00."

        val inputBox = EditText(this)
        inputBox.setText(sampleSms)
        inputBox.setPadding(40, 30, 40, 30)

        AlertDialog.Builder(this)
            .setTitle("Paste or Test SMS")
            .setMessage("Edit or paste an M-Pesa / Bank message below:")
            .setView(inputBox)
            .setPositiveButton("Process SMS") { _, _ ->
                val smsText = inputBox.text.toString().trim()
                if (smsText.isNotEmpty()) {
                    val promptIntent = Intent(this, MpesaPromptActivity::class.java).apply {
                        putExtra("NEW_MPESA_SMS", smsText)
                        putExtra("TRANSACTION_PROVIDER", "M-PESA")
                    }
                    startActivity(promptIntent)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showClearDataConfirmation() {
        AlertDialog.Builder(this)
            .setTitle("Reset Financial Data")
            .setMessage("Are you sure you want to clear all your recorded transactions from the database? Your login account will stay intact.")
            .setPositiveButton("Reset") { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        AppDatabase.getDatabase(this@Home).transactionDao().clearAllForUser(currentUserKey)
                    }
                    loadDashboardDataFromDatabase()
                    Toast.makeText(this@Home, "All database transactions cleared!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun formatMoney(amount: Double): String {
        return String.format(Locale.US, "%,.2f", amount)
    }
}