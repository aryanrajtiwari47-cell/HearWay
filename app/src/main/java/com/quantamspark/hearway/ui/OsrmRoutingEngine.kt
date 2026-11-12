package com.quantamspark.hearway.ui

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class OsrmRouteResult(
    val waypoints: List<LatLng>,
    val distanceMeters: Double,
    val durationSeconds: Double
) {
    val formattedDistance: String
        get() = if (distanceMeters >= 1000.0) {
            "%.1f km".format(distanceMeters / 1000.0)
        } else {
            "${distanceMeters.toInt()} m"
        }

    val formattedDuration: String
        get() {
            val minutes = (durationSeconds / 60.0).toInt()
            return if (minutes >= 60) {
                val hours = minutes / 60
                val remMin = minutes % 60
                "${hours}h ${remMin}m"
            } else {
                "${minutes.coerceAtLeast(1)} min"
            }
        }
}

data class GeocodingPlace(
    val displayName: String,
    val shortName: String,
    val latitude: Double,
    val longitude: Double
)

object OsrmRoutingEngine {

    private const val TAG = "OsrmRoutingEngine"

    /**
     * Queries free public OSRM driving engine to get turn-by-turn road route polyline coordinates.
     */
    suspend fun fetchRoadRoute(
        startLat: Double,
        startLon: Double,
        destLat: Double,
        destLon: Double
    ): OsrmRouteResult? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val urlStr = "https://router.project-osrm.org/route/v1/driving/$startLon,$startLat;$destLon,$destLat?overview=full&geometries=geojson"
            val url = URL(urlStr)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("User-Agent", "HearWay-Android-Sentinel/1.0")
            }

            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "OSRM responded with HTTP ${conn.responseCode}")
                return@withContext null
            }

            val text = conn.inputStream.bufferedReader().use(BufferedReader::readText)
            val json = JSONObject(text)
            val routes = json.optJSONArray("routes") ?: return@withContext null
            if (routes.length() == 0) return@withContext null

            val primaryRoute = routes.getJSONObject(0)
            val distance = primaryRoute.optDouble("distance", 0.0)
            val duration = primaryRoute.optDouble("duration", 0.0)

            val geometry = primaryRoute.optJSONObject("geometry") ?: return@withContext null
            val coordinates = geometry.optJSONArray("coordinates") ?: return@withContext null

            val waypoints = mutableListOf<LatLng>()
            for (i in 0 until coordinates.length()) {
                val pt = coordinates.optJSONArray(i) ?: continue
                val lon = pt.optDouble(0)
                val lat = pt.optDouble(1)
                waypoints.add(LatLng(lat, lon))
            }

            OsrmRouteResult(
                waypoints = waypoints,
                distanceMeters = distance,
                durationSeconds = duration
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching road route from OSRM", e)
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Free OpenStreetMap Nominatim geocoding search for destination queries.
     */
    suspend fun searchPlaces(query: String): List<GeocodingPlace> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        var conn: HttpURLConnection? = null
        try {
            val encodedQuery = URLEncoder.encode(query.trim(), "UTF-8")
            val urlStr = "https://nominatim.openstreetmap.org/search?q=$encodedQuery&format=json&limit=5&addressdetails=1"
            val url = URL(urlStr)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "HearWay-Android-Sentinel/1.0")
            }

            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext emptyList()
            }

            val text = conn.inputStream.bufferedReader().use(BufferedReader::readText)
            val arr = JSONArray(text)
            val places = mutableListOf<GeocodingPlace>()

            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val lat = item.optDouble("lat", 0.0)
                val lon = item.optDouble("lon", 0.0)
                val display = item.optString("display_name", "")
                val nameParts = display.split(",")
                val shortName = nameParts.firstOrNull()?.trim() ?: display

                if (lat != 0.0 && lon != 0.0) {
                    places.add(GeocodingPlace(display, shortName, lat, lon))
                }
            }
            places
        } catch (e: Exception) {
            Log.e(TAG, "Error searching Nominatim places", e)
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }
}
