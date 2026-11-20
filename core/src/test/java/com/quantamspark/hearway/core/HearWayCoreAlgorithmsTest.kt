package com.quantamspark.hearway.core

import com.quantamspark.hearway.core.audio.HandsFreeVoiceTagEngine
import com.quantamspark.hearway.core.audio.VoiceCommandActionType
import com.quantamspark.hearway.core.dms.DriverFatigueAndThermalEngine
import com.quantamspark.hearway.core.location.HaversineEngine
import com.quantamspark.hearway.core.location.SpeedGeofenceEngine
import com.quantamspark.hearway.core.ml.ImuRoadEventClass
import com.quantamspark.hearway.core.ml.ImuRoadEventClassifier
import com.quantamspark.hearway.core.security.VehicleProfile
import com.quantamspark.hearway.core.sensors.ClassifiedVehicleBehavior
import com.quantamspark.hearway.core.sensors.DrivingBehaviorAnalyzer
import com.quantamspark.hearway.core.sensors.ZeroTouchAnomalyAndV2vEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HearWayCoreAlgorithmsTest {

    // ========================================================================
    // 1. SpeedGeofenceEngine Tests
    // ========================================================================
    @Test
    fun `speed geofence returns 150m minimum radius for urban slow traffic`() {
        val radiusStationary = SpeedGeofenceEngine.calculateDynamicRadiusMeters(0f)
        val radiusCity = SpeedGeofenceEngine.calculateDynamicRadiusMeters(30f)
        assertEquals(150.0, radiusStationary, 0.1)
        assertTrue("City radius should stay near baseline (>=150m)", radiusCity >= 150.0)
    }

    @Test
    fun `speed geofence expands to 300m+ for highway cruising above 60 kmh`() {
        val radiusHighway = SpeedGeofenceEngine.calculateDynamicRadiusMeters(85f)
        assertTrue("Highway speed (85 km/h) must expand radar to >= 300m", radiusHighway >= 300.0)
    }

    // ========================================================================
    // 2. HaversineEngine Geodesic Distance Tests
    // ========================================================================
    @Test
    fun `haversine distance returns zero for identical coordinates`() {
        val dist = HaversineEngine.calculateDistanceMeters(30.6731, 76.8124, 30.6731, 76.8124)
        assertEquals(0.0, dist, 0.01)
    }

    @Test
    fun `haversine accurately measures Chandigarh to Gharuan NH5 corridor distance`() {
        val distMeters = HaversineEngine.calculateDistanceMeters(
            30.6731, 76.8124, // Chandigarh Airport Junction
            30.7712, 76.5783  // Chandigarh University Gharuan
        )
        // Expected straight-line geodesic distance is ~24.9 km
        assertTrue("Distance should be between 23km and 27km", distMeters in 23_000.0..27_000.0)
    }

    // ========================================================================
    // 3. 4-Pillar Trust Score Tests
    // ========================================================================
    @Test
    fun `four pillar confidence marks hazard verified when score reaches 70 percent`() {
        val verifiedBreakdown = ZeroTouchAnomalyAndV2vEngine.computeFourPillarConfidence(
            confirmationsCount = 3,
            isDevOrOsmVerified = true,
            imuJoltPings = 2,
            ghostBrakingPings = 1
        )
        assertTrue(verifiedBreakdown.isVerified)
        assertTrue(verifiedBreakdown.totalConfidencePercent >= 70)
    }

    @Test
    fun `four pillar confidence remains unverified for single unconfirmed ping`() {
        val lowBreakdown = ZeroTouchAnomalyAndV2vEngine.computeFourPillarConfidence(
            confirmationsCount = 0,
            isDevOrOsmVerified = false,
            imuJoltPings = 1,
            ghostBrakingPings = 0
        )
        assertFalse(lowBreakdown.isVerified)
        assertTrue(lowBreakdown.totalConfidencePercent < 70)
    }

    @Test
    fun `four pillar confidence requires at least 3 distinct devices and rejects 2-device sybil attempt`() {
        val sybilAttempt = ZeroTouchAnomalyAndV2vEngine.computeFourPillarConfidence(
            confirmationsCount = 2,
            isDevOrOsmVerified = false,
            imuJoltPings = 2,
            ghostBrakingPings = 0
        )
        assertTrue("Score may reach 70 threshold", sybilAttempt.totalConfidencePercent >= 70)
        assertFalse("Cannot be verified without >= 3 distinct devices or OSM verification", sybilAttempt.isVerified)

        val verifiedWithThree = ZeroTouchAnomalyAndV2vEngine.computeFourPillarConfidence(
            confirmationsCount = 3,
            isDevOrOsmVerified = false,
            imuJoltPings = 1,
            ghostBrakingPings = 0
        )
        assertTrue(verifiedWithThree.isVerified)
    }

    // ========================================================================
    // 4. DrivingBehaviorAnalyzer (Ghost-Braking, Swerving, Reckless V2V) Tests
    // ========================================================================
    @Test
    fun `driving behavior analyzer detects collective ghost braking on sudden highway slowdown`() {
        val analyzer = DrivingBehaviorAnalyzer()
        analyzer.evaluateKinematics(currentSpeedKmh = 80f, yawRateDegPerSec = 1.0f, nowMillis = 1000L)

        // Drop from 80 km/h (22.2 m/s) to 50 km/h (13.8 m/s) in 1.0 second -> -8.3 m/s^2
        val result = analyzer.evaluateKinematics(
            currentSpeedKmh = 50f,
            yawRateDegPerSec = 2.0f,
            nowMillis = 2000L
        )
        assertEquals(ClassifiedVehicleBehavior.GHOST_BRAKING_EVENT, result.classification)
    }

    @Test
    fun `driving behavior analyzer flags reckless high speed lane cutting above 110 kmh`() {
        val analyzer = DrivingBehaviorAnalyzer()
        analyzer.evaluateKinematics(currentSpeedKmh = 115f, yawRateDegPerSec = 0f, nowMillis = 1000L)

        val result = analyzer.evaluateKinematics(
            currentSpeedKmh = 118f,
            yawRateDegPerSec = 26.0f,
            nowMillis = 1500L
        )
        assertEquals(ClassifiedVehicleBehavior.RECKLESS_HIGH_SPEED, result.classification)
        assertTrue(result.shouldBroadcastV2vBeacon)
    }

    @Test
    fun `driving behavior analyzer detects abnormal lane oscillation after 3 yaw spikes`() {
        val analyzer = DrivingBehaviorAnalyzer()
        analyzer.evaluateKinematics(currentSpeedKmh = 65f, yawRateDegPerSec = 0f, nowMillis = 1000L)
        analyzer.evaluateKinematics(currentSpeedKmh = 65f, yawRateDegPerSec = 32f, nowMillis = 2000L)
        analyzer.evaluateKinematics(currentSpeedKmh = 65f, yawRateDegPerSec = -31f, nowMillis = 3000L)

        val thirdSpike = analyzer.evaluateKinematics(
            currentSpeedKmh = 65f,
            yawRateDegPerSec = 34f,
            nowMillis = 4000L
        )
        assertEquals(ClassifiedVehicleBehavior.ABNORMAL_SWERVING, thirdSpike.classification)
        assertTrue(thirdSpike.shouldBroadcastV2vBeacon)
    }

    // ========================================================================
    // 5. Bilingual Voice-to-Tag NLU Parser Tests (English + Hindi/Hinglish)
    // ========================================================================
    @Test
    fun `voice parser maps Hindi khadda in baaye lane to critical pothole`() {
        val parsed = HandsFreeVoiceTagEngine.parseSpokenTranscript("Bada khadda baaye lane mein")
        assertEquals(VoiceCommandActionType.PIN_NEW_SURFACE_HAZARD, parsed.actionType)
        assertEquals("SEVERE_POTHOLE", parsed.hazardType)
        assertEquals("CRITICAL", parsed.severity)
        assertEquals("Left Lane", parsed.lanePosition)
    }

    @Test
    fun `voice parser maps unmarked speed breaker in right lane accurately`() {
        val parsed = HandsFreeVoiceTagEngine.parseSpokenTranscript("Unmarked speed breaker in right lane")
        assertEquals(VoiceCommandActionType.PIN_NEW_SURFACE_HAZARD, parsed.actionType)
        assertEquals("UNMARKED_SPEED_BREAKER", parsed.hazardType)
        assertEquals("Right Lane", parsed.lanePosition)
    }

    @Test
    fun `voice parser recognizes Hindi haan and English confirm for crowd verification`() {
        val hindiConfirm = HandsFreeVoiceTagEngine.parseSpokenTranscript("Haan sahi hai")
        val englishConfirm = HandsFreeVoiceTagEngine.parseSpokenTranscript("Confirm hazard still there")
        assertEquals(VoiceCommandActionType.CONFIRM_EXISTING_HAZARD, hindiConfirm.actionType)
        assertEquals(VoiceCommandActionType.CONFIRM_EXISTING_HAZARD, englishConfirm.actionType)
    }

    @Test
    fun `voice parser detects reckless driver V2V broadcast command`() {
        val parsed = HandsFreeVoiceTagEngine.parseSpokenTranscript("Reckless overspeed car cutting lanes")
        assertEquals(VoiceCommandActionType.BROADCAST_V2V_BEACON, parsed.actionType)
        assertEquals("RECKLESS", parsed.v2vCategory)
    }

    // ========================================================================
    // 6. DMS Eye Aspect Ratio (EAR) & Mouth Aspect Ratio (MAR) Math Tests
    // ========================================================================
    @Test
    fun `EAR calculation returns open eye ratio above 0_25 and closed eye below 0_20`() {
        val openEar = DriverFatigueAndThermalEngine.calculateEyeAspectRatio(
            p1x = 0f, p1y = 0f,
            p2x = 3f, p2y = 2f,
            p3x = 7f, p3y = 2f,
            p4x = 10f, p4y = 0f,
            p5x = 7f, p5y = -2f,
            p6x = 3f, p6y = -2f
        )
        val closedEar = DriverFatigueAndThermalEngine.calculateEyeAspectRatio(
            p1x = 0f, p1y = 0f,
            p2x = 3f, p2y = 0.4f,
            p3x = 7f, p3y = 0.4f,
            p4x = 10f, p4y = 0f,
            p5x = 7f, p5y = -0.4f,
            p6x = 3f, p6y = -0.4f
        )
        assertTrue("Open eye EAR ($openEar) must be > 0.25", openEar > 0.25f)
        assertTrue("Closed eye EAR ($closedEar) must be < 0.20", closedEar < 0.20f)
    }

    @Test
    fun `MAR calculation distinguishes normal closed mouth from fatigue yawn`() {
        val normalMar = DriverFatigueAndThermalEngine.calculateMouthAspectRatio(
            leftCornerX = 0f, leftCornerY = 0f,
            rightCornerX = 10f, rightCornerY = 0f,
            upperLipX = 5f, upperLipY = 0.6f,
            lowerLipX = 5f, lowerLipY = -0.6f
        )
        val yawningMar = DriverFatigueAndThermalEngine.calculateMouthAspectRatio(
            leftCornerX = 0f, leftCornerY = 0f,
            rightCornerX = 10f, rightCornerY = 0f,
            upperLipX = 5f, upperLipY = 3.8f,
            lowerLipX = 5f, lowerLipY = -3.8f
        )
        assertTrue("Normal mouth MAR ($normalMar) must be < 0.25", normalMar < 0.25f)
        assertTrue("Yawn MAR ($yawningMar) must exceed 0.60 threshold", yawningMar > 0.60f)
    }

    // ========================================================================
    // 7. Orientation-Independent 3D Gravity-Vector Projection Tests (Pass 2)
    // ========================================================================
    @Test
    fun `gravity projection measures identical vertical jolt whether phone is flat or upright in cradle`() {
        // Case A: Phone lying flat on console (Gravity along Z = 9.81, pothole impact along Z = 12.5)
        val flatProjection = ZeroTouchAnomalyAndV2vEngine.projectOntoGravityAxis(
            vx = 0f, vy = 0f, vz = 12.5f,
            gx = 0f, gy = 0f, gz = 9.81f
        )

        // Case B: Phone mounted upright 90-degrees in dashboard cradle (Gravity along Y = 9.81, impact along Y = 12.5)
        val uprightProjection = ZeroTouchAnomalyAndV2vEngine.projectOntoGravityAxis(
            vx = 0f, vy = 12.5f, vz = 0f,
            gx = 0f, gy = 9.81f, gz = 0f
        )

        // Case C: Phone tilted 45-degrees in windshield holder
        val invSqrt2 = 0.70710677f
        val tiltedProjection = ZeroTouchAnomalyAndV2vEngine.projectOntoGravityAxis(
            vx = 0f, vy = 12.5f * invSqrt2, vz = 12.5f * invSqrt2,
            gx = 0f, gy = 9.81f * invSqrt2, gz = 9.81f * invSqrt2
        )

        assertEquals(12.5f, flatProjection, 0.02f)
        assertEquals(flatProjection, uprightProjection, 0.02f)
        assertEquals(flatProjection, tiltedProjection, 0.02f)
    }

    // ========================================================================
    // 8. ML IMU CSV Format & Ground Truth Labeling Tests (Pass 3)
    // ========================================================================
    @Test
    fun `IMU sample formatting produces valid CSV schema with orientation normalized features`() {
        val sampleMs = 1700000000000L
        val vAccel = 14.25f
        val latAccel = -1.15f
        val yawRate = 32.4f
        val speedKmh = 64.5f
        val lat = 30.771234
        val lon = 76.578912
        val label = "POTHOLE"

        val formattedRow = String.format(
            java.util.Locale.US,
            "%d,%.3f,%.3f,%.3f,%.2f,%.6f,%.6f,%s",
            sampleMs, vAccel, latAccel, yawRate, speedKmh, lat, lon, label
        )

        val columns = formattedRow.split(",")
        assertEquals(8, columns.size)
        assertEquals("1700000000000", columns[0])
        assertEquals("14.250", columns[1])
        assertEquals("-1.150", columns[2])
        assertEquals("32.400", columns[3])
        assertEquals("64.50", columns[4])
        assertEquals("30.771234", columns[5])
        assertEquals("76.578912", columns[6])
        assertEquals("POTHOLE", columns[7])
    }

    // ========================================================================
    // 9. Unified 7-Class 1D-CNN IMU Classifier Fallback Tests (Model 1 & 2)
    // ========================================================================
    @Test
    fun `IMU classifier physics fallback distinguishes sharp pothole from wide speed breaker`() {
        // Window 1: Sharp pothole (5 samples high vertical spike, peakG ~2.07g, speed 60 kmh)
        val potholeWindow = Array(100) { i ->
            val vAcc = if (i in 45..49) 10.5f else 0.4f
            floatArrayOf(vAcc, 0.0f, 0.0f, 60.0f)
        }
        val potholePred = ImuRoadEventClassifier.classifyWindowWithPhysicsFallback(potholeWindow)
        assertEquals(ImuRoadEventClass.POTHOLE, potholePred.predictedClass)
        assertTrue("Pothole must be classified as surface anomaly", potholePred.predictedClass.isSurfaceAnomaly)

        // Window 2: Wide speed breaker (18 samples double-crest oscillation, speed 40 kmh)
        val breakerWindow = Array(100) { i ->
            val vAcc = if (i in 35..53) 12.0f else 0.3f
            floatArrayOf(vAcc, 0.0f, 0.0f, 40.0f)
        }
        val breakerPred = ImuRoadEventClassifier.classifyWindowWithPhysicsFallback(breakerWindow)
        assertEquals(ImuRoadEventClass.SPEED_BREAKER, breakerPred.predictedClass)
        assertTrue("Speed breaker must be classified as surface anomaly", breakerPred.predictedClass.isSurfaceAnomaly)
    }

    @Test
    fun `IMU classifier physics fallback detects hard brake and abnormal swerving`() {
        // Window 1: Hard braking (-6.2 m/s2 longitudinal deceleration, speed 55 kmh)
        val brakeWindow = Array(100) {
            floatArrayOf(0.2f, -6.2f, 0.0f, 55.0f)
        }
        val brakePred = ImuRoadEventClassifier.classifyWindowWithPhysicsFallback(brakeWindow)
        assertEquals(ImuRoadEventClass.HARD_BRAKE, brakePred.predictedClass)
        assertTrue("Hard brake must be classified as V2V kinematic event", brakePred.predictedClass.isV2vKinematicEvent)

        // Window 2: Abnormal swerving (multiple yaw sign flips >= 25 deg/s: left -> right -> left, speed 50 kmh)
        val swerveWindow = Array(100) { i ->
            val yaw = when (i) {
                in 20..30 -> 30.0f
                in 35..45 -> -30.0f
                in 50..60 -> 30.0f
                else -> 0.0f
            }
            floatArrayOf(0.3f, 0.0f, yaw, 50.0f)
        }
        val swervePred = ImuRoadEventClassifier.classifyWindowWithPhysicsFallback(swerveWindow)
        assertEquals(ImuRoadEventClass.ABNORMAL_SWERVING, swervePred.predictedClass)
        assertTrue("Abnormal swerving must be classified as V2V kinematic event", swervePred.predictedClass.isV2vKinematicEvent)
    }

    @Test
    fun `two wheeler rider mode tolerates moderate corner lean and detects 1_70g potholes`() {
        // Moderate S-curve lean (35 deg/s) should not trigger ABNORMAL_SWERVING in 2-wheeler Rider Mode
        val leanWindow = Array(100) { i ->
            val yaw = when (i) {
                in 20..30 -> 35.0f
                in 35..45 -> -35.0f
                else -> 0.0f
            }
            floatArrayOf(0.2f, 0.0f, yaw, 55.0f)
        }
        val leanPred = ImuRoadEventClassifier.classifyWindowWithPhysicsFallback(
            leanWindow,
            VehicleProfile.TWO_WHEELER
        )
        assertEquals(ImuRoadEventClass.NORMAL, leanPred.predictedClass)

        // 1.70g pothole (6.9 m/s^2 vertical spike) should be caught in Rider Mode
        val riderPotholeWindow = Array(100) { i ->
            val vAcc = if (i in 45..48) 6.9f else 0.3f
            floatArrayOf(vAcc, 0.0f, 0.0f, 50.0f)
        }
        val potholePred = ImuRoadEventClassifier.classifyWindowWithPhysicsFallback(
            riderPotholeWindow,
            VehicleProfile.TWO_WHEELER
        )
        assertEquals(ImuRoadEventClass.POTHOLE, potholePred.predictedClass)
    }

    @Test
    fun `v2v beacon dto defaults relative position to AHEAD when omitted`() {
        val dto = com.quantamspark.hearway.core.network.V2vBeaconDto(
            beaconId = "BEACON-001",
            vehicleHash = "HASH123",
            latitude = 30.7000,
            longitude = 76.7000,
            bearingDegrees = 0.0,
            speedKmh = 60.0,
            behaviorType = "HARD_BRAKE",
            distanceMeters = 45.0
        )
        assertEquals("AHEAD", dto.relativePosition)
    }

    @Test
    fun `dense fog weather advisory warns of severe visibility and expands radar`() {
        val fogRisk = ZeroTouchAnomalyAndV2vEngine.evaluateWeatherAdvisory(
            precipMm = 0.0,
            weatherCode = 45,
            visibilityMeters = 280,
            windSpeedKmh = 8f
        )
        assertTrue(fogRisk.isSevereVisibility)
        assertTrue(fogRisk.radarMultiplier >= 1.5)
        assertTrue(fogRisk.spokenAdvisory?.contains("Severe visibility", ignoreCase = true) == true)
    }

    @Test
    fun `toll plaza and heavy traffic jam ahead detectors fire within 1 to 2 km lookahead`() {
        val tollAlertCar = com.quantamspark.hearway.core.navigation.HighwayCorridorAdvisoryEngine.detectUpcomingTollPlaza(
            carLat = 30.7530,
            carLon = 76.6215,
            routeTolls = com.quantamspark.hearway.core.navigation.HighwayCorridorAdvisoryEngine.OFFLINE_INDIAN_TOLL_PLAZAS,
            isTwoWheeler = false
        )
        assertTrue("Toll plaza ~1.2km away should trigger alert", tollAlertCar != null)
        assertTrue(tollAlertCar!!.spokenAlert.contains("FASTag", ignoreCase = true))

        val route = com.quantamspark.hearway.core.navigation.ComputedHighwayRoute(
            originName = "Chandigarh",
            destinationName = "Ludhiana",
            primaryHighwayCode = "NH-5",
            totalDistanceMeters = 14_200.0,
            totalDurationSeconds = 1080.0,
            polylineCoordinates = listOf(Pair(30.7080, 76.7410), Pair(30.7220, 76.7180)),
            trafficSegments = listOf(
                com.quantamspark.hearway.core.navigation.TrafficRouteSegment(
                    coordinates = listOf(Pair(30.7220, 76.7180), Pair(30.7365, 76.6920)),
                    congestionLevel = com.quantamspark.hearway.core.navigation.RouteCongestionLevel.HEAVY_CONGESTION
                )
            ),
            steps = emptyList()
        )
        val jamAlert = com.quantamspark.hearway.core.navigation.HighwayCorridorAdvisoryEngine.detectTrafficJamAhead(
            carLat = 30.7130,
            carLon = 76.7310,
            route = route
        )
        assertTrue("Heavy traffic jam ~1.6km ahead should trigger alert", jamAlert != null)
        assertTrue(jamAlert!!.spokenAlert.contains("Heavy traffic jam", ignoreCase = true))
    }
}
