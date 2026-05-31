package com.example.largatricycle

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

class RoleSelectionActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_role_selection)

        // Using Button IDs from the XML layout
        findViewById<android.widget.Button>(R.id.cardPassenger).setOnClickListener {
            saveRoleAndStart("passenger", PassengerMapActivity::class.java)
        }

        findViewById<android.widget.Button>(R.id.cardDriver).setOnClickListener {
            saveRoleAndStart("driver", DriverMapActivity::class.java)
        }
    }

    private fun saveRoleAndStart(role: String, activityClass: Class<*>) {
        // MOCK ROLE SAVE: Proceed directly to Map for UI testing
        Toast.makeText(this, "Role selected: $role", Toast.LENGTH_SHORT).show()
        startActivity(Intent(this, activityClass))
        finish()

        /* Real Firebase Logic (Commented out for testing)
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return...
        */
    }
}