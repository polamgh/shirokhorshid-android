package com.psiphon3.ui.azadi

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psiphon3.R
import com.psiphon3.azadi.AzadiEventLogger
import com.psiphon3.ui.IranFlagStripe
import com.psiphon3.ui.VpnWorldMapBackground
import com.psiphon3.ui.theme.AppColors
import com.psiphon3.ui.theme.GrandHotel
import com.psiphon3.ui.theme.azadiSurface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

enum class LaunchPhase {
    LANGUAGE,
    SPLASH,
    ONBOARDING,
    DONE
}

/** The wordmark is a logo, so it stays Latin in every language (as on iOS). */
private const val WORDMARK = "AzadiTunnel"

/**
 * iOS `AppIconImage`: the app logo on its near-black tile, clipped to the iOS icon
 * shape (corner radius = size × 0.2237).
 */
@Composable
private fun AppIconTile(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.2237f))
            .background(Color(0xFF05070B)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.ic_app_logo),
            contentDescription = null,
            modifier = Modifier.size(size * 0.8f)
        )
    }
}

// region Splash

/**
 * iOS `SplashView`: the dotted world fades in, the icon springs up inside a flag-coloured
 * halo, the script wordmark writes itself, the flag rule grows from the centre, the lion
 * takes one peek, then everything zooms and fades away (about 3.4 s in total).
 *
 * The splash paints its own opaque background and swallows touches, so it can be laid over
 * other content: its last 0.4 s is the zoom + fade that reveals whatever is underneath.
 * [onFinished] is called once the fade is over; after that the splash draws nothing.
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val currentOnFinished by rememberUpdatedState(onFinished)
    val context = LocalContext.current
    // Android's "remove animations" setting is the counterpart of iOS Reduce Motion.
    val reduceMotion = remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }

    val map = remember { Animatable(0f) }
    val icon = remember { Animatable(0f) }
    val halo = remember { Animatable(0f) }
    val write = remember { Animatable(0f) }
    val rule = remember { Animatable(0f) }
    val tagline = remember { Animatable(0f) }
    val loader = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    var finished by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            map.snapTo(1f)
            icon.snapTo(1f)
            halo.snapTo(1f)
            write.snapTo(1.05f)
            rule.snapTo(1f)
            tagline.snapTo(1f)
            delay(1200)
        } else {
            launch { map.animateTo(1f, tween(1600, easing = EaseOut)) }
            delay(100)
            // spring(response: 0.55, dampingFraction: 0.62)
            launch { icon.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 130f)) }
            launch { halo.animateTo(1f, tween(900, easing = EaseInOut)) }
            delay(350)
            launch { write.animateTo(1.05f, tween(950, easing = EaseInOut)) }
            delay(600)
            // spring(response: 0.6, dampingFraction: 0.8)
            launch { rule.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 110f)) }
            delay(200)
            launch { tagline.animateTo(1f, tween(500, easing = EaseOut)) }
            launch { loader.animateTo(1f, tween(300, delayMillis = 200, easing = EaseIn)) }
            delay(1750)
            launch { exit.animateTo(1f, tween(400, easing = EaseIn)) }
            delay(420)
        }
        finished = true
        currentOnFinished()
    }

    if (finished) return

    val taglineText = stringResource(R.string.ios_splash_tagline)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("splashScreen")
            // Nothing underneath may be tapped while the splash is up.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            }
            .graphicsLayer {
                val e = exit.value
                alpha = 1f - e
                scaleX = 1f + 0.08f * e
                scaleY = 1f + 0.08f * e
            }
            .drawBehind {
                drawRect(
                    Brush.verticalGradient(listOf(AppColors.SurfaceTop, AppColors.SurfaceBottom))
                )
                val glowRadius = 380.dp.toPx()
                drawRect(
                    Brush.radialGradient(
                        0f to AppColors.IranGreenBright.copy(alpha = 0.18f),
                        10.dp.toPx() / glowRadius to AppColors.IranGreenBright.copy(alpha = 0.18f),
                        1f to Color.Transparent,
                        center = Offset(size.width * 0.5f, size.height * 0.42f),
                        radius = glowRadius
                    ),
                    alpha = icon.value.coerceIn(0f, 1f)
                )
            },
        contentAlignment = Alignment.Center
    ) {
        VpnWorldMapBackground(
            origin = null,
            destination = null,
            originCountryCode = null,
            destinationCountryCode = null,
            isConnected = false,
            isConnecting = false,
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .offset(y = (-40).dp)
                .graphicsLayer {
                    val m = map.value
                    val s = 1.12f - 0.12f * m
                    scaleX = s
                    scaleY = s
                    alpha = 0.75f * m
                }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .clearAndSetSemantics { contentDescription = "$WORDMARK. $taglineText" },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))

            Box(modifier = Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                // Green glow under the icon (iOS: shadow radius 24, y 8, 45 %).
                Canvas(modifier = Modifier.size(200.dp)) {
                    val visible = icon.value.coerceIn(0f, 1f)
                    if (visible > 0f) {
                        val glowCenter = Offset(center.x, center.y + 8.dp.toPx())
                        val radius = 90.dp.toPx()
                        val green = AppColors.IranGreenBright
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to green.copy(alpha = 0.45f),
                                0.55f to green.copy(alpha = 0.36f),
                                0.76f to green.copy(alpha = 0.14f),
                                1f to Color.Transparent,
                                center = glowCenter,
                                radius = radius
                            ),
                            radius = radius,
                            center = glowCenter,
                            alpha = visible
                        )
                    }
                }
                SplashHalo(progress = { halo.value })
                AppIconTile(
                    size = 104.dp,
                    modifier = Modifier.graphicsLayer {
                        val v = icon.value
                        val s = 0.4f + 0.6f * v
                        scaleX = s
                        scaleY = s
                        alpha = v.coerceIn(0f, 1f)
                    }
                )
            }

            SplashWordmark(
                progress = { write.value },
                showLion = !reduceMotion,
                modifier = Modifier.padding(top = 6.dp)
            )

            IranFlagStripe(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .width(150.dp)
                    .graphicsLayer { scaleX = rule.value.coerceAtLeast(0f) }
            )

            Text(
                text = taglineText,
                color = AppColors.SubtitleText,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = 36.dp)
                    .padding(top = 16.dp)
                    .graphicsLayer {
                        val t = tagline.value
                        alpha = t
                        translationY = 10.dp.toPx() * (1f - t)
                    }
            )

            Spacer(Modifier.weight(1f))

            if (reduceMotion) {
                Spacer(Modifier.height(SplashLoaderHeight))
            } else {
                SplashLoader(modifier = Modifier.graphicsLayer { alpha = loader.value })
            }
            Spacer(Modifier.height(54.dp))
        }
    }
}

/** Flag-coloured ring that sweeps open around the icon, over a soft green glow. */
@Composable
private fun SplashHalo(progress: () -> Float) {
    Canvas(
        modifier = Modifier
            .size(200.dp)
            .graphicsLayer {
                val s = 0.85f + 0.15f * progress().coerceIn(0f, 1f)
                scaleX = s
                scaleY = s
            }
    ) {
        val p = progress().coerceIn(0f, 1f)
        if (p <= 0f) return@Canvas
        val ringRadius = 78.dp.toPx()

        // iOS: a 14pt ring blurred by 10pt. A radial falloff gives the same soft band
        // without needing RenderEffect (unavailable before Android 12).
        val spread = 17.dp.toPx()
        val outer = ringRadius + spread
        drawCircle(
            brush = Brush.radialGradient(
                0f to Color.Transparent,
                (ringRadius - spread) / outer to Color.Transparent,
                ringRadius / outer to AppColors.IranGreenBright.copy(alpha = 0.14f * p),
                1f to Color.Transparent,
                center = center,
                radius = outer
            ),
            radius = outer,
            center = center
        )

        // The sweep starts at 12 o'clock and runs clockwise.
        rotate(-90f) {
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(
                        AppColors.IranGreenBright,
                        AppColors.IranWhite,
                        AppColors.IranRed,
                        AppColors.IranGreenBright
                    ),
                    center = center
                ),
                startAngle = 0f,
                sweepAngle = 360f * p,
                useCenter = false,
                topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                size = Size(ringRadius * 2, ringRadius * 2),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

/** The script wordmark, revealed left to right like a pen stroke, with one lion peek. */
@Composable
private fun SplashWordmark(
    progress: () -> Float,
    showLion: Boolean,
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier = modifier) {
            if (showLion) {
                SplashLion(modifier = Modifier.matchParentSize())
            }
            Text(
                text = WORDMARK,
                fontFamily = GrandHotel,
                fontSize = 46.sp,
                lineHeight = 53.sp,
                color = AppColors.PrimaryText,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        val p = progress()
                        if (p <= 0f) return@drawWithContent
                        drawContent()
                        val solidUntil = (p - 0.04f).coerceIn(0f, 1f)
                        if (solidUntil < 1f) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0f to Color.Black,
                                    solidUntil to Color.Black,
                                    (p + 0.04f).coerceIn(solidUntil, 1f) to Color.Transparent
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
                    .padding(horizontal = 4.dp)
            )
        }
    }
}

/**
 * iOS `PeekingLion(startDelay: 1.35, repeats: false, maxSpots: 1)`: the lion rises once
 * from behind the letters, maybe hops, glances around and ducks back down.
 */
@Composable
private fun SplashLion(modifier: Modifier = Modifier) {
    // Top of the lion inside the 42dp clip window, in dp (hidden 44, peek 17, hop 8).
    val top = remember { Animatable(44f) }
    val tilt = remember { Animatable(0f) }
    var spot by remember { mutableFloatStateOf(0.7f) }

    LaunchedEffect(Unit) {
        delay(1350)
        spot = 0.05f + Random.nextFloat() * 0.9f
        launch { top.animateTo(17f, spring(dampingRatio = 0.5f, stiffness = 247f)) }
        delay(450)
        if (Random.nextBoolean()) {
            top.animateTo(8f, tween(160, easing = EaseOut))
            launch { top.animateTo(17f, spring(dampingRatio = 0.45f, stiffness = 385f)) }
            delay(350)
        }
        repeat(Random.nextInt(1, 4)) {
            val target = Random.nextFloat() * 32f - 16f
            launch { tilt.animateTo(target, tween(260, easing = EaseInOut)) }
            delay(Random.nextLong(350, 700))
        }
        launch { tilt.animateTo(0f, tween(200, easing = EaseInOut)) }
        delay(250)
        top.animateTo(44f, spring(dampingRatio = 0.9f, stiffness = 305f))
    }

    Box(
        modifier = modifier
            // Window bottom (the hide line) sits 27dp below the top of the word.
            .offset(y = (-15).dp)
            .drawWithContent {
                clipRect(bottom = 42.dp.toPx()) { this@drawWithContent.drawContent() }
            }
    ) {
        Text(
            text = "🦁",
            fontSize = 22.sp,
            modifier = Modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(Constraints())
                    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
                    val height = if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height
                    layout(width, height) {
                        val track = (width - 26.dp.roundToPx()).coerceAtLeast(0)
                        placeable.place(
                            x = (track * spot).roundToInt(),
                            y = top.value.dp.roundToPx()
                        )
                    }
                }
                .graphicsLayer {
                    rotationZ = tilt.value
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
        )
    }
}

private val SplashLoaderHeight = 21.dp

/** Three flag-coloured dots bouncing in sequence. */
@Composable
private fun SplashLoader(modifier: Modifier = Modifier) {
    var seconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { seconds = (it - start) / 1_000_000_000f }
        }
    }
    val colors = remember {
        listOf(AppColors.IranGreenBright, AppColors.IranWhite, AppColors.IranRed)
    }
    // 3 × 7dp dots with 9dp gaps; the extra height is headroom for the 7dp bounce.
    Canvas(modifier = modifier.size(width = 39.dp, height = SplashLoaderHeight)) {
        val radius = 3.5.dp.toPx()
        val step = 16.dp.toPx()
        val rest = size.height - radius
        colors.forEachIndexed { index, color ->
            val raw = (seconds * 1.6f - index * 0.18f) % 1f
            val phase = if (raw < 0f) raw + 1f else raw
            val lift = max(0f, sin(phase * 2f * PI.toFloat()))
            val dot = Offset(radius + index * step, rest - 7.dp.toPx() * lift)
            val dotAlpha = 0.55f + 0.45f * lift
            drawCircle(color = color, radius = radius, center = dot, alpha = dotAlpha)
            if (index == 1) {
                drawCircle(
                    color = Color.Black,
                    radius = radius,
                    center = dot,
                    alpha = 0.15f * dotAlpha,
                    style = Stroke(width = 0.5.dp.toPx())
                )
            }
        }
    }
}

// endregion

// region Language picker

/** iOS `LanguageSelectionView`. Every text is fixed: it must read the same in any locale. */
@Composable
fun LanguageSelectionScreen(
    onSelectEnglish: () -> Unit,
    onSelectPersian: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .azadiSurface()
            .testTag("languageSelectionScreen")
            // Opaque to touches as well: this is a full-screen cover.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent()
                    }
                }
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically)
    ) {
        AppIconTile(size = 80.dp)

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = WORDMARK,
                color = AppColors.PrimaryText,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Choose your language",
                color = AppColors.PrimaryText,
                fontSize = 20.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "زبان خود را انتخاب کنید",
                color = AppColors.PrimaryText,
                fontSize = 20.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LanguageOptionCard(
                title = "English",
                subtitle = "Left-to-right interface",
                onClick = onSelectEnglish,
                modifier = Modifier.testTag("language_picker_english")
            )
            LanguageOptionCard(
                title = "فارسی",
                subtitle = "رابط راست‌به‌چپ",
                onClick = onSelectPersian,
                modifier = Modifier.testTag("language_picker_persian")
            )
        }
    }
}

@Composable
private fun LanguageOptionCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardBackgroundElevated)
            .border(1.dp, AppColors.CardStroke, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = AppColors.PrimaryText,
                fontSize = 20.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = AppColors.SubtitleText,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = AppColors.SubtitleText
        )
    }
}

// endregion

// region Onboarding

private data class OnboardingPage(
    val icon: ImageVector?,
    val usesLogo: Boolean = false,
    /** Draws a small lock inside the shield, like SF Symbols `lock.shield`. */
    val lockBadge: Boolean = false,
    val titleRes: Int,
    val bodyRes: Int
)

private val OnboardingPages = listOf(
    OnboardingPage(
        icon = null,
        usesLogo = true,
        titleRes = R.string.ios_onboarding_welcome_title,
        bodyRes = R.string.ios_onboarding_welcome_body
    ),
    OnboardingPage(
        icon = Icons.Outlined.Shield,
        lockBadge = true,
        titleRes = R.string.ios_onboarding_privacy_title,
        bodyRes = R.string.ios_onboarding_privacy_body
    ),
    OnboardingPage(
        icon = Icons.Outlined.Language,
        titleRes = R.string.ios_onboarding_transport_title,
        bodyRes = R.string.ios_onboarding_transport_body
    ),
    OnboardingPage(
        icon = Icons.AutoMirrored.Filled.CallSplit,
        titleRes = R.string.ios_onboarding_fallback_title,
        bodyRes = R.string.ios_onboarding_fallback_body
    ),
    OnboardingPage(
        icon = Icons.Filled.Favorite,
        titleRes = R.string.ios_onboarding_support_title,
        bodyRes = R.string.ios_onboarding_support_body
    )
)

/** iOS `OnboardingView`: five swipeable pages, page dots and one green button. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(onComplete: () -> Unit, onSkip: () -> Unit = onComplete) {
    val pages = OnboardingPages
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val page = pagerState.currentPage
    val isLastPage = page >= pages.lastIndex

    BackHandler {
        if (page > 0) {
            scope.launch { pagerState.animateScrollToPage(page - 1) }
        } else {
            onSkip()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .azadiSurface(),
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.ios_onboarding_nav_title),
                        color = AppColors.PrimaryText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (page > 0) {
                        TextButton(onClick = {
                            AzadiEventLogger.logSync("ONBOARDING_COMPLETED", "skipped=true")
                            onSkip()
                        }) {
                            Text(
                                text = stringResource(R.string.ios_onboarding_skip),
                                color = AppColors.SubtitleText,
                                fontSize = 17.sp
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { index ->
                OnboardingPageContent(pages[index])
            }

            // Page dots, as drawn by the iOS paged TabView.
            Row(
                modifier = Modifier
                    .padding(top = 8.dp, bottom = 20.dp)
                    .clearAndSetSemantics { },
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pages.size) { index ->
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (index == page) Color.White else Color.White.copy(alpha = 0.3f)
                            )
                    )
                }
            }

            Button(
                onClick = {
                    if (!isLastPage) {
                        scope.launch { pagerState.animateScrollToPage(page + 1) }
                    } else {
                        AzadiEventLogger.logSync("ONBOARDING_COMPLETED", "pages=${pages.size}")
                        onComplete()
                    }
                },
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp)
                    .fillMaxWidth()
                    .testTag("onboarding_continue_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.IranGreen,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp)
            ) {
                Text(
                    text = stringResource(
                        if (isLastPage) R.string.ios_onboarding_get_started
                        else R.string.ios_onboarding_continue
                    ),
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun OnboardingPageContent(item: OnboardingPage) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .semantics(mergeDescendants = true) { },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(40.dp))
        if (item.usesLogo) {
            AppIconTile(size = 72.dp)
        } else if (item.icon != null) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = AppColors.IranGreen,
                    modifier = Modifier.size(56.dp)
                )
                if (item.lockBadge) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = AppColors.IranGreen,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(item.titleRes),
            color = AppColors.PrimaryText,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(item.bodyRes),
            color = AppColors.SubtitleText,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 28.dp)
        )
        Spacer(Modifier.height(16.dp))
    }
}

// endregion

// region Connection disclaimer

/**
 * iOS `ConnectionDisclaimerSheet`: a full-height sheet with a navigation bar (Cancel,
 * centred title, "I Understand and Agree") over the scrolling disclaimer text.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionDisclaimerSheet(
    onAccept: () -> Unit,
    onCancel: () -> Unit
) {
    LaunchedEffect(Unit) {
        AzadiEventLogger.logSync("DISCLAIMER_PRESENTED", "source=first_connect")
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }

    // Slide the sheet away before reporting the choice, as iOS does.
    fun close(then: () -> Unit) {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
            } catch (e: CancellationException) {
                // Only the slide was interrupted (for example by a drag): still report.
                ensureActive()
            }
            then()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = sheetState,
        containerColor = AppColors.SheetBackground,
        dragHandle = null,
        modifier = Modifier.testTag("connectionDisclaimerSheet")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { close(onCancel) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("disclaimerCancelButton")
                ) {
                    Text(
                        text = stringResource(R.string.ios_cancel),
                        color = AppColors.NavBlue,
                        fontSize = 17.sp,
                        maxLines = 1
                    )
                }
                Text(
                    text = stringResource(R.string.ios_before_you_connect_title),
                    color = AppColors.PrimaryText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                TextButton(
                    onClick = { close(onAccept) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("disclaimerAcceptButton")
                ) {
                    Text(
                        text = stringResource(R.string.ios_i_understand_and_agree),
                        color = AppColors.NavBlue,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(
                    text = stringResource(R.string.ios_disclaimer_intro),
                    color = AppColors.PrimaryText,
                    fontSize = 17.sp,
                    lineHeight = 22.sp
                )
                DisclaimerSection(
                    title = stringResource(R.string.ios_disclaimer_responsible_use_title),
                    body = stringResource(R.string.ios_disclaimer_responsible_use)
                )
                DisclaimerSection(
                    title = stringResource(R.string.ios_disclaimer_no_guarantee_title),
                    body = stringResource(R.string.ios_disclaimer_no_guarantee)
                )
                DisclaimerSection(
                    title = stringResource(R.string.ios_disclaimer_privacy_diagnostics_title),
                    body = stringResource(R.string.ios_disclaimer_privacy_diagnostics)
                )
                DisclaimerSection(
                    title = stringResource(R.string.ios_disclaimer_no_illegal_content_title),
                    body = stringResource(R.string.ios_disclaimer_no_illegal_content)
                )
                DisclaimerSection(
                    title = stringResource(R.string.ios_disclaimer_third_party_networks_title),
                    body = stringResource(R.string.ios_disclaimer_third_party_networks)
                )
            }
        }
    }
}

@Composable
private fun DisclaimerSection(title: String, body: String) {
    Column(
        modifier = Modifier.semantics(mergeDescendants = true) { },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            color = AppColors.PrimaryText,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            lineHeight = 22.sp
        )
        Text(
            text = body,
            color = AppColors.SubtitleText,
            fontSize = 15.sp,
            lineHeight = 20.sp
        )
    }
}

// endregion
