package com.example.myexpenses

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity

class Registration_Activity : AppCompatActivity() {
    lateinit var usernameInput: EditText
    lateinit var emailInput: EditText
    lateinit var passwordInput: EditText
    lateinit var confirmPasswordInput: EditText
    lateinit var registerBtn: Button
    lateinit var loginRedirectText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_registration)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        usernameInput = findViewById(R.id.reg_username_input)
        emailInput = findViewById(R.id.reg_email_input)
        passwordInput = findViewById(R.id.reg_password_input)
        confirmPasswordInput = findViewById(R.id.reg_confirm_password_input)
        registerBtn = findViewById(R.id.register_button)
        loginRedirectText = findViewById(R.id.login_redirect_text)

        registerBtn.setOnClickListener {
            val username = usernameInput.text.toString().trim()
            val email = emailInput.text.toString().trim()
            val password = passwordInput.text.toString().trim()
            val confirmPassword = confirmPasswordInput.text.toString().trim()

            // 1. Validate inputs
            if (username.isEmpty()) {
                usernameInput.error = "Username is required"
                usernameInput.requestFocus()
                return@setOnClickListener
            }
            if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                emailInput.error = "Enter a valid email"
                emailInput.requestFocus()
                return@setOnClickListener
            }
            if (password.length < 6) {
                passwordInput.error = "Password must be at least 6 characters"
                passwordInput.requestFocus()
                return@setOnClickListener
            }
            if (password != confirmPassword) {
                confirmPasswordInput.error = "Passwords do not match"
                confirmPasswordInput.requestFocus()
                return@setOnClickListener
            }

            val sharedPreferences = getSharedPreferences("UserPrefs", MODE_PRIVATE)
            val lowerUser = username.lowercase()
            val lowerEmail = email.lowercase()

            // Check if username or email is already registered by someone else
            if (sharedPreferences.contains("user_${lowerUser}_password")) {
                usernameInput.error = "This username is already taken"
                usernameInput.requestFocus()
                return@setOnClickListener
            }
            if (sharedPreferences.contains("email_to_user_${lowerEmail}")) {
                emailInput.error = "An account with this email already exists"
                emailInput.requestFocus()
                return@setOnClickListener
            }

            // 2. Save user-scoped credentials
            val editor = sharedPreferences.edit()
            editor.putString("user_${lowerUser}_username", username)
            editor.putString("user_${lowerUser}_email", email)
            editor.putString("user_${lowerUser}_password", password)
            editor.putString("email_to_user_${lowerEmail}", lowerUser)

            // Add to list of all registered users
            val allUsers = sharedPreferences.getString("all_users_list", "") ?: ""
            val updatedUsers = if (allUsers.isEmpty()) lowerUser else "$allUsers,$lowerUser"
            editor.putString("all_users_list", updatedUsers)

            editor.apply()

            Toast.makeText(this, "Account created successfully! Please login.", Toast.LENGTH_SHORT).show()

            val intent = Intent(this, MainActivity::class.java)
            startActivity(intent)
            finish()
        }

        loginRedirectText.setOnClickListener {
            finish()
        }
    }
}