package com.example.myexpenses

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log

class MpesaSmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            val fullBody = StringBuilder()
            var sender = ""

            for (msg in messages) {
                sender = msg.displayOriginatingAddress ?: ""
                fullBody.append(msg.messageBody)
            }

            val smsText = fullBody.toString()
            Log.i("SmartSpendReceiver", "SMS from: $sender | Body: $smsText")

            val upperSender = sender.uppercase()
            val upperText = smsText.uppercase()

            val isMpesa = upperSender.contains("MPESA") ||
                    upperText.contains("CONFIRMED.") ||
                    upperText.contains("YOU HAVE RECEIVED") ||
                    upperText.contains("WITHDRAW KSH") ||
                    upperText.contains("GIVE KSH")

            val isBank = upperSender.contains("EQUITY") ||
                    upperSender.contains("KCB") ||
                    upperSender.contains("COOP") ||
                    upperSender.contains("NCBA") ||
                    upperSender.contains("STANBIC") ||
                    upperSender.contains("ABSA") ||
                    upperSender.contains("DTB") ||
                    upperSender.contains("FAMILY") ||
                    upperSender.contains("STANCHART") ||
                    (upperText.contains("DEBITED") || upperText.contains("CREDITED") &&
                            (upperText.contains("KES") || upperText.contains("KSH")))

            if (isMpesa || isBank) {
                val provider = when {
                    upperSender.contains("EQUITY") -> "EQUITY BANK"
                    upperSender.contains("KCB") -> "KCB BANK"
                    upperSender.contains("COOP") -> "CO-OP BANK"
                    upperSender.contains("NCBA") -> "NCBA BANK"
                    upperSender.contains("STANBIC") -> "STANBIC BANK"
                    upperSender.contains("ABSA") -> "ABSA BANK"
                    isMpesa -> "M-PESA"
                    else -> "BANK"
                }

                // Check if user is currently logged in
                val prefs = context.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
                val isLoggedIn = prefs.getBoolean("is_logged_in", false)

                if (isLoggedIn) {
                    Log.i("SmartSpendReceiver", "User is logged in! Launching floating prompt for $provider...")

                    val promptIntent = Intent(context, MpesaPromptActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra("NEW_MPESA_SMS", smsText)
                        putExtra("TRANSACTION_PROVIDER", provider)
                    }
                    context.startActivity(promptIntent)
                } else {
                    Log.i("SmartSpendReceiver", "User is logged out. Queuing transaction for next login...")

                    // Queue the SMS in pending list with delimiter "###---###"
                    val currentQueue = prefs.getString("pending_sms_queue", "") ?: ""
                    val item = "$provider:::$smsText"
                    val newQueue = if (currentQueue.isEmpty()) item else "$currentQueue###---###$item"

                    prefs.edit()
                        .putString("pending_sms_queue", newQueue)
                        .apply()
                }
            }
        }
    }
}