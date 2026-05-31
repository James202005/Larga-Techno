package com.example.largatricycle

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.preference.PreferenceManager
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        Configuration.getInstance().load(this, PreferenceManager.getDefaultSharedPreferences(this))
        Configuration.getInstance().userAgentValue = packageName

        setContentView(R.layout.activity_driver_map)

        map = findViewById(R.id.mapView)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.controller.setZoom(18.0)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        database = FirebaseDatabase.getInstance().reference

        setupLocationUpdates()
        listenForPings()
        requestPermissions()
    }

    private fun setupLocationUpdates() {
        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000)
            .setMinUpdateIntervalMillis(2000)
            .build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                val location = locationResult.lastLocation ?: return
                updateDriverLocation(location)
                checkProximityToPings(location)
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
        
        map.controller.setCenter(GeoPoint(location.latitude, location.longitude))
    }

    private fun listenForPings() {
        database.child("active_pings").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                var totalWaiters = 0
                activePings.clear()
                snapshot.children.forEach { child ->
                    val ping = child.getValue(PassengerPing::class.java)
                    val id = child.key
                    if (ping != null && id != null && ping.status != "completed") {
                        activePings[id] = ping
                        if (ping.status == "waiting") totalWaiters += ping.passengerCount
                        updatePingMarker(id, ping)
                    }
                }
                findViewById<TextView>(R.id.txtPassengerEstimate).text = "Est. No. of passengers: $totalWaiters"
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun updatePingMarker(id: String, ping: PassengerPing) {
        val existingMarker = pingMarkers[id] ?: Marker(map).also {
            it.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            map.overlays.add(it)
            pingMarkers[id] = it
        }
        existingMarker.position = GeoPoint(ping.lat, ping.lon)
        existingMarker.title = "Passengers: ${ping.passengerCount} (${ping.status})"
        map.invalidate()
    }

    private fun checkProximityToPings(driverLoc: Location) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        
        // Fetch current driver data to get seat count
        database.child("drivers").child(uid).get().addOnSuccessListener { snapshot ->
            val driver = snapshot.getValue(DriverData::class.java) ?: return@addOnSuccessListener
            
            activePings.forEach { (pingId, ping) ->
                val pingLoc = Location("").apply {
                    latitude = ping.lat
                    longitude = ping.lon
                }
                val distance = driverLoc.distanceTo(pingLoc)

                if (distance <= 3.0 && ping.status == "waiting") {
                    // AUTO ONBOARD
                    updatePingStatus(pingId, "onboard")
                    updateSeatCount(uid, driver.activeSeats + ping.passengerCount)
                } else if (distance > 5.0 && ping.status == "onboard") {
                    // AUTO COMPLETED
                    updatePingStatus(pingId, "completed")
                    updateSeatCount(uid, driver.activeSeats - ping.passengerCount)
                }
            }
        }
    }

    private fun updatePingStatus(pingId: String, status: String) {
        database.child("active_pings").child(pingId).child("status").setValue(status)
    }

    private fun updateSeatCount(driverId: String, count: Int) {
        val newCount = if (count < 0) 0 else count
        database.child("drivers").child(driverId).child("activeSeats").setValue(newCount)
        findViewById<TextView>(R.id.txtCurrentSeats).text = "Active Seats: $newCount"
    }

    private fun requestPermissions() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
        } else {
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
    }

    override fun onPause() {
        super.onPause()
        map.onPause()
    }
}