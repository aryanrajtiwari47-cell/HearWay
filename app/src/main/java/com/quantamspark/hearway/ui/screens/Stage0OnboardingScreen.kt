package com.quantamspark.hearway.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SignalCellularConnectedNoInternet0Bar
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import com.quantamspark.hearway.R
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quantamspark.hearway.ui.theme.HearWayPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val ONBOARDING_PAGE_COUNT = 9

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Stage0OnboardingScreen(
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGE_COUNT })
    val coroutineScope = rememberCoroutineScope()

    // Per-slide fluid accent colors for atmospheric backdrop + pill CTA
    val slideAccents = remember {
        listOf(
            Color(0xFF0284C7), // Slide 1: Aegis Radar (Cobalt)
            Color(0xFF10B981), // Slide 2: 4-Pillar Consensus (Emerald)
            Color(0xFFF59E0B), // Slide 3: Passive IMU (Amber)
            Color(0xFFEF4444), // Slide 4: V2V Relay (Crimson)
            Color(0xFF38BDF8), // Slide 5: Voice NLU (Sky)
            Color(0xFFD97706), // Slide 6: 4W / 2W Profiles (Gold)
            Color(0xFF059669), // Slide 7: Offline Cache (Green)
            Color(0xFF0EA5E9), // Slide 8: Free Cruise (Ocean)
            Color(0xFF2563EB)  // Slide 9: Ignition (Highway Blue)
        )
    }
    val activeAccent by animateColorAsState(
        targetValue = slideAccents[pagerState.currentPage.coerceIn(0, slideAccents.lastIndex)],
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "fluidSlideAccent"
    )

    // Slow fluid ambient drift for living background orbs
    val ambientTransition = rememberInfiniteTransition(label = "fluidOrbs")
    val orbDrift by ambientTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbDrift"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF050810), Color(0xFF0B132B), Color(0xFF060911))
                )
            )
    ) {
        // Living fluid atmospheric glow backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            val topOrbCenter = Offset(
                x = size.width * (0.28f + 0.14f * cos(orbDrift)),
                y = size.height * (0.16f + 0.05f * sin(orbDrift))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(activeAccent.copy(alpha = 0.34f), Color.Transparent),
                    center = topOrbCenter,
                    radius = size.width * 0.85f
                ),
                radius = size.width * 0.85f,
                center = topOrbCenter
            )

            val bottomOrbCenter = Offset(
                x = size.width * (0.76f - 0.12f * sin(orbDrift)),
                y = size.height * (0.82f + 0.04f * cos(orbDrift))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(activeAccent.copy(alpha = 0.22f), Color.Transparent),
                    center = bottomOrbCenter,
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = bottomOrbCenter
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar: HearWay Shield Brand Identity, Step Counter & Skip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_hearway_logo),
                        contentDescription = "HearWay Shield Logo",
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "HEARWAY",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFF8FAFC),
                            letterSpacing = 1.6.sp
                        )
                        Text(
                            text = "Step ${pagerState.currentPage + 1} of $ONBOARDING_PAGE_COUNT",
                            fontSize = 10.5.sp,
                            color = Color(0xFF94A3B8),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (pagerState.currentPage < ONBOARDING_PAGE_COUNT - 1) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onSkip() }
                    ) {
                        Text(
                            text = "Skip",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE2E8F0),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Fluid Parallax Horizontal Pager with Elevated Interactive Card
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                    .coerceIn(-1f, 1f)
                val absOffset = abs(pageOffset)
                val cardScale = 1f - (absOffset * 0.065f)
                val cardAlpha = 1f - (absOffset * 0.45f)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .graphicsLayer {
                            scaleX = cardScale
                            scaleY = cardScale
                            alpha = cardAlpha
                            translationX = pageOffset * 28f
                        }
                ) {
                    Card(
                        shape = RoundedCornerShape(26.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xF7F8FAFC)),
                        border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.28f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            when (page) {
                                0 -> Slide1WelcomeAegisRadar()
                                1 -> Slide2FourPillarConsensus()
                                2 -> Slide3PassiveImuTelemetry()
                                3 -> Slide4V2vSafetyMesh()
                                4 -> Slide5BilingualVoiceNlu()
                                5 -> Slide6DualCockpitProfiles()
                                6 -> Slide7OfflineCorridorCaching()
                                7 -> Slide8NavigationVsFreeCruise()
                                8 -> Slide9PrivacyAndIgnition(onIgnite = onComplete)
                            }
                        }
                    }
                }
            }

            // Fluid Bottom Dock: Expanding Spring Pills + Full-Width Pill CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    repeat(ONBOARDING_PAGE_COUNT) { index ->
                        val isSelected = pagerState.currentPage == index
                        val pillWidth by animateDpAsState(
                            targetValue = if (isSelected) 26.dp else 7.dp,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
                            label = "pillWidth"
                        )
                        val pillColor by animateColorAsState(
                            targetValue = if (isSelected) activeAccent else Color.White.copy(alpha = 0.26f),
                            animationSpec = tween(durationMillis = 220),
                            label = "pillColor"
                        )
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(pillWidth)
                                .clip(CircleShape)
                                .background(pillColor)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedVisibility(visible = pagerState.currentPage > 0) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .clickable {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                    }
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.ArrowBack,
                                    contentDescription = "Previous Slide",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    val isLastPage = pagerState.currentPage == ONBOARDING_PAGE_COUNT - 1
                    Button(
                        onClick = {
                            if (isLastPage) {
                                onComplete()
                            } else {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                        },
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text(
                            text = if (isLastPage) "Finish & Ignite Cockpit" else "Next",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                        if (!isLastPage) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// Slide 1: Welcome & Aegis Highway Spatial Radar
// ============================================================================
@Composable
private fun Slide1WelcomeAegisRadar() {
    var sonarTrigger by remember { mutableIntStateOf(0) }
    val infiniteTransition = rememberInfiniteTransition(label = "radarPulse")
    val radarPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radarPhase"
    )

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "Aegis Spatial Radar",
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold,
        color = HearWayPalette.TextPrimary,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "HearWay projects a 500-meter predictive hazard defense bubble around your vehicle on Indian highways.",
        fontSize = 13.5.sp,
        color = HearWayPalette.TextSecondary,
        textAlign = TextAlign.Center,
        lineHeight = 19.sp
    )

    Spacer(modifier = Modifier.height(20.dp))

    // Interactive Radar Dome Canvas
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
        border = BorderStroke(1.dp, Color(0xFF1E293B)),
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = size.height * 0.42f

                // Fixed range rings (150m, 300m, 500m)
                listOf(0.35f, 0.68f, 1.0f).forEach { fraction ->
                    drawCircle(
                        color = Color(0xFF0284C7).copy(alpha = 0.22f),
                        radius = maxRadius * fraction,
                        center = center,
                        style = Stroke(width = 1.5f)
                    )
                }

                // Continuous expanding pulse wave
                drawCircle(
                    color = Color(0xFF38BDF8).copy(alpha = (1f - radarPhase) * 0.45f),
                    radius = maxRadius * radarPhase,
                    center = center,
                    style = Stroke(width = 2.5f)
                )

                // Simulated hazard dots in radar horizon
                val hazards = listOf(
                    Triple(center.x + 60f, center.y - 45f, Color(0xFFEF4444)),
                    Triple(center.x - 70f, center.y + 35f, Color(0xFFF59E0B)),
                    Triple(center.x + 85f, center.y + 40f, Color(0xFF10B981))
                )
                hazards.forEach { (hx, hy, hColor) ->
                    drawCircle(color = hColor, radius = 5.dp.toPx(), center = Offset(hx, hy))
                    drawCircle(color = Color.White, radius = 2.dp.toPx(), center = Offset(hx, hy))
                }

                // Center vehicle icon dot
                drawCircle(color = Color(0xFF0284C7), radius = 8.dp.toPx(), center = center)
                drawCircle(color = Color.White, radius = 4.dp.toPx(), center = center)
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.White.copy(alpha = 0.12f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .clickable { sonarTrigger++ }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Explore,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (sonarTrigger % 2 == 1) "Sonar Wave Emitted" else "Tap to Emit Sonar Ping",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE2E8F0)
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        LegendDot(color = Color(0xFFEF4444), label = "P1 Crater")
        LegendDot(color = Color(0xFFF59E0B), label = "Caution Zone")
        LegendDot(color = Color(0xFF10B981), label = "V2V Peer")
    }
}

// ============================================================================
// Slide 2: 4-Pillar Sybil-Resistant Consensus
// ============================================================================
@Composable
private fun Slide2FourPillarConsensus() {
    var p1Selected by remember { mutableStateOf(true) }
    var p2Selected by remember { mutableStateOf(true) }
    var p3Selected by remember { mutableStateOf(false) }
    var p4Selected by remember { mutableStateOf(false) }

    val trustScore = (if (p1Selected) 35 else 0) +
            (if (p2Selected) 30 else 0) +
            (if (p3Selected) 20 else 0) +
            (if (p4Selected) 15 else 0)

    val isVerified = trustScore >= 70
    val scoreColor by animateColorAsState(
        targetValue = if (isVerified) Color(0xFF16A34A) else Color(0xFFD97706),
        animationSpec = tween(durationMillis = 250),
        label = "scoreColor"
    )

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "4-Pillar Truth Consensus",
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold,
        color = HearWayPalette.TextPrimary,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "Anti-Sybil verification stops road spam. Hazards only alert drivers when consensus reaches 70%.",
        fontSize = 13.5.sp,
        color = HearWayPalette.TextSecondary,
        textAlign = TextAlign.Center,
        lineHeight = 19.sp
    )

    Spacer(modifier = Modifier.height(18.dp))

    // Interactive Trust Gauge Card
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$trustScore% TRUST SCORE",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = scoreColor
            )
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { trustScore / 100f },
                color = scoreColor,
                trackColor = Color(0xFFF1F5F9),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isVerified) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
            ) {
                Text(
                    text = if (isVerified) "VERIFIED HAZARD • Broadcasted to Corridor" else "UNVERIFIED • Gated as Low Priority",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = scoreColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Tap pillars to test real-time consensus arbitration:",
                fontSize = 11.sp,
                color = HearWayPalette.TextSecondary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Pillar Toggles
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PillarToggleRow(
                    name = "Pillar 1: Community Device Confirmations (>=3)",
                    weight = "+35%",
                    isChecked = p1Selected,
                    onToggle = { p1Selected = it }
                )
                PillarToggleRow(
                    name = "Pillar 2: Developer / OpenStreetMap Verification",
                    weight = "+30%",
                    isChecked = p2Selected,
                    onToggle = { p2Selected = it }
                )
                PillarToggleRow(
                    name = "Pillar 3: Passive IMU Suspension Jolts",
                    weight = "+20%",
                    isChecked = p3Selected,
                    onToggle = { p3Selected = it }
                )
                PillarToggleRow(
                    name = "Pillar 4: Ghost-Braking Telemetry",
                    weight = "+15%",
                    isChecked = p4Selected,
                    onToggle = { p4Selected = it }
                )
            }
        }
    }
}

// ============================================================================
// Slide 3: Zero-Touch Passive IMU Telemetry
// ============================================================================
@Composable
private fun Slide3PassiveImuTelemetry() {
    var gForceValue by remember { mutableFloatStateOf(1.05f) }
    val isPotholeTriggered = gForceValue >= 1.80f

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "Zero-Touch IMU Telemetry",
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold,
        color = HearWayPalette.TextPrimary,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "Your phone's 50 Hz accelerometer reads road roughness (IRI) and logs potholes automatically without taking hands off the wheel.",
        fontSize = 13.5.sp,
        color = HearWayPalette.TextSecondary,
        textAlign = TextAlign.Center,
        lineHeight = 19.sp
    )

    Spacer(modifier = Modifier.height(18.dp))

    // Interactive Seismic Waveform Card
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
        border = BorderStroke(1.dp, Color(0xFF1E293B)),
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val midY = size.height / 2f
                val path = Path()
                path.moveTo(0f, midY)

                val points = 30
                val stepX = size.width / points
                for (i in 1..points) {
                    val spike = if (isPotholeTriggered && i in 13..17) {
                        (sin(i * 1.5f) * (gForceValue - 1f) * 45f)
                    } else {
                        (sin(i * 0.8f) * 8f)
                    }
                    path.lineTo(i * stepX, midY + spike)
                }

                drawPath(
                    path = path,
                    color = if (isPotholeTriggered) Color(0xFFEF4444) else Color(0xFF38BDF8),
                    style = Stroke(width = 3f, cap = StrokeCap.Round)
                )
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isPotholeTriggered) Color(0xFFEF4444) else Color.White.copy(alpha = 0.15f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Text(
                    text = String.format(java.util.Locale.US, "IMU %.2fg", gForceValue),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            if (isPotholeTriggered) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF7F1D1D).copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                ) {
                    Text(
                        text = "Pothole Anomaly Detected & Buffered to Outbox",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFCA5A5),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Interactive Bump Slider
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Simulate Vertical Shock",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = HearWayPalette.TextPrimary
                )
                Text(
                    text = if (isPotholeTriggered) "Threshold Exceeded (>=1.80g)" else "Smooth Road (<1.80g)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isPotholeTriggered) Color(0xFFEF4444) else Color(0xFF10B981)
                )
            }
            Slider(
                value = gForceValue,
                onValueChange = { gForceValue = it },
                valueRange = 0.6f..2.8f,
                colors = SliderDefaults.colors(
                    thumbColor = HearWayPalette.BrandBlue,
                    activeTrackColor = HearWayPalette.BrandBlue,
                    inactiveTrackColor = Color(0xFFE2E8F0)
                )
            )
        }
    }
}

// ============================================================================
// Slide 4: Real-Time V2V Safety Mesh & Braking Relay
// ============================================================================
@Composable
private fun Slide4V2vSafetyMesh() {
    var isEmergencyBrakeActive by remember { mutableStateOf(false) }

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "V2V Emergency Relay",
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold,
        color = HearWayPalette.TextPrimary,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "Vehicle-to-Vehicle telemetry connects nearby cars within 500m. Emergency braking reaches trailing drivers in under 1.2s.",
        fontSize = 13.5.sp,
        color = HearWayPalette.TextSecondary,
        textAlign = TextAlign.Center,
        lineHeight = 19.sp
    )

    Spacer(modifier = Modifier.height(18.dp))

    // V2V Two-Car Corridor Simulation Card
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Vehicle A (Leader)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = if (isEmergencyBrakeActive) Color(0xFFDC2626) else Color(0xFF0284C7),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.DirectionsCar,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isEmergencyBrakeActive) "Car A (Braking!)" else "Car A (Lead)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isEmergencyBrakeActive) Color(0xFFDC2626) else HearWayPalette.TextPrimary
                    )
                }

                // V2V Radio Relay Arrow
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "1.2s Mesh Ping",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isEmergencyBrakeActive) Color(0xFFDC2626) else HearWayPalette.BrandBlue
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = null,
                        tint = if (isEmergencyBrakeActive) Color(0xFFDC2626) else HearWayPalette.BrandBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "45m Distance",
                        fontSize = 10.sp,
                        color = HearWayPalette.TextSecondary
                    )
                }

                // Vehicle B (Trailing / You)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF1E293B),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.DirectionsCar,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Car B (Your Car)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = HearWayPalette.TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Simulated Alert Card on Car B
            AnimatedVisibility(
                visible = isEmergencyBrakeActive,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEE2E2),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Emergency Hard Braking Ahead (45m)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF991B1B)
                            )
                            Text(
                                text = "P1 Immediate Audio + Strong Double Haptic Alert",
                                fontSize = 10.5.sp,
                                color = Color(0xFFB91C1C)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { isEmergencyBrakeActive = !isEmergencyBrakeActive },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isEmergencyBrakeActive) Color(0xFFDC2626) else HearWayPalette.BrandBlue
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isEmergencyBrakeActive) "Reset V2V Highway Lane" else "Simulate Emergency Brake on Car A",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ============================================================================
// Slide 5: Hands-Free Bilingual Voice NLU
// ============================================================================
@Composable
private fun Slide5BilingualVoiceNlu() {
    var recognizedCommand by remember { mutableStateOf("Khadda 50m") }
    var parsedCategory by remember { mutableStateOf("POTHOLE (Severe)") }

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "Hands-Free Voice NLU",
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold,
        color = HearWayPalette.TextPrimary,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "Speak naturally in Hindi, English, or Hinglish at 100 km/h without taking your hands off the steering wheel.",
        fontSize = 13.5.sp,
        color = HearWayPalette.TextSecondary,
        textAlign = TextAlign.Center,
        lineHeight = 19.sp
    )

    Spacer(modifier = Modifier.height(18.dp))

    // Voice Waveform & Intent Card
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFFEFF6FF),
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = HearWayPalette.BrandBlue,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "\"$recognizedCommand\"",
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = HearWayPalette.TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFFDCFCE7)
            ) {
                Text(
                    text = "Acoustic Intent: $parsedCategory",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF15803D),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Tap sample commands to test bilingual intent parsing:",
                fontSize = 11.sp,
                color = HearWayPalette.TextSecondary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Quick Speech Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Pair("Khadda 50m", "POTHOLE (Severe)"),
                    Pair("Speed Breaker", "SPEED_BREAKER"),
                    Pair("Paani / Flooding", "WATERLOGGING")
                ).forEach { (phrase, cat) ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (recognizedCommand == phrase) HearWayPalette.BrandBlueLight else Color(0xFFF1F5F9),
                        border = BorderStroke(
                            1.dp,
                            if (recognizedCommand == phrase) HearWayPalette.BrandBlue else Color(0xFFE2E8F0)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                recognizedCommand = phrase
                                parsedCategory = cat
                            }
                    ) {
                        Text(
                            text = phrase,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (recognizedCommand == phrase) HearWayPalette.BrandBlue else HearWayPalette.TextPrimary,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// Slide 6: Dual Cockpit Profiles (4-Wheeler vs. 2-Wheeler Rider Mode)
// ============================================================================
@Composable
private fun Slide6DualCockpitProfiles() {
    var isRiderModeSelected by remember { mutableStateOf(false) }

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "Dual Cockpit Profiles",
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold,
        color = HearWayPalette.TextPrimary,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "Switching between Car and Motorcycle dynamically tunes sensor physics, lean angle tolerances, and touch ergonomics.",
        fontSize = 13.5.sp,
        color = HearWayPalette.TextSecondary,
        textAlign = TextAlign.Center,
        lineHeight = 19.sp
    )

    Spacer(modifier = Modifier.height(18.dp))

    // Profile Selector Card
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Segmented Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF1F5F9), RoundedCornerShape(10.dp))
                    .padding(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (!isRiderModeSelected) Color.White else Color.Transparent,
                    shadowElevation = if (!isRiderModeSelected) 1.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { isRiderModeSelected = false }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = null,
                            tint = if (!isRiderModeSelected) HearWayPalette.BrandBlue else HearWayPalette.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "4-Wheeler (Car)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!isRiderModeSelected) HearWayPalette.BrandBlue else HearWayPalette.TextSecondary
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isRiderModeSelected) Color.White else Color.Transparent,
                    shadowElevation = if (isRiderModeSelected) 1.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { isRiderModeSelected = true }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.TwoWheeler,
                            contentDescription = null,
                            tint = if (isRiderModeSelected) Color(0xFFD97706) else HearWayPalette.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "2-Wheeler (Rider)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isRiderModeSelected) Color(0xFFD97706) else HearWayPalette.TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Profile Features Breakdown
            if (isRiderModeSelected) {
                ProfileSpecPill(title = "Glove-Safe UI", desc = "76 dp oversized action buttons for gloved hands.")
                ProfileSpecPill(title = "Hardware Voting", desc = "Volume Up key votes +1 on nearest hazard.")
                ProfileSpecPill(title = "42°/s Lean Allowance", desc = "High cornering yaw tolerated without false alarms.")
                ProfileSpecPill(title = "Battery Guard", desc = "Camera DMS suspended on bike mounts.")
            } else {
                ProfileSpecPill(title = "Full DMS Fatigue Engine", desc = "Eyes-on-road & micro-sleep camera analysis.")
                ProfileSpecPill(title = "Cockpit Telemetry", desc = "Speedometer, dynamic radar, and Android Auto sync.")
                ProfileSpecPill(title = "28°/s Swerve Trigger", desc = "Strict lane swerving detection for 4-wheelers.")
            }
        }
    }
}

// ============================================================================
// Slide 7: 100% Offline Corridor Caching
// ============================================================================
@Composable
private fun Slide7OfflineCorridorCaching() {
    var isSimulatingCache by remember { mutableStateOf(false) }
    var cacheProgress by remember { mutableFloatStateOf(0.15f) }
    val coroutineScope = rememberCoroutineScope()

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "Zero-Cellular Corridor Cache",
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold,
        color = HearWayPalette.TextPrimary,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "Highways frequently lose cellular data. HearWay pre-caches map vectors and hazard tables into local SQLite Room DB.",
        fontSize = 13.5.sp,
        color = HearWayPalette.TextSecondary,
        textAlign = TextAlign.Center,
        lineHeight = 19.sp
    )

    Spacer(modifier = Modifier.height(18.dp))

    // Interactive Pre-Cache Simulation Card
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Custom Offline Corridor Badge
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(if (cacheProgress >= 1f) Color(0xFF16A34A) else Color(0xFFF1F5F9)),
                contentAlignment = Alignment.Center
            ) {
                if (cacheProgress >= 1f) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.SignalCellularConnectedNoInternet0Bar,
                        contentDescription = null,
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (cacheProgress >= 1f) "100% Corridor Cached & Offline Ready" else "NH-5 Corridor Pre-Cache: ${(cacheProgress * 100).toInt()}%",
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (cacheProgress >= 1f) Color(0xFF16A34A) else HearWayPalette.TextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { cacheProgress },
                color = if (cacheProgress >= 1f) Color(0xFF16A34A) else HearWayPalette.BrandBlue,
                trackColor = Color(0xFFF1F5F9),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = {
                    if (!isSimulatingCache) {
                        isSimulatingCache = true
                        cacheProgress = 0.2f
                        coroutineScope.launch {
                            while (cacheProgress < 1f) {
                                delay(120)
                                cacheProgress += 0.15f
                            }
                            cacheProgress = 1f
                            isSimulatingCache = false
                        }
                    }
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (cacheProgress >= 1f) Color(0xFF16A34A) else HearWayPalette.BrandBlue
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (cacheProgress >= 1f) "Corridor Fully Cached in Room DB" else "Simulate NH-5 Corridor Pre-Cache",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ============================================================================
// Slide 8: Fixed Corridor Route vs. Free Cruise Mode
// ============================================================================
@Composable
private fun Slide8NavigationVsFreeCruise() {
    var isFreeCruiseSelected by remember { mutableStateOf(true) }

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "Route Nav or Free Cruise",
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold,
        color = HearWayPalette.TextPrimary,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "Choose between fixed turn-by-turn route navigation or open radar Free Cruise mode with all route polylines cleanly removed.",
        fontSize = 13.5.sp,
        color = HearWayPalette.TextSecondary,
        textAlign = TextAlign.Center,
        lineHeight = 19.sp
    )

    Spacer(modifier = Modifier.height(18.dp))

    // Interactive Mode Comparison Card
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF1F5F9), RoundedCornerShape(10.dp))
                    .padding(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (!isFreeCruiseSelected) Color.White else Color.Transparent,
                    shadowElevation = if (!isFreeCruiseSelected) 1.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { isFreeCruiseSelected = false }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AltRoute,
                            contentDescription = null,
                            tint = if (!isFreeCruiseSelected) HearWayPalette.BrandBlue else HearWayPalette.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Corridor Nav",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!isFreeCruiseSelected) HearWayPalette.BrandBlue else HearWayPalette.TextSecondary
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isFreeCruiseSelected) Color.White else Color.Transparent,
                    shadowElevation = if (isFreeCruiseSelected) 1.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { isFreeCruiseSelected = true }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Explore,
                            contentDescription = null,
                            tint = if (isFreeCruiseSelected) Color(0xFF047857) else HearWayPalette.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Free Cruise",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isFreeCruiseSelected) Color(0xFF047857) else HearWayPalette.TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (isFreeCruiseSelected) {
                ProfileSpecPill(title = "No Route Polylines", desc = "Map polylines removed; drive freely on any road.")
                ProfileSpecPill(title = "Open Spatial Radar", desc = "Live 150m-500m threat ring scans road ahead.")
                ProfileSpecPill(title = "V2V Safety Mesh", desc = "Broadcasts and alerts on nearby vehicles in real time.")
            } else {
                ProfileSpecPill(title = "Turn-by-Turn Guidance", desc = "Blue highway polyline with distance and ETA.")
                ProfileSpecPill(title = "Multi-Color Traffic", desc = "Live highway congestion segments mapped.")
                ProfileSpecPill(title = "Corridor Pre-Cache", desc = "Locks destination route cache into local database.")
            }
        }
    }
}

// ============================================================================
// Slide 9: Privacy & Cockpit Ignition
// ============================================================================
@Composable
private fun Slide9PrivacyAndIgnition(onIgnite: () -> Unit) {
    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "Ready for the Highway",
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold,
        color = HearWayPalette.TextPrimary,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "HearWay processes telemetry on-device. Your sensor and GPS data stays private with zero persistent tracking.",
        fontSize = 13.5.sp,
        color = HearWayPalette.TextSecondary,
        textAlign = TextAlign.Center,
        lineHeight = 19.sp
    )

    Spacer(modifier = Modifier.height(18.dp))

    // Privacy Pillars Card
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            PrivacyToggleRow(
                title = "Hardware GPS",
                desc = "Required for spatial radar and road snapping.",
                isEnabled = true
            )
            PrivacyToggleRow(
                title = "IMU Sensors (Zero-Touch)",
                desc = "Classifies potholes on-device (no cloud upload).",
                isEnabled = true
            )
            PrivacyToggleRow(
                title = "Bilingual Voice Mic",
                desc = "Offline intent parsing (only on trigger).",
                isEnabled = true
            )
            PrivacyToggleRow(
                title = "Camera DMS (Optional)",
                desc = "Face analysis stays strictly inside local RAM.",
                isEnabled = false
            )
        }
    }

    Spacer(modifier = Modifier.height(20.dp))

    // Final Ignition CTA Button
    Button(
        onClick = onIgnite,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = HearWayPalette.BrandBlue),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Bolt,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Ignite Highway Cockpit",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

// ============================================================================
// Supporting UI Helper Composables
// ============================================================================
@Composable
private fun PillarToggleRow(
    name: String,
    weight: String,
    isChecked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isChecked) Color(0xFFF0FDF4) else Color(0xFFF8FAFC),
        border = BorderStroke(
            1.dp,
            if (isChecked) Color(0xFF86EFAC) else Color(0xFFE2E8F0)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!isChecked) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isChecked) Icons.Default.CheckCircle else Icons.Default.Security,
                    contentDescription = null,
                    tint = if (isChecked) Color(0xFF16A34A) else Color(0xFF94A3B8),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = name,
                    fontSize = 11.5.sp,
                    color = if (isChecked) Color(0xFF166534) else HearWayPalette.TextPrimary,
                    fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium
                )
            }
            Text(
                text = weight,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isChecked) Color(0xFF16A34A) else Color(0xFF64748B)
            )
        }
    }
}

@Composable
private fun ProfileSpecPill(title: String, desc: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            tint = Color(0xFF10B981),
            modifier = Modifier
                .size(16.dp)
                .padding(top = 2.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = HearWayPalette.TextPrimary
            )
            Text(
                text = desc,
                fontSize = 11.sp,
                color = HearWayPalette.TextSecondary,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun PrivacyToggleRow(title: String, desc: String, isEnabled: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = HearWayPalette.TextPrimary
            )
            Text(
                text = desc,
                fontSize = 10.5.sp,
                color = HearWayPalette.TextSecondary
            )
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (isEnabled) Color(0xFFDCFCE7) else Color(0xFFF1F5F9)
        ) {
            Text(
                text = if (isEnabled) "Active" else "Optional",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (isEnabled) Color(0xFF15803D) else Color(0xFF64748B),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = HearWayPalette.TextSecondary,
            fontWeight = FontWeight.Medium
        )
    }
}
