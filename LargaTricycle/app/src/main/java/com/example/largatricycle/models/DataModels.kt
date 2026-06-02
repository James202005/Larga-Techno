package com.example.largatricycle.models

import com.google.firebase.database.IgnoreExtraProperties

@IgnoreExtraProperties
data class UserData(
    val uid: String = "",
    val username: String = "",
    val email: String = "",
    val role: String = "" // "passenger" or "driver"
)

@IgnoreExtraProperties
data class DriverData(
    val uid: String = "",
    val name: String = "",
    val type: String = "Tricycle", // "Tricycle" or "Habal-Habal"
    val destination: String = "BILTAP LOOP",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val activeSeats: Int = 0,
    val totalSeats: Int = 4
)

@IgnoreExtraProperties
data class PassengerPing(
    val uid: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val passengerCount: Int = 1,
    val status: String = "waiting", // "waiting", "accepted", "onboard", "completed"
    val driverId: String = "",
    val driverName: String = "",
    val driverVehicle: String = ""
)