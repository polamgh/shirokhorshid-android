package com.psiphon3.ui.azadi

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psiphon3.R
import com.psiphon3.azadi.AzadiEventLogger
import com.psiphon3.ui.VpnWorldMapBackground
import com.psiphon3.ui.theme.AppColors
import com.psiphon3.ui.theme.GrandHotel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sleek, branded non-blocking full-screen sheet shown when a user connects from outside Iran,
 * inviting them to optionally donate to help keep AzadiTunnel free for Iranians, while always
 * allowing immediate connection in one tap.
 */
@Composable
fun OutsideIranDonationSheet(
    onContinueConnect: () -> Unit,
    onDismissOnly: () -> Unit
) {
    var showSupportPage by remember { mutableStateOf(false) }
    // iOS moves the support page in from the trailing edge.
    val trailingSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1

    LaunchedEffect(Unit) {
        AzadiEventLogger.logSync("OUTSIDE_IRAN_DONATE_PRESENTED")
    }

    BackHandler {
        if (showSupportPage) {
            showSupportPage = false
        } else {
            AzadiEventLogger.logSync("OUTSIDE_IRAN_DONATE_DISMISSED")
            onDismissOnly()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("outsideIranDonationSheet")
    ) {
        AnimatedContent(
            targetState = showSupportPage,
            transitionSpec = {
                val move = spring<IntOffset>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
                if (targetState) {
                    (slideInHorizontally(move) { it * trailingSign } + fadeIn(tween(260))) togetherWith
                        fadeOut(tween(200))
                } else {
                    fadeIn(tween(240)) togetherWith
                        (slideOutHorizontally(move) { it * trailingSign } + fadeOut(tween(200)))
                }
            },
            label = "OutsideIranDonateTransition"
        ) { showingSupport ->
            if (showingSupport) {
                AzadiSupportScreen(
                    onBack = { showSupportPage = false },
                    onContinueConnect = {
                        AzadiEventLogger.logSync("OUTSIDE_IRAN_DONATE_CONNECT_AFTER_SUPPORT")
                        onContinueConnect()
                    },
                    // iOS: "Cancel" closes the whole sheet rather than going back to the hero.
                    onCancel = onDismissOnly
                )
            } else {
                OutsideIranDonateHero(
                    onDonateClick = {
                        AzadiEventLogger.logSync("OUTSIDE_IRAN_DONATE_TAPPED")
                        showSupportPage = true
                    },
                    onContinueConnect = {
                        AzadiEventLogger.logSync("OUTSIDE_IRAN_DONATE_SKIPPED_CONNECT")
                        onContinueConnect()
                    },
                    onDismissOnly = {
                        AzadiEventLogger.logSync("OUTSIDE_IRAN_DONATE_DISMISSED")
                        onDismissOnly()
                    }
                )
            }
        }
    }
}

@Composable
private fun OutsideIranDonateHero(
    onDonateClick: () -> Unit,
    onContinueConnect: () -> Unit,
    onDismissOnly: () -> Unit
) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        appeared = true
    }

    // iOS: spring(response 0.55, damping 0.82) drives every appear animation.
    val appear by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow),
        label = "Appear"
    )
    val contentAlpha = appear.coerceIn(0f, 1f)
    val heroScale = 0.82f + 0.18f * appear

    val infiniteTransition = rememberInfiniteTransition(label = "HaloSpin")
    val haloAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "HaloAngle"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF080D17),
                        Color(0xFF0D1424),
                        Color(0xFF0A0F1C)
                    )
                )
            )
    ) {
        // Ambient glows: green behind the hero, a faint red near the bottom trailing corner.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val greenCenter = Offset(size.width * 0.5f, size.height * 0.22f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(AppColors.IranGreenBright.copy(alpha = 0.22f), Color.Transparent),
                    center = greenCenter,
                    radius = 320.dp.toPx()
                ),
                radius = 320.dp.toPx(),
                center = greenCenter
            )
            val redCenter = Offset(size.width * 0.85f, size.height * 0.78f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(AppColors.IranRed.copy(alpha = 0.10f), Color.Transparent),
                    center = redCenter,
                    radius = 260.dp.toPx()
                ),
                radius = 260.dp.toPx(),
                center = redCenter
            )
        }

        // Subtle dotted world map behind the hero, as on the splash and dashboard.
        VpnWorldMapBackground(
            origin = null,
            destination = null,
            originCountryCode = null,
            destinationCountryCode = null,
            isConnected = false,
            isConnecting = false,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .offset(y = (-12).dp)
                .fillMaxWidth()
                .height(240.dp)
                .alpha(0.55f)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with frosted close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, top = 14.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .clickable(onClick = onDismissOnly)
                        .testTag("outsideIranDonateCloseButton"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.ios_cancel),
                        tint = AppColors.SubtitleText,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 22.dp, end = 22.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Brand Hero: Logo in tricolor Iran-flag halo + script wordmark + PeekingLion
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(132.dp)
                            .graphicsLayer {
                                scaleX = heroScale
                                scaleY = heroScale
                                alpha = contentAlpha
                                // The aura is wider than this box: fade without an offscreen
                                // layer so it is not cut off at the box edges.
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        // Soft emerald aura (a blurred 132pt disc on iOS)
                        Canvas(modifier = Modifier.requiredSize(168.dp)) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0f to AppColors.IranGreenBright.copy(alpha = 0.22f),
                                    0.55f to AppColors.IranGreenBright.copy(alpha = 0.16f),
                                    1f to Color.Transparent
                                )
                            )
                        }
                        // Rotating tricolor Iran-flag halo ring
                        Canvas(
                            modifier = Modifier
                                .size(118.dp)
                                .rotate(haloAngle - 90f)
                        ) {
                            drawArc(
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        AppColors.IranGreenBright,
                                        AppColors.IranWhite,
                                        AppColors.IranRed,
                                        AppColors.IranGreenBright
                                    )
                                ),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                        // iOS AppIconImage(88): rounded tile, corner radius = size × 0.2237
                        val iconShape = RoundedCornerShape(88.dp * 0.2237f)
                        Image(
                            painter = painterResource(R.drawable.ic_app_logo),
                            contentDescription = null,
                            modifier = Modifier
                                .size(88.dp)
                                .shadow(
                                    elevation = 14.dp,
                                    shape = iconShape,
                                    ambientColor = AppColors.IranGreenBright,
                                    spotColor = AppColors.IranGreenBright
                                )
                                .clip(iconShape)
                                // The Android logo has no backdrop of its own; the iOS icon
                                // sits on near-black.
                                .background(Color(0xFF0B0D11))
                        )
                    }

                    // Signature AzadiTunnel wordmark with animated PeekingLion character peeking behind
                    AzadiWordmarkWithLion(
                        modifier = Modifier
                            .alpha(contentAlpha)
                            .graphicsLayer { translationY = (1f - appear) * 8.dp.toPx() }
                    )

                    // Green · White · Red tricolor accent rule (always LTR)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier
                                .alpha(contentAlpha)
                                .width(120.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                        ) {
                            Box(Modifier.weight(1f).fillMaxHeight().background(AppColors.IranGreenBright))
                            Box(Modifier.weight(1f).fillMaxHeight().background(AppColors.IranWhite))
                            Box(Modifier.weight(1f).fillMaxHeight().background(AppColors.IranRed))
                        }
                    }
                }

                // Frosted Glass Message Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(contentAlpha)
                        .graphicsLayer { translationY = (1f - appear) * 14.dp.toPx() }
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.08f),
                                    Color.White.copy(alpha = 0.04f)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.20f),
                                    Color.White.copy(alpha = 0.06f)
                                )
                            ),
                            shape = RoundedCornerShape(24.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ios_outside_iran_donate_title),
                        color = AppColors.PrimaryText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        lineHeight = 26.sp
                    )

                    Text(
                        text = stringResource(R.string.ios_outside_iran_donate_body),
                        color = AppColors.SubtitleText,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 24.sp
                    )

                    // Reassurance note: 100% optional, connect right away
                    Row(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(AppColors.IranGreenBright.copy(alpha = 0.14f))
                            .border(
                                1.dp,
                                AppColors.IranGreenBright.copy(alpha = 0.28f),
                                RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = null,
                            tint = AppColors.IranGreenBright,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.ios_outside_iran_donate_free_note),
                            modifier = Modifier.weight(1f),
                            color = AppColors.PrimaryText.copy(alpha = 0.9f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 16.sp
                        )
                    }
                }

                // Action Buttons
                Column(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .fillMaxWidth()
                        .alpha(contentAlpha)
                        .graphicsLayer { translationY = (1f - appear) * 18.dp.toPx() },
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Primary CTA: Emerald gradient Donate button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(
                                elevation = 12.dp,
                                shape = RoundedCornerShape(16.dp),
                                ambientColor = AppColors.IranGreenBright.copy(alpha = 0.4f),
                                spotColor = AppColors.IranGreenBright.copy(alpha = 0.4f)
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                // top-leading → bottom-trailing, as on iOS
                                Brush.linearGradient(
                                    colors = listOf(AppColors.IranGreenBright, AppColors.IranGreen)
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(16.dp))
                            .clickable(onClick = onDonateClick)
                            .testTag("outsideIranDonateButton")
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.ios_outside_iran_donate_button),
                            color = Color.White,
                            fontSize = 17.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }

                    // Secondary non-blocking CTA: Continue & Connect immediately
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.07f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                            .clickable(onClick = onContinueConnect)
                            .testTag("outsideIranDonateContinueButton")
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = AppColors.IranGreenBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.ios_outside_iran_donate_continue_button),
                            color = AppColors.PrimaryText,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }
    }
}

private enum class LionPose(val topDp: Float) {
    HIDDEN(44f),
    EARS(31f),
    PEEK(15f),
    HOP(7f)
}

/**
 * Signature `AzadiTunnel` script wordmark with the animated peeking lion (`🦁`)
 * popping up from behind the letters, breathing, glancing, hopping, and scurrying.
 */
@Composable
private fun AzadiWordmarkWithLion(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    var trackWidthPx by remember { mutableIntStateOf(0) }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = modifier.padding(top = 6.dp)
        ) {
            if (trackWidthPx > 0) {
                val trackWidthDp = with(density) { trackWidthPx.toDp() }
                PeekingLion(
                    trackWidthDp = trackWidthDp.value,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(y = (-22).dp)
                )
            }
            Text(
                text = "AzadiTunnel",
                fontFamily = GrandHotel,
                fontSize = 42.sp,
                color = AppColors.PrimaryText,
                maxLines = 1,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .onSizeChanged { trackWidthPx = it.width }
            )
        }
    }
}

@Composable
private fun PeekingLion(
    trackWidthDp: Float,
    modifier: Modifier = Modifier
) {
    val windowHeightDp = 42f
    val lionSizeDp = 28f

    var pose by remember { mutableStateOf(LionPose.HIDDEN) }
    var position by remember { mutableFloatStateOf(0.72f) }
    var tilt by remember { mutableFloatStateOf(0f) }

    val topAnim by animateFloatAsState(
        targetValue = pose.topDp,
        animationSpec = when (pose) {
            LionPose.PEEK -> spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMediumLow)
            LionPose.HOP -> tween(160, easing = FastOutSlowInEasing)
            LionPose.EARS -> tween(220, easing = FastOutLinearInEasing)
            LionPose.HIDDEN -> spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessLow)
        },
        label = "LionTop"
    )
    val posAnim by animateFloatAsState(
        targetValue = position,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "LionPos"
    )
    val tiltAnim by animateFloatAsState(
        targetValue = tilt,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "LionTilt"
    )

    val breathTransition = rememberInfiniteTransition(label = "LionBreath")
    val breathPhase by breathTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "BreathPhase"
    )

    LaunchedEffect(Unit) {
        delay(350)
        while (true) {
            val count = Random.nextInt(2, 4)
            val spots = List(count) { Random.nextFloat() * 0.85f + 0.07f }
            position = spots.first()
            // Pop up at first spot
            pose = LionPose.PEEK
            tilt = 0f
            delay(480)
            if (Random.nextBoolean()) {
                pose = LionPose.HOP
                delay(170)
                pose = LionPose.PEEK
                delay(360)
            }
            repeat(Random.nextInt(1, 3)) {
                tilt = Random.nextFloat() * 30f - 15f
                delay(Random.nextLong(380, 700))
            }
            tilt = 0f
            delay(250)

            // Scurry behind letters to remaining spots
            for (spot in spots.drop(1)) {
                pose = LionPose.EARS
                delay(220)
                tilt = if (spot > position) 14f else -14f
                position = spot
                delay(600)
                pose = LionPose.PEEK
                tilt = 0f
                delay(460)
                if (Random.nextBoolean()) {
                    pose = LionPose.HOP
                    delay(170)
                    pose = LionPose.PEEK
                    delay(350)
                }
                repeat(Random.nextInt(1, 3)) {
                    tilt = Random.nextFloat() * 30f - 15f
                    delay(Random.nextLong(380, 680))
                }
                tilt = 0f
                delay(240)
            }

            pose = LionPose.HIDDEN
            tilt = 0f
            delay(Random.nextLong(2200, 4200))
        }
    }

    val breathing = if (pose == LionPose.PEEK) sin(breathPhase) else 0f
    val density = LocalDensity.current
    val xPx = with(density) { (maxOf(0f, trackWidthDp - lionSizeDp) * posAnim).dp.toPx() }
    val yPx = with(density) { (topAnim + breathing * 1.1f).dp.toPx() }

    Box(
        modifier = modifier
            .width(maxOf(trackWidthDp, lionSizeDp).dp)
            .height(windowHeightDp.dp)
            .clipToBounds()
    ) {
        Text(
            text = "\uD83E\uDD81",
            fontSize = 22.sp,
            modifier = Modifier
                .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    scaleX = 1f - 0.02f * breathing
                    scaleY = 1f + 0.04f * breathing
                    rotationZ = tiltAnim
                }
        )
    }
}
