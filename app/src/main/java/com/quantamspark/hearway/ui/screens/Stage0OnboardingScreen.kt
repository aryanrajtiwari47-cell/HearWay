package com.quantamspark.hearway.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Info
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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

private data class OnboardingSlideMeta(
    val title: String,
    val subtitle: String,
    val accent: Color,
    val badge: String
)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Stage0OnboardingScreen(
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGE_COUNT })
    val coroutineScope = rememberCoroutineScope()
    var showInteractiveDemoSheet by remember { mutableStateOf(false) }

    // System Back closes the (i) interactive demo sheet first, then steps backward through slides
    BackHandler(enabled = showInteractiveDemoSheet || pagerState.currentPage > 0) {
        if (showInteractiveDemoSheet) {
            showInteractiveDemoSheet = false
        } else if (pagerState.currentPage > 0) {
            coroutineScope.launch {
                pagerState.animateScrollToPage(pagerState.currentPage - 1)
            }
        }
    }

    val slides = remember {
        listOf(
            OnboardingSlideMeta(
                title = "Aegis Spatial\nHighway Radar",
                subtitle = "A live 500-meter predictive safety bubble scanning potholes, breakers, and vehicles ahead.",
                accent = Color(0xFF0284C7),
                badge = "500m Predictive Bubble"
            ),
            OnboardingSlideMeta(
                title = "4-Pillar Truth\nConsensus",
                subtitle = "Anti-Sybil scoring combines votes, OSM, IMU jolts, and ghost braking before alerting.",
                accent = Color(0xFF10B981),
                badge = "Zero Road Spam"
            ),
            OnboardingSlideMeta(
                title = "Zero-Touch\nIMU Telemetry",
                subtitle = "50 Hz gravity-normalized sensors detect deep potholes automatically while you drive.",
                accent = Color(0xFFF59E0B),
                badge = "Hands-Free Detection"
            ),
            OnboardingSlideMeta(
                title = "V2V Emergency\nBraking Relay",
                subtitle = "Instant 1.2-second peer beacons warn trailing drivers of sudden hard brakes ahead.",
                accent = Color(0xFFEF4444),
                badge = "1.2s Live Mesh"
            ),
            OnboardingSlideMeta(
                title = "Bilingual Voice\nCo-Pilot",
                subtitle = "Speak naturally in Hindi, English, or Hinglish to tag and confirm hazards hands-free.",
                accent = Color(0xFF38BDF8),
                badge = "Hindi • English • Hinglish"
            ),
            OnboardingSlideMeta(
                title = "Dual 4W Car &\n2W Rider Modes",
                subtitle = "Dynamically tunes lean-angle physics, helmet audio, glove buttons, and camera DMS.",
                accent = Color(0xFFD97706),
                badge = "Car & Motorcycle Tuned"
            ),
            OnboardingSlideMeta(
                title = "Zero-Cellular\nCorridor Cache",
                subtitle = "Pre-caches highway hazards into local SQLite Room DB so alerts never drop in dead zones.",
                accent = Color(0xFF059669),
                badge = "100% Offline Ready"
            ),
            OnboardingSlideMeta(
                title = "Corridor Nav or\nFree Cruise",
                subtitle = "Switch between turn-by-turn highway guidance and an uncluttered open-map safety radar.",
                accent = Color(0xFF0EA5E9),
                badge = "Clean 80% Open Map"
            ),
            OnboardingSlideMeta(
                title = "Private by Design.\nReady to Drive.",
                subtitle = "On-device camera DMS in volatile RAM and anonymous telemetry with full user control.",
                accent = Color(0xFF2563EB),
                badge = "On-Device Privacy"
            )
        )
    }

    val currentSlide = slides[pagerState.currentPage.coerceIn(0, slides.lastIndex)]
    val activeAccent by animateColorAsState(
        targetValue = currentSlide.accent,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "fluidSlideAccent"
    )

    // Continuous living motion clock for ambient orbs & animated vector scenes
    val infiniteTransition = rememberInfiniteTransition(label = "fluidOnboardingMotion")
    val orbDrift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbDrift"
    )
    val scenePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scenePhase"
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
        // Full-bleed color-changing fluid atmospheric backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            val topOrb = Offset(
                x = size.width * (0.26f + 0.16f * cos(orbDrift)),
                y = size.height * (0.18f + 0.06f * sin(orbDrift))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(activeAccent.copy(alpha = 0.42f), Color.Transparent),
                    center = topOrb,
                    radius = size.width * 0.95f
                ),
                radius = size.width * 0.95f,
                center = topOrb
            )

            val centerOrb = Offset(
                x = size.width * (0.50f + 0.08f * sin(orbDrift)),
                y = size.height * (0.54f + 0.04f * cos(orbDrift))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(activeAccent.copy(alpha = 0.24f), Color.Transparent),
                    center = centerOrb,
                    radius = size.width * 0.78f
                ),
                radius = size.width * 0.78f,
                center = centerOrb
            )

            val bottomOrb = Offset(
                x = size.width * (0.78f - 0.14f * sin(orbDrift)),
                y = size.height * (0.86f + 0.04f * cos(orbDrift))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(activeAccent.copy(alpha = 0.28f), Color.Transparent),
                    center = bottomOrb,
                    radius = size.width * 0.75f
                ),
                radius = size.width * 0.75f,
                center = bottomOrb
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar: HearWay Shield Brand Identity & Skip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_hearway_logo),
                        contentDescription = "HearWay Shield Logo",
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "HEARWAY",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFF8FAFC),
                        letterSpacing = 1.8.sp
                    )
                }

                if (pagerState.currentPage < ONBOARDING_PAGE_COUNT - 1) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onSkip() }
                    ) {
                        Text(
                            text = "Skip",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE2E8F0),
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Full-Bleed Edge-to-Edge Parallax Pager (Editorial Header + Animated Vector Scene)
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                val slide = slides[page]
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                    .coerceIn(-1f, 1f)
                val absOffset = abs(pageOffset)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp)
                        .graphicsLayer {
                            alpha = 1f - (absOffset * 0.55f)
                            translationX = pageOffset * 34f
                        },
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Editorial Left-Aligned Headline & Subtitle (Image 1 Style)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Text(
                            text = slide.title,
                            fontSize = 30.sp,
                            lineHeight = 35.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFF8FAFC),
                            letterSpacing = (-0.5).sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = slide.subtitle,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            color = Color(0xFFCBD5E1),
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Centerpiece Full-Screen Animated Flat-Vector Circular Scene (Image 2 Style)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .graphicsLayer {
                                val s = 1f - (absOffset * 0.12f)
                                scaleX = s
                                scaleY = s
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedVectorSceneForSlide(
                            page = page,
                            accent = slide.accent,
                            phase = scenePhase,
                            modifier = Modifier.size(286.dp)
                        )
                    }

                    // Subtle Feature Pill & Interactive Hint
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, slide.accent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { showInteractiveDemoSheet = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(slide.accent)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${slide.badge}  •  Tap (i) for Live Demo",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFE2E8F0)
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Dock: Centered Spring Progress Pills + Bottom-Left (i) Interactive Demo Button + Full-Width Pill CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 14.dp)
                ) {
                    repeat(ONBOARDING_PAGE_COUNT) { index ->
                        val isSelected = pagerState.currentPage == index
                        val pillWidth by animateDpAsState(
                            targetValue = if (isSelected) 26.dp else 7.dp,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
                            label = "pillWidth"
                        )
                        val pillColor by animateColorAsState(
                            targetValue = if (isSelected) activeAccent else Color.White.copy(alpha = 0.28f),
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Bottom-Left Interactive (i) Button → Full Interactive Demo Mode
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.5.dp, activeAccent.copy(alpha = 0.75f)),
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .clickable { showInteractiveDemoSheet = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Open Full Interactive Demo",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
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
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text(
                            text = if (isLastPage) "Finish & Ignite" else "Next",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.5.sp,
                            color = Color.White
                        )
                        if (!isLastPage) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Full Interactive Demo Mode Sheet (Triggered by Bottom-Left (i) Button)
        AnimatedVisibility(
            visible = showInteractiveDemoSheet,
            enter = slideInVertically(animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(animationSpec = tween(220, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(160))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xB8050810))
                    .clickable { showInteractiveDemoSheet = false }
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = Color(0xFFF8FAFC),
                    shadowElevation = 18.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(top = 56.dp)
                        .clickable(enabled = false) {}
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = activeAccent.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "INTERACTIVE DEMO • ${pagerState.currentPage + 1}/$ONBOARDING_PAGE_COUNT",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = activeAccent,
                                        letterSpacing = 0.8.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { showInteractiveDemoSheet = false },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFE2E8F0))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close Interactive Demo",
                                    tint = HearWayPalette.TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            when (pagerState.currentPage) {
                                0 -> Slide1WelcomeAegisRadar()
                                1 -> Slide2FourPillarConsensus()
                                2 -> Slide3PassiveImuTelemetry()
                                3 -> Slide4V2vSafetyMesh()
                                4 -> Slide5BilingualVoiceNlu()
                                5 -> Slide6DualCockpitProfiles()
                                6 -> Slide7OfflineCorridorCaching()
                                7 -> Slide8NavigationVsFreeCruise()
                                8 -> Slide9PrivacyAndIgnition(
                                    onIgnite = {
                                        showInteractiveDemoSheet = false
                                        onComplete()
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-screen animated flat-vector circular illustrations inspired by clean scenic vector motion:
 * Every slide plays a continuous 60fps geometric animation tailored to HearWay's road-safety theme.
 */
@Composable
private fun AnimatedVectorSceneForSlide(
    page: Int,
    accent: Color,
    phase: Float,
    modifier: Modifier = Modifier
) {
    val angleRad = phase * 2f * Math.PI.toFloat()

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.42f

        // Soft outer concentric rings
        drawCircle(
            color = accent.copy(alpha = 0.16f),
            radius = r * 1.14f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.5.dp.toPx())
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.22f), Color(0xFF0B132B).copy(alpha = 0.88f)),
                center = Offset(cx, cy),
                radius = r
            ),
            radius = r,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.22f),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 2.dp.toPx())
        )

        when (page) {
            // Slide 1: Scenic Mountain Highway + Expanding Aegis Radar Waves
            0 -> {
                val roadY = cy + r * 0.44f
                // Stylized vector mountain peaks (Image 2 scenic nod)
                val mountains = Path().apply {
                    moveTo(cx - r * 0.72f, roadY)
                    lineTo(cx - r * 0.30f, cy - r * 0.14f)
                    lineTo(cx + r * 0.06f, roadY)
                    moveTo(cx - r * 0.10f, roadY)
                    lineTo(cx + r * 0.34f, cy - r * 0.26f)
                    lineTo(cx + r * 0.74f, roadY)
                }
                drawPath(mountains, color = Color(0xFF334155).copy(alpha = 0.75f))

                // Rising ambient sun/moon orb
                drawCircle(
                    color = Color(0xFFFDE047).copy(alpha = 0.85f),
                    radius = r * 0.16f,
                    center = Offset(cx + r * 0.02f, cy - r * 0.24f + sin(angleRad) * 5f)
                )

                // Expanding sonar rings
                listOf(phase, (phase + 0.5f) % 1f).forEach { wave ->
                    drawCircle(
                        color = accent.copy(alpha = (1f - wave) * 0.7f),
                        radius = r * (0.20f + 0.70f * wave),
                        center = Offset(cx, cy + r * 0.06f),
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                }

                // Highway tarmac strip + scrolling dashes
                drawLine(
                    color = Color(0xFF1E293B),
                    start = Offset(cx - r * 0.76f, roadY),
                    end = Offset(cx + r * 0.76f, roadY),
                    strokeWidth = 14.dp.toPx(),
                    cap = StrokeCap.Round
                )
                for (i in -3..3) {
                    val dashX = cx + ((i * 28f + phase * 56f) % (r * 1.1f)) - r * 0.2f
                    if (dashX in (cx - r * 0.65f)..(cx + r * 0.65f)) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.75f),
                            start = Offset(dashX, roadY),
                            end = Offset(dashX + 12f, roadY),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Vector Car silhouette
                drawRoundRect(
                    color = Color(0xFF38BDF8),
                    topLeft = Offset(cx - 22.dp.toPx(), roadY - 14.dp.toPx()),
                    size = Size(44.dp.toPx(), 16.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
                drawCircle(Color(0xFFEF4444), radius = 5.dp.toPx(), center = Offset(cx + r * 0.42f, cy - r * 0.10f))
                drawCircle(Color(0xFFF59E0B), radius = 5.dp.toPx(), center = Offset(cx - r * 0.44f, cy + r * 0.08f))
            }

            // Slide 2: Circular 4-Pillar Trust Gauge + Orbiting Verification Nodes
            1 -> {
                val sweep = 180f + (155f * (0.5f + 0.5f * sin(angleRad)))
                drawArc(
                    color = Color.White.copy(alpha = 0.14f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.68f, cy - r * 0.68f),
                    size = Size(r * 1.36f, r * 1.36f),
                    style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.68f, cy - r * 0.68f),
                    size = Size(r * 1.36f, r * 1.36f),
                    style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                )
                // 4 orbiting verification pillar nodes
                val nodeColors = listOf(Color(0xFF10B981), Color(0xFF38BDF8), Color(0xFFF59E0B), Color(0xFFA78BFA))
                nodeColors.forEachIndexed { idx, col ->
                    val a = angleRad * 0.6f + (idx * Math.PI.toFloat() / 2f)
                    val nx = cx + cos(a) * r * 0.68f
                    val ny = cy + sin(a) * r * 0.68f
                    drawCircle(col, radius = 9.dp.toPx(), center = Offset(nx, ny))
                    drawCircle(Color.White, radius = 3.5.dp.toPx(), center = Offset(nx, ny))
                }
                // Center checkmark badge
                drawCircle(accent.copy(alpha = 0.25f), radius = r * 0.30f, center = Offset(cx, cy))
                val checkPath = Path().apply {
                    moveTo(cx - 14.dp.toPx(), cy + 2.dp.toPx())
                    lineTo(cx - 4.dp.toPx(), cy + 12.dp.toPx())
                    lineTo(cx + 16.dp.toPx(), cy - 10.dp.toPx())
                }
                drawPath(checkPath, color = Color.White, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
            }

            // Slide 3: Bouncing Suspension Car + Live Seismic IMU Wave
            2 -> {
                val wavePath = Path()
                val steps = 36
                val startX = cx - r * 0.78f
                val span = r * 1.56f
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val x = startX + t * span
                    val spikeDist = abs(t - phase)
                    val bump = if (spikeDist < 0.14f) {
                        sin((t - phase) * 32f) * (1f - spikeDist / 0.14f) * r * 0.34f
                    } else {
                        sin(t * 14f + angleRad) * 6f
                    }
                    val y = cy + r * 0.20f + bump
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                drawPath(wavePath, color = accent, style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round))

                // Bouncing car above wave
                val bounceY = -abs(sin(angleRad * 2f)) * 14.dp.toPx()
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(cx - 26.dp.toPx(), cy - 30.dp.toPx() + bounceY),
                    size = Size(52.dp.toPx(), 20.dp.toPx()),
                    cornerRadius = CornerRadius(7.dp.toPx())
                )
                drawCircle(accent, radius = 6.dp.toPx(), center = Offset(cx - 14.dp.toPx(), cy - 8.dp.toPx() + bounceY))
                drawCircle(accent, radius = 6.dp.toPx(), center = Offset(cx + 14.dp.toPx(), cy - 8.dp.toPx() + bounceY))
            }

            // Slide 4: V2V Two-Car Highway Relay + Pulsing Radio Arcs
            3 -> {
                val roadY = cy + r * 0.14f
                drawLine(
                    color = Color(0xFF334155),
                    start = Offset(cx - r * 0.80f, roadY),
                    end = Offset(cx + r * 0.80f, roadY),
                    strokeWidth = 20.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Lead Car A (Right, braking red)
                val carAX = cx + r * 0.34f
                drawRoundRect(
                    color = Color(0xFFEF4444),
                    topLeft = Offset(carAX - 20.dp.toPx(), roadY - 12.dp.toPx()),
                    size = Size(40.dp.toPx(), 16.dp.toPx()),
                    cornerRadius = CornerRadius(5.dp.toPx())
                )
                // Trailing Car B (Left, blue)
                val carBX = cx - r * 0.42f
                drawRoundRect(
                    color = Color(0xFF38BDF8),
                    topLeft = Offset(carBX - 20.dp.toPx(), roadY - 12.dp.toPx()),
                    size = Size(40.dp.toPx(), 16.dp.toPx()),
                    cornerRadius = CornerRadius(5.dp.toPx())
                )
                // Pulsing V2V radio arcs traveling from Car A to Car B
                listOf(phase, (phase + 0.33f) % 1f, (phase + 0.66f) % 1f).forEach { p ->
                    val arcR = r * (0.14f + 0.46f * p)
                    drawArc(
                        color = Color(0xFFF87171).copy(alpha = (1f - p) * 0.85f),
                        startAngle = 140f,
                        sweepAngle = 80f,
                        useCenter = false,
                        topLeft = Offset(carAX - arcR, roadY - arcR),
                        size = Size(arcR * 2f, arcR * 2f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Slide 5: Bilingual Voice NLU Acoustic Equalizer Halo
            4 -> {
                drawCircle(
                    color = accent.copy(alpha = 0.22f + 0.14f * sin(angleRad)),
                    radius = r * 0.56f,
                    center = Offset(cx, cy)
                )
                val barCount = 7
                val spacing = 14.dp.toPx()
                val startX = cx - ((barCount - 1) * spacing) / 2f
                for (i in 0 until barCount) {
                    val h = (18f + 36f * abs(sin(angleRad * 1.5f + i * 0.7f))).dp.toPx()
                    val bx = startX + i * spacing
                    drawLine(
                        color = if (i % 2 == 0) Color.White else accent,
                        start = Offset(bx, cy - h / 2f),
                        end = Offset(bx, cy + h / 2f),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Slide 6: Dual 4W / 2W Lean-Angle Telemetry Medallion
            5 -> {
                val leanAngle = sin(angleRad) * 28f
                drawArc(
                    color = Color.White.copy(alpha = 0.16f),
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.70f, cy - r * 0.70f),
                    size = Size(r * 1.40f, r * 1.40f),
                    style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = accent,
                    startAngle = 270f,
                    sweepAngle = leanAngle,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.70f, cy - r * 0.70f),
                    size = Size(r * 1.40f, r * 1.40f),
                    style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                )
                // Tilting horizon line
                val dx = cos(Math.toRadians(leanAngle.toDouble())).toFloat() * r * 0.45f
                val dy = sin(Math.toRadians(leanAngle.toDouble())).toFloat() * r * 0.45f
                drawLine(
                    color = Color.White,
                    start = Offset(cx - dx, cy - dy),
                    end = Offset(cx + dx, cy + dy),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(accent, radius = 12.dp.toPx(), center = Offset(cx, cy))
                drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(cx, cy))
            }

            // Slide 7: Offline Corridor Circular Pre-Cache Sweep (Image 2 75% ring nod)
            6 -> {
                val sweep = 360f * phase
                drawArc(
                    color = Color.White.copy(alpha = 0.15f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.68f, cy - r * 0.68f),
                    size = Size(r * 1.36f, r * 1.36f),
                    style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.68f, cy - r * 0.68f),
                    size = Size(r * 1.36f, r * 1.36f),
                    style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                )
                // Center SQLite shield stack
                listOf(-18f, 0f, 18f).forEachIndexed { idx, offsetY ->
                    val lit = phase > (idx + 1) * 0.28f
                    drawRoundRect(
                        color = if (lit) accent else Color(0xFF334155),
                        topLeft = Offset(cx - 26.dp.toPx(), cy + offsetY.dp.toPx() - 6.dp.toPx()),
                        size = Size(52.dp.toPx(), 11.dp.toPx()),
                        cornerRadius = CornerRadius(5.dp.toPx())
                    )
                }
            }

            // Slide 8: Guided Route Polyline Morphing with Free Cruise Radar
            7 -> {
                val sCurve = Path().apply {
                    moveTo(cx - r * 0.30f, cy + r * 0.56f)
                    cubicTo(cx - r * 0.44f, cy + r * 0.10f, cx + r * 0.44f, cy - r * 0.10f, cx + r * 0.24f, cy - r * 0.56f)
                }
                drawPath(sCurve, color = accent.copy(alpha = 0.85f), style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(
                    color = Color(0xFF34D399).copy(alpha = (1f - phase) * 0.7f),
                    radius = r * (0.16f + 0.56f * phase),
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.5.dp.toPx())
                )
                drawCircle(Color.White, radius = 9.dp.toPx(), center = Offset(cx, cy))
                drawCircle(accent, radius = 5.dp.toPx(), center = Offset(cx, cy))
            }

            // Slide 9: Glowing Privacy Shield + Ignition Aura
            else -> {
                listOf(phase, (phase + 0.5f) % 1f).forEach { wave ->
                    drawCircle(
                        color = accent.copy(alpha = (1f - wave) * 0.6f),
                        radius = r * (0.34f + 0.52f * wave),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
                val s = r * 0.012f
                val shield = Path().apply {
                    moveTo(cx, cy - 42f * s)
                    lineTo(cx + 34f * s, cy - 28f * s)
                    cubicTo(cx + 34f * s, cy + 6f * s, cx + 20f * s, cy + 30f * s, cx, cy + 44f * s)
                    cubicTo(cx - 20f * s, cy + 30f * s, cx - 34f * s, cy + 6f * s, cx - 34f * s, cy - 28f * s)
                    close()
                }
                drawPath(shield, color = accent.copy(alpha = 0.85f))
                drawPath(shield, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = 2.5.dp.toPx()))
                val check = Path().apply {
                    moveTo(cx - 12.dp.toPx(), cy + 2.dp.toPx())
                    lineTo(cx - 3.dp.toPx(), cy + 11.dp.toPx())
                    lineTo(cx + 14.dp.toPx(), cy - 9.dp.toPx())
                }
                drawPath(check, color = Color.White, style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round))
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
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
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
                            imageVector = Icons.AutoMirrored.Filled.AltRoute,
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
