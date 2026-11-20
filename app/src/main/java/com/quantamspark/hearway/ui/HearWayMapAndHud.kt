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
import com.quantamspark.hearway.core.navigation.TrafficRouteSegment
import com.quantamspark.hearway.core.network.V2vBeaconDto
import com.quantamspark.hearway.core.sensors.ZeroTouchAnomalyAndV2vEngine
import com.quantamspark.hearway.ui.viewmodel.NearbyPeerVehicleUiModel
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.Icon
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.Polygon
import org.maplibre.android.annotations.PolygonOptions
import org.maplibre.android.annotations.Polyline
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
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
        defaultPitch = 48.0,
        defaultZoom = 15.2
    ),
    SATELLITE_HYBRID(
        displayName = "Satellite Aerial View",
        badgeLabel = "Satellite",
        styleJsonOrUrl = """
            {
              "version": 8,
              "name": "Satellite Hybrid",
              "sources": {
                "esri-world-imagery": {
                  "type": "raster",
                  "tiles": [
                    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
                  ],
                  "tileSize": 256
                },
                "esri-boundaries-labels": {
                  "type": "raster",
                  "tiles": [
                    "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}"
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
                  "maxzoom": 20
                },
                {
                  "id": "esri-labels-layer",
                  "type": "raster",
                  "source": "esri-boundaries-labels",
                  "minzoom": 0,
                  "maxzoom": 20
                }
              ]
            }
        """.trimIndent(),
        defaultPitch = 50.0,
        defaultZoom = 15.5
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
        defaultPitch = 48.0,
        defaultZoom = 15.2
    )
}

/**
 * Safely applies MapLibre map styles supporting both remote HTTP/HTTPS URLs (OpenFreeMap vector tiles)
 * and raw JSON style definitions (such as Esri satellite hybrid raster tiles) via [Style.Builder].
 */
fun applyMapStyle(
    map: MapLibreMap,
    mode: HearWayMapLayerMode,
    onLoaded: ((Style) -> Unit)? = null
) {
    val styleStr = mode.styleJsonOrUrl.trim()
    val builder = Style.Builder()
    if (styleStr.startsWith("{")) {
        builder.fromJson(styleStr)
    } else {
        builder.fromUri(styleStr)
    }
    if (onLoaded != null) {
        map.setStyle(builder) { style ->
            onLoaded(style)
        }
    } else {
        map.setStyle(builder)
    }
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
    val trustConfidencePercent: Int,
    val trustSummaryLabel: String,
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

        // Uses live persisted imuJoltCount & ghostBrakeCount from SQLite (zero fake placeholders!)
        val trustBreakdown = ZeroTouchAnomalyAndV2vEngine.computeFourPillarConfidence(
            confirmationsCount = entity.confirmationsCount,
            isDevOrOsmVerified = entity.isVerified,
            imuJoltPings = entity.imuJoltCount,
            ghostBrakingPings = entity.ghostBrakeCount
        )

        val shouldAlert = tier == AnomalyThreatTier.RED_CRITICAL &&
            distanceMeters <= (activeGeofenceMeters * 0.65).coerceAtLeast(95.0)

        return EvaluatedHazardUiModel(
            entity = entity,
            distanceMeters = distanceMeters,
            tier = tier,
            cleanTitle = cleanTitle,
            locationSubtitle = "${entity.highwayCode} • ${entity.description}",
            trustConfidencePercent = trustBreakdown.totalConfidencePercent,
            trustSummaryLabel = trustBreakdown.summaryLabel,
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
    trafficSegments: List<TrafficRouteSegment> = emptyList(),
    mapLayerMode: HearWayMapLayerMode,
    recenterTrigger: Int,
    onHazardPinClicked: (EvaluatedHazardUiModel) -> Unit,
    onMapLongClickToFlag: (Double, Double) -> Unit,
    modifier: Modifier = Modifier,
    nearbyPeerVehicles: List<NearbyPeerVehicleUiModel> = emptyList(),
    nearbyV2vVehicles: List<V2vBeaconDto> = emptyList()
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
    var styleLoadedEpoch by remember { mutableStateOf(0) }

    // Persistent references so we don't call map.clear() on every GPS frame (zero flicker!)
    var carMarkerRef by remember { mutableStateOf<Marker?>(null) }
    var radarPolygonRef by remember { mutableStateOf<Polygon?>(null) }
    var routePolylineRef by remember { mutableStateOf<Polyline?>(null) }
    val trafficPolylinesList = remember { mutableListOf<Polyline>() }
    val hazardMarkersList = remember { mutableListOf<Marker>() }
    val markerToHazardMap = remember { mutableMapOf<Long, EvaluatedHazardUiModel>() }
    val cachedCompactPinIcons = remember { mutableMapOf<Int, Icon>() }
    val peerVehicleMarkersList = remember { mutableListOf<Marker>() }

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

            // Invalidate overlay references so they are rebuilt cleanly on the new style
            routePolylineRef?.let { try { map.removePolyline(it) } catch (e: Exception) {} }
            routePolylineRef = null
            trafficPolylinesList.forEach { try { map.removePolyline(it) } catch (e: Exception) {} }
            trafficPolylinesList.clear()
            carMarkerRef?.let { try { map.removeMarker(it) } catch (e: Exception) {} }
            carMarkerRef = null
            radarPolygonRef?.let { try { map.removePolygon(it) } catch (e: Exception) {} }
            radarPolygonRef = null
            hazardMarkersList.forEach { try { map.removeMarker(it) } catch (e: Exception) {} }
            hazardMarkersList.clear()
            markerToHazardMap.clear()
            peerVehicleMarkersList.forEach { try { map.removeMarker(it) } catch (e: Exception) {} }
            peerVehicleMarkersList.clear()

            applyMapStyle(map, mapLayerMode) {
                styleLoadedEpoch++
            }

            val camPos = CameraPosition.Builder()
                .target(LatLng(safeLat, safeLon))
                .zoom(mapLayerMode.defaultZoom)
                .tilt(mapLayerMode.defaultPitch)
                .bearing(carBearing.toDouble())
                .build()
            map.animateCamera(CameraUpdateFactory.newCameraPosition(camPos), 650)
        }
    }

    // Smoothly update Route Polyline / Multi-color Traffic Segments
    LaunchedEffect(mapInstance, routeWaypoints, trafficSegments, styleLoadedEpoch) {
        val map = mapInstance ?: return@LaunchedEffect
        if (styleLoadedEpoch == 0) return@LaunchedEffect

        routePolylineRef?.let { try { map.removePolyline(it) } catch (e: Exception) {} }
        trafficPolylinesList.forEach { try { map.removePolyline(it) } catch (e: Exception) {} }
        trafficPolylinesList.clear()

        if (trafficSegments.isNotEmpty()) {
            trafficSegments.forEach { seg ->
                val segLatLngs = seg.coordinates
                    .filter { !(abs(it.first) < 0.001 && abs(it.second) < 0.001) }
                    .map { LatLng(it.first, it.second) }
                if (segLatLngs.size >= 2) {
                    val poly = map.addPolyline(
                        PolylineOptions()
                            .addAll(segLatLngs)
                            .color(AndroidColor.parseColor(seg.congestionLevel.hexColor))
                            .width(8.0f)
                    )
                    trafficPolylinesList.add(poly)
                }
            }
        } else if (routeWaypoints.size >= 2) {
            val validLatLngs = routeWaypoints
                .filter { !(abs(it.first) < 0.001 && abs(it.second) < 0.001) }
                .map { LatLng(it.first, it.second) }

            if (validLatLngs.size >= 2) {
                routePolylineRef = map.addPolyline(
                    PolylineOptions()
                        .addAll(validLatLngs)
                        .color(AndroidColor.parseColor("#2563EB"))
                        .width(7.5f)
                )
            }
        }
    }

    // Smoothly update Car Marker & Radar Ring in-place (60 FPS no-flicker movement)
    LaunchedEffect(mapInstance, safeLat, safeLon, activeGeofenceMeters, styleLoadedEpoch) {
        val map = mapInstance ?: return@LaunchedEffect
        if (styleLoadedEpoch == 0) return@LaunchedEffect

        val iconFactory = IconFactory.getInstance(context)
        val currentPos = LatLng(safeLat, safeLon)

        if (carMarkerRef == null) {
            val carBitmap = createCarChevronBitmap()
            carMarkerRef = map.addMarker(
                MarkerOptions()
                    .position(currentPos)
                    .icon(iconFactory.fromBitmap(carBitmap))
                    .title("Your Vehicle")
            )
        } else {
            carMarkerRef?.position = currentPos
        }

        radarPolygonRef?.let { try { map.removePolygon(it) } catch (e: Exception) {} }
        val radarPts = buildGeofenceCircleLatLngs(safeLat, safeLon, activeGeofenceMeters)
        radarPolygonRef = map.addPolygon(
            PolygonOptions()
                .addAll(radarPts)
                .fillColor(AndroidColor.argb(24, 37, 99, 235))
                .strokeColor(AndroidColor.argb(115, 37, 99, 235))
        )
    }

    // Follow-Car Camera Interpolation
    LaunchedEffect(mapInstance, recenterTrigger) {
        val map = mapInstance ?: return@LaunchedEffect
        if (recenterTrigger > 0) {
            val camPos = CameraPosition.Builder()
                .target(LatLng(safeLat, safeLon))
                .zoom(mapLayerMode.defaultZoom)
                .tilt(mapLayerMode.defaultPitch)
                .bearing(carBearing.toDouble())
                .build()
            map.easeCamera(CameraUpdateFactory.newCameraPosition(camPos), 320)
        }
    }

    // Update Hazard Pins on bucketed distance steps with cached compact pin bitmaps for smooth 60fps driving
    val nearestDistBucket = evaluatedHazards.firstOrNull()?.distanceMeters?.let { dist ->
        val step = if (dist <= 150.0) 5 else 10
        (dist / step).roundToInt() * step
    } ?: -1
    val nearestHazardId = evaluatedHazards.firstOrNull()?.entity?.hazardId
    LaunchedEffect(mapInstance, evaluatedHazards.size, nearestHazardId, nearestDistBucket, styleLoadedEpoch) {
        val map = mapInstance ?: return@LaunchedEffect
        if (styleLoadedEpoch == 0) return@LaunchedEffect

        hazardMarkersList.forEach { try { map.removeMarker(it) } catch (e: Exception) {} }
        hazardMarkersList.clear()
        markerToHazardMap.clear()

        val iconFactory = IconFactory.getInstance(context)

        evaluatedHazards.forEach { hazard ->
            val showExpandedPill = hazard.entity.hazardId == nearestHazardId
            val markerIcon = if (!showExpandedPill) {
                cachedCompactPinIcons.getOrPut(hazard.tier.androidHexColor) {
                    iconFactory.fromBitmap(
                        createHazardPinBitmap(
                            colorInt = hazard.tier.androidHexColor,
                            titleText = hazard.cleanTitle,
                            distanceText = "",
                            showExpandedPill = false
                        )
                    )
                }
            } else {
                iconFactory.fromBitmap(
                    createHazardPinBitmap(
                        colorInt = hazard.tier.androidHexColor,
                        titleText = hazard.cleanTitle,
                        distanceText = "${hazard.distanceMeters.roundToInt()} m ahead",
                        showExpandedPill = true
                    )
                )
            }
            val marker = map.addMarker(
                MarkerOptions()
                    .position(LatLng(hazard.entity.latitude, hazard.entity.longitude))
                    .icon(markerIcon)
            )
            hazardMarkersList.add(marker)
            markerToHazardMap[marker.id] = hazard
        }
    }

    // Update V2V Peer Vehicle Markers on Mesh
    LaunchedEffect(mapInstance, nearbyPeerVehicles, nearbyV2vVehicles, styleLoadedEpoch) {
        val map = mapInstance ?: return@LaunchedEffect
        if (styleLoadedEpoch == 0) return@LaunchedEffect

        peerVehicleMarkersList.forEach { try { map.removeMarker(it) } catch (e: Exception) {} }
        peerVehicleMarkersList.clear()

        val iconFactory = IconFactory.getInstance(context)
        if (nearbyPeerVehicles.isNotEmpty()) {
            nearbyPeerVehicles.forEach { peer ->
                val peerBitmap = createPeerVehicleMarkerBitmap(
                    behaviorType = peer.behaviorType,
                    speedKmh = peer.speedKmh.toDouble(),
                    distanceMeters = peer.distanceMeters.toDouble()
                )
                val marker = map.addMarker(
                    MarkerOptions()
                        .position(LatLng(peer.latitude, peer.longitude))
                        .icon(iconFactory.fromBitmap(peerBitmap))
                        .title("V2V: ${peer.behaviorType} (${peer.speedKmh} km/h)")
                )
                peerVehicleMarkersList.add(marker)
            }
        } else {
            nearbyV2vVehicles.forEach { peer ->
                val peerBitmap = createPeerVehicleMarkerBitmap(
                    behaviorType = peer.behaviorType,
                    speedKmh = peer.speedKmh,
                    distanceMeters = peer.distanceMeters
                )
                val marker = map.addMarker(
                    MarkerOptions()
                        .position(LatLng(peer.latitude, peer.longitude))
                        .icon(iconFactory.fromBitmap(peerBitmap))
                        .title("V2V: ${peer.behaviorType} (${peer.speedKmh.roundToInt()} km/h)")
                )
                peerVehicleMarkersList.add(marker)
            }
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

                    appliedLayerMode = mapLayerMode
                    applyMapStyle(map, mapLayerMode) {
                        styleLoadedEpoch++
                    }

                    val initialCam = CameraPosition.Builder()
                        .target(LatLng(safeLat, safeLon))
                        .zoom(mapLayerMode.defaultZoom)
                        .tilt(mapLayerMode.defaultPitch)
                        .bearing(carBearing.toDouble())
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

private fun createPeerVehicleMarkerBitmap(
    behaviorType: String,
    speedKmh: Double,
    distanceMeters: Double
): Bitmap {
    val width = 300
    val height = 86
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val themeColor = when {
        behaviorType.contains("RECKLESS", ignoreCase = true) ||
            behaviorType.contains("SWERVING", ignoreCase = true) ->
            AndroidColor.parseColor("#DC2626") // Threat Red
        behaviorType.contains("LEARNER", ignoreCase = true) ->
            AndroidColor.parseColor("#7C3AED") // Purple Learner
        else ->
            AndroidColor.parseColor("#0284C7") // Blue Connected
    }

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = themeColor
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
    }

    val rect = RectF(6f, 6f, width - 6f, height - 6f)
    canvas.drawRoundRect(rect, 40f, 40f, bgPaint)
    canvas.drawRoundRect(rect, 40f, 40f, borderPaint)

    // Left Icon Aura Circle
    val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = themeColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(44f, height / 2f, 26f, circlePaint)

    val iconTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = 22f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val iconChar = when {
        behaviorType.contains("LEARNER", ignoreCase = true) -> "L"
        behaviorType.contains("RECKLESS", ignoreCase = true) -> "!"
        else -> "V"
    }
    canvas.drawText(iconChar, 44f, (height / 2f) + 8f, iconTextPaint)

    // Text Label: "Learner (L) • 65 km/h"
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#0F172A")
        textSize = 21f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val label = when {
        behaviorType.contains("LEARNER", ignoreCase = true) -> "Learner (L)"
        behaviorType.contains("RECKLESS", ignoreCase = true) -> "Reckless!"
        else -> "V2V Vehicle"
    }
    canvas.drawText("$label • ${speedKmh.roundToInt()} km/h", 80f, 36f, titlePaint)

    // Subtitle: "240m ahead"
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = themeColor
        textSize = 19f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawText("${distanceMeters.roundToInt()}m ahead", 80f, 64f, subPaint)

    return bitmap
}
