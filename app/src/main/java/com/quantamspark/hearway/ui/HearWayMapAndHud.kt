package com.quantamspark.hearway.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.quantamspark.hearway.core.data.local.HazardEntity
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolygonOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class HearWayMapLayerMode(
    val displayName: String,
    val badgeLabel: String,
    val styleJsonOrUrl: String,
    val defaultPitch: Double,
    val defaultZoom: Double
) {
    STANDARD_VECTOR(
        displayName = "Standard Highway Vector",
        badgeLabel = "Standard",
        styleJsonOrUrl = "https://tiles.openfreemap.org/styles/bright",
        defaultPitch = 38.0,
        defaultZoom = 14.5
    ),
    SATELLITE_HYBRID(
        displayName = "Satellite Aerial View",
        badgeLabel = "Satellite",
        styleJsonOrUrl = """
            {
              "version": 8,
              "sources": {
                "esri-world-imagery": {
                  "type": "raster",
                  "tiles": [
                    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
                  ],
                  "tileSize": 256
                }
              },
              "layers": [
                {
                  "id": "esri-satellite-layer",
                  "type": "raster",
                  "source": "esri-world-imagery",
                  "minzoom": 0,
                  "maxzoom": 19
                }
              ]
            }
        """.trimIndent(),
        defaultPitch = 45.0,
        defaultZoom = 15.2
    ),
    STATUE_3D_LANDMARK(
        displayName = "3D Landmarks & Buildings",
        badgeLabel = "3D View",
        styleJsonOrUrl = "https://tiles.openfreemap.org/styles/liberty",
        defaultPitch = 60.0,
        defaultZoom = 16.0
    ),
    DARK_NIGHT(
        displayName = "Night-Safe Dark Cockpit",
        badgeLabel = "Night OLED",
        styleJsonOrUrl = "https://tiles.openfreemap.org/styles/dark",
        defaultPitch = 42.0,
        defaultZoom = 14.8
    )
}

enum class AnomalyThreatTier(
    val primaryColor: Color,
    val softBgColor: Color,
    val androidHexColor: Int,
    val badgeText: String
) {
    BLUE_ADVISORY(
        primaryColor = Color(0xFF2563EB),
        softBgColor = Color(0xFFDBEAFE),
        androidHexColor = AndroidColor.parseColor("#2563EB"),
        badgeText = "Advisory"
    ),
    YELLOW_CAUTION(
        primaryColor = Color(0xFFF59E0B),
        softBgColor = Color(0xFFFEF3C7),
        androidHexColor = AndroidColor.parseColor("#F59E0B"),
        badgeText = "Caution"
    ),
    RED_CRITICAL(
        primaryColor = Color(0xFFEF4444),
        softBgColor = Color(0xFFFEE2E2),
        androidHexColor = AndroidColor.parseColor("#EF4444"),
        badgeText = "Critical"
    )
}

data class EvaluatedHazardUiModel(
    val entity: HazardEntity,
    val distanceMeters: Double,
    val tier: AnomalyThreatTier,
    val cleanTitle: String,
    val locationSubtitle: String,
    val triggersFullScreenAlert: Boolean
)

object ThreatLevelClassifier {
    fun classify(
        entity: HazardEntity,
        distanceMeters: Double,
        activeGeofenceMeters: Double
    ): EvaluatedHazardUiModel {
        val tier = when {
            entity.severity.equals("CRITICAL", ignoreCase = true) ||
                entity.hazardType.contains("BREAKER", ignoreCase = true) ||
                entity.hazardType.contains("POTHOLE", ignoreCase = true) -> AnomalyThreatTier.RED_CRITICAL

            entity.severity.equals("HIGH", ignoreCase = true) ||
                entity.hazardType.contains("DIVERSION", ignoreCase = true) ||
                entity.hazardType.contains("CONSTRUCTION", ignoreCase = true) -> AnomalyThreatTier.YELLOW_CAUTION

            else -> AnomalyThreatTier.BLUE_ADVISORY
        }

        val cleanTitle = when {
            entity.hazardType.contains("BREAKER", ignoreCase = true) -> "Unmarked Speed Breaker"
            entity.hazardType.contains("POTHOLE", ignoreCase = true) -> "Severe Pothole Cluster"
            entity.hazardType.contains("DIVERSION", ignoreCase = true) -> "Highway Lane Diversion"
            entity.hazardType.contains("DEBRIS", ignoreCase = true) -> "Road Surface Debris"
            else -> entity.hazardType.replace("_", " ")
        }

        val shouldAlert = tier == AnomalyThreatTier.RED_CRITICAL &&
            distanceMeters <= (activeGeofenceMeters * 0.65).coerceAtLeast(95.0)

        return EvaluatedHazardUiModel(
            entity = entity,
            distanceMeters = distanceMeters,
            tier = tier,
            cleanTitle = cleanTitle,
            locationSubtitle = "${entity.highwayCode} • ${entity.description}",
            triggersFullScreenAlert = shouldAlert
        )
    }
}

@Composable
fun HearWayLiveMapCanvas(
    carLat: Double,
    carLon: Double,
    carBearing: Float,
    activeGeofenceMeters: Double,
    evaluatedHazards: List<EvaluatedHazardUiModel>,
    routeWaypoints: List<Pair<Double, Double>> = emptyList(),
    mapLayerMode: HearWayMapLayerMode,
    recenterTrigger: Int,
    isDrivingCockpit: Boolean = false,
    onHazardPinClicked: (EvaluatedHazardUiModel) -> Unit,
    onMapLongClickToFlag: (Double, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    remember {
        MapLibre.getInstance(context)
        true
    }

    val mapView = remember { MapView(context) }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var appliedLayerMode by remember { mutableStateOf<HearWayMapLayerMode?>(null) }
    val markerToHazardMap = remember { mutableMapOf<Long, EvaluatedHazardUiModel>() }

    // Safe coordinate fallback so camera NEVER jumps to (0.0, 0.0) off Africa
    val safeLat = if (abs(carLat) < 0.001 && abs(carLon) < 0.001) 30.6731 else carLat
    val safeLon = if (abs(carLat) < 0.001 && abs(carLon) < 0.001) 76.8124 else carLon

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(mapInstance, mapLayerMode) {
        val map = mapInstance ?: return@LaunchedEffect
        if (appliedLayerMode != mapLayerMode) {
            appliedLayerMode = mapLayerMode
            val rawStyle = mapLayerMode.styleJsonOrUrl
            map.setStyle(rawStyle)
            val camPos = CameraPosition.Builder()
                .target(LatLng(safeLat, safeLon))
                .zoom(mapLayerMode.defaultZoom)
                .tilt(mapLayerMode.defaultPitch)
                .bearing(carBearing.toDouble())
                .build()
            map.animateCamera(CameraUpdateFactory.newCameraPosition(camPos), 750)
        }
    }

    LaunchedEffect(mapInstance, recenterTrigger) {
        val map = mapInstance ?: return@LaunchedEffect
        val camPos = CameraPosition.Builder()
            .target(LatLng(safeLat, safeLon))
            .zoom(mapLayerMode.defaultZoom)
            .tilt(mapLayerMode.defaultPitch)
            .bearing(carBearing.toDouble())
            .build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(camPos), 650)
    }

    // 1. Auto-fit complete route bounds in Preview Stage
    LaunchedEffect(mapInstance, isDrivingCockpit, routeWaypoints) {
        val map = mapInstance ?: return@LaunchedEffect
        if (!isDrivingCockpit && routeWaypoints.size >= 2) {
            val valid = routeWaypoints.filter { !(abs(it.first) < 0.001 && abs(it.second) < 0.001) }
            if (valid.size >= 2) {
                val boundsBuilder = LatLngBounds.Builder()
                valid.forEach { boundsBuilder.include(LatLng(it.first, it.second)) }
                try {
                    map.animateCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 160), 800)
                } catch (_: Exception) {}
            }
        }
    }

    // 2. Smooth turn-by-turn vehicle tracking in Cockpit Stage
    LaunchedEffect(mapInstance, safeLat, safeLon, carBearing, isDrivingCockpit) {
        val map = mapInstance ?: return@LaunchedEffect
        if (isDrivingCockpit) {
            val camPos = CameraPosition.Builder()
                .target(LatLng(safeLat, safeLon))
                .zoom(mapLayerMode.defaultZoom)
                .tilt(mapLayerMode.defaultPitch)
                .bearing(carBearing.toDouble())
                .build()
            map.animateCamera(CameraUpdateFactory.newCameraPosition(camPos), 450)
        }
    }

    LaunchedEffect(mapInstance, safeLat, safeLon, activeGeofenceMeters, evaluatedHazards, routeWaypoints) {
        val map = mapInstance ?: return@LaunchedEffect
        map.clear()
        markerToHazardMap.clear()

        val iconFactory = IconFactory.getInstance(context)

        // 1. Draw Road-Aligned NH-5 Route Polyline (Never straight lines to Africa!)
        if (routeWaypoints.size >= 2) {
            val validLatLngs = routeWaypoints
                .filter { !(abs(it.first) < 0.001 && abs(it.second) < 0.001) }
                .map { LatLng(it.first, it.second) }

            if (validLatLngs.size >= 2) {
                map.addPolyline(
                    PolylineOptions()
                        .addAll(validLatLngs)
                        .color(AndroidColor.parseColor("#2563EB"))
                        .width(6.5f)
                )
            }
        }

        // 2. Draw Subtle Speed-Adaptive Radar Ring around Car
        val radarPolygon = buildGeofenceCircleLatLngs(
            centerLat = safeLat,
            centerLon = safeLon,
            radiusMeters = activeGeofenceMeters
        )
        map.addPolygon(
            PolygonOptions()
                .addAll(radarPolygon)
                .fillColor(AndroidColor.argb(26, 37, 99, 235))
                .strokeColor(AndroidColor.argb(120, 37, 99, 235))
        )

        // 3. Draw Vehicle Navigation Chevron
        val carBitmap = createCarChevronBitmap()
        map.addMarker(
            MarkerOptions()
                .position(LatLng(safeLat, safeLon))
                .icon(iconFactory.fromBitmap(carBitmap))
                .title("Your Vehicle")
        )

        // 4. Draw Hazard Pins (ONLY the single nearest hazard gets the expanded distance pill!)
        val nearestId = evaluatedHazards.firstOrNull()?.entity?.hazardId
        evaluatedHazards.forEach { hazard ->
            val showExpandedPill = hazard.entity.hazardId == nearestId
            val pinBitmap = createHazardPinBitmap(
                colorInt = hazard.tier.androidHexColor,
                titleText = hazard.cleanTitle,
                distanceText = "${hazard.distanceMeters.roundToInt()} m ahead",
                showExpandedPill = showExpandedPill
            )
            val marker: Marker = map.addMarker(
                MarkerOptions()
                    .position(LatLng(hazard.entity.latitude, hazard.entity.longitude))
                    .icon(iconFactory.fromBitmap(pinBitmap))
            )
            markerToHazardMap[marker.id] = hazard
        }
    }

    AndroidView(
        modifier = modifier,
        factory = {
            mapView.apply {
                getMapAsync { map ->
                    mapInstance = map
                    map.uiSettings.isCompassEnabled = false
                    map.uiSettings.isLogoEnabled = false
                    map.uiSettings.isAttributionEnabled = false

                    // Immediately initiate style loading
                    map.setStyle(mapLayerMode.styleJsonOrUrl)

                    val initialCam = CameraPosition.Builder()
                        .target(LatLng(safeLat, safeLon))
                        .zoom(mapLayerMode.defaultZoom)
                        .tilt(mapLayerMode.defaultPitch)
                        .build()
                    map.moveCamera(CameraUpdateFactory.newCameraPosition(initialCam))

                    map.setOnMarkerClickListener { clickedMarker ->
                        val found = markerToHazardMap[clickedMarker.id]
                        if (found != null) {
                            onHazardPinClicked(found)
                            true
                        } else {
                            false
                        }
                    }

                    map.addOnMapLongClickListener { latLng ->
                        if (!(abs(latLng.latitude) < 0.001 && abs(latLng.longitude) < 0.001)) {
                            onMapLongClickToFlag(latLng.latitude, latLng.longitude)
                        }
                        true
                    }
                }
            }
        }
    )
}

private fun buildGeofenceCircleLatLngs(
    centerLat: Double,
    centerLon: Double,
    radiusMeters: Double,
    points: Int = 36
): List<LatLng> {
    val result = ArrayList<LatLng>(points)
    val latRadians = Math.toRadians(centerLat)
    val degLatPerMeter = 1.0 / 111320.0
    val degLonPerMeter = 1.0 / (111320.0 * cos(latRadians).coerceAtLeast(0.0001))

    for (i in 0 until points) {
        val angle = 2.0 * Math.PI * i / points
        val dLat = radiusMeters * cos(angle) * degLatPerMeter
        val dLon = radiusMeters * sin(angle) * degLonPerMeter
        result.add(LatLng(centerLat + dLat, centerLon + dLon))
    }
    return result
}

private fun createCarChevronBitmap(): Bitmap {
    val sizePx = 104
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = sizePx / 2f
    val cy = sizePx / 2f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(65, 37, 99, 235)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 46f, haloPaint)

    val diskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 34f, diskPaint)

    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#2563EB")
        style = Paint.Style.FILL
    }
    val path = Path().apply {
        moveTo(cx, cy - 20f)
        lineTo(cx + 16f, cy + 16f)
        lineTo(cx, cy + 8f)
        lineTo(cx - 16f, cy + 16f)
        close()
    }
    canvas.drawPath(path, arrowPaint)
    return bitmap
}

private fun createHazardPinBitmap(
    colorInt: Int,
    titleText: String,
    distanceText: String,
    showExpandedPill: Boolean
): Bitmap {
    if (!showExpandedPill) {
        // Compact, zero-clutter pin for secondary hazards along the route
        val size = 76
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f

        val whiteRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            style = Paint.Style.FILL
        }
        c.drawCircle(cx, cy, 30f, whiteRing)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInt
            style = Paint.Style.FILL
        }
        c.drawCircle(cx, cy, 24f, fillPaint)

        val bangPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        c.drawText("!", cx, cy + 10f, bangPaint)
        return bmp
    }

    // Google Maps-style floating callout pill ONLY for the #1 nearest hazard
    val width = 440
    val height = 104
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }

    val rect = RectF(8f, 8f, width - 8f, height - 8f)
    canvas.drawRoundRect(rect, 48f, 48f, bgPaint)
    canvas.drawRoundRect(rect, 48f, 48f, borderPaint)

    val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
        style = Paint.Style.FILL
    }
    canvas.drawCircle(54f, height / 2f, 32f, circlePaint)

    val iconTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = 32f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText("▲", 54f, (height / 2f) + 11f, iconTextPaint)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#0F172A")
        textSize = 24f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val clippedTitle = if (titleText.length > 22) titleText.take(20) + "…" else titleText
    canvas.drawText(clippedTitle, 102f, 46f, titlePaint)

    val distPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
        textSize = 23f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawText("• $distanceText", 102f, 78f, distPaint)

    return bitmap
}
