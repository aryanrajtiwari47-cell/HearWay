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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import com.quantamspark.hearway.core.audio.HandsFreeVoiceTagEngine
import com.quantamspark.hearway.core.audio.VoiceAlertManager
import com.quantamspark.hearway.core.data.CorridorCacheRepository
import com.quantamspark.hearway.core.data.local.HearWayDatabase
import com.quantamspark.hearway.core.dms.DriverFatigueAndThermalEngine
import com.quantamspark.hearway.core.dms.LiveCameraDmsAnalyzer
import com.quantamspark.hearway.core.location.HearWayLocationForegroundService
import com.quantamspark.hearway.core.navigation.HearWayRoutingAndSearchEngine
import com.quantamspark.hearway.core.network.NetworkMonitor
import com.quantamspark.hearway.core.network.OfflineOutboxSyncWorker
import com.quantamspark.hearway.core.network.RetrofitClient
import com.quantamspark.hearway.core.security.SecurityAndModeManager
import com.quantamspark.hearway.core.sensors.ZeroTouchAnomalyAndV2vEngine
import com.quantamspark.hearway.ui.HearWayLiveMapCanvas
import com.quantamspark.hearway.ui.screens.CleanSettingsScreen
import com.quantamspark.hearway.ui.screens.InteractiveDestinationSearchModal
import com.quantamspark.hearway.ui.screens.Phase4AndroidAutoSplitScreenCockpit
import com.quantamspark.hearway.ui.screens.ReportAnomalyAndV2vModal
import com.quantamspark.hearway.ui.screens.Stage1DestinationAndPreCacheOverlay
import com.quantamspark.hearway.ui.screens.Stage2ActiveHighwayCockpitOverlay
import com.quantamspark.hearway.ui.screens.Stage3ZeroGlareCriticalAlertSheet
import com.quantamspark.hearway.ui.theme.HearWayTheme
import com.quantamspark.hearway.ui.viewmodel.HearWayViewModel
import com.quantamspark.hearway.ui.viewmodel.NavigationStage
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private lateinit var voiceAlertManager: VoiceAlertManager
    private lateinit var voiceTagEngine: HandsFreeVoiceTagEngine
    private lateinit var dmsEngine: DriverFatigueAndThermalEngine
    private lateinit var liveCameraDmsAnalyzer: LiveCameraDmsAnalyzer
    private lateinit var viewModel: HearWayViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        voiceAlertManager = VoiceAlertManager(applicationContext)
        voiceTagEngine = HandsFreeVoiceTagEngine(applicationContext)
        dmsEngine = DriverFatigueAndThermalEngine(applicationContext)
        liveCameraDmsAnalyzer = LiveCameraDmsAnalyzer(applicationContext, dmsEngine)
        OfflineOutboxSyncWorker.enqueueWhenNetworkAvailable(applicationContext)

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
            voiceTagEngine = voiceTagEngine,
            routingEngine = routingEngine,
            zeroTouchEngine = zeroTouchEngine,
            dmsEngine = dmsEngine
        )

        setContent {
            HearWayTheme(darkTheme = false) {
                HearWayGoogleMapsRoot(
                    viewModel = viewModel,
                    liveCameraDmsAnalyzer = liveCameraDmsAnalyzer
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::liveCameraDmsAnalyzer.isInitialized) liveCameraDmsAnalyzer.shutdown()
        if (::dmsEngine.isInitialized) dmsEngine.stopBackgroundMonitoring()
        if (::voiceTagEngine.isInitialized) voiceTagEngine.shutdown()
        if (::voiceAlertManager.isInitialized) voiceAlertManager.shutdown()
    }
}

@Composable
fun HearWayGoogleMapsRoot(
    viewModel: HearWayViewModel,
    liveCameraDmsAnalyzer: LiveCameraDmsAnalyzer
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            HearWayLocationForegroundService.startService(context)
        }
        if (perms[Manifest.permission.CAMERA] == true) {
            liveCameraDmsAnalyzer.startFrontCameraDms(lifecycleOwner)
        }
    }

    LaunchedEffect(Unit) {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val hasCamera = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (hasCamera) {
            liveCameraDmsAnalyzer.startFrontCameraDms(lifecycleOwner)
        }

        if (hasFine) {
            HearWayLocationForegroundService.startService(context)
        } else {
            val list = mutableListOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.CAMERA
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
                trafficSegments = uiState.activeRoute.trafficSegments,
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
                modifier = Modifier.fillMaxSize(),
                nearbyV2vVehicles = uiState.nearbyV2vVehicles
            )
        }

        when (uiState.stage) {
            NavigationStage.ROUTE_PREVIEW_PRECACHE -> {
                Stage1DestinationAndPreCacheOverlay(
                    uiState = uiState,
                    onOpenDestinationSearch = { viewModel.toggleSearchSheet(true) },
                    onStartNavigation = { viewModel.startNavigationCockpit() },
                    onOpenAndroidAutoHeadUnit = { viewModel.openAndroidAutoHeadUnitPreview() },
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
                    onStartVoiceTagging = { viewModel.startHandsFreeVoiceTagging(false) },
                    onSimulateVoiceTag = { viewModel.triggerSimulatedVoiceTag(false) },
                    onCycleDmsStatus = { viewModel.cycleDmsSimulationState() },
                    onOpenAndroidAutoHeadUnit = { viewModel.openAndroidAutoHeadUnitPreview() },
                    onToggleLayerMenu = { viewModel.toggleLayerMenu() },
                    onSelectLayer = { viewModel.selectMapLayerMode(it) },
                    onRecenter = { viewModel.recenterCamera() },
                    onOpenReportSheet = { viewModel.openReportSheetAt() },
                    onConfirmPlusOne = { hazardId ->
                        viewModel.confirmHazardPlusOne(hazardId)
                        Toast.makeText(
                            context,
                            "+1 Vote Recorded (1-Vote-Per-Device Enforced)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            }

            NavigationStage.ANDROID_AUTO_PREVIEW -> {
                Phase4AndroidAutoSplitScreenCockpit(
                    uiState = uiState,
                    onExitCarScreen = { viewModel.startNavigationCockpit() },
                    onToggleAutoDriveDemo = { viewModel.toggleAutoDriveDemo() },
                    onStartVoiceTagging = { viewModel.startHandsFreeVoiceTagging(false) },
                    onCycleDmsStatus = { viewModel.cycleDmsSimulationState() },
                    onConfirmPlusOne = { hazardId ->
                        viewModel.confirmHazardPlusOne(hazardId)
                        Toast.makeText(context, "Android Auto +1 Confirmed!", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            NavigationStage.SETTINGS_SCREEN -> {
                CleanSettingsScreen(
                    uiState = uiState,
                    onToggleAudio = { viewModel.toggleAudioAlerts(it) },
                    onToggleOffline = { viewModel.toggleOfflineMode(it) },
                    onToggleVehicleVisibility = { viewModel.toggleVehicleVisibility(it) },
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
        }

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
                    priorityLabel = uiState.activeAudioPriorityTier.label,
                    isListeningForVoice = uiState.voiceListenStatus.isListening,
                    onConfirmPlusOne = {
                        viewModel.confirmHazardPlusOne(criticalHazard.entity.hazardId)
                        Toast.makeText(context, "+1 Confirmed!", Toast.LENGTH_SHORT).show()
                    },
                    onVoiceConfirm = {
                        viewModel.startHandsFreeVoiceTagging(forConfirmationOnly = true)
                    },
                    onDismiss = { viewModel.dismissCriticalAlert() }
                )
            }
        }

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
