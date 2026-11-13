package com.quantamspark.hearway.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedGeofenceEngineTest {

    @Test
    fun testSpeedAdaptiveAlertDistance() {
        // Low speed (< 60 km/h) -> 150m radar radius
        val lowSpeedRadius = SpeedGeofenceEngine.calculateDynamicRadiusMeters(45.0f)
        assertEquals(150.0, lowSpeedRadius, 0.1)
        assertTrue(SpeedGeofenceEngine.shouldTriggerAlert(45.0, 140.0))
        assertFalse(SpeedGeofenceEngine.shouldTriggerAlert(45.0, 160.0))

        // High highway speed (>= 60 km/h) -> 300m radar radius
        val highSpeedRadius = SpeedGeofenceEngine.calculateDynamicRadiusMeters(85.0f)
        assertEquals(300.0, highSpeedRadius, 0.1)
        assertTrue(SpeedGeofenceEngine.shouldTriggerAlert(85.0, 280.0))
        assertFalse(SpeedGeofenceEngine.shouldTriggerAlert(85.0, 320.0))
    }

    @Test
    fun testCriticalBrakingThreshold() {
        // Critical braking distance is <= 60 meters
        assertTrue("55m is within critical braking threshold", SpeedGeofenceEngine.isCritical(55.0))
        assertTrue("60m is on critical braking boundary", SpeedGeofenceEngine.isCritical(60.0))
        assertFalse("75m is outside critical braking threshold", SpeedGeofenceEngine.isCritical(75.0))
    }

    @Test
    fun testBoundingBoxCalculationAndContainment() {
        val centerLat = 30.6731
        val centerLon = 76.8124
        val box = SpeedGeofenceEngine.computeBoundingBox(centerLat, centerLon, radiusMeters = 500.0)

        // Center should always be contained
        assertTrue("Center point must be inside bounding box", box.contains(centerLat, centerLon))

        // Nearby point ~200m away should be contained
        val nearbyLat = centerLat + (200.0 / 111320.0)
        assertTrue("Point 200m away must be inside 500m bounding box", box.contains(nearbyLat, centerLon))

        // Far point ~2000m away should be excluded
        val farLat = centerLat + (2000.0 / 111320.0)
        assertFalse("Point 2000m away must be outside 500m bounding box", box.contains(farLat, centerLon))
    }
}
