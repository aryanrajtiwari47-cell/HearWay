package com.quantamspark.hearway.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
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
import androidx.compose.ui.res.painterResource
import com.quantamspark.hearway.R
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
    onToggleNightMode: (Boolean) -> Unit = {},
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

    // Smooth spring animation for bottom sheet height & floating controls clearance
    val sheetPeekHeight = 104.dp
    val sheetExpandedHeight = 420.dp
    val animatedSheetHeight by animateDpAsState(
        targetValue = if (isSheetExpanded) sheetExpandedHeight else sheetPeekHeight,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
        label = "sheetHeight"
    )

    val isNight = uiState.nightModeOledEnabled
    val cardBg by animateColorAsState(
        targetValue = if (isNight) Color(0xFF0B1120) else Color.White,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "stage1CardBg"
    )
    val cardBorder = if (isNight) BorderStroke(1.dp, Color(0xFF1E293B)) else null
    val primaryText by animateColorAsState(
        targetValue = if (isNight) Color(0xFFE2E8F0) else HearWayPalette.TextPrimary,
        animationSpec = tween(durationMillis = 240),
        label = "stage1PrimaryText"
    )
    val secondaryText by animateColorAsState(
        targetValue = if (isNight) Color(0xFF94A3B8) else HearWayPalette.TextSecondary,
        animationSpec = tween(durationMillis = 240),
        label = "stage1SecondaryText"
    )
    val accentBlue by animateColorAsState(
        targetValue = if (isNight) Color(0xFF0369A1) else HearWayPalette.BrandBlue,
        animationSpec = tween(durationMillis = 240),
        label = "stage1AccentBlue"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Top Floating Search Bar & Clean 3-Chip Strip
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
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = cardBorder,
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
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isNight) Color(0xFF1E293B) else HearWayPalette.BrandBlueLight),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.isFreeRideMode) {
                                Icon(
                                    imageVector = Icons.Default.Explore,
                                    contentDescription = "Free Cruise",
                                    tint = if (isNight) Color(0xFF38BDF8) else HearWayPalette.BrandBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_hearway_logo),
                                    contentDescription = "HearWay Shield Logo",
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Text(
                                text = if (uiState.isFreeRideMode) "FREE CRUISE RADAR" else "WHERE TO?",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (uiState.isFreeRideMode) Color(0xFF10B981) else (if (isNight) Color(0xFF38BDF8) else HearWayPalette.BrandBlue),
                                letterSpacing = 0.6.sp
                            )
                            Text(
                                text = if (uiState.isFreeRideMode) "Open Spatial Radar Active" else uiState.activeRoute.destinationName,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = primaryText,
                                maxLines = 1
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenDestinationSearch,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                tint = if (isNight) Color(0xFF38BDF8) else HearWayPalette.BrandBlue
                            )
                        }

                        IconButton(
                            onClick = { onToggleNightMode(!isNight) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isNight) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = if (isNight) "Switch to Light Theme" else "Switch to OLED Dark Theme",
                                tint = if (isNight) Color(0xFFFBBF24) else Color(0xFF475569)
                            )
                        }

                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Settings",
                                tint = primaryText
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Clean 3-Chip Primary Strip (Car/Rider, Free Cruise, Weather)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isRider = uiState.vehicleProfile == VehicleProfile.TWO_WHEELER
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        isRider && isNight -> Color(0xFF451A03)
                        isRider -> Color(0xFFFEF3C7)
                        isNight -> Color(0xFF0B1120)
                        else -> Color.White
                    },
                    border = if (isNight) BorderStroke(1.dp, if (isRider) Color(0xFFD97706) else Color(0xFF1E293B)) else null,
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
                            imageVector = if (isRider) Icons.Default.TwoWheeler else Icons.Default.DirectionsCar,
                            contentDescription = null,
                            tint = if (isRider) Color(0xFFF59E0B) else primaryText,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isRider) "2W Rider" else "4W Car",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isRider) Color(0xFFFBBF24) else primaryText
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        uiState.isFreeRideMode && isNight -> Color(0xFF064E3B)
                        uiState.isFreeRideMode -> Color(0xFFDCFCE7)
                        isNight -> Color(0xFF0B1120)
                        else -> Color.White
                    },
                    border = if (isNight) BorderStroke(1.dp, if (uiState.isFreeRideMode) Color(0xFF10B981) else Color(0xFF1E293B)) else null,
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
                            tint = if (uiState.isFreeRideMode) Color(0xFF34D399) else primaryText,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Free Cruise",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.isFreeRideMode) Color(0xFF34D399) else primaryText
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        uiState.weatherRisk.isWetOrFoggy && isNight -> Color(0xFF7C2D12)
                        uiState.weatherRisk.isWetOrFoggy -> Color(0xFFFEF3C7)
                        isNight -> Color(0xFF0B1120)
                        else -> Color.White
                    },
                    border = if (isNight) BorderStroke(1.dp, if (uiState.weatherRisk.isWetOrFoggy) Color(0xFFEA580C) else Color(0xFF1E293B)) else null,
                    shadowElevation = 1.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Cloud,
                            contentDescription = null,
                            tint = if (uiState.weatherRisk.isWetOrFoggy) Color(0xFFFDBA74) else Color(0xFF38BDF8),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = uiState.weatherRisk.conditionSummary.substringBefore(" •"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.weatherRisk.isWetOrFoggy) Color(0xFFFDBA74) else primaryText
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isNight) Color(0xFF1E1B4B) else Color(0xFFEEF2FF),
                    border = BorderStroke(1.dp, if (isNight) Color(0xFF6366F1) else Color(0xFFA5B4FC)),
                    shadowElevation = 1.dp,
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
                            tint = if (isNight) Color(0xFFA5B4FC) else Color(0xFF4F46E5),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "DTI Demo",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isNight) Color(0xFFC7D2FE) else Color(0xFF4338CA)
                        )
                    }
                }
            }
        }

        // Map Floating Controls: Recenter, Layers, Voice Mic, and Report Hazard
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = animatedSheetHeight + 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val fabBg = if (isNight) Color(0xFF0B1120) else Color.White
            FloatingActionButton(
                onClick = onRecenter,
                shape = CircleShape,
                containerColor = fabBg,
                contentColor = primaryText,
                modifier = Modifier
                    .size(46.dp)
                    .then(if (isNight) Modifier.border(1.dp, Color(0xFF1E293B), CircleShape) else Modifier)
            ) {
                Icon(imageVector = Icons.Default.MyLocation, contentDescription = "Your Location")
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
                Icon(imageVector = Icons.Default.Layers, contentDescription = "Map Layers")
            }

            FloatingActionButton(
                onClick = onStartVoiceTagging,
                shape = CircleShape,
                containerColor = if (uiState.voiceListenStatus.isListening) Color(0xFFDC2626) else accentBlue,
                contentColor = Color.White,
                modifier = Modifier.size(46.dp)
            ) {
                Icon(imageVector = Icons.Default.Mic, contentDescription = "Voice Search & Tag", modifier = Modifier.size(20.dp))
            }

            FloatingActionButton(
                onClick = onOpenReportSheet,
                shape = CircleShape,
                containerColor = if (isNight) Color(0xFF9A3412) else Color(0xFFEA580C),
                contentColor = Color.White,
                modifier = Modifier.size(46.dp)
            ) {
                Icon(imageVector = Icons.Default.Warning, contentDescription = "Report Hazard", modifier = Modifier.size(20.dp))
            }
        }

        // Map Layers Popup Menu
        AnimatedVisibility(
            visible = uiState.showLayerMenu,
            enter = scaleIn(initialScale = 0.92f, animationSpec = tween(180, easing = FastOutSlowInEasing)) + fadeIn(tween(160)),
            exit = scaleOut(targetScale = 0.92f, animationSpec = tween(140)) + fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = animatedSheetHeight + 180.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = cardBorder,
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier.width(220.dp)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        text = "Map View Options",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = secondaryText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                    HearWayMapLayerMode.values().forEach { mode ->
                        val selected = mode == uiState.mapLayerMode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                selected && isNight -> Color(0xFF1E293B)
                                selected -> HearWayPalette.BrandBlueLight
                                else -> Color.Transparent
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLayer(mode) }
                        ) {
                            Text(
                                text = mode.displayName,
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = when {
                                    selected && isNight -> Color(0xFF38BDF8)
                                    selected -> HearWayPalette.BrandBlue
                                    else -> primaryText
                                },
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
                .animateContentSize(animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f)),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = cardBorder,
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
                            .background(if (isNight) Color(0xFF334155) else Color(0xFFCBD5E1))
                    )
                }

                val statusGreenText = if (isNight) Color(0xFF34D399) else Color(0xFF15803D)
                val statusGreenBg = if (isNight) Color(0xFF064E3B) else Color(0xFFDCFCE7)
                val highlightBlueText = if (isNight) Color(0xFF38BDF8) else HearWayPalette.BrandBlue
                val highlightBlueBg = if (isNight) Color(0xFF1E293B) else HearWayPalette.BrandBlueLight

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
                                color = statusGreenText,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.isFreeRideMode) "(Radar)" else "(${uiState.activeRoute.formattedDistanceKm})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (uiState.isFreeRideMode) highlightBlueText else secondaryText,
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
                                color = statusGreenBg
                            ) {
                                Text(
                                    text = if (uiState.isFreeRideMode) "Radar Active" else uiState.activeRoute.congestionLevel.label,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = statusGreenText,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.isFreeRideMode) "Live Scanning" else "${uiState.activeRoute.primaryHighwayCode} Corridor",
                                fontSize = 11.5.sp,
                                color = secondaryText,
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
                                containerColor = if (uiState.isFreeRideMode) Color(0xFF047857) else accentBlue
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
                                tint = secondaryText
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
                            color = if (isNight) Color(0xFF1E293B) else HearWayPalette.DividerSubtle
                        )

                        // Mode Switcher Segmented Tabs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isNight) Color(0xFF111827) else Color(0xFFF1F5F9))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (!uiState.isFreeRideMode) (if (isNight) Color(0xFF1E293B) else Color.White) else Color.Transparent,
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
                                        tint = if (!uiState.isFreeRideMode) highlightBlueText else secondaryText,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Corridor Route",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (!uiState.isFreeRideMode) highlightBlueText else secondaryText
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (uiState.isFreeRideMode) (if (isNight) Color(0xFF1E293B) else Color.White) else Color.Transparent,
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
                                        tint = if (uiState.isFreeRideMode) statusGreenText else secondaryText,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Free Ride Mode",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (uiState.isFreeRideMode) statusGreenText else secondaryText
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
                                    .background(highlightBlueBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AltRoute,
                                    contentDescription = null,
                                    tint = highlightBlueText,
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
                                        color = primaryText
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = highlightBlueBg
                                    ) {
                                        Text(
                                            text = "LIVE",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = highlightBlueText,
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
                                    color = secondaryText,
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
                                    tint = statusGreenText,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Offline SQLite Corridor Shield",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = secondaryText
                                )
                            }
                            Text(
                                text = "${uiState.evaluatedHazards.size} Hazards Pre-Cached • 100% Offline Ready",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = statusGreenText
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
                            trackColor = statusGreenBg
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
                                    containerColor = if (uiState.isFreeRideMode) Color(0xFF047857) else accentBlue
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
                                border = BorderStroke(1.dp, if (isNight) Color(0xFF334155) else HearWayPalette.DividerSubtle),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = primaryText)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Science,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = highlightBlueText
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "DTI Demo",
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
    isNightMode: Boolean = false,
    onQueryChanged: (String) -> Unit,
    onSelectPlace: (PlaceSearchResult) -> Unit,
    onClose: () -> Unit
) {
    val screenBg = if (isNightMode) Color(0xFF050810) else Color.White
    val cardBg = if (isNightMode) Color(0xFF0B1120) else Color(0xFFF8FAFC)
    val cardBorder = if (isNightMode) BorderStroke(1.dp, Color(0xFF1E293B)) else null
    val primaryText = if (isNightMode) Color(0xFFE2E8F0) else HearWayPalette.TextPrimary
    val secondaryText = if (isNightMode) Color(0xFF94A3B8) else HearWayPalette.TextSecondary
    val accentBlue = if (isNightMode) Color(0xFF38BDF8) else HearWayPalette.BrandBlue

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Search",
                        tint = primaryText
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Where to? (Highway Search)",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = primaryText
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
                    tint = accentBlue
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChanged("") }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear Text",
                            tint = secondaryText
                        )
                    }
                }
            },
            placeholder = {
                Text(
                    text = "Search city, highway corridor, or landmark...",
                    color = secondaryText
                )
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Verified Highway Corridors & Places",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = secondaryText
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
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = cardBorder,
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
                                    .background(if (isNightMode) Color(0xFF1E293B) else HearWayPalette.BrandBlueLight),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Place,
                                    contentDescription = null,
                                    tint = accentBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = place.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = primaryText
                                )
                                Text(
                                    text = place.subtitle,
                                    fontSize = 12.sp,
                                    color = secondaryText
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isNightMode) Color(0xFF064E3B) else Color(0xFFDCFCE7)
                        ) {
                            Text(
                                text = place.highwayTag,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isNightMode) Color(0xFF34D399) else Color(0xFF047857),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
