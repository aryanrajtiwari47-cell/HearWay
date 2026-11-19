package com.quantamspark.hearway.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import com.quantamspark.hearway.core.security.VehicleProfile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quantamspark.hearway.ui.HearWayMapLayerMode
import com.quantamspark.hearway.ui.theme.HearWayPalette
import com.quantamspark.hearway.ui.viewmodel.HearWayUiState
import com.quantamspark.hearway.ui.viewmodel.V2vBehaviorType
import kotlin.math.roundToInt

@Composable
fun Stage2ActiveHighwayCockpitOverlay(
    uiState: HearWayUiState,
    onExitToPreview: () -> Unit,
    onToggleAutoDriveDemo: () -> Unit,
    onSimulateImuJolt: () -> Unit,
    onStartVoiceTagging: () -> Unit,
    onSimulateVoiceTag: () -> Unit,
    onCycleDmsStatus: () -> Unit,
    onOpenAndroidAutoHeadUnit: () -> Unit,
    onToggleLayerMenu: () -> Unit,
    onSelectLayer: (HearWayMapLayerMode) -> Unit,
    onRecenter: () -> Unit,
    onOpenReportSheet: () -> Unit,
    onConfirmPlusOne: (String) -> Unit,
    onOpenDemoLab: () -> Unit = {}
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Top Turn-by-Turn Maneuver Banner (Automotive Cockpit HUD Header)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .align(Alignment.TopCenter)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.isOffRouteRerouting) {
                        Color(0xFF9A3412) // Alert Amber/Orange
                    } else {
                        Color(0xFF064E3B) // Cockpit Forest Green
                    }
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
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
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowBack,
                                    contentDescription = "Exit to Overview",
                                    tint = Color.White
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (uiState.isFreeRideMode) Icons.Default.Explore else Icons.Default.Navigation,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (uiState.isFreeRideMode) {
                                        "Free Cruise"
                                    } else if (uiState.isOffRouteRerouting) {
                                        "Recalculating..."
                                    } else {
                                        "${uiState.distanceToNextTurnMeters} m"
                                    },
                                    color = Color.White,
                                    fontSize = if (uiState.isFreeRideMode) 22.sp else 26.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = if (uiState.isFreeRideMode) {
                                        "Open Spatial Radar • Live V2V & Anomaly Defense"
                                    } else {
                                        uiState.nextTurnInstruction
                                    },
                                    color = Color(0xFFD1FAE5),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        // Simulation Pill (Clean & Purposeful, Gated)
                        if (uiState.isAutoDriveDemoRunning) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFFEF08A),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onToggleAutoDriveDemo() }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF047857))
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Sim Running",
                                        color = Color(0xFF0F172A),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenDemoLab() }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Science,
                                        contentDescription = "Demo Lab",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Demo",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Live Sub-Route & Precision Telemetry Bar
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color.White.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = if (uiState.isFreeRideMode) "Free Cruise • Open Radar" else "${uiState.activeRoute.primaryHighwayCode} Corridor",
                                color = Color(0xFFA7F3D0),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (uiState.vehicleProfile == VehicleProfile.TWO_WHEELER) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xFFFEF3C7)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.TwoWheeler,
                                            contentDescription = null,
                                            tint = Color(0xFFB45309),
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "Rider",
                                            color = Color(0xFFB45309),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color.White.copy(alpha = 0.15f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Speed,
                                        contentDescription = null,
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "IMU ${String.format(java.util.Locale.US, "%.2f", uiState.liveVerticalGForce)}g",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color.White.copy(alpha = 0.15f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Visibility,
                                        contentDescription = null,
                                        tint = Color(0xFF34D399),
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = uiState.dmsTelemetry.formattedHudBadge,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Voice Status & Transcript Banner
            AnimatedVisibility(
                visible = uiState.isVoiceSpeaking ||
                    uiState.liveVoiceTranscript.isNotBlank() ||
                    uiState.lastVoiceTagResultBanner != null
            ) {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val icon = if (uiState.liveVoiceTranscript.isNotBlank()) Icons.Default.Mic else Icons.Default.VolumeUp
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                uiState.liveVoiceTranscript.isNotBlank() ->
                                    uiState.liveVoiceTranscript
                                uiState.lastVoiceTagResultBanner != null ->
                                    uiState.lastVoiceTagResultBanner ?: ""
                                else ->
                                    "${uiState.activeAudioPriorityTier.label}: ${uiState.activeSpokenAlertText}"
                            },
                            color = Color(0xFF38BDF8),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Auto-Detected Jolt Banner
            AnimatedVisibility(visible = uiState.lastAutoDetectedJoltBanner != null) {
                uiState.lastAutoDetectedJoltBanner?.let { banner ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        Text(
                            text = banner,
                            color = Color(0xFFFEF08A),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            // V2V Advisory Banner
            AnimatedVisibility(visible = uiState.activeV2vAdvisory != V2vBehaviorType.NONE) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = uiState.activeV2vAdvisory.badgeColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = "V2V BEACON • ${uiState.activeV2vAdvisory.title}",
                            color = Color.White,
                            fontSize = 13.sp,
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

            // Nearby Connected Peer Vehicles Banner
            AnimatedVisibility(visible = uiState.isVehicleVisibilityOn && uiState.nearbyV2vVehicles.isNotEmpty()) {
                val nearestPeer = uiState.nearbyV2vVehicles.firstOrNull()
                nearestPeer?.let { peer ->
                    val badgeBg = when {
                        peer.behaviorType.contains("RECKLESS", ignoreCase = true) ||
                            peer.behaviorType.contains("SWERVING", ignoreCase = true) -> Color(0xFFDC2626)
                        peer.behaviorType.contains("LEARNER", ignoreCase = true) -> Color(0xFF7C3AED)
                        else -> Color(0xFF0284C7)
                    }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = badgeBg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "V2V MESH • ${peer.behaviorType} (${peer.speedKmh.roundToInt()} km/h)",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "${peer.distanceMeters.roundToInt()}m ahead on highway vector • Sharing Mesh Telemetry",
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 11.sp
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.25f)
                            ) {
                                Text(
                                    text = "${uiState.nearbyV2vVehicles.size} Visible",
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Map Layers Popup Menu
        AnimatedVisibility(
            visible = uiState.showLayerMenu,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 110.dp, end = 16.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier.width(220.dp)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        text = "Map Layer",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = HearWayPalette.TextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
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
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (selected) HearWayPalette.BrandBlue else HearWayPalette.TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // Speedometer (Google Maps Cockpit Circular Speed Dial)
        Surface(
            shape = CircleShape,
            color = Color.White,
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 120.dp)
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
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = HearWayPalette.TextPrimary
                )
                Text(
                    text = "km/h",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = HearWayPalette.TextSecondary
                )
            }
        }

        // Floating Action Buttons (Right-Side Google Maps Style)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FloatingActionButton(
                onClick = onRecenter,
                shape = CircleShape,
                containerColor = Color.White,
                contentColor = HearWayPalette.TextPrimary,
                modifier = Modifier.size(46.dp)
            ) {
                Icon(imageVector = Icons.Default.LocationOn, contentDescription = "Recenter")
            }

            FloatingActionButton(
                onClick = onToggleLayerMenu,
                shape = CircleShape,
                containerColor = Color.White,
                contentColor = HearWayPalette.BrandBlue,
                modifier = Modifier.size(46.dp)
            ) {
                Icon(imageVector = Icons.Default.Layers, contentDescription = "Layers")
            }

            // Hands-Free Push-to-Talk Voice Tagging FAB
            FloatingActionButton(
                onClick = onStartVoiceTagging,
                shape = CircleShape,
                containerColor = if (uiState.voiceListenStatus.isListening) Color(0xFFEF4444) else Color(0xFF1D4ED8),
                contentColor = Color.White,
                modifier = Modifier.size(54.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Push to Talk Voice Tag",
                    modifier = Modifier.size(24.dp)
                )
            }

            FloatingActionButton(
                onClick = onOpenReportSheet,
                shape = CircleShape,
                containerColor = Color(0xFFEA580C),
                contentColor = Color.White,
                modifier = Modifier.size(50.dp)
            ) {
                Icon(imageVector = Icons.Default.Warning, contentDescription = "Report Hazard / V2V")
            }
        }

        // Bottom Trip Bar (High-Contrast Automotive Status Bar)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .align(Alignment.BottomCenter),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = if (uiState.isFreeRideMode) "Free Cruise" else "${uiState.remainingEtaMinutes} min",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF15803D)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isFreeRideMode) "(Open Radar)" else "(${uiState.remainingDistanceKm})",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.isFreeRideMode) HearWayPalette.BrandBlue else HearWayPalette.TextSecondary
                        )
                    }

                    val nearest = uiState.nearestHazard
                    Text(
                        text = if (nearest != null) {
                            "Next: ${nearest.cleanTitle} (${nearest.distanceMeters.roundToInt()}m • ${nearest.trustConfidencePercent}% Trust)"
                        } else {
                            "Corridor Clear • 0 Immediate Threats"
                        },
                        fontSize = 12.sp,
                        color = HearWayPalette.TextSecondary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    uiState.nearestHazard?.let { nearest ->
                        Button(
                            onClick = { onConfirmPlusOne(nearest.entity.hazardId) },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = HearWayPalette.BrandBlue),
                            modifier = Modifier.height(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ThumbUp,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("+1", fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    IconButton(
                        onClick = onExitToPreview,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFFEE2E2))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "End Navigation",
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Phase4AndroidAutoSplitScreenCockpit(
    uiState: HearWayUiState,
    onExitCarScreen: () -> Unit,
    onToggleAutoDriveDemo: () -> Unit,
    onStartVoiceTagging: () -> Unit,
    onCycleDmsStatus: () -> Unit,
    onConfirmPlusOne: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060911))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier
                .weight(0.40f)
                .fillMaxHeight(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.DirectionsCar,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ANDROID AUTO DHU",
                                color = Color(0xFF38BDF8),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF1E293B),
                            modifier = Modifier.clickable { onExitCarScreen() }
                        ) {
                            Text(
                                text = "Phone UI",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "${uiState.distanceToNextTurnMeters}m",
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = uiState.nextTurnInstruction,
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF1E293B),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Steering PTT Voice",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Button(
                                onClick = onStartVoiceTagging,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (uiState.voiceListenStatus.isListening) Color(0xFFEF4444) else HearWayPalette.BrandBlue
                                ),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(if (uiState.voiceListenStatus.isListening) "Rec..." else "Voice Tag", fontSize = 11.sp)
                            }
                        }
                    }
                }

                Column {
                    uiState.nearestHazard?.let { nearest ->
                        Button(
                            onClick = { onConfirmPlusOne(nearest.entity.hazardId) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = HearWayPalette.BrandBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(imageVector = Icons.Default.ThumbUp, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("+1 Confirm Hazard (${nearest.distanceMeters.roundToInt()}m)", fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${uiState.remainingEtaMinutes} min (${uiState.remainingDistanceKm})",
                            color = Color(0xFF10B981),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${uiState.speedKmh.roundToInt()} km/h",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(0.60f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1E293B)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "MapLibre Highway Radar Active (Auto Mode)",
                color = Color(0xFF94A3B8),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
