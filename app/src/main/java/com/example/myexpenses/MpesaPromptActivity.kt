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

        // 1. Extract Transaction Reference Code
        val txCode = extractTransactionCode(sms)

        // 2. Cross-SMS Deduplication Check for Current User
        if (txCode.isNotEmpty() && isAlreadyLogged(txCode)) {
            Toast.makeText(this, "Linked transfer ($txCode) already recorded!", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // 3. Detect Direction & Paybill Possibilities
        val upperSms = sms.uppercase()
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
        detailsText.text = if (party.isNotEmpty()) "$party  •  $codeLabel$feeLabel" else "$codeLabel$feeLabel"

        saveBtn.setOnClickListener {
            val reason = reasonInput.text.toString().trim()
            if (reason.isEmpty() && !isSelfTransferState) {
                reasonInput.error = "Please enter what this was for!"
                return@setOnClickListener
            }

            val finalReason = if (isSelfTransferState && reason.isEmpty()) "Deposit to My Bank Account" else reason
            val category = classify(finalReason, isIncome, isWithdrawal, isDeposit, isSelfTransferState)

            saveUserTransaction(
                amount = amount,
                fee = fee,
                isIncome = isIncome,
                isWithdrawal = isWithdrawal,
                isDeposit = isDeposit,
                isSelfTransfer = isSelfTransferState,
                category = category,
                reason = finalReason,
                txCode = txCode,
                provider = provider
            )

            Toast.makeText(this, "Saved: $category", Toast.LENGTH_SHORT).show()
            finish()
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

    private fun isAlreadyLogged(code: String): Boolean {
        val prefs = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        val loggedCodes = prefs.getString("data_${currentUserKey}_txCodes", "") ?: ""
        return loggedCodes.contains(code)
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
                    text.contains("kplc") || text.contains("token") || text.contains("water") || text.contains("wifi") || text.contains("zuku") || text.contains("safaricom") -> "Utilities & Bills"
                    text.contains("naivas") || text.contains("quickmart") || text.contains("food") || text.contains("lunch") || text.contains("supper") || text.contains("mboga") || text.contains("chandarana") || text.contains("carrefour") -> "Food & Groceries"
                    text.contains("matatu") || text.contains("fare") || text.contains("uber") || text.contains("bolt") || text.contains("fuel") || text.contains("stage") -> "Transport"
                    text.contains("rent") || text.contains("house") -> "Rent & Housing"
                    text.contains("cement") || text.contains("hardware") || text.contains("timber") || text.contains("construction") || text.contains("materials") -> "Building & Hardware"
                    text.contains("hospital") || text.contains("chemist") || text.contains("medicine") -> "Health"
                    text.contains("fee") || text.contains("school") -> "Education & Fees"
                    isWithdrawal -> "Cash In Hand"
                    else -> "General Expense"
                }
            }
        }
    }

    private fun saveUserTransaction(
        amount: Double,
        fee: Double,
        isIncome: Boolean,
        isWithdrawal: Boolean,
        isDeposit: Boolean,
        isSelfTransfer: Boolean,
        category: String,
        reason: String,
        txCode: String,
        provider: String
    ) {
        val prefs = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        val prefix = "data_${currentUserKey}"

        var totalIncome = prefs.getFloat("${prefix}_income", 0f).toDouble()
        var totalExpense = prefs.getFloat("${prefix}_expense", 0f).toDouble()
        var totalFees = prefs.getFloat("${prefix}_fees", 0f).toDouble()
        var transactionHistory = prefs.getString("${prefix}_history", "") ?: ""
        var loggedCodes = prefs.getString("${prefix}_txCodes", "") ?: ""

        when {
            isSelfTransfer -> {}
            isIncome -> totalIncome += amount
            isDeposit -> {}
            isWithdrawal -> totalExpense += amount
            else -> totalExpense += amount
        }
        totalFees += fee

        if (txCode.isNotEmpty()) {
            loggedCodes = if (loggedCodes.isEmpty()) txCode else "$loggedCodes,$txCode"
        }

        val sign = when {
            isSelfTransfer -> "↔"
            isIncome -> "+"
            else -> "-"
        }
        val feeNote = if (fee > 0.0) " (Fee: Ksh ${formatMoney(fee)})" else ""
        val newEntry = "• [$provider | $category] $reason\n   $sign Ksh ${formatMoney(amount)}$feeNote"
        transactionHistory = if (transactionHistory.isEmpty()) newEntry else "$newEntry\n\n$transactionHistory"

        prefs.edit()
            .putFloat("${prefix}_income", totalIncome.toFloat())
            .putFloat("${prefix}_expense", totalExpense.toFloat())
            .putFloat("${prefix}_fees", totalFees.toFloat())
            .putString("${prefix}_history", transactionHistory)
            .putString("${prefix}_txCodes", loggedCodes)
            .apply()
    }

    private fun formatMoney(amount: Double): String {
        return String.format(Locale.US, "%,.2f", amount)
    }
}