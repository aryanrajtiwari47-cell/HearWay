package com.quantamspark.hearway.ui.screens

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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quantamspark.hearway.BuildConfig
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
    onConfirmPlusOne: () -> Unit,
    onVoiceConfirm: () -> Unit,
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
                shape = RoundedCornerShape(20.dp),
                color = if (isListeningForVoice) Color(0xFF7F1D1D) else Color(0xFF111827),
                modifier = Modifier.clickable { onVoiceConfirm() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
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
                        text = if (isListeningForVoice) {
                            "🎙️ Listening: Say \"Confirm\" or \"Haan\"..."
                        } else {
                            "🎙️ Tap or Say \"Confirm\" to verify hands-free"
                        },
                        color = Color(0xFFE2E8F0),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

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
                text = String.format("GPS Locked: %.4f, %.4f (Highway Corridor)", targetLat, targetLon),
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
    onToggleV2vVisibility: (Boolean) -> Unit = {},
    onToggleCameraDms: (Boolean) -> Unit = {},
    onToggleCsvRecording: () -> Unit = {},
    onTagMlEvent: (String) -> Unit = {},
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
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("V2V Vehicle Mesh Visibility", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Broadcasts speed & position so nearby visible vehicles see you on highway radar, and alerts you when peers are within 500m.",
                            fontSize = 12.sp,
                            color = HearWayPalette.TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.v2vVehicleVisibilityEnabled,
                        onCheckedChange = onToggleV2vVisibility,
                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF0284C7))
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Front-Camera Driver Monitoring (DMS)", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Real-time on-device eye closure (EAR) and yawn (MAR) tracking via ML Kit Face Detection. Completely private (0 frames stored or uploaded). Thermal watchdog auto-disables camera at 42°C.",
                            fontSize = 12.sp,
                            color = HearWayPalette.TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.cameraDmsEnabled,
                        onCheckedChange = onToggleCameraDms,
                        colors = SwitchDefaults.colors(checkedTrackColor = HearWayPalette.BrandBlue)
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Highway Hazard Marking", fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFDCFCE7)
                            ) {
                                Text(
                                    text = "PERMANENT",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF15803D),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Potholes, unmarked speed breakers, and road hazards are permanently pinned and always visible on your corridor map for maximum highway safety.",
                            fontSize = 12.sp,
                            color = HearWayPalette.TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Permanently Active",
                        tint = Color(0xFF16A34A),
                        modifier = Modifier.size(24.dp)
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 8.dp))

                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("50 Hz IMU ML Logger", fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (uiState.isCsvDatasetLogging) Color(0xFFFEE2E2) else Color(0xFFF1F5F9)
                                ) {
                                    Text(
                                        text = if (uiState.isCsvDatasetLogging) "REC: ${uiState.csvLoggedSamplesCount} SAMPLES" else "STANDBY",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (uiState.isCsvDatasetLogging) Color(0xFFDC2626) else Color(0xFF64748B),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Records orientation-normalized IMU streams to CSV for 1D-CNN Model 1 training.",
                                fontSize = 12.sp,
                                color = HearWayPalette.TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = onToggleCsvRecording,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.isCsvDatasetLogging) Color(0xFFDC2626) else HearWayPalette.BrandBlue
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                if (uiState.isCsvDatasetLogging) "Stop CSV" else "Start CSV",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (uiState.isCsvDatasetLogging) {
                        Spacer(modifier = Modifier.height(10.dp))
                        if (uiState.speedKmh > 5f) {
                            Text(
                                "⚠️ Tagging buttons locked above 5 km/h to prevent driver distraction. Use voice tagging or tag when parked.",
                                fontSize = 11.sp,
                                color = HearWayPalette.ThreatRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Text(
                                "Tap to retroactively tag past 1.5s drive window:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HearWayPalette.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("POTHOLE", "SPEED_BREAKER", "HARD_BRAKE", "ROUGH_PATCH").forEach { label ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFF3F4F6),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onTagMlEvent(label) }
                                    ) {
                                        Text(
                                            text = label.replace("_", " "),
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1F2937),
                                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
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

                if (BuildConfig.DEBUG) {
                    Divider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRestoreNh5Corridor() }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "[Debug Only] Restore NH-5 Demo Corridor (4 Pins)",
                            color = HearWayPalette.BrandBlue,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
