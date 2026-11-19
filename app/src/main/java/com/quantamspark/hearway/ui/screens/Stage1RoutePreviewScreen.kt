package com.quantamspark.hearway.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SignalCellularConnectedNoInternet0Bar
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.Warning
import com.quantamspark.hearway.core.security.VehicleProfile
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quantamspark.hearway.core.navigation.PlaceSearchResult
import com.quantamspark.hearway.ui.HearWayMapLayerMode
import com.quantamspark.hearway.ui.theme.HearWayPalette
import com.quantamspark.hearway.ui.viewmodel.HearWayUiState

/**
 * Offline Corridor Caching Indicator:
 * Shows a circular progress pie / ring over the circular "no cellular network" icon while caching,
 * and smoothly turns into a vibrant green circle with a tick when corridor pre-caching is complete.
 */
@Composable
fun OfflineCorridorCacheProgressBadge(
    progress: Float,
    isComplete: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val animatedProgress by animateFloatAsState(
        targetValue = if (isComplete) 1.0f else progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "cacheProgress"
    )

    Surface(
        shape = CircleShape,
        color = if (isComplete) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
        border = BorderStroke(
            width = 1.5.dp,
            color = if (isComplete) Color(0xFF16A34A) else Color(0xFFCBD5E1)
        ),
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            if (!isComplete) {
                // Circular progress ring over the no cellular network icon
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 3.dp.toPx()
                    val diameter = size.minDimension - strokeWidth
                    val topLeft = Offset(strokeWidth / 2, strokeWidth / 2)
                    val arcSize = Size(diameter, diameter)

                    drawArc(
                        color = Color(0xFFE2E8F0),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )

                    drawArc(
                        color = Color(0xFF0284C7),
                        startAngle = -90f,
                        sweepAngle = 360f * animatedProgress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }

                Icon(
                    imageVector = Icons.Default.SignalCellularConnectedNoInternet0Bar,
                    contentDescription = "Corridor Pre-Caching Offline",
                    tint = Color(0xFF64748B),
                    modifier = Modifier.size(18.dp)
                )
            } else {
                // Completed: Turned green symbol with a tick
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF16A34A)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Offline Corridor Cached Ready",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun Stage1DestinationAndPreCacheOverlay(
    uiState: HearWayUiState,
    onOpenDestinationSearch: () -> Unit,
    onStartNavigation: () -> Unit,
    onStartFreeRide: () -> Unit = {},
    onToggleFreeRideMode: (Boolean) -> Unit = {},
    onSelectVehicleProfile: (VehicleProfile) -> Unit = {},
    onOpenDemoLab: () -> Unit,
    onOpenAndroidAutoHeadUnit: () -> Unit,
    onToggleLearnerMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onRecenter: () -> Unit = {},
    onToggleLayerMenu: () -> Unit = {},
    onSelectLayer: (HearWayMapLayerMode) -> Unit = {},
    onStartVoiceTagging: () -> Unit = {},
    onOpenReportSheet: () -> Unit = {}
) {
    var isSheetExpanded by remember { mutableStateOf(false) }

    // Smooth 60 FPS animation for bottom sheet height & floating controls clearance
    val sheetPeekHeight = 104.dp
    val sheetExpandedHeight = 420.dp
    val animatedSheetHeight by animateDpAsState(
        targetValue = if (isSheetExpanded) sheetExpandedHeight else sheetPeekHeight,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "sheetHeight"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Top Floating Google Maps Style Search Bar & Quick Action Chips
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .align(Alignment.TopCenter)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onOpenDestinationSearch() },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(HearWayPalette.BrandBlueLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (uiState.isFreeRideMode) Icons.Default.Explore else Icons.Default.Directions,
                                contentDescription = null,
                                tint = HearWayPalette.BrandBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Text(
                                text = if (uiState.isFreeRideMode) "MODE: FREE RIDE CRUISE" else "WHERE TO? (HIGHWAY NAVIGATION)",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (uiState.isFreeRideMode) Color(0xFF047857) else HearWayPalette.BrandBlue,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = if (uiState.isFreeRideMode) "Free Cruise • Open Spatial Radar" else uiState.activeRoute.destinationName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HearWayPalette.TextPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenDestinationSearch,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                tint = HearWayPalette.BrandBlue
                            )
                        }

                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Settings",
                                tint = HearWayPalette.TextPrimary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Highway Quick Status & Mode Strip
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Free Ride Mode Toggle Chip
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (uiState.isFreeRideMode) Color(0xFFDCFCE7) else Color.White,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggleFreeRideMode(!uiState.isFreeRideMode) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Explore,
                            contentDescription = null,
                            tint = if (uiState.isFreeRideMode) Color(0xFF15803D) else HearWayPalette.TextPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isFreeRideMode) "Free Cruise (Active)" else "Free Cruise Mode",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.isFreeRideMode) Color(0xFF15803D) else HearWayPalette.TextPrimary
                        )
                    }
                }

                // 2-Wheeler Rider Mode Quick Chip
                val isRider = uiState.vehicleProfile == VehicleProfile.TWO_WHEELER
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isRider) Color(0xFFFEF3C7) else Color.White,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onSelectVehicleProfile(
                                if (isRider) VehicleProfile.FOUR_WHEELER else VehicleProfile.TWO_WHEELER
                            )
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TwoWheeler,
                            contentDescription = null,
                            tint = if (isRider) Color(0xFFB45309) else HearWayPalette.TextPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isRider) "Rider Mode (Active)" else "2-Wheeler Rider Mode",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isRider) Color(0xFFB45309) else HearWayPalette.TextPrimary
                        )
                    }
                }

                // Dedicated Demo & Simulation Mode Lab Button
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0F172A),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenDemoLab() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Science,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Simulation Lab",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                // Active Route Corridor Tag
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFEFF6FF)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(HearWayPalette.BrandBlue)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${uiState.activeRoute.primaryHighwayCode} Corridor",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HearWayPalette.BrandBlue
                        )
                    }
                }

                // Weather Risk
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (uiState.weatherRisk.isWetOrFoggy) Color(0xFFFEF3C7) else Color.White,
                    shadowElevation = 1.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Cloud,
                            contentDescription = null,
                            tint = if (uiState.weatherRisk.isWetOrFoggy) Color(0xFFB45309) else HearWayPalette.BrandBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = uiState.weatherRisk.conditionSummary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.weatherRisk.isWetOrFoggy) Color(0xFFB45309) else HearWayPalette.BrandBlue
                        )
                    }
                }

                // Learner Broadcast Toggle
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (uiState.isBroadcastingLearnerMode) Color(0xFFEDE9FE) else Color.White,
                    shadowElevation = 1.dp,
                    modifier = Modifier.clickable { onToggleLearnerMode() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.School,
                            contentDescription = null,
                            tint = if (uiState.isBroadcastingLearnerMode) Color(0xFF7C3AED) else HearWayPalette.TextPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isBroadcastingLearnerMode) "Learner Beacon Active" else "Learner Beacon (L)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.isBroadcastingLearnerMode) Color(0xFF7C3AED) else HearWayPalette.TextPrimary
                        )
                    }
                }

                // Android Auto DHU
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    shadowElevation = 1.dp,
                    modifier = Modifier.clickable { onOpenAndroidAutoHeadUnit() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = null,
                            tint = HearWayPalette.BrandBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Android Auto DHU",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HearWayPalette.TextPrimary
                        )
                    }
                }
            }
        }

        // Map Floating Controls: Recenter, Layers, Voice Mic, and Report Hazard
        // Positioned dynamically ABOVE the expandable bottom sheet to guarantee ZERO OVERLAP
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = animatedSheetHeight + 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FloatingActionButton(
                onClick = onRecenter,
                shape = CircleShape,
                containerColor = Color.White,
                contentColor = HearWayPalette.TextPrimary,
                modifier = Modifier.size(46.dp)
            ) {
                Icon(imageVector = Icons.Default.MyLocation, contentDescription = "Your Location")
            }

            FloatingActionButton(
                onClick = onToggleLayerMenu,
                shape = CircleShape,
                containerColor = Color.White,
                contentColor = HearWayPalette.BrandBlue,
                modifier = Modifier.size(46.dp)
            ) {
                Icon(imageVector = Icons.Default.Layers, contentDescription = "Map Layers")
            }

            FloatingActionButton(
                onClick = onStartVoiceTagging,
                shape = CircleShape,
                containerColor = if (uiState.voiceListenStatus.isListening) Color(0xFFEF4444) else Color(0xFF1D4ED8),
                contentColor = Color.White,
                modifier = Modifier.size(46.dp)
            ) {
                Icon(imageVector = Icons.Default.Mic, contentDescription = "Voice Search & Tag", modifier = Modifier.size(20.dp))
            }

            FloatingActionButton(
                onClick = onOpenReportSheet,
                shape = CircleShape,
                containerColor = Color(0xFFEA580C),
                contentColor = Color.White,
                modifier = Modifier.size(46.dp)
            ) {
                Icon(imageVector = Icons.Default.Warning, contentDescription = "Report Hazard Section", modifier = Modifier.size(20.dp))
            }
        }

        // Map Layers Popup Menu
        AnimatedVisibility(
            visible = uiState.showLayerMenu,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = animatedSheetHeight + 180.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier.width(220.dp)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        text = "Map View Options",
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

        // Expandable Google Maps Style Bottom Window
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(top = 8.dp, bottom = 12.dp)
                .align(Alignment.BottomCenter)
                .animateContentSize(animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                // Drag Handle Bar (Google Maps Style)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isSheetExpanded = !isSheetExpanded }
                        .padding(bottom = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFCBD5E1))
                    )
                }

                // Minimum / Compact Information Row (Always Visible)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isSheetExpanded = !isSheetExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = if (uiState.isFreeRideMode) "Free Cruise" else "${uiState.activeRoute.formattedEtaMinutes} min",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF15803D),
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.isFreeRideMode) "(Radar)" else "(${uiState.activeRoute.formattedDistanceKm})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (uiState.isFreeRideMode) HearWayPalette.BrandBlue else HearWayPalette.TextSecondary,
                                modifier = Modifier.padding(bottom = 2.dp),
                                maxLines = 1
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFDCFCE7)
                            ) {
                                Text(
                                    text = if (uiState.isFreeRideMode) "Radar Active" else uiState.activeRoute.congestionLevel.label,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF15803D),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.isFreeRideMode) "Live Scanning" else "${uiState.activeRoute.primaryHighwayCode} Corridor",
                                fontSize = 11.5.sp,
                                color = HearWayPalette.TextSecondary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Offline Corridor Caching Progress & Status Badge
                        OfflineCorridorCacheProgressBadge(
                            progress = uiState.preCacheProgress,
                            isComplete = uiState.isCorridorPreCached,
                            onClick = { isSheetExpanded = !isSheetExpanded }
                        )

                        // Quick Navigation Action
                        Button(
                            onClick = if (uiState.isFreeRideMode) onStartFreeRide else onStartNavigation,
                            modifier = Modifier.height(40.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.isFreeRideMode) Color(0xFF047857) else HearWayPalette.BrandBlue
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                        ) {
                            Icon(
                                imageVector = if (uiState.isFreeRideMode) Icons.Default.Explore else Icons.Default.Navigation,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (uiState.isFreeRideMode) "Cruise" else "Start",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(
                            onClick = { isSheetExpanded = !isSheetExpanded },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (isSheetExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                                contentDescription = if (isSheetExpanded) "Collapse" else "Expand",
                                tint = HearWayPalette.TextSecondary
                            )
                        }
                    }
                }

                // Expanded Detailed Section (Visible when dragged or tapped)
                AnimatedVisibility(
                    visible = isSheetExpanded,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        Divider(
                            modifier = Modifier.padding(bottom = 12.dp),
                            color = HearWayPalette.DividerSubtle
                        )

                        // Mode Switcher Segmented Tabs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFF1F5F9))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (!uiState.isFreeRideMode) Color.White else Color.Transparent,
                                shadowElevation = if (!uiState.isFreeRideMode) 1.dp else 0.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onToggleFreeRideMode(false) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Directions,
                                        contentDescription = null,
                                        tint = if (!uiState.isFreeRideMode) HearWayPalette.BrandBlue else HearWayPalette.TextSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Corridor Route",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (!uiState.isFreeRideMode) HearWayPalette.BrandBlue else HearWayPalette.TextSecondary
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (uiState.isFreeRideMode) Color.White else Color.Transparent,
                                shadowElevation = if (uiState.isFreeRideMode) 1.dp else 0.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onToggleFreeRideMode(true) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Explore,
                                        contentDescription = null,
                                        tint = if (uiState.isFreeRideMode) Color(0xFF047857) else HearWayPalette.TextSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Free Ride Mode",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (uiState.isFreeRideMode) Color(0xFF047857) else HearWayPalette.TextSecondary
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Routing & Corridor Engine Status
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(HearWayPalette.BrandBlueLight),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AltRoute,
                                    contentDescription = null,
                                    tint = HearWayPalette.BrandBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Live Highway Corridor Engine",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = HearWayPalette.TextPrimary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = HearWayPalette.BrandBlueLight
                                    ) {
                                        Text(
                                            text = "LIVE",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = HearWayPalette.BrandBlue,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (uiState.isFreeRideMode) {
                                        "Free Cruise • Real-time road snapping, IMU jolts & V2V radar mesh active"
                                    } else {
                                        "${uiState.activeRoute.originName} to ${uiState.activeRoute.destinationName}"
                                    },
                                    fontSize = 11.5.sp,
                                    color = HearWayPalette.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Offline Corridor Pre-Cache & Shield Stats
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Offline SQLite Corridor Shield",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = HearWayPalette.TextSecondary
                                )
                            }
                            Text(
                                text = "${uiState.evaluatedHazards.size} Hazards Pre-Cached • 100% Offline Ready",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF15803D)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        LinearProgressIndicator(
                            progress = { uiState.preCacheProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = Color(0xFF16A34A),
                            trackColor = Color(0xFFDCFCE7)
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Expanded Action Buttons Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = if (uiState.isFreeRideMode) onStartFreeRide else onStartNavigation,
                                modifier = Modifier
                                    .weight(1.1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (uiState.isFreeRideMode) Color(0xFF047857) else HearWayPalette.BrandBlue
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                            ) {
                                Icon(
                                    imageVector = if (uiState.isFreeRideMode) Icons.Default.Explore else Icons.Default.Navigation,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (uiState.isFreeRideMode) "Start Free Cruise" else "Start Navigation",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = onOpenDemoLab,
                                modifier = Modifier
                                    .weight(0.75f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HearWayPalette.TextPrimary)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Science,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color(0xFF0284C7)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Demo Lab",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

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
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close Search")
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Where to? (Highway Search)",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = HearWayPalette.TextPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChanged,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = HearWayPalette.BrandBlue
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChanged("") }) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Clear Text")
                    }
                }
            },
            placeholder = { Text("Search city, highway corridor, or landmark...") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Verified Highway Corridors & Places",
            fontSize = 12.5.sp,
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
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectPlace(place) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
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
                                    tint = HearWayPalette.BrandBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = place.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HearWayPalette.TextPrimary
                                )
                                Text(
                                    text = place.subtitle,
                                    fontSize = 12.sp,
                                    color = HearWayPalette.TextSecondary
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFDCFCE7)
                        ) {
                            Text(
                                text = place.highwayTag,
                                fontSize = 11.sp,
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
