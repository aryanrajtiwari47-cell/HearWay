package com.quantamspark.hearway.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.quantamspark.hearway.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quantamspark.hearway.BuildConfig
import com.quantamspark.hearway.core.security.VehicleProfile
import com.quantamspark.hearway.ui.AnomalyThreatTier
import com.quantamspark.hearway.ui.EvaluatedHazardUiModel
import com.quantamspark.hearway.ui.theme.HearWayPalette
import com.quantamspark.hearway.ui.viewmodel.HearWayUiState
import com.quantamspark.hearway.ui.viewmodel.V2vBehaviorType
import kotlin.math.roundToInt

@Composable
fun Stage3ZeroGlareCriticalAlertSheet(
    hazard: EvaluatedHazardUiModel,
    priorityLabel: String,
    isListeningForVoice: Boolean,
    isRiderMode: Boolean = false,
    onConfirmPlusOne: () -> Unit,
    onVoiceConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        shape = RoundedCornerShape(16.dp),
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
                text = "AUDIO-FIRST ALERT • ${priorityLabel.uppercase()}",
                color = Color(0xFF94A3B8),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(HearWayPalette.ThreatRed),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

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
                text = hazard.trustSummaryLabel,
                color = Color(0xFF38BDF8),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isListeningForVoice) Color(0xFF7F1D1D) else Color(0xFF111827),
                modifier = Modifier.clickable { onVoiceConfirm() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = if (isListeningForVoice) Color(0xFFEF4444) else HearWayPalette.ThreatRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isListeningForVoice) {
                            "Listening: Say \"Confirm\" or \"Haan\"..."
                        } else {
                            "Tap or Say \"Confirm\" to verify hands-free"
                        },
                        color = Color(0xFFE2E8F0),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val buttonHeight = if (isRiderMode) 76.dp else 52.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onConfirmPlusOne,
                    modifier = Modifier
                        .weight(1f)
                        .height(buttonHeight),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = HearWayPalette.ThreatRed)
                ) {
                    Icon(imageVector = Icons.Default.ThumbUp, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("+1 Confirm", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(buttonHeight),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Dismiss", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ReportAnomalyAndV2vModal(
    targetLat: Double,
    targetLon: Double,
    isNightMode: Boolean = false,
    onClose: () -> Unit,
    onSubmitSurfaceHazard: (AnomalyThreatTier, String) -> Unit,
    onTriggerV2vBeacon: (V2vBehaviorType) -> Unit
) {
    var selectedTier by remember { mutableStateOf(AnomalyThreatTier.RED_CRITICAL) }
    var notes by remember { mutableStateOf("") }

    val screenBg = if (isNightMode) Color(0xFF050810) else Color.White
    val cardBg = if (isNightMode) Color(0xFF0B1120) else Color.White
    val subtleBorder = if (isNightMode) Color(0xFF1E293B) else HearWayPalette.DividerSubtle
    val primaryText = if (isNightMode) Color(0xFFE2E8F0) else HearWayPalette.TextPrimary
    val secondaryText = if (isNightMode) Color(0xFF94A3B8) else HearWayPalette.TextSecondary
    val accentBlue = if (isNightMode) Color(0xFF0369A1) else HearWayPalette.BrandBlue

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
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
                    color = primaryText
                )
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = primaryText
                    )
                }
            }

            Text(
                text = String.format("GPS Locked: %.4f, %.4f (Highway Corridor)", targetLat, targetLon),
                fontSize = 13.sp,
                color = secondaryText
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "1. Static Road Surface Hazard",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = primaryText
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
                            color = if (isSelected) tier.primaryColor else subtleBorder,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { selectedTier = tier },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg)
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
                            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = primaryText)
                            Text(sub, fontSize = 12.5.sp, color = secondaryText)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "2. Moving Vehicle Behavior (V2V 60s Beacon)",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = primaryText
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onTriggerV2vBeacon(V2vBehaviorType.LEARNER_AHEAD) },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, subtleBorder)
                ) {
                    Icon(
                        imageVector = Icons.Default.School,
                        contentDescription = null,
                        tint = if (isNightMode) Color(0xFFA78BFA) else Color(0xFF7C3AED),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Learner Ahead",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = if (isNightMode) Color(0xFFA78BFA) else Color(0xFF7C3AED)
                    )
                }

                OutlinedButton(
                    onClick = { onTriggerV2vBeacon(V2vBehaviorType.RECKLESS_APPROACHING) },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, subtleBorder)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = HearWayPalette.ThreatRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reckless Driver", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = HearWayPalette.ThreatRed)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 100) notes = it },
                placeholder = {
                    Text(
                        text = "Voice or text note (e.g. Left lane near Kharar flyover)",
                        color = secondaryText
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { onSubmitSurfaceHazard(selectedTier, notes) },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accentBlue)
        ) {
            Icon(imageVector = Icons.Default.Send, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Pin Road Hazard to Corridor", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun CleanSettingsScreen(
    uiState: HearWayUiState,
    onToggleAudio: (Boolean) -> Unit,
    onToggleOffline: (Boolean) -> Unit,
    onToggleV2vVisibility: (Boolean) -> Unit = {},
    onToggleCameraDms: (Boolean) -> Unit = {},
    onSelectVehicleProfile: (VehicleProfile) -> Unit = {},
    onToggleNightMode: (Boolean) -> Unit = {},
    onToggleLearnerMode: () -> Unit = {},
    onOpenAndroidAutoHeadUnit: () -> Unit = {},
    onOpenDemoLab: () -> Unit = {},
    onToggleCsvRecording: () -> Unit = {},
    onTagMlEvent: (String) -> Unit = {},
    onClearAllPins: () -> Unit,
    onRestoreNh5Corridor: () -> Unit,
    onOpenOnboardingWalkthrough: () -> Unit = {},
    onBack: () -> Unit
) {
    val isNight = uiState.nightModeOledEnabled
    val screenBg = if (isNight) Color(0xFF050810) else HearWayPalette.BackgroundLight
    val cardBg = if (isNight) Color(0xFF0B1120) else Color.White
    val cardBorderColor = if (isNight) Color(0xFF1E293B) else Color(0xFFE2E8F0)
    val dividerColor = if (isNight) Color(0xFF1E293B) else Color(0xFFF1F5F9)
    val primaryText = if (isNight) Color(0xFFE2E8F0) else HearWayPalette.TextPrimary
    val secondaryText = if (isNight) Color(0xFF94A3B8) else HearWayPalette.TextSecondary
    val accentBlue = if (isNight) Color(0xFF0369A1) else HearWayPalette.BrandBlue

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = primaryText
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Settings",
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                color = primaryText
            )
            Spacer(modifier = Modifier.weight(1f))
            Image(
                painter = painterResource(id = R.drawable.ic_hearway_logo),
                contentDescription = "HearWay Shield Logo",
                modifier = Modifier.size(28.dp)
            )
        }

        // GROUP 1: VEHICLE & DRIVING
        Text(
            text = "VEHICLE & DRIVING",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = secondaryText,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp)
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Segmented 4W Car / 2W Rider Switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isNight) Color(0xFF111827) else Color(0xFFF1F5F9))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VehicleProfile.values().forEach { profile ->
                        val selected = uiState.vehicleProfile == profile
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (selected) accentBlue else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectVehicleProfile(profile) }
                        ) {
                            Text(
                                text = if (profile == VehicleProfile.FOUR_WHEELER) "4W Car" else "2W Rider",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else secondaryText,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 9.dp)
                            )
                        }
                    }
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp), color = dividerColor)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Night Mode (OLED)", fontWeight = FontWeight.Bold, color = primaryText)
                        Text(
                            text = "Zero-glare obsidian cockpit synced with Dark Night map tiles.",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.nightModeOledEnabled,
                        onCheckedChange = onToggleNightMode,
                        colors = SwitchDefaults.colors(checkedTrackColor = accentBlue)
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp), color = dividerColor)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Audio & Haptic Alerts", fontWeight = FontWeight.Bold, color = primaryText)
                        Text(
                            text = "Bilingual TTS cues with priority-coded vibration patterns.",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.audioAlertsEnabled,
                        onCheckedChange = onToggleAudio,
                        colors = SwitchDefaults.colors(checkedTrackColor = accentBlue)
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp), color = dividerColor)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Learner Beacon (L)", fontWeight = FontWeight.Bold, color = primaryText)
                        Text(
                            text = "Broadcasts a courteous L-driver advisory to trailing V2V vehicles.",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.isBroadcastingLearnerMode,
                        onCheckedChange = { onToggleLearnerMode() },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF7C3AED))
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp), color = dividerColor)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Strict Offline SQLite Mode", fontWeight = FontWeight.Bold, color = primaryText)
                        Text(
                            text = "Uses pre-cached local corridor records only.",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.forceOfflineSqliteMode,
                        onCheckedChange = onToggleOffline,
                        colors = SwitchDefaults.colors(checkedTrackColor = accentBlue)
                    )
                }
            }
        }

        // GROUP 2: CONNECTED SAFETY
        Text(
            text = "CONNECTED SAFETY",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = secondaryText,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 6.dp)
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("V2V Mesh Visibility", fontWeight = FontWeight.Bold, color = primaryText)
                        Text(
                            text = "Share speed, heading & hard-brake alerts with vehicles within 500m.",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.v2vVehicleVisibilityEnabled,
                        onCheckedChange = onToggleV2vVisibility,
                        colors = SwitchDefaults.colors(checkedTrackColor = accentBlue)
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp), color = dividerColor)

                val isRider = uiState.vehicleProfile == VehicleProfile.TWO_WHEELER
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Front-Camera DMS", fontWeight = FontWeight.Bold, color = primaryText)
                        Text(
                            text = if (isRider) {
                                "Auto-off in 2W Rider Mode (helmet & pocket safe)."
                            } else {
                                "On-device eye/yawn tracking (auto-cuts off at 42°C)."
                            },
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = !isRider && uiState.cameraDmsEnabled,
                        enabled = !isRider,
                        onCheckedChange = onToggleCameraDms,
                        colors = SwitchDefaults.colors(checkedTrackColor = accentBlue)
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp), color = dividerColor)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAndroidAutoHeadUnit() }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Android Auto DHU Preview", fontWeight = FontWeight.Bold, color = primaryText)
                        Text(
                            text = "Open split-screen car infotainment companion preview.",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                    Text(">", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = secondaryText)
                }
            }
        }

        // GROUP 3: DEVELOPER & ML LOGGER
        Text(
            text = "DEVELOPER",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = secondaryText,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 6.dp)
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDemoLab() }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Simulation Lab", fontWeight = FontWeight.Bold, color = primaryText)
                        Text(
                            text = "Test Auto-Drive, simulated potholes, voice NLU & DMS scenarios.",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                    Text(">", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = secondaryText)
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp), color = dividerColor)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("50 Hz IMU ML Logger", fontWeight = FontWeight.Bold, color = primaryText)
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (uiState.isCsvDatasetLogging) Color(0xFF450A0A) else (if (isNight) Color(0xFF1E293B) else Color(0xFFF1F5F9))
                            ) {
                                Text(
                                    text = if (uiState.isCsvDatasetLogging) "REC: ${uiState.csvLoggedSamplesCount}" else "STANDBY",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (uiState.isCsvDatasetLogging) Color(0xFFF87171) else secondaryText,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Records labeled CSV drives for 1D-CNN model training.",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = onToggleCsvRecording,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isCsvDatasetLogging) Color(0xFFDC2626) else accentBlue
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(
                            text = if (uiState.isCsvDatasetLogging) "Stop" else "Record",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (uiState.isCsvDatasetLogging && uiState.speedKmh <= 5f) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("POTHOLE", "SPEED_BREAKER", "HARD_BRAKE", "ROUGH_PATCH").forEach { label ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isNight) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onTagMlEvent(label) }
                            ) {
                                Text(
                                    text = label.replace("_", " "),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = primaryText,
                                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 2.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp), color = dividerColor)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onClearAllPins() }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Clear All Anomaly Pins", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    Icon(imageVector = Icons.Default.Delete, contentDescription = "Clear Pins", tint = Color(0xFFEF4444))
                }

                if (BuildConfig.DEBUG) {
                    Divider(modifier = Modifier.padding(vertical = 10.dp), color = dividerColor)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRestoreNh5Corridor() }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Restore NH-5 Corridor Pins", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Restore NH-5", tint = Color(0xFF38BDF8))
                    }
                }
            }
        }

        // Section 6: Feature Tour & Onboarding Walkthrough
        Text(
            text = "FEATURE TOUR & ONBOARDING",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF64748B),
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 6.dp)
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = BorderStroke(1.dp, cardBorderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenOnboardingWalkthrough() }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Replay Interactive Feature Tour",
                            color = accentBlue,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "9-slide animated Material 3 walkthrough of all HearWay features.",
                            color = secondaryText,
                            fontSize = 11.5.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Explore,
                        contentDescription = "Feature Tour",
                        tint = accentBlue
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))
    }
}
