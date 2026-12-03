package com.example.myexpenses

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class ProfileActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_profile)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.profile_main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(
                systemBars.left + dpToPx(20),
                systemBars.top + dpToPx(12),
                systemBars.right + dpToPx(20),
                systemBars.bottom + dpToPx(16)
            )
            insets
        }

        val prefs = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        val currentUserKey = prefs.getString("current_logged_in_user", "") ?: ""
        val displayName = prefs.getString("user_${currentUserKey}_username", "User") ?: "User"
        val email = prefs.getString("user_${currentUserKey}_email", "No email") ?: "No email"

        val backBtn: TextView = findViewById(R.id.profile_back_btn)
        val avatarText: TextView = findViewById(R.id.profile_avatar_text)
        val nameText: TextView = findViewById(R.id.profile_name_text)
        val emailText: TextView = findViewById(R.id.profile_email_text)
        val alertsSwitch: SwitchCompat = findViewById(R.id.switch_budget_alerts)
        val changePasswordRow: View = findViewById(R.id.profile_change_password_row)
        val logoutBtn: Button = findViewById(R.id.profile_logout_button)

        nameText.text = displayName
        emailText.text = email
        avatarText.text = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "U"

        alertsSwitch.isChecked = prefs.getBoolean("budget_alerts_enabled", true)
        alertsSwitch.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("budget_alerts_enabled", isChecked).apply()
            val msg = if (isChecked) "Budget alerts enabled" else "Budget alerts muted"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        backBtn.setOnClickListener { finish() }

        changePasswordRow.setOnClickListener {
            startActivity(Intent(this, ForgotPasswordActivity::class.java))
        }

        logoutBtn.setOnClickListener {
            prefs.edit()
                .putBoolean("is_logged_in", false)
                .remove("current_logged_in_user")
                .apply()

            Toast.makeText(this, "Logged out successfully", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }
}