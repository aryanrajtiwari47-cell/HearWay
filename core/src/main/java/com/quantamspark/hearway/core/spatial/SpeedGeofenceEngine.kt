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

    data class BoundingBox(
        val minLat: Double,
        val maxLat: Double,
        val minLon: Double,
        val maxLon: Double
    ) {
        fun contains(lat: Double, lon: Double): Boolean {
            return lat in minLat..maxLat && lon in minLon..maxLon
        }
    }

    /**
     * Computes a latitude/longitude spatial bounding box around a GPS fix for cache queries.
     */
    fun computeBoundingBox(lat: Double, lon: Double, radiusMeters: Double): BoundingBox {
        val latDelta = radiusMeters / 111320.0
        val lonDelta = radiusMeters / (111320.0 * kotlin.math.cos(Math.toRadians(lat)))
        return BoundingBox(
            minLat = lat - latDelta,
            maxLat = lat + latDelta,
            minLon = lon - lonDelta,
            maxLon = lon + lonDelta
        )
    }
}
