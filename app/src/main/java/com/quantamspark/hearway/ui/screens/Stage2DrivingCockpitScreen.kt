package com.quantamspark.hearway.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import com.quantamspark.hearway.R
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
    val isNight = uiState.nightModeOledEnabled
    val hudCardBg by animateColorAsState(
        targetValue = if (isNight) Color(0xFF0B1120) else Color.White,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "stage2CardBg"
    )
    val hudBorder = if (isNight) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E293B)) else null
    val hudPrimaryText by animateColorAsState(
        targetValue = if (isNight) Color(0xFFE2E8F0) else HearWayPalette.TextPrimary,
        animationSpec = tween(durationMillis = 240),
        label = "stage2PrimaryText"
    )
    val hudSecondaryText by animateColorAsState(
        targetValue = if (isNight) Color(0xFF94A3B8) else HearWayPalette.TextSecondary,
        animationSpec = tween(durationMillis = 240),
        label = "stage2SecondaryText"
    )
    val accentBlue by animateColorAsState(
        targetValue = if (isNight) Color(0xFF0369A1) else HearWayPalette.BrandBlue,
        animationSpec = tween(durationMillis = 240),
        label = "stage2AccentBlue"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Top Turn-by-Turn Maneuver Banner + Single Prioritized Alert Slot
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .align(Alignment.TopCenter)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        uiState.isOffRouteRerouting -> Color(0xFF7C2D12)
                        isNight -> Color(0xFF042F2E)
                        else -> Color(0xFF064E3B)
                    }
                ),
                border = if (isNight) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF065F46)) else null,
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onExitToPreview,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "Exit to Overview",
                                tint = Color(0xFFE2E8F0)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.isFreeRideMode) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_hearway_logo),
                                    contentDescription = "HearWay Shield Logo",
                                    modifier = Modifier.size(24.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Navigation,
                                    contentDescription = null,
                                    tint = Color(0xFFE2E8F0),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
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
                                color = Color(0xFFF8FAFC),
                                fontSize = if (uiState.isFreeRideMode) 20.sp else 25.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (uiState.isFreeRideMode) {
                                    "Open Spatial Radar Active"
                                } else {
                                    uiState.nextTurnInstruction
                                },
                                color = Color(0xFFA7F3D0),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }

                    if (uiState.isAutoDriveDemoRunning) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFEF08A),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleAutoDriveDemo() }
                        ) {
                            Text(
                                text = "Sim",
                                color = Color(0xFF0F172A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    } else if (uiState.vehicleProfile == VehicleProfile.TWO_WHEELER) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF451A03),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD97706))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.TwoWheeler,
                                    contentDescription = null,
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "2W",
                                    color = Color(0xFFFBBF24),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // SINGLE PRIORITIZED ALERT SLOT (Prevents stacked banners from blocking the map)
            val nearestPeer = uiState.nearbyPeerVehicles.firstOrNull()
            val singleAlertBanner: Triple<Color, String, String>? = when {
                uiState.liveVoiceTranscript.isNotBlank() || uiState.lastVoiceTagResultBanner != null -> Triple(
                    Color(0xFF0F172A),
                    "VOICE TAG",
                    uiState.liveVoiceTranscript.ifBlank { uiState.lastVoiceTagResultBanner ?: "" }
                )
                uiState.activeV2vAdvisory != V2vBehaviorType.NONE -> Triple(
                    uiState.activeV2vAdvisory.badgeColor,
                    "V2V BEACON • ${uiState.activeV2vAdvisory.title}",
                    nearestPeer?.let {
                        val dir = if (it.relativePosition == "BEHIND") "behind" else "ahead"
                        "${it.distanceMeters}m $dir • ${it.speedKmh} km/h"
                    } ?: uiState.activeV2vAdvisory.subtitle
                )
                uiState.weatherRisk.spokenAdvisory != null -> Triple(
                    if (uiState.weatherRisk.isSevereVisibility) Color(0xFF7C2D12) else Color(0xFF1E3A8A),
                    uiState.weatherRisk.conditionSummary.uppercase(),
                    uiState.weatherRisk.spokenAdvisory ?: ""
                )
                uiState.trafficJamAheadAlert != null -> Triple(
                    Color(0xFF92400E),
                    uiState.trafficJamAheadAlert.bannerTitle,
                    uiState.trafficJamAheadAlert.bannerSubtitle
                )
                uiState.upcomingTollAlert != null -> Triple(
                    Color(0xFF0F172A),
                    uiState.upcomingTollAlert.bannerTitle,
                    uiState.upcomingTollAlert.bannerSubtitle
                )
                uiState.lastAutoDetectedJoltBanner != null -> Triple(
                    Color(0xFF1E293B),
                    "PASSIVE IMU TELEMETRY",
                    uiState.lastAutoDetectedJoltBanner
                )
                else -> null
            }

            AnimatedVisibility(
                visible = singleAlertBanner != null,
                enter = expandVertically(animationSpec = spring(dampingRatio = 0.85f, stiffness = 400f)) + fadeIn(tween(180)),
                exit = shrinkVertically(animationSpec = tween(160, easing = FastOutSlowInEasing)) + fadeOut(tween(140))
            ) {
                singleAlertBanner?.let { (bgColor, title, subtitle) ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = bgColor),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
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
                                text = title,
                                color = Color(0xFFF8FAFC),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                            Text(
                                text = subtitle,
                                color = Color(0xFFE2E8F0).copy(alpha = 0.9f),
                                fontSize = 11.5.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Map Layers Popup Menu
        AnimatedVisibility(
            visible = uiState.showLayerMenu,
            enter = scaleIn(initialScale = 0.92f, animationSpec = tween(180, easing = FastOutSlowInEasing)) + fadeIn(tween(160)),
            exit = scaleOut(targetScale = 0.92f, animationSpec = tween(140)) + fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 110.dp, end = 16.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = hudCardBg),
                border = hudBorder,
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier.width(220.dp)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        text = "Map Layer",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = hudSecondaryText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                    HearWayMapLayerMode.values().forEach { mode ->
                        val selected = mode == uiState.mapLayerMode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accentBlue.copy(alpha = 0.22f) else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLayer(mode) }
                        ) {
                            Text(
                                text = mode.displayName,
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (selected) Color(0xFF38BDF8) else hudPrimaryText,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // OLED Dark-Glass Circular Speedometer Dial + V2V Dot
        val speedRingColor by animateColorAsState(
            targetValue = if (uiState.speedKmh > 80f) HearWayPalette.ThreatRed else accentBlue,
            animationSpec = tween(durationMillis = 260),
            label = "speedRingColor"
        )
        Surface(
            shape = CircleShape,
            color = if (isNight) Color(0xFF060911) else Color.White,
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 108.dp)
                .size(76.dp)
                .border(
                    width = 3.dp,
                    color = speedRingColor,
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
                    color = hudPrimaryText
                )
                Text(
                    text = "km/h",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = hudSecondaryText
                )
                if (uiState.v2vVehicleVisibilityEnabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981))
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "V2V",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981)
                        )
                    }
                }
            }
        }

        // Compact Right-Edge Vertical Icon Rail
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val fabBg = if (isNight) Color(0xFF0B1120) else Color.White
            FloatingActionButton(
                onClick = onRecenter,
                shape = CircleShape,
                containerColor = fabBg,
                contentColor = hudPrimaryText,
                modifier = Modifier
                    .size(46.dp)
                    .then(if (isNight) Modifier.border(1.dp, Color(0xFF1E293B), CircleShape) else Modifier)
            ) {
                Icon(imageVector = Icons.Default.LocationOn, contentDescription = "Recenter")
            }

            FloatingActionButton(
                onClick = onToggleLayerMenu,
                shape = CircleShape,
                containerColor = fabBg,
                contentColor = if (isNight) Color(0xFF38BDF8) else HearWayPalette.BrandBlue,
                modifier = Modifier
                    .size(46.dp)
                    .then(if (isNight) Modifier.border(1.dp, Color(0xFF1E293B), CircleShape) else Modifier)
            ) {
                Icon(imageVector = Icons.Default.Layers, contentDescription = "Layers")
            }

            FloatingActionButton(
                onClick = onStartVoiceTagging,
                shape = CircleShape,
                containerColor = if (uiState.voiceListenStatus.isListening) Color(0xFFDC2626) else accentBlue,
                contentColor = Color.White,
                modifier = Modifier.size(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Push to Talk Voice Tag",
                    modifier = Modifier.size(23.dp)
                )
            }

            FloatingActionButton(
                onClick = onOpenReportSheet,
                shape = CircleShape,
                containerColor = if (isNight) Color(0xFF9A3412) else Color(0xFFEA580C),
                contentColor = Color.White,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(imageVector = Icons.Default.Warning, contentDescription = "Report Hazard / V2V")
            }
        }

        // Sleek OLED Bottom Trip Bar (Strictly Inset Inside Screen)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .align(Alignment.BottomCenter),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = hudCardBg),
            border = hudBorder,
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
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isNight) Color(0xFF34D399) else Color(0xFF15803D)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isFreeRideMode) "• Open Radar" else "• ${uiState.remainingDistanceKm}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = hudSecondaryText
                        )
                    }

                    val nextSubtitle = when {
                        uiState.upcomingTollAlert != null ->
                            "Next: ${uiState.upcomingTollAlert.toll.name}"
                        uiState.nearestHazard != null ->
                            "Next: ${uiState.nearestHazard.cleanTitle} (${uiState.nearestHazard.distanceMeters.roundToInt()}m)"
                        else ->
                            "Corridor Clear • Audio Radar Active"
                    }
                    Text(
                        text = nextSubtitle,
                        fontSize = 12.sp,
                        color = hudSecondaryText,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    uiState.nearestHazard?.let { nearest ->
                        Button(
                            onClick = { onConfirmPlusOne(nearest.entity.hazardId) },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accentBlue),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ThumbUp,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("+1", fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    IconButton(
                        onClick = onExitToPreview,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isNight) Color(0xFF450A0A) else Color(0xFFFEE2E2))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "End Navigation",
                            tint = Color(0xFFEF4444),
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
