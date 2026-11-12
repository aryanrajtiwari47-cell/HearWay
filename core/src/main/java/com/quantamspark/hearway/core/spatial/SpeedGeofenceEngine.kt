package com.quantamspark.hearway.core.spatial

object SpeedGeofenceEngine {
    const val SPEED_THRESHOLD_KMH = 60.0
    const val HIGH_SPEED_ALERT_DISTANCE_METERS = 300.0
    const val LOW_SPEED_ALERT_DISTANCE_METERS = 150.0
    const val CRITICAL_DISTANCE_METERS = 60.0

    /**
     * Determines whether an alert should be triggered based on vehicle speed and hazard distance.
     */
    fun shouldTriggerAlert(speedKmh: Double, distanceMeters: Double): Boolean {
        val alertThreshold = if (speedKmh > SPEED_THRESHOLD_KMH) {
            HIGH_SPEED_ALERT_DISTANCE_METERS
        } else {
            LOW_SPEED_ALERT_DISTANCE_METERS
        }
        return distanceMeters <= alertThreshold && distanceMeters > 5.0
    }

    fun calculateDynamicRadiusMeters(speedKmh: Float): Double {
        return if (speedKmh > SPEED_THRESHOLD_KMH) {
            HIGH_SPEED_ALERT_DISTANCE_METERS
        } else {
            LOW_SPEED_ALERT_DISTANCE_METERS
        }
    }

    fun isCritical(distanceMeters: Double): Boolean = distanceMeters <= CRITICAL_DISTANCE_METERS

    fun isCriticalBrakingDistance(distanceMeters: Double): Boolean = isCritical(distanceMeters)
}
