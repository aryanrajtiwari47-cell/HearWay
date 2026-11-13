package com.quantamspark.hearway.core.sensors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DrivingBehaviorAnalyzerTest {

    private lateinit var analyzer: DrivingBehaviorAnalyzer

    @Before
    fun setUp() {
        analyzer = DrivingBehaviorAnalyzer()
    }

    @Test
    fun testNormalHighwayFlow() {
        val t0 = 1000L
        analyzer.evaluateKinematics(currentSpeedKmh = 70f, yawRateDegPerSec = 2f, nowMillis = t0)

        val t1 = t0 + 1000L // 1s later
        val result = analyzer.evaluateKinematics(currentSpeedKmh = 70f, yawRateDegPerSec = 3f, nowMillis = t1)

        assertEquals(ClassifiedVehicleBehavior.NORMAL, result.classification)
        assertFalse(result.shouldBroadcastV2vBeacon)
    }

    @Test
    fun testEmergencyGhostBrakingDetection() {
        val t0 = 1000L
        analyzer.evaluateKinematics(currentSpeedKmh = 80f, yawRateDegPerSec = 0f, nowMillis = t0)

        // Sudden drop from 80 km/h (22.2 m/s) to 30 km/h (8.3 m/s) in 1.0s
        // Deceleration = (8.3 - 22.2) / 1.0 = -13.9 m/s^2 (well below -4.5 m/s^2 threshold)
        val t1 = t0 + 1000L
        val result = analyzer.evaluateKinematics(currentSpeedKmh = 30f, yawRateDegPerSec = 0f, nowMillis = t1)

        assertEquals(ClassifiedVehicleBehavior.GHOST_BRAKING_EVENT, result.classification)
        assertTrue("Deceleration must be strongly negative", result.decelerationMps2 <= -4.5f)
    }

    @Test
    fun testRecklessHighSpeedLaneCut() {
        val t0 = 1000L
        analyzer.evaluateKinematics(currentSpeedKmh = 125f, yawRateDegPerSec = 5f, nowMillis = t0)

        // Cruising at 125 km/h (> 110 km/h) with a sharp 25°/s yaw cut
        val t1 = t0 + 500L
        val result = analyzer.evaluateKinematics(currentSpeedKmh = 125f, yawRateDegPerSec = 25f, nowMillis = t1)

        assertEquals(ClassifiedVehicleBehavior.RECKLESS_HIGH_SPEED, result.classification)
        assertTrue("Reckless high-speed driving must trigger V2V broadcast", result.shouldBroadcastV2vBeacon)
    }
}
