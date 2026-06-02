package com.example.largatricycle

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.example.largatricycle.models.PassengerPing
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

class PassengerMapActivity : AppCompatActivity() {
    private lateinit var map: MapView
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var bottomSheetBehavior: BottomSheetBehavior<View>
    private lateinit var locationCallback: LocationCallback
    private var currentMarker: Marker? = null
    private var passengerCount = 1
    private var lastLocation: Location? = null
    private var hasPinged = false
    private var pingListener: ValueEventListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Osmdroid config
        Configuration.getInstance().load(this, getSharedPreferences("osmdroid", android.content.Context.MODE_PRIVATE))
        Configuration.getInstance().userAgentValue = packageName

        setContentView(R.layout.activity_passenger_map)

        // Initialize BottomSheet (hidden by default, shown when driver accepts)
        val bottomSheet = findViewById<View>(R.id.bottomSheet)
        bottomSheetBehavior = BottomSheetBehavior.from(bottomSheet)
        bottomSheetBehavior.peekHeight = 0
        bottomSheetBehavior.state = BottomSheetBehavior.STATE_HIDDEN

        map = findViewById(R.id.mapView)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        val mapController = map.controller
        mapController.setZoom(18.0)
        
        // Default to Tubungan, Iloilo
        val startPoint = GeoPoint(10.7951, 122.3164)
        mapController.setCenter(startPoint)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        // Sign in anonymously so each device gets a unique UID
        signInAnonymously()

        setupUI()
        setupLocationUpdates()
        requestPermissions()
    }

    private fun signInAnonymously() {
        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser == null) {
            auth.signInAnonymously()
                .addOnSuccessListener {
                    android.util.Log.d("PassengerMap", "Signed in as: ${auth.currentUser?.uid}")
                }
                .addOnFailureListener { e ->
                    android.util.Log.e("PassengerMap", "Anonymous sign-in failed", e)
                    Toast.makeText(this, "Sign-in failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun setupUI() {
        val txtCount = findViewById<TextView>(R.id.txtPassengerCount)
        val btnPing = findViewById<Button>(R.id.btnPing)

        findViewById<Button>(R.id.idIncrement).setOnClickListener {
            if (!hasPinged) {
                passengerCount++
                txtCount.text = passengerCount.toString()
            }
        }
        findViewById<Button>(R.id.idDecrement).setOnClickListener {
            if (!hasPinged && passengerCount > 1) {
                passengerCount--
                txtCount.text = passengerCount.toString()
            }
        }

        btnPing.setOnClickListener {
            if (hasPinged) {
                cancelPing()
            } else {
                pingLocation()
            }
        }
        
        findViewById<Button>(R.id.btnBack).setOnClickListener {
            if (hasPinged) cancelPing()
            startActivity(android.content.Intent(this, RoleSelectionActivity::class.java))
            finish()
        }
    }

    private fun setupLocationUpdates() {
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                val location = locationResult.lastLocation ?: return
                lastLocation = location
                
                val userPoint = GeoPoint(location.latitude, location.longitude)
                
                if (currentMarker == null) {
                    // Center the map only on the first location fix
                    map.controller.setCenter(userPoint)
                    currentMarker = Marker(map).apply {
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        title = "You are here"
                        map.overlays.add(this)
                    }
                }
                currentMarker?.position = userPoint
                map.invalidate()
            }
        }
    }

    private fun requestPermissions() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
        } else {
            startLocationUpdates()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates()
        }
    }

    private fun startLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.requestLocationUpdates(
                LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000).build(),
                locationCallback,
                Looper.getMainLooper()
            )
        }
    }

    private fun pingLocation() {
        val loc = lastLocation
        if (loc == null) {
            Toast.makeText(this, "Waiting for GPS location...", Toast.LENGTH_SHORT).show()
            return
        }
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: "dummy_uid"
        val ping = PassengerPing(uid, loc.latitude, loc.longitude, passengerCount, "waiting")
        
        try {
            FirebaseDatabase.getInstance().getReference("active_pings")
                .child(uid)
                .setValue(ping)
                .addOnSuccessListener {
                    hasPinged = true
                    updateUIForPingState()
                    listenForPingUpdates(uid)
                    Toast.makeText(this, "Location Pinged! Waiting for a driver...", Toast.LENGTH_SHORT).show()
                }
        } catch (e: Exception) {
            // Simulate for offline testing
            hasPinged = true
            updateUIForPingState()
            Toast.makeText(this, "Ping simulated (Firebase not connected)", Toast.LENGTH_SHORT).show()
        }
    }

    private fun cancelPing() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: "dummy_uid"
        try {
            FirebaseDatabase.getInstance().getReference("active_pings")
                .child(uid)
                .removeValue()
        } catch (e: Exception) {}

        // Remove listener
        pingListener?.let {
            FirebaseDatabase.getInstance().getReference("active_pings").child(uid).removeEventListener(it)
        }
        pingListener = null

        hasPinged = false
        updateUIForPingState()
        
        // Reset bottom sheet
        bottomSheetBehavior.state = BottomSheetBehavior.STATE_HIDDEN

        // Reset marker title
        currentMarker?.title = "You are here"
        map.invalidate()

        Toast.makeText(this, "Ping cancelled", Toast.LENGTH_SHORT).show()
    }

    private fun updateUIForPingState() {
        val btnPing = findViewById<Button>(R.id.btnPing)
        val statusCard = findViewById<MaterialCardView>(R.id.statusCard)
        val txtStatus = findViewById<TextView>(R.id.txtStatus)

        if (hasPinged) {
            btnPing.text = "CANCEL PING"
            btnPing.backgroundTintList = android.content.res.ColorStateList.valueOf(
                resources.getColor(android.R.color.holo_red_dark, theme)
            )
            statusCard.visibility = View.VISIBLE
            txtStatus.text = "⏳ Waiting for driver..."
        } else {
            btnPing.text = "PING YOUR LOCATION"
            btnPing.backgroundTintList = android.content.res.ColorStateList.valueOf(
                resources.getColor(R.color.larga_blue, theme)
            )
            statusCard.visibility = View.GONE
        }
    }

    private fun listenForPingUpdates(uid: String) {
        pingListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val ping = snapshot.getValue(PassengerPing::class.java) ?: return
                
                when (ping.status) {
                    "accepted" -> {
                        // Driver accepted! Show driver info
                        showDriverAccepted(ping)
                    }
                    "onboard" -> {
                        val txtStatus = findViewById<TextView>(R.id.txtStatus)
                        txtStatus.text = "🚗 You are onboard!"
                    }
                    "completed" -> {
                        val txtStatus = findViewById<TextView>(R.id.txtStatus)
                        txtStatus.text = "✅ Trip completed!"
                        hasPinged = false
                        updateUIForPingState()
                    }
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        }

        FirebaseDatabase.getInstance().getReference("active_pings")
            .child(uid)
            .addValueEventListener(pingListener!!)
    }

    private fun showDriverAccepted(ping: PassengerPing) {
        // Update status banner
        val statusCard = findViewById<MaterialCardView>(R.id.statusCard)
        val txtStatus = findViewById<TextView>(R.id.txtStatus)
        statusCard.visibility = View.VISIBLE
        txtStatus.text = "✅ Driver accepted your request!"

        // Update bottom sheet with driver info
        findViewById<TextView>(R.id.txtBottomSheetTitle).text = "Driver Found!"
        findViewById<TextView>(R.id.txtDriverName).text = "Driver: ${ping.driverName.ifEmpty { "Unknown" }}"
        findViewById<TextView>(R.id.txtVehicleType).text = "Vehicle: ${ping.driverVehicle.ifEmpty { "Tricycle" }}"
        findViewById<TextView>(R.id.txtSeats).text = "Your party: ${ping.passengerCount} passenger(s)"

        // Show the bottom sheet
        bottomSheetBehavior.peekHeight = 280
        bottomSheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED

        // Update marker
        currentMarker?.title = "Driver is coming!"
        map.invalidate()
    }

    override fun onResume() {
        super.onResume()
        map.onResume()
        startLocationUpdates()
    }

    override fun onPause() {
        super.onPause()
        map.onPause()
        if (::fusedLocationClient.isInitialized && ::locationCallback.isInitialized) {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Clean up Firebase listener
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: "dummy_uid"
        pingListener?.let {
            FirebaseDatabase.getInstance().getReference("active_pings").child(uid).removeEventListener(it)
        }
    }
}