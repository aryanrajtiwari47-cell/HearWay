package com.quantamspark.hearway.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HaversineEngineTest {

    @Test
    fun testExactDistanceBetweenChandigarhAndKharar() {
        // Chandigarh ISBT Sector 17 to Kharar Bus Stand along NH-5 corridor (~12.5 km)
        val chdLat = 30.7398
        val chdLon = 76.7827
        val khararLat = 30.7455
        val khararLon = 76.6465

        val distanceMeters = HaversineEngine.calculateDistanceMeters(chdLat, chdLon, khararLat, khararLon)

        // Great-circle distance is ~13,000 meters (+/- 500m)
        assertTrue("Distance should be approximately 13km", distanceMeters in 12500.0..13500.0)
    }

    @Test
    fun testZeroDistanceForIdenticalCoordinates() {
        val lat = 30.6731
        val lon = 76.8124
        val distance = HaversineEngine.calculateDistanceMeters(lat, lon, lat, lon)
        assertEquals(0.0, distance, 0.001)
    }

    @Test
    fun testCardinalBearingCalculation() {
        // Due North: same lon, higher lat
        val bearingNorth = HaversineEngine.calculateBearing(30.0, 76.0, 31.0, 76.0)
        assertEquals(0.0f, bearingNorth, 1.0f)

        // Due East: same lat, higher lon
        val bearingEast = HaversineEngine.calculateBearing(30.0, 76.0, 30.0, 77.0)
        assertEquals(90.0f, bearingEast, 1.5f)
    }

    @Test
    fun testNullIslandAndCoordinateValidation() {
        // Null Island (0, 0)
        assertFalse("Null Island (0,0) must be rejected", HaversineEngine.isValidCoordinate(0.0, 0.0))
        assertFalse("Near Null Island (<0.001) must be rejected", HaversineEngine.isValidCoordinate(0.0001, 0.0002))

        // Out-of-bounds coordinates
        assertFalse("Latitude > 90 must be rejected", HaversineEngine.isValidCoordinate(95.0, 76.8))
        assertFalse("Longitude > 180 must be rejected", HaversineEngine.isValidCoordinate(30.7, 185.0))

        // Valid NH-5 coordinates
        assertTrue("Valid Chandigarh coordinate must pass", HaversineEngine.isValidCoordinate(30.6731, 76.8124))
    }
}
