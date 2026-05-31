package com.example.largatricycle

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Redirect to WelcomeActivity
        startActivity(Intent(this, WelcomeActivity::class.java))
        finish()
    }
}