package com.example.largatricycle

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.location.Location
import android.os.Bundle
import android.os.Looper
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.largatricycle.models.DriverData
import com.example.largatricycle.models.PassengerPing
import com.google.android.gms.location.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

class DriverMapActivity : AppCompatActivity() {
    private lateinit var map: MapView
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private lateinit var database: DatabaseReference
    private var driverData: DriverData = DriverData()
    private val activePings = mutableMapOf<String, PassengerPing>()
    private val pingMarkers = mutableMapOf<String, Marker>()
    private var driverMarker: Marker? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        Configuration.getInstance().load(this, getSharedPreferences("osmdroid", android.content.Context.MODE_PRIVATE))
        Configuration.getInstance().userAgentValue = packageName

        setContentView(R.layout.activity_driver_map)

        map = findViewById(R.id.mapView)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.controller.setZoom(18.0)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        database = FirebaseDatabase.getInstance().reference

        // Sign in anonymously so each device gets a unique UID
        signInAnonymously()

        setupLocationUpdates()
        listenForPings()
        requestPermissions()

        findViewById<android.widget.Button>(R.id.btnBack).setOnClickListener {
            startActivity(android.content.Intent(this, RoleSelectionActivity::class.java))
            finish()
        }
    }

    private fun signInAnonymously() {
        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser == null) {
            auth.signInAnonymously()
                .addOnSuccessListener {
                    android.util.Log.d("DriverMap", "Signed in as: ${auth.currentUser?.uid}")
                }
                .addOnFailureListener { e ->
                    android.util.Log.e("DriverMap", "Anonymous sign-in failed", e)
                    android.widget.Toast.makeText(this, "Sign-in failed: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun setupLocationUpdates() {
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                val location = locationResult.lastLocation ?: return
                updateDriverLocation(location)
            }
        }
    }

    private fun updateDriverLocation(location: Location) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: "dummy_driver"
        val updates = mapOf(
            "lat" to location.latitude,
            "lon" to location.longitude
        )
        try {
            database.child("drivers").child(uid).updateChildren(updates)
        } catch (e: Exception) {}
        
        val driverPoint = GeoPoint(location.latitude, location.longitude)
        
        // Show/update driver's own marker
        if (driverMarker == null) {
            map.controller.setCenter(driverPoint)
            driverMarker = Marker(map).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                title = "You (Driver)"
                map.overlays.add(this)
            }
        }
        driverMarker?.position = driverPoint
        map.invalidate()
    }

    private fun listenForPings() {
        database.child("active_pings").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                var totalWaiters = 0
                val currentPingIds = mutableSetOf<String>()
                activePings.clear()

                snapshot.children.forEach { child ->
                    val ping = child.getValue(PassengerPing::class.java)
                    val id = child.key
                    if (ping != null && id != null && ping.status != "completed") {
                        activePings[id] = ping
                        currentPingIds.add(id)
                        if (ping.status == "waiting") totalWaiters += ping.passengerCount
                        updatePingMarker(id, ping)
                    }
                }

                // Remove markers for pings that no longer exist
                val toRemove = pingMarkers.keys - currentPingIds
                toRemove.forEach { id ->
                    pingMarkers[id]?.let { map.overlays.remove(it) }
                    pingMarkers.remove(id)
                }

                findViewById<TextView>(R.id.txtPassengerEstimate).text = "Est. No. of passengers: $totalWaiters"
                map.invalidate()
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun updatePingMarker(id: String, ping: PassengerPing) {
        val driverUid = FirebaseAuth.getInstance().currentUser?.uid ?: "dummy_driver"

        val existingMarker = pingMarkers[id] ?: Marker(map).also {
            it.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            map.overlays.add(it)
            pingMarkers[id] = it
        }
        existingMarker.position = GeoPoint(ping.lat, ping.lon)

        // Update marker appearance based on status
        when (ping.status) {
            "waiting" -> {
                existingMarker.title = "Passenger waiting (${ping.passengerCount} pax)"
                existingMarker.snippet = "Tap to accept"
                // Set click listener to show accept dialog
                existingMarker.setOnMarkerClickListener { _, _ ->
                    showAcceptDialog(id, ping)
                    true
                }
            }
            "accepted" -> {
                if (ping.driverId == driverUid) {
                    existingMarker.title = "Accepted by you (${ping.passengerCount} pax)"
                    existingMarker.snippet = "Passenger notified"
                } else {
                    existingMarker.title = "Accepted by another driver"
                    existingMarker.snippet = "${ping.passengerCount} pax"
                }
                existingMarker.setOnMarkerClickListener { marker, _ ->
                    marker.showInfoWindow()
                    true
                }
            }
            "onboard" -> {
                existingMarker.title = "Onboard (${ping.passengerCount} pax)"
                existingMarker.snippet = null
                existingMarker.setOnMarkerClickListener { marker, _ ->
                    marker.showInfoWindow()
                    true
                }
            }
        }
        map.invalidate()
    }

    private fun showAcceptDialog(pingId: String, ping: PassengerPing) {
        AlertDialog.Builder(this)
            .setTitle("Passenger Request")
            .setMessage("${ping.passengerCount} passenger(s) waiting.\n\nDo you want to accept this passenger?")
            .setPositiveButton("Accept") { _, _ ->
                acceptPassenger(pingId, ping)
            }
            .setNegativeButton("Decline") { dialog, _ ->
                dialog.dismiss()
            }
            .setCancelable(true)
            .show()
    }

    private fun acceptPassenger(pingId: String, ping: PassengerPing) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: "dummy_driver"
        val driverName = FirebaseAuth.getInstance().currentUser?.displayName ?: "Driver"

        val updates = mapOf<String, Any>(
            "status" to "accepted",
            "driverId" to uid,
            "driverName" to driverName,
            "driverVehicle" to "Tricycle"
        )

        try {
            database.child("active_pings").child(pingId).updateChildren(updates)
                .addOnSuccessListener {
                    Toast.makeText(this, "Passenger accepted!", Toast.LENGTH_SHORT).show()
                }
                .addOnFailureListener {
                    Toast.makeText(this, "Failed to accept passenger", Toast.LENGTH_SHORT).show()
                }
        } catch (e: Exception) {
            Toast.makeText(this, "Accept simulated (Firebase not connected)", Toast.LENGTH_SHORT).show()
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
}