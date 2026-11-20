package com.quantamspark.hearway

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import com.quantamspark.hearway.ui.screens.DemoSimulationLabScreen
import com.quantamspark.hearway.ui.screens.InteractiveDestinationSearchModal
import com.quantamspark.hearway.ui.screens.Phase4AndroidAutoSplitScreenCockpit
import com.quantamspark.hearway.ui.screens.ReportAnomalyAndV2vModal
import com.quantamspark.hearway.ui.screens.Stage0OnboardingScreen
import com.quantamspark.hearway.ui.screens.Stage1DestinationAndPreCacheOverlay
import com.quantamspark.hearway.ui.screens.Stage2ActiveHighwayCockpitOverlay
import com.quantamspark.hearway.ui.screens.Stage3ZeroGlareCriticalAlertSheet
import com.quantamspark.hearway.ui.theme.HearWayPalette
import com.quantamspark.hearway.ui.theme.HearWayTheme
import com.quantamspark.hearway.ui.viewmodel.HearWayViewModel
import com.quantamspark.hearway.ui.viewmodel.NavigationStage
import androidx.lifecycle.ViewModelProvider
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private lateinit var voiceAlertManager: VoiceAlertManager
    private lateinit var voiceTagEngine: HandsFreeVoiceTagEngine
    private lateinit var dmsEngine: DriverFatigueAndThermalEngine
    private lateinit var liveCameraDmsAnalyzer: LiveCameraDmsAnalyzer
    private lateinit var zeroTouchEngine: ZeroTouchAnomalyAndV2vEngine
    private lateinit var viewModel: HearWayViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        voiceAlertManager = VoiceAlertManager(applicationContext)
        voiceTagEngine = HandsFreeVoiceTagEngine(applicationContext)
        dmsEngine = DriverFatigueAndThermalEngine(applicationContext)
        liveCameraDmsAnalyzer = LiveCameraDmsAnalyzer(applicationContext, dmsEngine)
        zeroTouchEngine = ZeroTouchAnomalyAndV2vEngine(applicationContext)

        val networkMonitor = NetworkMonitor(applicationContext)
        val securityManager = SecurityAndModeManager(applicationContext)
        val database = HearWayDatabase.getInstance(applicationContext)
        val routingEngine = HearWayRoutingAndSearchEngine()

        val repository = CorridorCacheRepository(
            context = applicationContext,
            hazardDao = database.hazardDao(),
            apiService = RetrofitClient.apiService,
            networkMonitor = networkMonitor,
            securityManager = securityManager
        )

        val factory = HearWayViewModel.provideFactory(
            context = applicationContext,
            repository = repository,
            securityManager = securityManager,
            voiceAlertManager = voiceAlertManager,
            voiceTagEngine = voiceTagEngine,
            routingEngine = routingEngine,
            zeroTouchEngine = zeroTouchEngine,
            dmsEngine = dmsEngine
        )
        viewModel = ViewModelProvider(this, factory)[HearWayViewModel::class.java]

        OfflineOutboxSyncWorker.enqueueWhenNetworkAvailable(applicationContext)

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            HearWayTheme(darkTheme = uiState.nightModeOledEnabled) {
                HearWayGoogleMapsRoot(
                    viewModel = viewModel,
                    liveCameraDmsAnalyzer = liveCameraDmsAnalyzer
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (::viewModel.isInitialized &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_HEADSETHOOK) &&
            viewModel.uiState.value.vehicleProfile == com.quantamspark.hearway.core.security.VehicleProfile.TWO_WHEELER &&
            viewModel.uiState.value.stage == NavigationStage.ACTIVE_DRIVING_COCKPIT
        ) {
            viewModel.handleHardwareConfirmOrReportTrigger()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            if (::zeroTouchEngine.isInitialized) zeroTouchEngine.stopPassiveMonitoring()
            if (::liveCameraDmsAnalyzer.isInitialized) liveCameraDmsAnalyzer.shutdown()
            if (::dmsEngine.isInitialized) dmsEngine.stopBackgroundMonitoring()
            if (::voiceTagEngine.isInitialized) voiceTagEngine.shutdown()
            if (::voiceAlertManager.isInitialized) voiceAlertManager.shutdown()
        }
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
    var showAnimatedSplash by rememberSaveable { mutableStateOf(true) }

    // Intercept Android system Back button / gesture so overlays and sub-screens close cleanly instead of exiting the app
    val hasInternalBackTarget = uiState.isSearchSheetExpanded ||
        uiState.showReportBottomSheet ||
        uiState.showLayerMenu ||
        (uiState.activeCriticalAlertHazard != null && uiState.stage == NavigationStage.ACTIVE_DRIVING_COCKPIT) ||
        uiState.stage == NavigationStage.SETTINGS_SCREEN ||
        uiState.stage == NavigationStage.DEMO_MODE_LAB ||
        uiState.stage == NavigationStage.ACTIVE_DRIVING_COCKPIT ||
        uiState.stage == NavigationStage.ANDROID_AUTO_PREVIEW ||
        (uiState.stage == NavigationStage.ONBOARDING_WALKTHROUGH && uiState.hasCompletedOnboarding)

    BackHandler(enabled = hasInternalBackTarget) {
        when {
            uiState.isSearchSheetExpanded -> viewModel.toggleSearchSheet(false)
            uiState.showReportBottomSheet -> viewModel.closeReportSheet()
            uiState.showLayerMenu -> viewModel.toggleLayerMenu()
            uiState.activeCriticalAlertHazard != null && uiState.stage == NavigationStage.ACTIVE_DRIVING_COCKPIT ->
                viewModel.dismissCriticalAlert()
            uiState.stage == NavigationStage.ANDROID_AUTO_PREVIEW -> viewModel.startNavigationCockpit()
            uiState.stage == NavigationStage.SETTINGS_SCREEN ||
                uiState.stage == NavigationStage.DEMO_MODE_LAB ||
                uiState.stage == NavigationStage.ACTIVE_DRIVING_COCKPIT ||
                (uiState.stage == NavigationStage.ONBOARDING_WALKTHROUGH && uiState.hasCompletedOnboarding) ->
                viewModel.returnToRoutePreview()
        }
    }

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

    // Request hardware permissions only AFTER user accepts the Safety & Privacy Consent card
    LaunchedEffect(uiState.showPrivacyConsentModal) {
        if (uiState.showPrivacyConsentModal) return@LaunchedEffect

        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCamera = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (hasFine) {
            HearWayLocationForegroundService.startService(context)
        }
        if (hasCamera) {
            liveCameraDmsAnalyzer.startFrontCameraDms(lifecycleOwner)
        }

        if (!hasFine || !hasCamera) {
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
            uiState.stage == NavigationStage.ACTIVE_DRIVING_COCKPIT ||
            uiState.stage == NavigationStage.DEMO_MODE_LAB
        ) {
            HearWayLiveMapCanvas(
                carLat = uiState.carLat,
                carLon = uiState.carLon,
                carBearing = uiState.bearingDegrees,
                activeGeofenceMeters = uiState.activeGeofenceMeters,
                evaluatedHazards = uiState.evaluatedHazards,
                nearbyPeerVehicles = uiState.nearbyPeerVehicles,
                routeWaypoints = if (uiState.isFreeRideMode) emptyList() else uiState.activeRoute.polylineCoordinates,
                trafficSegments = if (uiState.isFreeRideMode) emptyList() else uiState.activeRoute.trafficSegments,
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

        AnimatedContent(
            targetState = uiState.stage,
            transitionSpec = {
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.985f, animationSpec = tween(220, easing = FastOutSlowInEasing)))
                    .togetherWith(fadeOut(tween(150)))
            },
            label = "stageTransition"
        ) { currentStage ->
            when (currentStage) {
            NavigationStage.ROUTE_PREVIEW_PRECACHE -> {
                Stage1DestinationAndPreCacheOverlay(
                    uiState = uiState,
                    onOpenDestinationSearch = { viewModel.toggleSearchSheet(true) },
                    onStartNavigation = { viewModel.startNavigationCockpit() },
                    onStartFreeRide = { viewModel.startFreeRideNavigation() },
                    onToggleFreeRideMode = { viewModel.toggleFreeRideMode(it) },
                    onSelectVehicleProfile = { viewModel.setVehicleProfile(it) },
                    onToggleNightMode = { viewModel.toggleNightModeOled(it) },
                    onOpenDemoLab = { viewModel.openDemoSimulationLab() },
                    onOpenAndroidAutoHeadUnit = { viewModel.openAndroidAutoHeadUnitPreview() },
                    onToggleLearnerMode = { viewModel.toggleLearnerBroadcastMode() },
                    onOpenSettings = { viewModel.openSettings() },
                    onRecenter = { viewModel.recenterCamera() },
                    onToggleLayerMenu = { viewModel.toggleLayerMenu() },
                    onSelectLayer = { viewModel.selectMapLayerMode(it) },
                    onStartVoiceTagging = { viewModel.startHandsFreeVoiceTagging(false) },
                    onOpenReportSheet = { viewModel.openReportSheetAt(uiState.carLat, uiState.carLon) }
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
                    },
                    onOpenDemoLab = { viewModel.openDemoSimulationLab() }
                )
            }

            NavigationStage.DEMO_MODE_LAB -> {
                DemoSimulationLabScreen(
                    uiState = uiState,
                    onBack = { viewModel.returnToRoutePreview() },
                    onLaunchCockpit = { viewModel.startNavigationCockpit() },
                    onToggleAutoDriveDemo = { viewModel.toggleAutoDriveDemo() },
                    onSimulateImuJolt = {
                        viewModel.triggerSimulatedImuJolt()
                        Toast.makeText(context, "2.8g Pothole Jolt Injected!", Toast.LENGTH_SHORT).show()
                    },
                    onStartVoiceTagging = { viewModel.startHandsFreeVoiceTagging(false) },
                    onSimulateVoiceTag = { viewModel.triggerSimulatedVoiceTag(false) },
                    onCycleDmsStatus = { viewModel.cycleDmsSimulationState() },
                    onToggleLearnerMode = { viewModel.toggleLearnerBroadcastMode() },
                    onRestoreNh5Corridor = {
                        viewModel.seedCleanSpacedNh5Corridor()
                        Toast.makeText(context, "Clean NH-5 Corridor Restored!", Toast.LENGTH_SHORT).show()
                    },
                    onClearAllPins = {
                        viewModel.clearAllHazardsFromDatabase()
                        Toast.makeText(context, "All anomaly tags wiped!", Toast.LENGTH_SHORT).show()
                    },
                    onToggleCsvRecording = {
                        val msg = viewModel.toggleCsvDriveRecording()
                        Toast.makeText(context, "ML Logger: $msg", Toast.LENGTH_SHORT).show()
                    },
                    onSimulateHardBrakeV2v = {
                        viewModel.simulateDtiHardBrakeV2v()
                        Toast.makeText(context, "DTI Demo: V2V Hard-Brake Ahead (45m)", Toast.LENGTH_SHORT).show()
                    },
                    onSimulateTollPlaza = {
                        viewModel.simulateDtiUpcomingToll()
                        Toast.makeText(context, "DTI Demo: Toll Plaza 800m Ahead", Toast.LENGTH_SHORT).show()
                    },
                    onSimulateTrafficJam = {
                        viewModel.simulateDtiTrafficJam()
                        Toast.makeText(context, "DTI Demo: Heavy Traffic Jam 1.2km Ahead", Toast.LENGTH_SHORT).show()
                    },
                    onSimulateDenseFog = {
                        viewModel.simulateDtiDenseFog()
                        Toast.makeText(context, "DTI Demo: Dense Fog Visibility Toggled", Toast.LENGTH_SHORT).show()
                    },
                    onClearDemoScenarios = {
                        viewModel.clearDtiDemoScenarios()
                        Toast.makeText(context, "DTI Demo Scenarios Reset", Toast.LENGTH_SHORT).show()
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
                    onToggleV2vVisibility = { enabled ->
                        viewModel.toggleV2vVehicleVisibility(enabled)
                        Toast.makeText(
                            context,
                            if (enabled) "V2V Vehicle Visibility ON" else "V2V Vehicle Visibility OFF (Hazards remain permanent)",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onSelectVehicleProfile = { profile ->
                        viewModel.setVehicleProfile(profile)
                        Toast.makeText(
                            context,
                            "Profile: ${profile.label}",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onToggleNightMode = { enabled ->
                        viewModel.toggleNightModeOled(enabled)
                    },
                    onToggleLearnerMode = { viewModel.toggleLearnerBroadcastMode() },
                    onOpenAndroidAutoHeadUnit = { viewModel.openAndroidAutoHeadUnitPreview() },
                    onOpenDemoLab = { viewModel.openDemoSimulationLab() },
                    onToggleCameraDms = { viewModel.toggleCameraDms(it) },
                    onToggleAudio = { viewModel.toggleAudioAlerts(it) },
                    onToggleOffline = { viewModel.toggleOfflineMode(it) },
                    onToggleCsvRecording = {
                        val msg = viewModel.toggleCsvDriveRecording()
                        Toast.makeText(context, "ML Logger: $msg", Toast.LENGTH_SHORT).show()
                    },
                    onTagMlEvent = { label ->
                        viewModel.tagGroundTruthMlEvent(label)
                        Toast.makeText(context, "Tagged: $label", Toast.LENGTH_SHORT).show()
                    },
                    onClearAllPins = {
                        viewModel.clearAllHazardsFromDatabase()
                        Toast.makeText(context, "All anomaly tags wiped!", Toast.LENGTH_SHORT).show()
                    },
                    onRestoreNh5Corridor = {
                        viewModel.seedCleanSpacedNh5Corridor()
                        Toast.makeText(context, "Clean NH-5 Corridor pins restored!", Toast.LENGTH_SHORT).show()
                    },
                    onOpenOnboardingWalkthrough = { viewModel.openOnboardingWalkthrough() },
                    onBack = { viewModel.returnToRoutePreview() }
                )
            }

            NavigationStage.ONBOARDING_WALKTHROUGH -> {
                Stage0OnboardingScreen(
                    onComplete = { viewModel.completeOnboarding() },
                    onSkip = { viewModel.completeOnboarding() }
                )
            }
            }
        }

        AnimatedVisibility(
            visible = uiState.isSearchSheetExpanded,
            enter = slideInVertically(animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f)) { it / 6 } + fadeIn(tween(200)),
            exit = slideOutVertically(animationSpec = tween(170, easing = FastOutSlowInEasing)) { it / 6 } + fadeOut(tween(150))
        ) {
            InteractiveDestinationSearchModal(
                query = uiState.searchQuery,
                suggestions = uiState.searchSuggestions,
                isNightMode = uiState.nightModeOledEnabled,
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
            enter = slideInVertically(animationSpec = spring(dampingRatio = 0.82f, stiffness = 400f)) { it / 2 } + fadeIn(tween(180)),
            exit = slideOutVertically(animationSpec = tween(180, easing = FastOutSlowInEasing)) { it / 2 } + fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            uiState.activeCriticalAlertHazard?.let { criticalHazard ->
                Stage3ZeroGlareCriticalAlertSheet(
                    hazard = criticalHazard,
                    priorityLabel = uiState.activeAudioPriorityTier.label,
                    isListeningForVoice = uiState.voiceListenStatus.isListening,
                    isRiderMode = uiState.vehicleProfile == com.quantamspark.hearway.core.security.VehicleProfile.TWO_WHEELER,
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
            enter = slideInVertically(animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f)) { it / 5 } + fadeIn(tween(200)),
            exit = slideOutVertically(animationSpec = tween(170, easing = FastOutSlowInEasing)) { it / 5 } + fadeOut(tween(150))
        ) {
            ReportAnomalyAndV2vModal(
                targetLat = uiState.pendingReportLat,
                targetLon = uiState.pendingReportLon,
                isNightMode = uiState.nightModeOledEnabled,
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

        // First-Launch Driver Safety & On-Device Privacy Consent Overlay
        AnimatedVisibility(
            visible = uiState.showPrivacyConsentModal && !showAnimatedSplash,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(180))
        ) {
            FirstLaunchSafetyAndPrivacyConsentOverlay(
                isNightMode = uiState.nightModeOledEnabled,
                onAccept = { viewModel.acceptPrivacyConsent() }
            )
        }

        // Geometric Logo-Reveal Splash Loading Screen
        AnimatedVisibility(
            visible = showAnimatedSplash,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(340, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 1.04f, animationSpec = tween(340))
        ) {
            HearWayAnimatedSplashScreen(
                isNightMode = uiState.nightModeOledEnabled,
                onSplashFinished = { showAnimatedSplash = false }
            )
        }
    }
}

@Composable
fun FirstLaunchSafetyAndPrivacyConsentOverlay(
    isNightMode: Boolean = false,
    onAccept: () -> Unit
) {
    val cardBg = if (isNightMode) Color(0xFF0B1120) else Color.White
    val cardBorder = if (isNightMode) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E293B)) else null
    val primaryText = if (isNightMode) Color(0xFFE2E8F0) else HearWayPalette.TextPrimary
    val secondaryText = if (isNightMode) Color(0xFF94A3B8) else HearWayPalette.TextSecondary
    val accentBlue = if (isNightMode) Color(0xFF0369A1) else HearWayPalette.BrandBlue

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6060911))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (isNightMode) Color(0xFF38BDF8) else HearWayPalette.BrandBlue,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "HearWay Driver Safety & Privacy",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = primaryText
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                listOf(
                    "Eyes on the Road: Always mount your device securely and rely on hands-free audio alerts while driving.",
                    "100% On-Device Camera DMS: Front-camera eye & yawn landmarks run strictly in volatile RAM. No video or photos are ever saved or uploaded.",
                    "Anonymous Telemetry & Control: Pothole jolts and location vectors use an anonymous device hash, and you can toggle V2V vehicle visibility anytime in Settings."
                ).forEach { bullet ->
                    Row(
                        modifier = Modifier.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (isNightMode) Color(0xFF34D399) else Color(0xFF16A34A),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = bullet,
                            fontSize = 13.sp,
                            color = secondaryText
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = onAccept,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accentBlue)
                ) {
                    Text(
                        text = "Agree & Start Safe Navigation",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Geometric Logo-Reveal Splash Screen inspired by spline-driven branding motion:
 * Traces HearWay's actual shield + S-curve highway geometry using PathMeasure,
 * expands a subtle radar pulse ring, and transitions cleanly into the live app.
 */
@Composable
fun HearWayAnimatedSplashScreen(
    isNightMode: Boolean,
    onSplashFinished: () -> Unit
) {
    val shieldTraceProgress = remember { Animatable(0f) }
    val shieldFillAlpha = remember { Animatable(0f) }
    val highwayTraceProgress = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.86f) }
    val radarPulseProgress = remember { Animatable(0f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val wordmarkOffsetY = remember { Animatable(18f) }

    val smoothCurve = remember { CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f) }

    LaunchedEffect(Unit) {
        // Stage 1: Trace outer shield geometry + gentle spring scale
        launch {
            logoScale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f)
            )
        }
        shieldTraceProgress.animateTo(
            targetValue = 1.0f,
            animationSpec = tween(durationMillis = 560, easing = smoothCurve)
        )

        // Stage 2: Fill shield core + sweep the 3 highway S-curves upward
        launch {
            shieldFillAlpha.animateTo(
                targetValue = 1.0f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
        }
        launch {
            highwayTraceProgress.animateTo(
                targetValue = 1.0f,
                animationSpec = tween(durationMillis = 520, easing = smoothCurve)
            )
        }

        // Stage 3: Subtle radar ring pulse + wordmark reveal
        delay(180L)
        launch {
            radarPulseProgress.animateTo(
                targetValue = 1.0f,
                animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing)
            )
        }
        launch {
            wordmarkAlpha.animateTo(
                targetValue = 1.0f,
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
            )
        }
        wordmarkOffsetY.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 380, easing = smoothCurve)
        )

        delay(420L)
        onSplashFinished()
    }

    val bgColor = if (isNightMode) Color(0xFF050810) else Color(0xFFE7EFF4)
    val wordmarkColor = if (isNightMode) Color(0xFFE2E8F0) else Color(0xFF121314)
    val subtitleColor = if (isNightMode) Color(0xFF94A3B8) else Color(0xFF5E6163)
    val pulseColor = if (isNightMode) Color(0xFF38BDF8) else Color(0xFF2563EB)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(164.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .size(164.dp)
                        .graphicsLayer {
                            scaleX = logoScale.value
                            scaleY = logoScale.value
                        }
                ) {
                    val sx = size.width / 108f
                    val sy = size.height / 108f
                    val center = Offset(size.width / 2f, size.height / 2f)

                    // Subtle expanding radar pulse ring
                    val pulse = radarPulseProgress.value
                    if (pulse > 0f && pulse < 1f) {
                        drawCircle(
                            color = pulseColor.copy(alpha = (1f - pulse) * 0.32f),
                            radius = (size.minDimension * 0.34f) + (size.minDimension * 0.24f * pulse),
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // Outer Shield Path (exact ic_hearway_logo.xml geometry)
                    val outerShield = Path().apply {
                        moveTo(54f * sx, 8f * sy)
                        lineTo(90f * sx, 22f * sy)
                        cubicTo(90f * sx, 56f * sy, 76f * sx, 82f * sy, 54f * sx, 98f * sy)
                        cubicTo(32f * sx, 82f * sy, 18f * sx, 56f * sy, 18f * sx, 22f * sy)
                        close()
                    }

                    // Inner Dark Navy Shield Core
                    val innerShield = Path().apply {
                        moveTo(54f * sx, 14f * sy)
                        lineTo(84f * sx, 26f * sy)
                        cubicTo(84f * sx, 54f * sy, 72f * sx, 77f * sy, 54f * sx, 91f * sy)
                        cubicTo(36f * sx, 77f * sy, 24f * sx, 54f * sy, 24f * sx, 26f * sy)
                        close()
                    }

                    // Fill fades in once outer trace completes
                    if (shieldFillAlpha.value > 0f) {
                        drawPath(
                            path = outerShield,
                            color = Color(0xFF2563EB).copy(alpha = shieldFillAlpha.value)
                        )
                        drawPath(
                            path = innerShield,
                            color = Color(0xFF0B132B).copy(alpha = shieldFillAlpha.value)
                        )
                    }

                    // Animated geometric stroke trace of outer shield
                    val shieldMeasure = PathMeasure()
                    shieldMeasure.setPath(outerShield, false)
                    val tracedShield = Path()
                    shieldMeasure.getSegment(
                        startDistance = 0f,
                        stopDistance = shieldMeasure.length * shieldTraceProgress.value,
                        destination = tracedShield,
                        startWithMoveTo = true
                    )
                    drawPath(
                        path = tracedShield,
                        color = if (isNightMode) Color(0xFF38BDF8) else Color(0xFF2563EB),
                        style = Stroke(
                            width = 2.8f * sx,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Animated Highway S-Curves sweeping upward inside the shield
                    val hProgress = highwayTraceProgress.value
                    if (hProgress > 0f) {
                        fun drawTracedCurve(fullPath: Path, color: Color, strokeWidth: Float, dashed: Boolean = false) {
                            val pm = PathMeasure()
                            pm.setPath(fullPath, false)
                            val segment = Path()
                            pm.getSegment(0f, pm.length * hProgress, segment, true)
                            drawPath(
                                path = segment,
                                color = color,
                                style = Stroke(
                                    width = strokeWidth * sx,
                                    cap = StrokeCap.Round,
                                    pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(5f * sx, 5f * sx), 0f) else null
                                )
                            )
                        }

                        val leftEdge = Path().apply {
                            moveTo(42f * sx, 78f * sy)
                            cubicTo(36f * sx, 62f * sy, 64f * sx, 50f * sy, 56f * sx, 28f * sy)
                        }
                        val rightEdge = Path().apply {
                            moveTo(56f * sx, 82f * sy)
                            cubicTo(50f * sx, 64f * sy, 76f * sx, 52f * sy, 66f * sx, 28f * sy)
                        }
                        val centerLine = Path().apply {
                            moveTo(49f * sx, 76f * sy)
                            cubicTo(44f * sx, 62f * sy, 70f * sx, 51f * sy, 61f * sx, 30f * sy)
                        }

                        drawTracedCurve(leftEdge, Color.White, 4.5f)
                        drawTracedCurve(rightEdge, Color(0xFF60A5FA), 4.5f)
                        drawTracedCurve(centerLine, Color(0xFF38BDF8), 2.2f, dashed = true)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = wordmarkAlpha.value
                    translationY = wordmarkOffsetY.value
                }
            ) {
                Text(
                    text = "HEARWAY",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = wordmarkColor,
                    letterSpacing = 5.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "HIGHWAY SAFETY CO-PILOT",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = subtitleColor,
                    letterSpacing = 2.2.sp
                )
            }
        }
    }
}
