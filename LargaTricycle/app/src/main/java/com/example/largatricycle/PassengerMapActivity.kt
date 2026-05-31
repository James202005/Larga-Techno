package com.example.largatricycle

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.preference.PreferenceManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.example.largatricycle.models.PassengerPing
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

class PassengerMapActivity : AppCompatActivity() {
    private lateinit var map: MapView
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var bottomSheetBehavior: BottomSheetBehavior<android.view.View>
    private var passengerCount = 1
    private var lastLocation: Location? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Osmdroid config
        Configuration.getInstance().load(this, PreferenceManager.getDefaultSharedPreferences(this))
        Configuration.getInstance().userAgentValue = packageName

        setContentView(R.layout.activity_passenger_map)

        // Initialize BottomSheet
        val bottomSheet = findViewById<android.view.View>(R.id.bottomSheet)
        bottomSheetBehavior = BottomSheetBehavior.from(bottomSheet)
        bottomSheetBehavior.peekHeight = 150 // Set a visible peek height
        bottomSheetBehavior.state = BottomSheetBehavior.STATE_COLLAPSED

        map = findViewById(R.id.mapView)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        val mapController = map.controller
        mapController.setZoom(18.0)
        
        // Default to Tubungan, Iloilo
        val startPoint = GeoPoint(10.7951, 122.3164)
        mapController.setCenter(startPoint)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        setupUI()
        requestPermissions()
    }

    private fun setupUI() {
        val txtCount = findViewById<TextView>(R.id.txtPassengerCount)
        findViewById<Button>(R.id.idIncrement).setOnClickListener {
            passengerCount++
            txtCount.text = passengerCount.toString()
        }
        findViewById<Button>(R.id.idDecrement).setOnClickListener {
            if (passengerCount > 1) {
                passengerCount--
                txtCount.text = passengerCount.toString()
            }
        }

        findViewById<Button>(R.id.btnPing).setOnClickListener {
            pingLocation()
        }
    }

    private fun requestPermissions() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
        } else {
            getCurrentLocation()
        }
    }

    private fun getCurrentLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    lastLocation = location
                    val userPoint = GeoPoint(location.latitude, location.longitude)
                    map.controller.setCenter(userPoint)
                    
                    val marker = Marker(map)
                    marker.position = userPoint
                    marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    marker.title = "You are here"
                    
                    // Show BottomSheet when marker is clicked
                    marker.setOnMarkerClickListener { m, _ ->
                        bottomSheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED
                        true
                    }

                    map.overlays.add(marker)
                    map.invalidate()
                }
            }
        }
    }

    private fun pingLocation() {
        val loc = lastLocation ?: return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: "dummy_uid"
        val ping = PassengerPing(uid, loc.latitude, loc.longitude, passengerCount, "waiting")
        
        try {
            FirebaseDatabase.getInstance().getReference("active_pings")
                .child(uid)
                .setValue(ping)
                .addOnSuccessListener {
                    Toast.makeText(this, "Location Pinged!", Toast.LENGTH_SHORT).show()
                }
        } catch (e: Exception) {
            Toast.makeText(this, "Ping simulated (Firebase not connected)", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        map.onResume()
    }

    override fun onPause() {
        super.onPause()
        map.onPause()
    }
}