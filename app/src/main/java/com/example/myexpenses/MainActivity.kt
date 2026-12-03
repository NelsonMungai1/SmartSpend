package com.example.myexpenses

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    lateinit var usernameInput: EditText
    lateinit var PasswordInput: EditText
    lateinit var loginBtn: Button
    lateinit var registertext: TextView
    lateinit var forgotPasswordText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Check if user is already logged in (Persistent Session)
        val sharedPreferences = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        val isLoggedIn = sharedPreferences.getBoolean("is_logged_in", false)
        val currentUserKey = sharedPreferences.getString("current_logged_in_user", null)

        if (isLoggedIn && !currentUserKey.isNullOrEmpty()) {
            val intent = Intent(this, Home::class.java)
            startActivity(intent)
            finish()
            return
        }

        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        usernameInput = findViewById(R.id.username_input)
        PasswordInput = findViewById(R.id.Password_input)
        loginBtn = findViewById(R.id.login_button)
        registertext = findViewById(R.id.register_text)
        forgotPasswordText = findViewById(R.id.forgot_password_text)

        loginBtn.setOnClickListener {
            val inputIdentifier = usernameInput.text.toString().trim()
            val password = PasswordInput.text.toString().trim()

            if (inputIdentifier.isEmpty()) {
                usernameInput.error = "Username or Email is required"
                usernameInput.requestFocus()
                return@setOnClickListener
            }
            if (password.isEmpty()) {
                PasswordInput.error = "Password is required"
                PasswordInput.requestFocus()
                return@setOnClickListener
            }

            // Multi-user lookup: Determine user key from username or email
            val lowerIdentifier = inputIdentifier.lowercase()
            val userKey = if (sharedPreferences.contains("user_${lowerIdentifier}_password")) {
                lowerIdentifier
            } else {
                sharedPreferences.getString("email_to_user_${lowerIdentifier}", null)
            }

            if (userKey == null) {
                usernameInput.error = "No account found with this username or email"
                usernameInput.requestFocus()
                return@setOnClickListener
            }

            val savedPassword = sharedPreferences.getString("user_${userKey}_password", null)
            val displayName = sharedPreferences.getString("user_${userKey}_username", userKey)

            if (password != savedPassword) {
                PasswordInput.error = "Incorrect password"
                PasswordInput.requestFocus()
                return@setOnClickListener
            }

            // Successful login: Save persistent active session
            sharedPreferences.edit()
                .putBoolean("is_logged_in", true)
                .putString("current_logged_in_user", userKey)
                .apply()

            Toast.makeText(this, "Welcome back, $displayName!", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, Home::class.java)
            startActivity(intent)
            finish()
        }

        forgotPasswordText.setOnClickListener {
            val intent = Intent(this, ForgotPasswordActivity::class.java)
            startActivity(intent)
        }

        registertext.setOnClickListener {
            val intent = Intent(this, Registration_Activity::class.java)
            startActivity(intent)
        }
    }
}