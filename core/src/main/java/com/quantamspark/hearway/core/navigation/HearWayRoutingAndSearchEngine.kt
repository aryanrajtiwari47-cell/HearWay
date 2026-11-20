package com.quantamspark.hearway.core.navigation

import com.quantamspark.hearway.core.spatial.HaversineEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class PlaceSearchResult(
    val title: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val highwayTag: String = "NH-5"
)

data class TurnManeuverStep(
    val instructionText: String,
    val roadName: String,
    val maneuverType: String,
    val maneuverModifier: String,
    val distanceMeters: Double,
    val locationLat: Double,
    val locationLon: Double
)

data class TrafficRouteSegment(
    val coordinates: List<Pair<Double, Double>>,
    val congestionLevel: RouteCongestionLevel
)

data class ComputedHighwayRoute(
    val originName: String,
    val destinationName: String,
    val primaryHighwayCode: String,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Double,
    val polylineCoordinates: List<Pair<Double, Double>>,
    val trafficSegments: List<TrafficRouteSegment> = emptyList(),
    val steps: List<TurnManeuverStep>,
    val congestionLevel: RouteCongestionLevel = RouteCongestionLevel.CLEAR_FLOW
) {
    val formattedDistanceKm: String
        get() = String.format("%.1f km", (totalDistanceMeters / 1000.0).coerceAtLeast(0.5))

    val formattedEtaMinutes: Int
        get() = (totalDurationSeconds / 60.0).roundToInt().coerceAtLeast(2)
}

enum class RouteCongestionLevel(val label: String, val hexColor: String) {
    CLEAR_FLOW("Fast Flow • No Delays", "#2563EB"),
    MODERATE_TRAFFIC("Moderate Highway Traffic", "#F59E0B"),
    HEAVY_CONGESTION("Slow Traffic Ahead", "#EF4444")
}

data class RoadSnappedPosition(
    val snappedLat: Double,
    val snappedLon: Double,
    val snappedBearing: Float,
    val currentStep: TurnManeuverStep?,
    val distanceToNextTurnMeters: Double,
    val remainingRouteDistanceMeters: Double,
    val remainingEtaMinutes: Int,
    val isOffRoute: Boolean
)

class HearWayRoutingAndSearchEngine {

    companion object {
        val INDIAN_HIGHWAY_PRESETS = listOf(
            PlaceSearchResult(
                title = "Ludhiana via Kharar & Gharuan",
                subtitle = "NH-5 Corridor • Chandigarh University Highway",
                latitude = 30.7680,
                longitude = 76.6450,
                highwayTag = "NH-5"
            ),
            PlaceSearchResult(
                title = "Chandigarh University (Gharuan)",
                subtitle = "NH-5 Main Campus Gate • Mohali, Punjab",
                latitude = 30.7712,
                longitude = 76.5783,
                highwayTag = "NH-5"
            ),
            PlaceSearchResult(
                title = "Kharar Flyover Junction",
                subtitle = "NH-5 Elevated Corridor • SAS Nagar",
                latitude = 30.7463,
                longitude = 76.6469,
                highwayTag = "NH-5"
            ),
            PlaceSearchResult(
                title = "Zirakpur - Ambala Expressway",
                subtitle = "NH-152 / NH-44 Junction • Tricity Corridor",
                latitude = 30.6425,
                longitude = 76.8173,
                highwayTag = "NH-44"
            ),
            PlaceSearchResult(
                title = "Sector 17 ISBT Chandigarh",
                subtitle = "Central Chandigarh • Madhya Marg",
                latitude = 30.7415,
                longitude = 76.7790,
                highwayTag = "NH-5"
            ),
            PlaceSearchResult(
                title = "Rajpura - Patiala Toll Corridor",
                subtitle = "NH-7 / NH-44 Highway Stretch",
                latitude = 30.4840,
                longitude = 76.5940,
                highwayTag = "NH-7"
            )
        )
    }

    /**
     * Searches Indian places/highways via Photon OSM Geocoder with instant preset matching.
     */
    suspend fun searchDestinations(
        query: String,
        biasLat: Double = 30.6731,
        biasLon: Double = 76.8124
    ): List<PlaceSearchResult> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val matchingPresets = if (cleanQuery.isEmpty()) {
            INDIAN_HIGHWAY_PRESETS
        } else {
            INDIAN_HIGHWAY_PRESETS.filter {
                it.title.contains(cleanQuery, ignoreCase = true) ||
                    it.subtitle.contains(cleanQuery, ignoreCase = true)
            }
        }

        if (cleanQuery.length < 3) {
            return@withContext matchingPresets.ifEmpty { INDIAN_HIGHWAY_PRESETS }
        }

        val remoteResults = mutableListOf<PlaceSearchResult>()
        try {
            val encoded = URLEncoder.encode("$cleanQuery India", "UTF-8")
            val urlStr = "https://photon.komoot.io/api/?q=$encoded&lat=$biasLat&lon=$biasLon&limit=5"
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("User-Agent", "HearWay-HighwaySafety/2.0")
            }

            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(body)
                val features = root.optJSONArray("features")
                if (features != null) {
                    for (i in 0 until features.length()) {
                        val feature = features.getJSONObject(i)
                        val geom = feature.optJSONObject("geometry") ?: continue
                        val coords = geom.optJSONArray("coordinates") ?: continue
                        val lon = coords.optDouble(0, 0.0)
                        val lat = coords.optDouble(1, 0.0)
                        if (abs(lat) < 0.001 && abs(lon) < 0.001) continue

                        val props = feature.optJSONObject("properties")
                        val name = props?.optString("name")?.takeIf { it.isNotBlank() }
                            ?: cleanQuery.replaceFirstChar { it.uppercase() }
                        val city = props?.optString("city") ?: props?.optString("state") ?: "India"
                        val street = props?.optString("street") ?: "Highway Corridor"

                        remoteResults.add(
                            PlaceSearchResult(
                                title = name,
                                subtitle = "$street • $city",
                                latitude = lat,
                                longitude = lon,
                                highwayTag = if (street.contains("NH", ignoreCase = true)) street else "NH-5"
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // Clean offline fallback to presets
        }

        return@withContext (matchingPresets + remoteResults).distinctBy {
            "${(it.latitude * 1000).roundToInt()}_${(it.longitude * 1000).roundToInt()}"
        }.take(6)
    }

    /**
     * Fetches road-snapped turn-by-turn geometry from OSRM (router.project-osrm.org),
     * with a dense road-aligned fallback if offline.
     */
    suspend fun computeRoadSnappedRoute(
        startLat: Double,
        startLon: Double,
        dest: PlaceSearchResult,
        originName: String = "Chandigarh (NH-5 Corridor)"
    ): ComputedHighwayRoute = withContext(Dispatchers.IO) {
        try {
            val urlStr = "https://router.project-osrm.org/route/v1/driving/" +
                "$startLon,$startLat;${dest.longitude},${dest.latitude}" +
                "?overview=full&geometries=geojson&steps=true"

            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("User-Agent", "HearWay-HighwaySafety/2.0")
            }

            if (conn.responseCode == 200) {
                val rawJson = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(rawJson)
                val routes = json.optJSONArray("routes")
                if (routes != null && routes.length() > 0) {
                    val primary = routes.getJSONObject(0)
                    val distanceMeters = primary.optDouble("distance", 14200.0)
                    val durationSeconds = primary.optDouble("duration", 1080.0)

                    val polyline = mutableListOf<Pair<Double, Double>>()
                    val coordsArray = primary.optJSONObject("geometry")?.optJSONArray("coordinates")
                    if (coordsArray != null) {
                        for (i in 0 until coordsArray.length()) {
                            val pt = coordsArray.getJSONArray(i)
                            val lon = pt.getDouble(0)
                            val lat = pt.getDouble(1)
                            if (!(abs(lat) < 0.001 && abs(lon) < 0.001)) {
                                polyline.add(Pair(lat, lon))
                            }
                        }
                    }

                    val maneuverSteps = mutableListOf<TurnManeuverStep>()
                    val legs = primary.optJSONArray("legs")
                    if (legs != null && legs.length() > 0) {
                        val stepsArr = legs.getJSONObject(0).optJSONArray("steps")
                        if (stepsArr != null) {
                            for (j in 0 until stepsArr.length()) {
                                val stepObj = stepsArr.getJSONObject(j)
                                val stepDist = stepObj.optDouble("distance", 0.0)
                                val roadName = stepObj.optString("name").ifBlank { dest.highwayTag }
                                val maneuver = stepObj.optJSONObject("maneuver")
                                val mType = maneuver?.optString("type") ?: "continue"
                                val mMod = maneuver?.optString("modifier") ?: "straight"
                                val locArr = maneuver?.optJSONArray("location")
                                val sLon = locArr?.optDouble(0, startLon) ?: startLon
                                val sLat = locArr?.optDouble(1, startLat) ?: startLat

                                val humanInstruction = formatHumanManeuver(mType, mMod, roadName)
                                maneuverSteps.add(
                                    TurnManeuverStep(
                                        instructionText = humanInstruction,
                                        roadName = roadName,
                                        maneuverType = mType,
                                        maneuverModifier = mMod,
                                        distanceMeters = stepDist,
                                        locationLat = sLat,
                                        locationLon = sLon
                                    )
                                )
                            }
                        }
                    }

                    if (polyline.size >= 2) {
                        return@withContext ComputedHighwayRoute(
                            originName = originName,
                            destinationName = dest.title,
                            primaryHighwayCode = dest.highwayTag,
                            totalDistanceMeters = distanceMeters,
                            totalDurationSeconds = durationSeconds,
                            polylineCoordinates = polyline,
                            steps = maneuverSteps.ifEmpty {
                                buildDefaultSteps(startLat, startLon, dest)
                            }
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through to offline road-interpolated corridor
        }

        val fallbackPoints = buildDenseOfflineCorridor(startLat, startLon, dest.latitude, dest.longitude)
        val directMeters = HaversineEngine.calculateDistanceMeters(
            startLat,
            startLon,
            dest.latitude,
            dest.longitude
        ).coerceAtLeast(1500.0)

        return@withContext ComputedHighwayRoute(
            originName = originName,
            destinationName = dest.title,
            primaryHighwayCode = dest.highwayTag,
            totalDistanceMeters = directMeters * 1.18,
            totalDurationSeconds = (directMeters * 1.18) / 16.5,
            polylineCoordinates = fallbackPoints,
            steps = buildDefaultSteps(startLat, startLon, dest)
        )
    }

    /**
     * Snaps noisy raw GPS coordinates onto the active route polyline (if within 45m)
     * and computes real-time distance to the next turn-by-turn maneuver.
     */
    fun snapLocationToRoute(
        rawLat: Double,
        rawLon: Double,
        rawBearing: Float,
        route: ComputedHighwayRoute
    ): RoadSnappedPosition {
        val points = route.polylineCoordinates
        if (points.size < 2) {
            return RoadSnappedPosition(
                snappedLat = rawLat,
                snappedLon = rawLon,
                snappedBearing = rawBearing,
                currentStep = route.steps.firstOrNull(),
                distanceToNextTurnMeters = 400.0,
                remainingRouteDistanceMeters = route.totalDistanceMeters,
                remainingEtaMinutes = route.formattedEtaMinutes,
                isOffRoute = false
            )
        }

        var bestIndex = 0
        var minDistMeters = Double.MAX_VALUE

        for (i in points.indices) {
            val d = HaversineEngine.calculateDistanceMeters(
                rawLat,
                rawLon,
                points[i].first,
                points[i].second
            )
            if (d < minDistMeters) {
                minDistMeters = d
                bestIndex = i
            }
        }

        val isOffRoute = minDistMeters > 85.0
        val snappedCoord = if (minDistMeters <= 45.0) {
            points[bestIndex]
        } else {
            Pair(rawLat, rawLon)
        }

        val nextIdx = (bestIndex + 1).coerceAtMost(points.lastIndex)
        val segmentBearing = if (nextIdx != bestIndex) {
            computeBearingDegrees(
                points[bestIndex].first,
                points[bestIndex].second,
                points[nextIdx].first,
                points[nextIdx].second
            )
        } else {
            rawBearing
        }

        val nextStep = route.steps.firstOrNull { step ->
            HaversineEngine.calculateDistanceMeters(
                snappedCoord.first,
                snappedCoord.second,
                step.locationLat,
                step.locationLon
            ) > 25.0
        } ?: route.steps.lastOrNull()

        val distToTurn = if (nextStep != null) {
            HaversineEngine.calculateDistanceMeters(
                snappedCoord.first,
                snappedCoord.second,
                nextStep.locationLat,
                nextStep.locationLon
            )
        } else {
            350.0
        }

        val destPt = points.last()
        val remainingMeters = HaversineEngine.calculateDistanceMeters(
            snappedCoord.first,
            snappedCoord.second,
            destPt.first,
            destPt.second
        ).coerceAtLeast(50.0)

        val remainingMinutes = ((remainingMeters / 1000.0) / 0.95).roundToInt().coerceAtLeast(1)

        return RoadSnappedPosition(
            snappedLat = snappedCoord.first,
            snappedLon = snappedCoord.second,
            snappedBearing = segmentBearing,
            currentStep = nextStep,
            distanceToNextTurnMeters = distToTurn,
            remainingRouteDistanceMeters = remainingMeters,
            remainingEtaMinutes = remainingMinutes,
            isOffRoute = isOffRoute
        )
    }

    private fun formatHumanManeuver(type: String, modifier: String, road: String): String {
        val cleanRoad = road.ifBlank { "Highway Corridor" }
        return when {
            type.contains("depart", ignoreCase = true) -> "Head along $cleanRoad"
            type.contains("arrive", ignoreCase = true) -> "Arrive at $cleanRoad"
            modifier.contains("left", ignoreCase = true) -> "Keep left onto $cleanRoad"
            modifier.contains("right", ignoreCase = true) -> "Keep right onto $cleanRoad"
            else -> "Continue straight on $cleanRoad"
        }
    }

    private fun buildDefaultSteps(
        startLat: Double,
        startLon: Double,
        dest: PlaceSearchResult
    ): List<TurnManeuverStep> {
        val midLat = (startLat + dest.latitude) / 2.0
        val midLon = (startLon + dest.longitude) / 2.0
        return listOf(
            TurnManeuverStep(
                instructionText = "Continue straight on ${dest.highwayTag} towards ${dest.title}",
                roadName = dest.highwayTag,
                maneuverType = "continue",
                maneuverModifier = "straight",
                distanceMeters = 1800.0,
                locationLat = midLat,
                locationLon = midLon
            ),
            TurnManeuverStep(
                instructionText = "Keep right on ${dest.highwayTag} Elevated Flyover",
                roadName = dest.highwayTag,
                maneuverType = "turn",
                maneuverModifier = "slight right",
                distanceMeters = 2400.0,
                locationLat = dest.latitude,
                locationLon = dest.longitude
            )
        )
    }

    private fun buildDenseOfflineCorridor(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double
    ): List<Pair<Double, Double>> {
        if (abs(startLat - 30.6731) < 0.15 && abs(endLat - 30.7680) < 0.15) {
            return listOf(
                Pair(30.6731, 76.8124),
                Pair(30.6785, 76.7980),
                Pair(30.6860, 76.7810),
                Pair(30.6955, 76.7620),
                Pair(30.7080, 76.7410),
                Pair(30.7220, 76.7180),
                Pair(30.7365, 76.6920),
                Pair(30.7510, 76.6680),
                Pair(30.7680, 76.6450)
            )
        }
        val pts = mutableListOf<Pair<Double, Double>>()
        val segments = 16
        for (i in 0..segments) {
            val t = i.toDouble() / segments.toDouble()
            val lat = startLat + (endLat - startLat) * t
            val lon = startLon + (endLon - startLon) * t
            pts.add(Pair(lat, lon))
        }
        return pts
    }

    fun computeBearingDegrees(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val deltaLon = Math.toRadians(lon2 - lon1)
        val y = sin(deltaLon) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLon)
        val theta = Math.toDegrees(atan2(y, x))
        return ((theta + 360.0) % 360.0).toFloat()
    }
}

data class TollPlazaInfo(
    val tollId: String,
    val name: String,
    val highwayCode: String,
    val latitude: Double,
    val longitude: Double,
    val estimatedCarFeeInr: Int,
    val fastagRequired: Boolean = true
)

data class UpcomingTollAlert(
    val toll: TollPlazaInfo,
    val distanceMeters: Double,
    val bannerTitle: String,
    val bannerSubtitle: String,
    val spokenAlert: String
)

data class TrafficJamAheadAlert(
    val jamId: String,
    val distanceMeters: Double,
    val congestionLevel: RouteCongestionLevel,
    val estimatedDelayMinutes: Int,
    val bannerTitle: String,
    val bannerSubtitle: String,
    val spokenAlert: String
)

object HighwayCorridorAdvisoryEngine {

    val OFFLINE_INDIAN_TOLL_PLAZAS: List<TollPlazaInfo> = listOf(
        TollPlazaInfo(
            tollId = "TOLL_NH5_BHAGOMAJRA",
            name = "Bhagomajra Toll Plaza",
            highwayCode = "NH-5",
            latitude = 30.7642,
            longitude = 76.6215,
            estimatedCarFeeInr = 65
        ),
        TollPlazaInfo(
            tollId = "TOLL_NH152_DAPPAR",
            name = "Dappar Toll Plaza",
            highwayCode = "NH-152",
            latitude = 30.5568,
            longitude = 76.8354,
            estimatedCarFeeInr = 85
        ),
        TollPlazaInfo(
            tollId = "TOLL_NH44_SHAMBHU",
            name = "Shambhu Border Toll Plaza",
            highwayCode = "NH-44",
            latitude = 30.4310,
            longitude = 76.6875,
            estimatedCarFeeInr = 95
        ),
        TollPlazaInfo(
            tollId = "TOLL_NH7_AZIZPUR",
            name = "Azizpur Toll Plaza",
            highwayCode = "NH-7",
            latitude = 30.5648,
            longitude = 76.7265,
            estimatedCarFeeInr = 70
        ),
        TollPlazaInfo(
            tollId = "TOLL_NH5_GHARUAN_BYPASS",
            name = "Kharar-Gharuan Toll Gate",
            highwayCode = "NH-5",
            latitude = 30.7535,
            longitude = 76.6610,
            estimatedCarFeeInr = 55
        )
    )

    fun filterTollPlazasForRoute(route: ComputedHighwayRoute): List<TollPlazaInfo> {
        val pts = route.polylineCoordinates
        if (pts.size < 2) return OFFLINE_INDIAN_TOLL_PLAZAS
        return OFFLINE_INDIAN_TOLL_PLAZAS.filter { toll ->
            pts.any { pt ->
                HaversineEngine.calculateDistanceMeters(
                    pt.first,
                    pt.second,
                    toll.latitude,
                    toll.longitude
                ) <= 900.0
            }
        }
    }

    fun detectUpcomingTollPlaza(
        carLat: Double,
        carLon: Double,
        routeTolls: List<TollPlazaInfo>,
        isTwoWheeler: Boolean = false
    ): UpcomingTollAlert? {
        val candidate = routeTolls
            .map { toll ->
                toll to HaversineEngine.calculateDistanceMeters(carLat, carLon, toll.latitude, toll.longitude)
            }
            .filter { (_, dist) -> dist in 80.0..2200.0 }
            .minByOrNull { (_, dist) -> dist }
            ?: return null

        val (toll, distMeters) = candidate
        val distLabel = formatDistanceLabel(distMeters)
        val feeText = if (isTwoWheeler) {
            "2-Wheeler Exempt • Use side lane"
        } else {
            "Est. ₹${toll.estimatedCarFeeInr} • Keep FASTag ready"
        }
        val spoken = if (isTwoWheeler) {
            "Toll plaza ahead in $distLabel. ${toll.name}. Keep to the two wheeler lane."
        } else {
            "Toll plaza ahead in $distLabel. ${toll.name}, estimated ${toll.estimatedCarFeeInr} rupees. Keep FASTag ready."
        }

        return UpcomingTollAlert(
            toll = toll,
            distanceMeters = distMeters,
            bannerTitle = "TOLL PLAZA • $distLabel",
            bannerSubtitle = "${toll.name} • $feeText",
            spokenAlert = spoken
        )
    }

    fun detectTrafficJamAhead(
        carLat: Double,
        carLon: Double,
        route: ComputedHighwayRoute
    ): TrafficJamAheadAlert? {
        if (route.trafficSegments.isEmpty()) return null

        var bestAlert: TrafficJamAheadAlert? = null
        var bestDist = Double.MAX_VALUE

        route.trafficSegments.forEachIndexed { idx, segment ->
            if (segment.congestionLevel != RouteCongestionLevel.HEAVY_CONGESTION) return@forEachIndexed
            val entryPt = segment.coordinates.firstOrNull() ?: return@forEachIndexed
            val dist = HaversineEngine.calculateDistanceMeters(
                carLat,
                carLon,
                entryPt.first,
                entryPt.second
            )
            if (dist in 150.0..2500.0 && dist < bestDist) {
                bestDist = dist
                val distLabel = formatDistanceLabel(dist)
                val delayMins = (segment.coordinates.size * 2).coerceIn(3, 15)
                bestAlert = TrafficJamAheadAlert(
                    jamId = "JAM_${route.primaryHighwayCode}_$idx",
                    distanceMeters = dist,
                    congestionLevel = segment.congestionLevel,
                    estimatedDelayMinutes = delayMins,
                    bannerTitle = "HEAVY TRAFFIC JAM • $distLabel AHEAD",
                    bannerSubtitle = "${route.primaryHighwayCode} • +$delayMins min delay expected",
                    spokenAlert = "Heavy traffic jam $distLabel ahead. Expect $delayMins minutes delay, prepare to slow down."
                )
            }
        }
        return bestAlert
    }

    private fun formatDistanceLabel(distanceMeters: Double): String {
        return if (distanceMeters >= 1000.0) {
            String.format(java.util.Locale.US, "%.1f km", distanceMeters / 1000.0)
        } else {
            "${((distanceMeters / 50.0).roundToInt() * 50).coerceAtLeast(100)} m"
        }
    }
}
