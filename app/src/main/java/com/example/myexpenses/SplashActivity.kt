package com.example.myexpenses

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_splash)

        Handler(Looper.getMainLooper()).postDelayed({
            val prefs = getSharedPreferences("UserPrefs", MODE_PRIVATE)
            val isLoggedIn = prefs.getBoolean("is_logged_in", false)
            val currentUser = prefs.getString("current_logged_in_user", null)

            val target = if (isLoggedIn && !currentUser.isNullOrEmpty()) {
                Home::class.java
            } else {
                MainActivity::class.java
            }

            startActivity(Intent(this, target))
            finish()
        }, 1200) // 1.2 second clean splash screen like Pretium
    }
}