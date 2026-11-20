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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import com.quantamspark.hearway.ui.theme.HearWayPalette
import com.quantamspark.hearway.ui.viewmodel.HearWayUiState

@Composable
fun DemoSimulationLabScreen(
    uiState: HearWayUiState,
    onBack: () -> Unit,
    onLaunchCockpit: () -> Unit,
    onToggleAutoDriveDemo: () -> Unit,
    onSimulateImuJolt: () -> Unit,
    onStartVoiceTagging: () -> Unit,
    onSimulateVoiceTag: () -> Unit,
    onCycleDmsStatus: () -> Unit,
    onToggleLearnerMode: () -> Unit,
    onRestoreNh5Corridor: () -> Unit,
    onClearAllPins: () -> Unit,
    onToggleCsvRecording: () -> Unit,
    onSimulateHardBrakeV2v: () -> Unit = {},
    onSimulateTollPlaza: () -> Unit = {},
    onSimulateTrafficJam: () -> Unit = {},
    onSimulateDenseFog: () -> Unit = {},
    onClearDemoScenarios: () -> Unit = {}
) {
    val isNight = uiState.nightModeOledEnabled
    val screenBg = if (isNight) Color(0xFF050810) else Color(0xFFF8FAFC)
    val cardBg = if (isNight) Color(0xFF0B1120) else Color.White
    val subtleSurfaceBg = if (isNight) Color(0xFF111827) else Color(0xFFF1F5F9)
    val cardBorderColor = if (isNight) Color(0xFF1E293B) else Color(0xFFE2E8F0)
    val primaryText = if (isNight) Color(0xFFE2E8F0) else HearWayPalette.TextPrimary
    val secondaryText = if (isNight) Color(0xFF94A3B8) else HearWayPalette.TextSecondary
    val accentBlue = if (isNight) Color(0xFF0369A1) else HearWayPalette.BrandBlue
    val highlightBlue = if (isNight) Color(0xFF38BDF8) else HearWayPalette.BrandBlue

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
    ) {
        // Top App Bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = cardBg,
            shadowElevation = if (isNight) 0.dp else 3.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "Back to Navigation",
                                tint = primaryText
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Science,
                                    contentDescription = null,
                                    tint = highlightBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "DTI Demo Lab",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = primaryText
                                )
                            }
                            Text(
                                text = "Highway Telemetry, IMU & Voice Fuzzer",
                                fontSize = 12.sp,
                                color = secondaryText
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            uiState.isAutoDriveDemoRunning && isNight -> Color(0xFF064E3B)
                            uiState.isAutoDriveDemoRunning -> Color(0xFFDCFCE7)
                            else -> subtleSurfaceBg
                        }
                    ) {
                        Text(
                            text = if (uiState.isAutoDriveDemoRunning) "● SIM RUNNING" else "STANDBY",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                uiState.isAutoDriveDemoRunning && isNight -> Color(0xFF34D399)
                                uiState.isAutoDriveDemoRunning -> Color(0xFF15803D)
                                else -> secondaryText
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Scrollable Simulation Controllers
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Master Action: Jump Straight to Cockpit
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                border = if (isNight) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E293B)) else null,
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Highway Driving Cockpit",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "View simulated driving in clean highway HUD",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.5.sp
                        )
                    }
                    Button(
                        onClick = onLaunchCockpit,
                        colors = ButtonDefaults.buttonColors(containerColor = accentBlue),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Navigation,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open HUD", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // DTI Demo: 1-Tap Indoor Highway Scenario Triggers
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (isNight) Color(0xFF4F46E5) else Color(0xFFC7D2FE)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DTI Demo — Highway Scenarios",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = primaryText
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = subtleSurfaceBg,
                            modifier = Modifier.clickable { onClearDemoScenarios() }
                        ) {
                            Text(
                                text = "Reset",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = secondaryText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Trigger live voice + HUD alerts indoors, then tap Open HUD to show them on the cockpit.",
                        fontSize = 12.sp,
                        color = secondaryText
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSimulateHardBrakeV2v,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                        ) {
                            Text("Hard-Brake V2V", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        Button(
                            onClick = onSimulateTollPlaza,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accentBlue)
                        ) {
                            Text("Toll Plaza 800m", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSimulateTrafficJam,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                        ) {
                            Text("Traffic Jam 1.2km", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        Button(
                            onClick = onSimulateDenseFog,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.weatherRisk.isSevereVisibility) Color(0xFF047857) else Color(0xFF4F46E5)
                            )
                        ) {
                            Text(
                                text = if (uiState.weatherRisk.isSevereVisibility) "Clear Fog" else "Dense Fog +60%",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Section 1: Auto-Drive Playback Controller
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = null,
                                tint = highlightBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Auto-Drive Highway Playback",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isNight) Color(0xFF1E293B) else Color(0xFFEFF6FF)
                        ) {
                            Text(
                                text = "72 km/h Sim Speed",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = highlightBlue,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Corridor: ${uiState.activeRoute.originName} to ${uiState.activeRoute.destinationName} (${uiState.activeRoute.primaryHighwayCode})",
                        fontSize = 13.sp,
                        color = secondaryText
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Remaining: ${uiState.remainingDistanceKm} • ${uiState.remainingEtaMinutes} min ETA",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryText
                        )
                        Text(
                            text = "Snap: ${uiState.carLat.toString().take(7)}, ${uiState.carLon.toString().take(7)}",
                            fontSize = 11.sp,
                            color = secondaryText
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = onToggleAutoDriveDemo,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isAutoDriveDemoRunning) Color(0xFFDC2626) else Color(0xFF047857)
                        )
                    ) {
                        Icon(
                            imageVector = if (uiState.isAutoDriveDemoRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (uiState.isAutoDriveDemoRunning) "Pause Simulated Drive" else "Start Highway Simulation Drive",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp
                        )
                    }
                }
            }

            // Section 2: 3D Gravity-Normalized IMU Jolt Injector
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
                        Text(
                            text = "3D Gravity IMU Jolt Injector",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (isNight) Color(0xFF451A03) else Color(0xFFFEF3C7)
                        ) {
                            Text(
                                text = String.format("Live: %.2f g", uiState.liveVerticalGForce),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isNight) Color(0xFFFBBF24) else Color(0xFFB45309),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Projects acceleration vector onto gravity unit vector (a · ĝ). Injects a 2.8g pothole anomaly to test spatial consensus and auto-tagging.",
                        fontSize = 12.5.sp,
                        color = secondaryText
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = onSimulateImuJolt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309))
                    ) {
                        Icon(imageVector = Icons.Default.Warning, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Trigger Simulated 2.8g Pothole Jolt", fontWeight = FontWeight.Bold)
                    }

                    AnimatedVisibility(visible = uiState.lastAutoDetectedJoltBanner != null) {
                        uiState.lastAutoDetectedJoltBanner?.let { banner ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isNight) Color(0xFF451A03) else Color(0xFFFEF3C7),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp)
                            ) {
                                Text(
                                    text = banner,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isNight) Color(0xFFFDE68A) else Color(0xFF92400E),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Section 3: Bilingual Voice NLU & Alert Simulator
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Voice NLU & Bilingual Alerts",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryText
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Test Hindi/Hinglish speech recognition: 'Khadda', 'Breaker', 'Paani', 'Confirm'.",
                        fontSize = 12.5.sp,
                        color = secondaryText
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onStartVoiceTagging,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.voiceListenStatus.isListening) Color(0xFFEF4444) else accentBlue
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.voiceListenStatus.isListening) "Listening..." else "Live Mic Tag",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = onSimulateVoiceTag,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = highlightBlue
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Sim: \"Khadda 200m\"",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = highlightBlue
                            )
                        }
                    }

                    if (uiState.liveVoiceTranscript.isNotBlank() || uiState.lastVoiceTagResultBanner != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = subtleSurfaceBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                        ) {
                            Text(
                                text = if (uiState.liveVoiceTranscript.isNotBlank()) {
                                    "Transcript: ${uiState.liveVoiceTranscript}"
                                } else {
                                    uiState.lastVoiceTagResultBanner ?: ""
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = primaryText,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            // Section 4: Driver Monitoring (DMS) State Fuzzer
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
                        Text(
                            text = "Driver Monitoring System (DMS)",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = when {
                                uiState.dmsStatus.isWarning && isNight -> Color(0xFF450A0A)
                                uiState.dmsStatus.isWarning -> Color(0xFFFEE2E2)
                                isNight -> Color(0xFF064E3B)
                                else -> Color(0xFFDCFCE7)
                            }
                        ) {
                            Text(
                                text = uiState.dmsStatus.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    uiState.dmsStatus.isWarning && isNight -> Color(0xFFF87171)
                                    uiState.dmsStatus.isWarning -> Color(0xFFDC2626)
                                    isNight -> Color(0xFF34D399)
                                    else -> Color(0xFF15803D)
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Cycles eye-aspect ratio (EAR) and mouth-aspect ratio (MAR) states to test high-priority fatigue voice alerts and 42°C thermal cutoffs.",
                        fontSize = 12.5.sp,
                        color = secondaryText
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = onCycleDmsStatus,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = if (isNight) Color(0xFF334155) else Color(0xFF475569))
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cycle Fatigue State (Attentive / Yawn / Sleep)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Section 5: V2V Mesh Telemetry & Test Corridor Management
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor),
                elevation = CardDefaults.cardElevation(defaultElevation = if (isNight) 0.dp else 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "V2V Mesh & Corridor Data Control",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryText
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = when {
                                uiState.isBroadcastingLearnerMode && isNight -> Color(0xFF2E1065)
                                uiState.isBroadcastingLearnerMode -> Color(0xFFEDE9FE)
                                else -> subtleSurfaceBg
                            },
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onToggleLearnerMode() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.School,
                                    contentDescription = null,
                                    tint = if (uiState.isBroadcastingLearnerMode) {
                                        if (isNight) Color(0xFFC4B5FD) else Color(0xFF7C3AED)
                                    } else {
                                        secondaryText
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (uiState.isBroadcastingLearnerMode) "Learner ON" else "Learner Beacon",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (uiState.isBroadcastingLearnerMode) {
                                        if (isNight) Color(0xFFC4B5FD) else Color(0xFF7C3AED)
                                    } else {
                                        primaryText
                                    }
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = subtleSurfaceBg,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onRestoreNh5Corridor() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = highlightBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Restore NH-5",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = highlightBlue
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = when {
                                uiState.isCsvDatasetLogging && isNight -> Color(0xFF450A0A)
                                uiState.isCsvDatasetLogging -> Color(0xFFFEE2E2)
                                else -> subtleSurfaceBg
                            },
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onToggleCsvRecording() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (uiState.isCsvDatasetLogging) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = if (uiState.isCsvDatasetLogging) {
                                        if (isNight) Color(0xFFF87171) else Color(0xFFDC2626)
                                    } else {
                                        secondaryText
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (uiState.isCsvDatasetLogging) "Stop CSV (${uiState.csvLoggedSamplesCount})" else "50Hz ML Logger",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (uiState.isCsvDatasetLogging) {
                                        if (isNight) Color(0xFFF87171) else Color(0xFFDC2626)
                                    } else {
                                        primaryText
                                    }
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isNight) Color(0xFF450A0A) else Color(0xFFFEF2F2),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onClearAllPins() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = if (isNight) Color(0xFFF87171) else HearWayPalette.ThreatRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Wipe Pins DB",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isNight) Color(0xFFF87171) else HearWayPalette.ThreatRed
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
