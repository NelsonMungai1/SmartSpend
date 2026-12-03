package com.example.myexpenses

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.myexpenses.data.AppDatabase
import com.example.myexpenses.data.TransactionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MpesaPromptActivity : AppCompatActivity() {

    lateinit var typeBadge: TextView
    lateinit var amountText: TextView
    lateinit var detailsText: TextView
    lateinit var toggleContainer: LinearLayout
    lateinit var radioGroup: RadioGroup
    lateinit var radioExpense: RadioButton
    lateinit var radioSelfTransfer: RadioButton
    lateinit var questionLabel: TextView
    lateinit var reasonInput: EditText
    lateinit var saveBtn: Button

    private var isSelfTransferState = false
    private var currentUserKey: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        currentUserKey = prefs.getString("current_logged_in_user", "") ?: ""

        if (currentUserKey.isEmpty()) {
            Toast.makeText(this, "Please login to categorize transactions", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        setContentView(R.layout.activity_mpesa_prompt)

        typeBadge = findViewById(R.id.prompt_type_badge)
        amountText = findViewById(R.id.prompt_amount_text)
        detailsText = findViewById(R.id.prompt_details_text)
        toggleContainer = findViewById(R.id.prompt_toggle_container)
        radioGroup = findViewById(R.id.prompt_radio_group)
        radioExpense = findViewById(R.id.radio_expense)
        radioSelfTransfer = findViewById(R.id.radio_self_transfer)
        questionLabel = findViewById(R.id.prompt_question_label)
        reasonInput = findViewById(R.id.prompt_reason_input)
        saveBtn = findViewById(R.id.prompt_save_button)

        val sms = intent.getStringExtra("NEW_MPESA_SMS") ?: ""
        val provider = intent.getStringExtra("TRANSACTION_PROVIDER") ?: "M-PESA"

        if (sms.isEmpty()) {
            finish()
            return
        }

        // Ignore cancelled/failed/reversed SMS even if pasted manually
        val upperSms = sms.uppercase()
        if (upperSms.contains("FAILED") || upperSms.contains("CANCELLED") ||
            upperSms.contains("CANCELED") || upperSms.contains("INSUFFICIENT") ||
            upperSms.contains("REVERSED") || upperSms.contains("WRONG PIN")
        ) {
            Toast.makeText(this, "Ignored cancelled/failed transaction.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val txCode = extractTransactionCode(sms)

        lifecycleScope.launch {
            if (txCode.isNotEmpty()) {
                val existing = withContext(Dispatchers.IO) {
                    AppDatabase.getDatabase(this@MpesaPromptActivity)
                        .transactionDao()
                        .findByTxCode(currentUserKey, txCode)
                }
                if (existing != null) {
                    Toast.makeText(this@MpesaPromptActivity, "Linked transfer ($txCode) already recorded!", Toast.LENGTH_SHORT).show()
                    finish()
                    return@launch
                }
            }
        }

        val isIncome = upperSms.contains("YOU HAVE RECEIVED") ||
                upperSms.contains("CREDITED") ||
                upperSms.contains("CREDIT")

        val isWithdrawal = upperSms.contains("WITHDRAW KSH") || upperSms.contains("WITHDRAWAL")
        val isDeposit = upperSms.contains("GIVE KSH") || upperSms.contains("DEPOSIT")

        val couldBeSelfOrBill = provider == "M-PESA" && (
                upperSms.contains("EQUITY") ||
                        upperSms.contains("KCB") ||
                        upperSms.contains("COOP") ||
                        upperSms.contains("CO-OP") ||
                        upperSms.contains("NCBA") ||
                        upperSms.contains("STANBIC") ||
                        upperSms.contains("BANK") ||
                        upperSms.contains("FOR ACCOUNT")
                )

        val amount = extractAmount(sms)
        if (amount == 0.0) {
            finish()
            return
        }
        val fee = extractFee(sms)
        val party = extractParty(sms, isIncome, isWithdrawal)
        val (txDate, txTime) = extractDateTime(sms)

        if (couldBeSelfOrBill) {
            toggleContainer.visibility = View.VISIBLE
            radioExpense.isChecked = true
            isSelfTransferState = false
            updateBadgeForExpense(provider)

            radioGroup.setOnCheckedChangeListener { _, checkedId ->
                if (checkedId == R.id.radio_self_transfer) {
                    isSelfTransferState = true
                    typeBadge.text = "SELF TRANSFER ($provider ➡️ MY BANK)"
                    typeBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#7E57C2"))
                    reasonInput.setText("Deposit to My Bank Account")
                    questionLabel.text = "Notes (Optional)"
                } else {
                    isSelfTransferState = false
                    updateBadgeForExpense(provider)
                    reasonInput.setText("")
                    reasonInput.hint = "e.g., Rent, Cement, Hardware, KPLC, Naivas"
                    questionLabel.text = "What was this transaction for? *"
                }
            }
        } else {
            toggleContainer.visibility = View.GONE
            when {
                isIncome -> {
                    typeBadge.text = "MONEY IN ($provider)"
                    typeBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#4CAF50"))
                    reasonInput.hint = "e.g., Salary, Client payment, Refund"
                }
                isWithdrawal -> {
                    typeBadge.text = "CASH WITHDRAWAL (Agent)"
                    typeBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#FFA000"))
                    reasonInput.hint = "What will this cash be used for?"
                }
                isDeposit -> {
                    typeBadge.text = "CASH DEPOSIT"
                    typeBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2196F3"))
                    reasonInput.hint = "Source of cash? (e.g., Pocket cash, Savings)"
                }
                else -> {
                    updateBadgeForExpense(provider)
                    reasonInput.hint = "e.g., Naivas groceries, KPLC token, Fare"
                }
            }
        }

        amountText.text = "Ksh ${formatMoney(amount)}"
        val feeLabel = if (fee > 0.0) "Fee: Ksh ${formatMoney(fee)}" else "No Fee"
        val codeLabel = if (txCode.isNotEmpty()) "Ref: $txCode  •  " else ""
        val dtLabel = if (txDate.isNotEmpty()) "$txDate $txTime  •  " else ""
        detailsText.text = if (party.isNotEmpty()) "$party  •  $dtLabel$codeLabel$feeLabel" else "$dtLabel$codeLabel$feeLabel"

        saveBtn.setOnClickListener {
            val reason = reasonInput.text.toString().trim()
            if (reason.isEmpty() && !isSelfTransferState) {
                reasonInput.error = "Please enter what this was for!"
                return@setOnClickListener
            }

            val finalReason = if (isSelfTransferState && reason.isEmpty()) "Deposit to My Bank Account" else reason
            val category = classify(finalReason, isIncome, isWithdrawal, isDeposit, isSelfTransferState)

            lifecycleScope.launch {
                val db = AppDatabase.getDatabase(this@MpesaPromptActivity)
                val entity = TransactionEntity(
                    userKey = currentUserKey,
                    txCode = txCode,
                    amount = amount,
                    fee = fee,
                    party = party,
                    provider = provider,
                    transactionDate = txDate,
                    transactionTime = txTime,
                    isIncome = isIncome,
                    isSelfTransfer = isSelfTransferState,
                    category = category,
                    reason = finalReason
                )

                val alertMessage = withContext(Dispatchers.IO) {
                    db.transactionDao().insertTransaction(entity)

                    // Check Budget status for Expenses!
                    if (!isIncome && !isSelfTransferState && !isDeposit) {
                        val budget = db.budgetDao().getBudgetForCategory(currentUserKey, category)
                        if (budget == null) {
                            "⚠️ Unbudgeted Expense: No budget set for '$category' (Ksh ${formatMoney(amount)})."
                        } else {
                            val totalSpent = db.transactionDao().getTotalSpentForCategory(currentUserKey, category)
                            val percent = (totalSpent / budget.monthlyLimit) * 100.0
                            when {
                                percent >= 100.0 -> "🚨 OVER BUDGET in $category! Spent Ksh ${formatMoney(totalSpent)} of Ksh ${formatMoney(budget.monthlyLimit)} (${percent.toInt()}%)."
                                percent >= 85.0 -> "🔴 Nearing Budget End in $category! Spent ${percent.toInt()}% (Ksh ${formatMoney(totalSpent)} / ${formatMoney(budget.monthlyLimit)})."
                                percent >= 50.0 -> "🟡 Halfway Past Budget in $category! You've used ${percent.toInt()}% of your Ksh ${formatMoney(budget.monthlyLimit)} budget."
                                else -> null
                            }
                        }
                    } else null
                }

                if (alertMessage != null) {
                    BudgetNotificationHelper.sendBudgetAlert(
                        this@MpesaPromptActivity,
                        "SmartSpend Budget Alert",
                        alertMessage,
                        category.hashCode()
                    )
                    Toast.makeText(this@MpesaPromptActivity, alertMessage, Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@MpesaPromptActivity, "Saved: $category", Toast.LENGTH_SHORT).show()
                }

                finish()
            }
        }
    }

    private fun updateBadgeForExpense(provider: String) {
        typeBadge.text = "MONEY OUT ($provider / Bill)"
        typeBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#EF5350"))
    }

    private fun extractTransactionCode(sms: String): String {
        val mpesaMatch = Regex("""^([A-Z0-9]{10})\s+Confirmed""", RegexOption.IGNORE_CASE).find(sms.trim())
        if (mpesaMatch != null) return mpesaMatch.groupValues[1].uppercase()

        val refMatch = Regex("""(?:Ref|Reference|Txn)[:\s]+([A-Z0-9]+)""", RegexOption.IGNORE_CASE).find(sms)
        if (refMatch != null) return refMatch.groupValues[1].uppercase()

        return ""
    }

    private fun extractAmount(sms: String): Double {
        val regex = Regex("""(?:Ksh|KES)\.?\s*([\d,]+\.?\d*)""", RegexOption.IGNORE_CASE)
        val match = regex.find(sms)
        return match?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
    }

    private fun extractFee(sms: String): Double {
        val costRegex = Regex("""(?:Transaction cost|Fee)[:,\s]*(?:Ksh|KES)\.?\s*([\d,]+\.?\d*)""", RegexOption.IGNORE_CASE)
        val match = costRegex.find(sms)
        return match?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
    }

    private fun extractParty(sms: String, isIncome: Boolean, isWithdrawal: Boolean): String {
        return when {
            isIncome -> {
                val match = Regex("""(?:from|Ref:)\s+([A-Z0-9\s]+?)(?:\s+\d{10}|\s+on|\.)""", RegexOption.IGNORE_CASE).find(sms)
                match?.groupValues?.get(1)?.trim()?.let { "From: $it" } ?: ""
            }
            isWithdrawal -> {
                val match = Regex("""from\s+\d+\s*-\s*([A-Z0-9\s]+?)\s*(?:New|\.)""", RegexOption.IGNORE_CASE).find(sms)
                match?.groupValues?.get(1)?.trim()?.let { "Agent: $it" } ?: ""
            }
            else -> {
                val match = Regex("""(?:sent to|paid to|at)\s+([A-Z0-9\s]+?)(?:\s+on|\s+\d{10}|\s+for|\.)""", RegexOption.IGNORE_CASE).find(sms)
                match?.groupValues?.get(1)?.trim()?.let { "To: $it" } ?: ""
            }
        }
    }

    private fun extractDateTime(sms: String): Pair<String, String> {
        var date = ""
        var time = ""

        val dtMatch = Regex("""on\s+(\d{1,2}[/-]\d{1,2}[/-]\d{2,4})(?:\s+at\s+|\s+)(\d{1,2}:\d{2}(?:\s*[APap][Mm])?)""", RegexOption.IGNORE_CASE).find(sms)
        if (dtMatch != null) {
            date = dtMatch.groupValues[1]
            time = dtMatch.groupValues[2]
        } else {
            val dateOnly = Regex("""(\d{1,2}[/-]\d{1,2}[/-]\d{2,4})""").find(sms)
            if (dateOnly != null) date = dateOnly.groupValues[1]
        }

        return Pair(date, time)
    }

    private fun classify(
        description: String,
        isIncome: Boolean,
        isWithdrawal: Boolean,
        isDeposit: Boolean,
        isSelfTransfer: Boolean
    ): String {
        if (isSelfTransfer) return "Bank Transfer (Self)"
        if (isDeposit) return "Deposit / Wallet Top-Up"

        val text = description.lowercase()
        return when {
            isIncome -> {
                when {
                    text.contains("salary") || text.contains("wages") -> "Salary & Wages"
                    text.contains("client") || text.contains("business") || text.contains("sale") -> "Business Income"
                    text.contains("gift") || text.contains("friend") || text.contains("mum") || text.contains("dad") -> "Family & Gifts"
                    else -> "Other Income"
                }
            }
            else -> {
                when {
                    text.contains("tithe") || text.contains("offering") || text.contains("church") || text.contains("sadaka") || text.contains("charity") -> "Tithe & Giving"
                    text.contains("saving") || text.contains("mshwari") || text.contains("sacco") || text.contains("mmf") || text.contains("ziidi") || text.contains("chama") -> "Savings & Emergency"
                    text.contains("kplc") || text.contains("token") || text.contains("water") || text.contains("wifi") || text.contains("zuku") || text.contains("safaricom") || text.contains("airtime") || text.contains("bundles") -> "Utilities & Bills"
                    text.contains("naivas") || text.contains("quickmart") || text.contains("food") || text.contains("lunch") || text.contains("supper") || text.contains("mboga") || text.contains("chandarana") || text.contains("carrefour") || text.contains("gas") -> "Food & Groceries"
                    text.contains("matatu") || text.contains("fare") || text.contains("uber") || text.contains("bolt") || text.contains("fuel") || text.contains("stage") || text.contains("boda") || text.contains("commute") -> "Transport"
                    text.contains("rent") || text.contains("house") -> "Rent & Housing"
                    text.contains("cement") || text.contains("hardware") || text.contains("timber") || text.contains("construction") || text.contains("materials") -> "Building & Hardware"
                    text.contains("hospital") || text.contains("chemist") || text.contains("medicine") || text.contains("haircut") || text.contains("kinyozi") -> "Health"
                    text.contains("fee") || text.contains("school") || text.contains("helb") -> "Education & Fees"
                    isWithdrawal -> "Cash In Hand"
                    else -> "General Expense"
                }
            }
        }
    }

    private fun formatMoney(amount: Double): String {
        return String.format(Locale.US, "%,.2f", amount)
    }
}