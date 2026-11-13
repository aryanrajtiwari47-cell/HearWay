package com.quantamspark.hearway.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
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
import com.quantamspark.hearway.BuildConfig
import com.quantamspark.hearway.ui.HearWayLiveMapCanvas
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
    onConfirmPlusOne: (String) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .align(Alignment.TopCenter)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.isOffRouteRerouting) {
                        Color(0xFFB45309)
                    } else {
                        Color(0xFF047857)
                    }
                ),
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
                                    contentDescription = "Back",
                                    tint = Color.White
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (uiState.isOffRouteRerouting) {
                                        "Off-Route • Recalculating..."
                                    } else {
                                        "${uiState.distanceToNextTurnMeters} m • ${uiState.activeRoute.primaryHighwayCode}"
                                    },
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = uiState.nextTurnInstruction,
                                    color = Color(0xFFD1FAE5),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // Indoor Demo Auto-Drive gated behind Debug build flag
                        if (BuildConfig.DEBUG) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (uiState.isAutoDriveDemoRunning) {
                                    Color(0xFFFEF08A)
                                } else {
                                    Color.White.copy(alpha = 0.2f)
                                },
                                modifier = Modifier.clickable { onToggleAutoDriveDemo() }
                            ) {
                                Text(
                                    text = if (uiState.isAutoDriveDemoRunning) "⏸ Demo" else "▶ [Debug] Drive",
                                    color = if (uiState.isAutoDriveDemoRunning) Color(0xFF0F172A) else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Production Live SpeechRecognizer Push-to-Talk
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (uiState.voiceListenStatus.isListening) {
                                Color(0xFFEF4444)
                            } else {
                                Color(0xFF1D4ED8)
                            },
                            modifier = Modifier.clickable { onStartVoiceTagging() }
                        ) {
                            Text(
                                text = uiState.voiceListenStatus.badgeText,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }

                        // Live Gravity-Projected IMU Readout
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF065F46),
                            modifier = Modifier.clickable {
                                if (BuildConfig.DEBUG) onSimulateImuJolt()
                            }
                        ) {
                            Text(
                                text = String.format("⚡ IMU %.2fg", uiState.liveVerticalGForce),
                                color = Color(0xFFFEF08A),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }

                        // Thermal & DMS Status Pill
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (uiState.dmsTelemetry.fatigueLevel.isWarning) {
                                Color(0xFFEF4444)
                            } else if (uiState.dmsTelemetry.isThermalThrottled) {
                                Color(0xFFB45309)
                            } else {
                                Color(0xFF065F46)
                            },
                            modifier = Modifier.clickable {
                                if (BuildConfig.DEBUG) onCycleDmsStatus()
                            }
                        ) {
                            Text(
                                text = uiState.dmsTelemetry.formattedHudBadge,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }

                        if (BuildConfig.DEBUG) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF065F46),
                                modifier = Modifier.clickable { onSimulateVoiceTag() }
                            ) {
                                Text(
                                    text = "🗣️ [Debug] Voice Sim",
                                    color = Color(0xFFA7F3D0),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0F172A),
                            modifier = Modifier.clickable { onOpenAndroidAutoHeadUnit() }
                        ) {
                            Text(
                                text = "🚘 Car DHU",
                                color = Color(0xFF38BDF8),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = uiState.isVoiceSpeaking ||
                    uiState.liveVoiceTranscript.isNotBlank() ||
                    uiState.lastVoiceTagResultBanner != null
            ) {
                val bannerText = when {
                    uiState.liveVoiceTranscript.isNotBlank() ->
                        "🎙️ ${uiState.liveVoiceTranscript}"
                    uiState.lastVoiceTagResultBanner != null ->
                        uiState.lastVoiceTagResultBanner
                    else ->
                        "🔊 ${uiState.activeAudioPriorityTier.label}: ${uiState.activeSpokenAlertText}"
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Text(
                        text = bannerText ?: "",
                        color = Color(0xFF38BDF8),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            AnimatedVisibility(visible = uiState.lastAutoDetectedJoltBanner != null) {
                uiState.lastAutoDetectedJoltBanner?.let { banner ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        Text(
                            text = banner,
                            color = Color(0xFFFEF08A),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = uiState.activeV2vAdvisory != V2vBehaviorType.NONE) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = uiState.activeV2vAdvisory.badgeColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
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
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = badgeBg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "V2V MESH • ${peer.behaviorType} (${peer.speedKmh.roundToInt()} km/h)",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "${peer.distanceMeters.roundToInt()}m ahead on highway vector • Sharing Mesh Telemetry",
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 11.5.sp
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.25f)
                            ) {
                                Text(
                                    text = "${uiState.nearbyV2vVehicles.size} Visible",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.showLayerMenu,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 155.dp, end = 16.dp)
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
                    color = HearWayPalette.TextPrimary
                )
                Text(
                    text = "km/h",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = HearWayPalette.TextSecondary
                )
            }
        }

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
                Icon(imageVector = Icons.Default.LocationOn, contentDescription = "Recenter")
            }

            FloatingActionButton(
                onClick = onToggleLayerMenu,
                shape = CircleShape,
                containerColor = Color.White,
                contentColor = HearWayPalette.BrandBlue,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(imageVector = Icons.Default.Layers, contentDescription = "Layers")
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
                            "Next: ${nearest.cleanTitle} (${nearest.distanceMeters.roundToInt()}m • ${nearest.trustConfidencePercent}% Trust)"
                        } else {
                            "Corridor Clear • 0 Immediate Threats"
                        },
                        fontSize = 12.5.sp,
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
            shape = RoundedCornerShape(24.dp),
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
                        Text(
                            text = "🚘 ANDROID AUTO DHU",
                            color = Color(0xFF38BDF8),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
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

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF047857)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "${uiState.distanceToNextTurnMeters} m • ${uiState.activeRoute.primaryHighwayCode}",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = uiState.nextTurnInstruction,
                                color = Color(0xFFD1FAE5),
                                fontSize = 12.5.sp,
                                maxLines = 2
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (uiState.dmsTelemetry.fatigueLevel.isWarning) {
                            Color(0xFFEF4444)
                        } else {
                            Color(0xFF1E293B)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { if (BuildConfig.DEBUG) onCycleDmsStatus() }
                    ) {
                        Text(
                            text = uiState.dmsTelemetry.formattedHudBadge,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val nearest = uiState.nearestHazard
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = nearest?.cleanTitle ?: "Corridor Clear",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (nearest != null) {
                                    "${nearest.distanceMeters.roundToInt()}m ahead • ${nearest.trustConfidencePercent}% Trust"
                                } else {
                                    "0 Immediate Threats on Route"
                                },
                                color = Color(0xFFFEF08A),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            uiState.nearestHazard?.let { onConfirmPlusOne(it.entity.hazardId) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = HearWayPalette.ThreatRed)
                    ) {
                        Text("👍 +1 Confirm", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onStartVoiceTagging,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = HearWayPalette.BrandBlue)
                        ) {
                            Text("🎙️ Voice", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        if (BuildConfig.DEBUG) {
                            Button(
                                onClick = onToggleAutoDriveDemo,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857))
                            ) {
                                Text(
                                    text = if (uiState.isAutoDriveDemoRunning) "⏸ Stop" else "▶ Drive",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(0.60f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp))
        ) {
            HearWayLiveMapCanvas(
                carLat = uiState.carLat,
                carLon = uiState.carLon,
                carBearing = uiState.bearingDegrees,
                activeGeofenceMeters = uiState.activeGeofenceMeters,
                evaluatedHazards = uiState.evaluatedHazards,
                routeWaypoints = uiState.activeRoute.polylineCoordinates,
                trafficSegments = uiState.activeRoute.trafficSegments,
                mapLayerMode = HearWayMapLayerMode.DARK_NIGHT,
                recenterTrigger = uiState.recenterTrigger,
                onHazardPinClicked = {},
                onMapLongClickToFlag = { _, _ -> },
                modifier = Modifier.fillMaxSize(),
                nearbyPeerVehicles = uiState.nearbyPeerVehicles
            )

            Surface(
                shape = CircleShape,
                color = Color(0xFF0F172A),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp)
                    .size(64.dp)
                    .border(2.dp, Color(0xFF38BDF8), CircleShape)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "${uiState.speedKmh.roundToInt()}",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "km/h",
                        color = Color(0xFF94A3B8),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
