package com.example.largatricycle

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.largatricycle.models.UserData
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

class SignUpActivity : AppCompatActivity() {
    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_up)

        auth = FirebaseAuth.getInstance()

        findViewById<Button>(R.id.btnRegister).setOnClickListener {
            val username = findViewById<TextInputEditText>(R.id.etUsername).text.toString()
            val email = findViewById<TextInputEditText>(R.id.etEmail).text.toString()
            val password = findViewById<TextInputEditText>(R.id.etPassword).text.toString()

            if (email.isEmpty() || password.isEmpty() || username.isEmpty()) {
                Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // MOCK REGISTRATION: Always succeed for UI testing
            Toast.makeText(this, "Mock Registration Successful!", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, RoleSelectionActivity::class.java))
            finish()

            /* Real Firebase Logic (Commented out for testing)
            auth.createUserWithEmailAndPassword(email, password)...
            */
        }
    }
}