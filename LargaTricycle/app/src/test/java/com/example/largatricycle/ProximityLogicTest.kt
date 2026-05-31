package com.example.largatricycle

import android.location.Location
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Note: This test requires Robolectric because it uses android.location.Location
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ProximityLogicTest {

    @Test
    fun testDistanceCalculation() {
        val loc1 = Location("").apply {
            latitude = 10.7951
            longitude = 122.3164
        }
        
        val loc2 = Location("").apply {
            latitude = 10.7951
            longitude = 122.3164
        }
        
        val distance = loc1.distanceTo(loc2)
        assertEquals(0f, distance, 0.1f)
    }

    @Test
    fun testProximityTrigger() {
        // Driver at point A
        val driverLoc = Location("").apply {
            latitude = 10.7951
            longitude = 122.3164
        }
        
        // Passenger at point A (0m distance)
        val passengerLoc = Location("").apply {
            latitude = 10.7951
            longitude = 122.3164
        }
        
        val distance = driverLoc.distanceTo(passengerLoc)
        val isWithin3m = distance <= 3.0
        
        assertEquals(true, isWithin3m)
    }
}