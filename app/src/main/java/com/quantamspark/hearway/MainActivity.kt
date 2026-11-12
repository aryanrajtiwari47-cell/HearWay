package com.quantamspark.hearway

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.quantamspark.hearway.core.audio.VoiceAlertManager
import com.quantamspark.hearway.core.data.CorridorCacheRepository
import com.quantamspark.hearway.core.data.local.HearWayDatabase
import com.quantamspark.hearway.core.location.HearWayLocationForegroundService
import com.quantamspark.hearway.core.navigation.HearWayRoutingAndSearchEngine
import com.quantamspark.hearway.core.navigation.PlaceSearchResult
import com.quantamspark.hearway.core.network.NetworkMonitor
import com.quantamspark.hearway.core.network.RetrofitClient
import com.quantamspark.hearway.core.security.SecurityAndModeManager
import com.quantamspark.hearway.core.sensors.ZeroTouchAnomalyAndV2vEngine
import com.quantamspark.hearway.ui.AnomalyThreatTier
import com.quantamspark.hearway.ui.EvaluatedHazardUiModel
import com.quantamspark.hearway.ui.HearWayLiveMapCanvas
import com.quantamspark.hearway.ui.HearWayMapLayerMode
import com.quantamspark.hearway.ui.theme.HearWayPalette
import com.quantamspark.hearway.ui.theme.HearWayTheme
import com.quantamspark.hearway.ui.viewmodel.HearWayUiState
import com.quantamspark.hearway.ui.viewmodel.HearWayViewModel
import com.quantamspark.hearway.ui.viewmodel.NavigationStage
import com.quantamspark.hearway.ui.viewmodel.V2vBehaviorType
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private lateinit var voiceAlertManager: VoiceAlertManager
    private lateinit var viewModel: HearWayViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        voiceAlertManager = VoiceAlertManager(applicationContext)
        val networkMonitor = NetworkMonitor(applicationContext)
        val securityManager = SecurityAndModeManager(applicationContext)
        val database = HearWayDatabase.getInstance(applicationContext)
        val routingEngine = HearWayRoutingAndSearchEngine()
        val zeroTouchEngine = ZeroTouchAnomalyAndV2vEngine(applicationContext)

        val repository = CorridorCacheRepository(
            context = applicationContext,
            hazardDao = database.hazardDao(),
            apiService = RetrofitClient.apiService,
            networkMonitor = networkMonitor,
            securityManager = securityManager
        )

        viewModel = HearWayViewModel(
            repository = repository,
            voiceAlertManager = voiceAlertManager,
            routingEngine = routingEngine,
            zeroTouchEngine = zeroTouchEngine
        )

        setContent {
            HearWayTheme(darkTheme = false) {
                HearWayGoogleMapsRoot(viewModel = viewModel)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::voiceAlertManager.isInitialized) {
            voiceAlertManager.shutdown()
        }
    }
}

@Composable
fun HearWayGoogleMapsRoot(viewModel: HearWayViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            HearWayLocationForegroundService.startService(context)
        }
    }

    LaunchedEffect(Unit) {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (hasFine) {
            HearWayLocationForegroundService.startService(context)
        } else {
            val list = mutableListOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                list.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            permissionLauncher.launch(list.toTypedArray())
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (uiState.stage == NavigationStage.ROUTE_PREVIEW_PRECACHE ||
            uiState.stage == NavigationStage.ACTIVE_DRIVING_COCKPIT
        ) {
            HearWayLiveMapCanvas(
                carLat = uiState.carLat,
                carLon = uiState.carLon,
                carBearing = uiState.bearingDegrees,
                activeGeofenceMeters = uiState.activeGeofenceMeters,
                evaluatedHazards = uiState.evaluatedHazards,
                routeWaypoints = uiState.activeRoute.polylineCoordinates,
                mapLayerMode = uiState.mapLayerMode,
                recenterTrigger = uiState.recenterTrigger,
                onHazardPinClicked = { hazard ->
                    Toast.makeText(
                        context,
                        "${hazard.cleanTitle} (${hazard.trustConfidencePercent}% Trust) • ${hazard.distanceMeters.roundToInt()}m",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onMapLongClickToFlag = { lat, lon ->
                    viewModel.openReportSheetAt(lat, lon)
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        when (uiState.stage) {
            NavigationStage.ROUTE_PREVIEW_PRECACHE -> {
                Stage1DestinationAndPreCacheOverlay(
                    uiState = uiState,
                    onOpenDestinationSearch = { viewModel.toggleSearchSheet(true) },
                    onStartNavigation = { viewModel.startNavigationCockpit() },
                    onToggleLearnerMode = { viewModel.toggleLearnerBroadcastMode() },
                    onOpenSettings = { viewModel.openSettings() },
                    onResetCleanCorridorPins = {
                        viewModel.seedCleanSpacedNh5Corridor()
                        Toast.makeText(
                            context,
                            "NH-5 500m Corridor Pre-Cached (4 Verified Hazards)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            }

            NavigationStage.ACTIVE_DRIVING_COCKPIT -> {
                Stage2ActiveHighwayCockpitOverlay(
                    uiState = uiState,
                    onExitToPreview = { viewModel.returnToRoutePreview() },
                    onToggleAutoDriveDemo = { viewModel.toggleAutoDriveDemo() },
                    onSimulateImuJolt = { viewModel.triggerSimulatedImuJolt() },
                    onCycleDmsStatus = { viewModel.cycleDmsSimulationState() },
                    onToggleLayerMenu = { viewModel.toggleLayerMenu() },
                    onSelectLayer = { viewModel.selectMapLayerMode(it) },
                    onRecenter = { viewModel.recenterCamera() },
                    onOpenReportSheet = { viewModel.openReportSheetAt() },
                    onConfirmPlusOne = { hazardId ->
                        viewModel.confirmHazardPlusOne(hazardId)
                        Toast.makeText(
                            context,
                            "+1 Confirmed! 4-Pillar Trust Score incremented.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            }

            NavigationStage.SETTINGS_SCREEN -> {
                CleanSettingsScreen(
                    uiState = uiState,
                    onToggleAudio = { viewModel.toggleAudioAlerts(it) },
                    onToggleOffline = { viewModel.toggleOfflineMode(it) },
                    onClearAllPins = {
                        viewModel.clearAllHazardsFromDatabase()
                        Toast.makeText(context, "All anomaly tags wiped!", Toast.LENGTH_SHORT).show()
                    },
                    onRestoreNh5Corridor = {
                        viewModel.seedCleanSpacedNh5Corridor()
                        Toast.makeText(context, "Clean NH-5 Corridor pins restored!", Toast.LENGTH_SHORT).show()
                    },
                    onBack = { viewModel.returnToRoutePreview() }
                )
            }

            NavigationStage.ANDROID_AUTO_PREVIEW -> {
                viewModel.returnToRoutePreview()
            }
        }

        // Interactive "Where to?" Destination Search Overlay (Phase 1)
        AnimatedVisibility(
            visible = uiState.isSearchSheetExpanded,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            InteractiveDestinationSearchModal(
                query = uiState.searchQuery,
                suggestions = uiState.searchSuggestions,
                onQueryChanged = { viewModel.onSearchQueryChanged(it) },
                onSelectPlace = { place ->
                    viewModel.selectDestinationAndPreCache(place)
                    Toast.makeText(
                        context,
                        "Routing to ${place.title} via ${place.highwayTag}",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onClose = { viewModel.toggleSearchSheet(false) }
            )
        }

        // Stage 3: Zero-Glare Pitch-Black Critical Audio Alert Sheet
        AnimatedVisibility(
            visible = uiState.activeCriticalAlertHazard != null &&
                uiState.stage == NavigationStage.ACTIVE_DRIVING_COCKPIT,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            uiState.activeCriticalAlertHazard?.let { criticalHazard ->
                Stage3ZeroGlareCriticalAlertSheet(
                    hazard = criticalHazard,
                    onConfirmPlusOne = {
                        viewModel.confirmHazardPlusOne(criticalHazard.entity.hazardId)
                        Toast.makeText(
                            context,
                            "+1 Confirmed! Community trust score updated.",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onDismiss = { viewModel.dismissCriticalAlert() }
                )
            }
        }

        // Report Road Anomaly & V2V Behavior Modal Sheet
        AnimatedVisibility(
            visible = uiState.showReportBottomSheet,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            ReportAnomalyAndV2vModal(
                targetLat = uiState.pendingReportLat,
                targetLon = uiState.pendingReportLon,
                onClose = { viewModel.closeReportSheet() },
                onSubmitSurfaceHazard = { tier, details ->
                    viewModel.submitNewHazardReport(tier, details)
                    Toast.makeText(context, "Hazard pinned to highway corridor!", Toast.LENGTH_SHORT).show()
                },
                onTriggerV2vBeacon = { v2vType ->
                    viewModel.triggerV2vAdvisory(v2vType)
                    viewModel.closeReportSheet()
                    Toast.makeText(context, "V2V Beacon Broadcasted (60s TTL)", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

// ============================================================================
// INTERACTIVE "WHERE TO?" DESTINATION SEARCH MODAL (PHOTON + OSRM)
// ============================================================================
@Composable
fun InteractiveDestinationSearchModal(
    query: String,
    suggestions: List<PlaceSearchResult>,
    onQueryChanged: (String) -> Unit,
    onSelectPlace: (PlaceSearchResult) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Where to? (Highway Search)",
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                color = HearWayPalette.TextPrimary
            )
            IconButton(onClick = onClose) {
                Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChanged,
            leadingIcon = {
                Icon(imageVector = Icons.Default.Search, contentDescription = null)
            },
            placeholder = { Text("Search city, highway, or landmark (e.g., Gharuan, Ambala)") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Corridor Destinations & Live OSM Results",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = HearWayPalette.TextSecondary
        )

        Spacer(modifier = Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            suggestions.forEach { place ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectPlace(place) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(HearWayPalette.BrandBlueLight),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Place,
                                    contentDescription = null,
                                    tint = HearWayPalette.BrandBlue
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = place.title,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HearWayPalette.TextPrimary
                                )
                                Text(
                                    text = place.subtitle,
                                    fontSize = 12.5.sp,
                                    color = HearWayPalette.TextSecondary
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFDCFCE7)
                        ) {
                            Text(
                                text = place.highwayTag,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF047857),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// STAGE 1: GOOGLE MAPS-STYLE DESTINATION SEARCH & 500m CORRIDOR PRE-CACHE
// ============================================================================
@Composable
fun Stage1DestinationAndPreCacheOverlay(
    uiState: HearWayUiState,
    onOpenDestinationSearch: () -> Unit,
    onStartNavigation: () -> Unit,
    onToggleLearnerMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onResetCleanCorridorPins: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .align(Alignment.TopCenter),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(HearWayPalette.BrandBlue)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Current Location",
                                fontSize = 11.sp,
                                color = HearWayPalette.TextSecondary
                            )
                            Text(
                                text = uiState.activeRoute.originName,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = HearWayPalette.TextPrimary
                            )
                        }
                    }

                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = HearWayPalette.TextPrimary
                        )
                    }
                }

                Divider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = HearWayPalette.DividerSubtle
                )

                // Tapping Destination opens live Photon + OSRM Search Modal
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF8FAFC))
                        .clickable { onOpenDestinationSearch() }
                        .padding(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Place,
                            contentDescription = null,
                            tint = HearWayPalette.ThreatRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Destination (Tap to Search India)",
                                fontSize = 11.sp,
                                color = HearWayPalette.TextSecondary
                            )
                            Text(
                                text = uiState.activeRoute.destinationName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HearWayPalette.TextPrimary
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = HearWayPalette.BrandBlue
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // V2V Learner Mode Toggle + Weather Risk Chip
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (uiState.isBroadcastingLearnerMode) {
                            Color(0xFFEDE9FE)
                        } else {
                            Color(0xFFF1F5F9)
                        },
                        modifier = Modifier.clickable { onToggleLearnerMode() }
                    ) {
                        Text(
                            text = if (uiState.isBroadcastingLearnerMode) {
                                "🟣 Learner Beacon ON (100m Aura)"
                            } else {
                                "🎓 Broadcast as Learner (L)"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.isBroadcastingLearnerMode) {
                                Color(0xFF6D28D9)
                            } else {
                                HearWayPalette.TextPrimary
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (uiState.weatherRisk.isWetOrFoggy) Color(0xFFFEF3C7) else Color(0xFFECFDF5)
                    ) {
                        Text(
                            text = "☁️ ${uiState.weatherRisk.conditionSummary}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.weatherRisk.isWetOrFoggy) Color(0xFFB45309) else Color(0xFF047857),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFEFF6FF),
                        modifier = Modifier.clickable { onResetCleanCorridorPins() }
                    ) {
                        Text(
                            text = "↻ Refresh Corridor Pins",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HearWayPalette.BrandBlue,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Bottom Pre-Cache & Start Navigation CTA Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .align(Alignment.BottomCenter),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Route Corridor Pre-Cache",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = HearWayPalette.TextPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (uiState.isCorridorPreCached) Color(0xFFDCFCE7) else Color(0xFFFEF9C3)
                    ) {
                        Text(
                            text = if (uiState.isCorridorPreCached) "100% Ready" else "Pre-Caching...",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (uiState.isCorridorPreCached) Color(0xFF15803D) else Color(0xFF854D0E),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "${uiState.evaluatedHazards.size} Hazards along Route • 500m Offline SQLite Buffer Cached",
                    fontSize = 13.5.sp,
                    color = HearWayPalette.TextSecondary,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (uiState.isCorridorPreCached) Color(0xFF16A34A) else Color(0xFFCA8A04),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    LinearProgressIndicator(
                        progress = uiState.preCacheProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFF16A34A),
                        trackColor = Color(0xFFDCFCE7)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "4-Pillar Fusion: OSM Overpass + IMU Jolts + Ghost-Braking + Crowd Votes",
                    fontSize = 11.5.sp,
                    color = HearWayPalette.BrandBlue,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onStartNavigation,
                    enabled = !uiState.isComputingRoute,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = HearWayPalette.BrandBlue)
                ) {
                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (uiState.isComputingRoute) "Computing OSRM Route..." else "Start Navigation (${uiState.remainingEtaMinutes} min • ${uiState.remainingDistanceKm})",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// ============================================================================
// STAGE 2: ACTIVE GOOGLE MAPS-STYLE HIGHWAY COCKPIT
// ============================================================================
@Composable
fun Stage2ActiveHighwayCockpitOverlay(
    uiState: HearWayUiState,
    onExitToPreview: () -> Unit,
    onToggleAutoDriveDemo: () -> Unit,
    onSimulateImuJolt: () -> Unit,
    onCycleDmsStatus: () -> Unit,
    onToggleLayerMenu: () -> Unit,
    onSelectLayer: (HearWayMapLayerMode) -> Unit,
    onRecenter: () -> Unit,
    onOpenReportSheet: () -> Unit,
    onConfirmPlusOne: (String) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top Google Maps Highway Signboard Green Banner
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF047857)),
                elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = onExitToPreview,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowBack,
                                    contentDescription = "Back to Route Preview",
                                    tint = Color.White
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = uiState.activeRoute.primaryHighwayCode,
                                    color = Color.White,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "In ${uiState.distanceToNextTurnMeters}m: ${uiState.nextTurnInstruction}",
                                    color = Color(0xFFD1FAE5),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            // Instant IMU Jolt Simulation Button
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFF59E0B),
                                modifier = Modifier.clickable { onSimulateImuJolt() }
                            ) {
                                Text(
                                    text = "⚡ Jolt",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                                )
                            }

                            // Indoor Auto-Drive Demo Button
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (uiState.isAutoDriveDemoRunning) {
                                    Color(0xFFFEF08A)
                                } else {
                                    Color.White.copy(alpha = 0.2f)
                                },
                                modifier = Modifier.clickable { onToggleAutoDriveDemo() }
                            ) {
                                Text(
                                    text = if (uiState.isAutoDriveDemoRunning) "⏸ Demo" else "▶ Demo",
                                    color = if (uiState.isAutoDriveDemoRunning) Color(0xFF0F172A) else Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Status Chips: DMS + Radar + Live G-Force
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (uiState.dmsStatus.isWarning) Color(0xFFEF4444) else Color(0xFF065F46),
                            modifier = Modifier.clickable { onCycleDmsStatus() }
                        ) {
                            Text(
                                text = "👁️ ${uiState.dmsStatus.label}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF065F46)
                        ) {
                            Text(
                                text = "Radar: ${uiState.activeGeofenceMeters.roundToInt()}m • ${uiState.mapLayerMode.badgeLabel}",
                                color = Color(0xFFA7F3D0),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (uiState.liveVerticalGForce >= 1.8f) Color(0xFFDC2626) else Color(0xFF065F46)
                        ) {
                            Text(
                                text = "⚡ ${uiState.liveVerticalGForce}g (IMU Z)",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Phase 2: Live Passive IMU Jolt Auto-Detected Toast Banner
            AnimatedVisibility(visible = uiState.lastAutoDetectedJoltBanner != null) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEA580C)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = uiState.lastAutoDetectedJoltBanner.orEmpty(),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }

            // V2V Behavioral Sub-Banner
            AnimatedVisibility(visible = uiState.activeV2vAdvisory != V2vBehaviorType.NONE) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = uiState.activeV2vAdvisory.badgeColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "V2V BEACON • ${uiState.activeV2vAdvisory.title}",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = uiState.activeV2vAdvisory.subtitle,
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
            }
        }

        // Layer Switcher Dropdown Card
        AnimatedVisibility(
            visible = uiState.showLayerMenu,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 160.dp, end = 16.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier.width(220.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    HearWayMapLayerMode.values().forEach { mode ->
                        val selected = mode == uiState.mapLayerMode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) HearWayPalette.BrandBlueLight else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLayer(mode) }
                        ) {
                            Text(
                                text = mode.displayName,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (selected) HearWayPalette.BrandBlue else HearWayPalette.TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom-Left Google Maps Circular Speedometer
        Surface(
            shape = CircleShape,
            color = Color.White,
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 106.dp)
                .size(72.dp)
                .border(
                    width = 3.dp,
                    color = if (uiState.speedKmh > 80f) HearWayPalette.ThreatRed else HearWayPalette.BrandBlue,
                    shape = CircleShape
                )
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "${uiState.speedKmh.roundToInt()}",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (uiState.speedKmh > 80f) HearWayPalette.ThreatRed else HearWayPalette.TextPrimary
                )
                Text(
                    text = "km/h",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = HearWayPalette.TextSecondary
                )
            }
        }

        // Right-Side Floating Action Stack
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 106.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FloatingActionButton(
                onClick = onRecenter,
                shape = CircleShape,
                containerColor = Color.White,
                contentColor = HearWayPalette.TextPrimary,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(imageVector = Icons.Default.LocationOn, contentDescription = "Recenter GPS")
            }

            FloatingActionButton(
                onClick = onToggleLayerMenu,
                shape = CircleShape,
                containerColor = Color.White,
                contentColor = HearWayPalette.BrandBlue,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(imageVector = Icons.Default.Layers, contentDescription = "Layer Switcher")
            }

            FloatingActionButton(
                onClick = onOpenReportSheet,
                shape = CircleShape,
                containerColor = Color(0xFFEA580C),
                contentColor = Color.White,
                modifier = Modifier.size(52.dp)
            ) {
                Icon(imageVector = Icons.Default.Warning, contentDescription = "Report Hazard / V2V")
            }
        }

        // Bottom Google Maps ETA & Nearest Hazard Bar
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .align(Alignment.BottomCenter),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ETA ${uiState.remainingEtaMinutes} min • ${uiState.remainingDistanceKm}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF047857)
                    )
                    val nearest = uiState.nearestHazard
                    Text(
                        text = if (nearest != null) {
                            "Next: ${nearest.cleanTitle} (${nearest.distanceMeters.roundToInt()}m ahead)"
                        } else {
                            "Corridor Clear • 0 Immediate Threats"
                        },
                        fontSize = 13.sp,
                        color = HearWayPalette.TextSecondary,
                        fontWeight = FontWeight.Medium
                    )
                }

                uiState.nearestHazard?.let { nearest ->
                    Button(
                        onClick = { onConfirmPlusOne(nearest.entity.hazardId) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = HearWayPalette.BrandBlue)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ThumbUp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("+1 (${nearest.entity.confirmationsCount})", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ============================================================================
// STAGE 3: ZERO-GLARE PITCH-BLACK AUDIO-FIRST ALERT & CONSENSUS SHEET
// ============================================================================
@Composable
fun Stage3ZeroGlareCriticalAlertSheet(
    hazard: EvaluatedHazardUiModel,
    onConfirmPlusOne: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF060911)),
        elevation = CardDefaults.cardElevation(defaultElevation = 18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "AUDIO-FIRST CRITICAL ALERT",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(HearWayPalette.ThreatRed),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(38.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = hazard.cleanTitle,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )

            Text(
                text = "• ${hazard.distanceMeters.roundToInt()} m ahead",
                color = HearWayPalette.ThreatRed,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "${hazard.trustSummaryLabel} • ${hazard.locationSubtitle}",
                color = Color(0xFFCBD5E1),
                fontSize = 12.5.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF111827)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = HearWayPalette.ThreatRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Playing hands-free voice alert...",
                        color = Color(0xFFE2E8F0),
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onConfirmPlusOne,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = HearWayPalette.ThreatRed)
                ) {
                    Icon(imageVector = Icons.Default.ThumbUp, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("+1 Confirm", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Dismiss", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ============================================================================
// REPORT ROAD ANOMALY + V2V BEHAVIOR MODAL
// ============================================================================
@Composable
fun ReportAnomalyAndV2vModal(
    targetLat: Double,
    targetLon: Double,
    onClose: () -> Unit,
    onSubmitSurfaceHazard: (AnomalyThreatTier, String) -> Unit,
    onTriggerV2vBeacon: (V2vBehaviorType) -> Unit
) {
    var selectedTier by remember { mutableStateOf(AnomalyThreatTier.RED_CRITICAL) }
    var notes by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Report Road or V2V Anomaly",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = HearWayPalette.TextPrimary
                )
                IconButton(onClick = onClose) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                }
            }

            Text(
                text = String.format("GPS Locked: %.4f, %.4f (Corridor Point)", targetLat, targetLon),
                fontSize = 13.sp,
                color = HearWayPalette.TextSecondary
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "1. Static Road Surface Hazard",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = HearWayPalette.TextPrimary
            )

            Spacer(modifier = Modifier.height(8.dp))

            listOf(
                Triple(AnomalyThreatTier.RED_CRITICAL, "Critical Hazard", "Unmarked speed breaker, deep crater"),
                Triple(AnomalyThreatTier.YELLOW_CAUTION, "Caution Zone", "Construction, lane diversion, waterlogging"),
                Triple(AnomalyThreatTier.BLUE_ADVISORY, "Surface Issue", "Minor pothole, road debris")
            ).forEach { (tier, title, sub) ->
                val isSelected = selectedTier == tier
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) tier.primaryColor else HearWayPalette.DividerSubtle,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { selectedTier = tier },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(tier.primaryColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (tier == AnomalyThreatTier.BLUE_ADVISORY) {
                                    Icons.Default.Info
                                } else {
                                    Icons.Default.Warning
                                },
                                contentDescription = null,
                                tint = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(sub, fontSize = 12.5.sp, color = HearWayPalette.TextSecondary)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "2. Moving Vehicle Behavior (V2V 60s Beacon)",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = HearWayPalette.TextPrimary
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onTriggerV2vBeacon(V2vBehaviorType.LEARNER_AHEAD) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("🟣 Learner Ahead", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }

                OutlinedButton(
                    onClick = { onTriggerV2vBeacon(V2vBehaviorType.RECKLESS_APPROACHING) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("🔴 Reckless Driver", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 100) notes = it },
                placeholder = { Text("Voice or text note (e.g. Left lane near Kharar flyover)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
        }

        Button(
            onClick = { onSubmitSurfaceHazard(selectedTier, notes) },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HearWayPalette.BrandBlue)
        ) {
            Icon(imageVector = Icons.Default.Send, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Pin Road Hazard to Corridor", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun CleanSettingsScreen(
    uiState: HearWayUiState,
    onToggleAudio: (Boolean) -> Unit,
    onToggleOffline: (Boolean) -> Unit,
    onClearAllPins: () -> Unit,
    onRestoreNh5Corridor: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HearWayPalette.BackgroundLight)
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back")
            }
            Text("HearWay Settings", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hands-Free Voice TTS Alerts", fontWeight = FontWeight.Bold)
                    Switch(
                        checked = uiState.audioAlertsEnabled,
                        onCheckedChange = onToggleAudio,
                        colors = SwitchDefaults.colors(checkedTrackColor = HearWayPalette.BrandBlue)
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Strict Offline SQLite Mode", fontWeight = FontWeight.Bold)
                    Switch(
                        checked = uiState.forceOfflineSqliteMode,
                        onCheckedChange = onToggleOffline,
                        colors = SwitchDefaults.colors(checkedTrackColor = HearWayPalette.BrandBlue)
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onClearAllPins() }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Clear All Anomaly Pins",
                        color = HearWayPalette.ThreatRed,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        tint = HearWayPalette.ThreatRed
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onRestoreNh5Corridor() }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Restore Clean NH-5 Demo Corridor (4 Pins)",
                        color = HearWayPalette.BrandBlue,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
