package com.psiphon3.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psiphon3.ui.theme.AppColors
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tan

/** A point on the dashboard world map. */
data class MapCoordinate(val latitude: Double, val longitude: Double)

object WorldMapLocations {
    /** Country centroids used when a geo lookup gives a country but no coordinates. */
    private val regionCentroids = mapOf(
        "US" to MapCoordinate(39.8, -98.6),
        "CA" to MapCoordinate(56.1, -106.3),
        "GB" to MapCoordinate(54.4, -2.5),
        "DE" to MapCoordinate(51.2, 10.4),
        "FR" to MapCoordinate(46.2, 2.2),
        "NL" to MapCoordinate(52.1, 5.3),
        "CH" to MapCoordinate(46.8, 8.2),
        "SE" to MapCoordinate(60.1, 18.6),
        "JP" to MapCoordinate(36.2, 138.3),
        "SG" to MapCoordinate(1.35, 103.8),
        "AU" to MapCoordinate(-25.3, 133.8),
        "IR" to MapCoordinate(32.4, 53.7),
        "AE" to MapCoordinate(23.4, 53.8),
        "IN" to MapCoordinate(20.6, 79.0),
        "BR" to MapCoordinate(-14.2, -51.9),
        "ZA" to MapCoordinate(-30.6, 22.9),
        // Remaining Psiphon egress regions (Android region list is longer than the iOS table).
        "AR" to MapCoordinate(-38.4, -63.6),
        "AT" to MapCoordinate(47.5, 14.6),
        "BE" to MapCoordinate(50.5, 4.5),
        "BG" to MapCoordinate(42.7, 25.5),
        "CL" to MapCoordinate(-35.7, -71.5),
        "CO" to MapCoordinate(4.6, -74.3),
        "CZ" to MapCoordinate(49.8, 15.5),
        "DK" to MapCoordinate(56.3, 9.5),
        "EE" to MapCoordinate(58.6, 25.0),
        "ES" to MapCoordinate(40.5, -3.7),
        "FI" to MapCoordinate(61.9, 25.7),
        "GR" to MapCoordinate(39.1, 21.8),
        "HK" to MapCoordinate(22.3, 114.2),
        "HR" to MapCoordinate(45.1, 15.2),
        "HU" to MapCoordinate(47.2, 19.5),
        "ID" to MapCoordinate(-0.8, 113.9),
        "IE" to MapCoordinate(53.4, -8.2),
        "IS" to MapCoordinate(64.9, -19.0),
        "IT" to MapCoordinate(41.9, 12.6),
        "KE" to MapCoordinate(-0.02, 37.9),
        "KR" to MapCoordinate(35.9, 127.8),
        "LT" to MapCoordinate(55.2, 23.9),
        "LV" to MapCoordinate(56.9, 24.6),
        "MX" to MapCoordinate(23.6, -102.5),
        "MY" to MapCoordinate(4.2, 102.0),
        "NO" to MapCoordinate(60.5, 8.5),
        "NZ" to MapCoordinate(-40.9, 174.9),
        "PL" to MapCoordinate(51.9, 19.1),
        "PT" to MapCoordinate(39.4, -8.2),
        "RO" to MapCoordinate(45.9, 25.0),
        "RS" to MapCoordinate(44.0, 21.0),
        "SK" to MapCoordinate(48.7, 19.7),
        "TR" to MapCoordinate(39.0, 35.2),
        "TW" to MapCoordinate(23.7, 121.0),
        "UA" to MapCoordinate(48.4, 31.2)
    )

    fun centroid(countryCode: String?): MapCoordinate? =
        regionCentroids[countryCode?.trim()?.uppercase().orEmpty()]

    /** Exact coordinates when valid, otherwise the country's centroid. */
    fun resolve(latitude: Double?, longitude: Double?, countryCode: String?): MapCoordinate? {
        if (latitude != null && longitude != null &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
            !(latitude == 0.0 && longitude == 0.0)
        ) {
            return MapCoordinate(latitude, longitude)
        }
        return centroid(countryCode)
    }

    fun flagEmoji(countryCode: String?): String? {
        val code = countryCode?.trim()?.uppercase().orEmpty()
        if (code.length != 2 || code.any { it !in 'A'..'Z' }) return null
        val sb = StringBuilder()
        for (c in code) sb.appendCodePoint(c.code + 127_397)
        return sb.toString()
    }
}

/** Miller cylindrical projection cropped to 80°N…58°S (same as the iOS map). */
internal object MillerProjection {
    private const val NORTH = 80.0
    private const val SOUTH = -58.0

    private fun y(latitude: Double): Double {
        val phi = Math.toRadians(latitude)
        return 1.25 * ln(tan(Math.PI / 4 + 0.4 * phi))
    }

    private val yTop = y(NORTH)
    private val yBottom = y(SOUTH)

    val aspect: Float = ((yTop - yBottom) / (2 * Math.PI)).toFloat()

    fun normalized(c: MapCoordinate): Offset {
        val lon = c.longitude.coerceIn(-180.0, 180.0)
        val lat = c.latitude.coerceIn(SOUTH, NORTH)
        return Offset(
            ((lon + 180) / 360).toFloat(),
            ((yTop - y(lat)) / (yTop - yBottom)).toFloat()
        )
    }

    @Suppress("unused")
    fun latitude(normalizedY: Double): Double {
        val value = yTop - normalizedY * (yTop - yBottom)
        return Math.toDegrees((atan(exp(value / 1.25)) - Math.PI / 4) / 0.4)
    }
}

/**
 * Dot-matrix land mask (hex-packed rows). Precomputed from the iOS app's simplified
 * coastlines with the same grid (150 columns, Miller projection, even-odd fill).
 */
internal object WorldLandMask {
    const val COLUMNS = 150
    const val ROWS = 71

    private const val HEX =
        "000000000ff9ffffe000f80000000000000000000000007f9fffff8003c0000000000000000000000000fc3ffffe000700000000600000000000000001e07ffff800000000001fe00000000000000006001fffe00000000800ffc00000000000060000007fff00000000800fff4000000000001fe00780fffc0000000203fffff040000010001f801f03ffe0000000307fffffffe00001fe031f003e07ff80001f0001fffffffffe601fffffe070781ff80001ff00ffffffffffffee7fffffffe0f87fc00007ff7ffffffffffffff9ffffffff83c1f81e007ffffffffffffffffe01fffffffc0f07c03001f7fffffffffffffff80fffffffc0100e00001f7fffffffffffffffe03fffffff01801800007cffffffffffffffbf00f83ffff80f40000001f1ffffffffffffd90000601ffff01f80000040cffffffffffffc0e0004007ffff0fe0000020a7fffffffffffe030000000fffffbfe00001a33ffffffffffff00c0000001fffffff80000d9ffffffffffffff0200000003ffffffd000006ffffffffffffffe000000000ffffff8c00000ffffffffffffffe0000000001ffffff0800003ffffffffffffffa0000000007fffffe000000fffaf3ffffffff80000000001fffffc000001f1be0effffffffc30000000007ffffe0000007827b79fffffffc00000000001fffff0000001e20bfe7ffffff1040000000003ffff800000070a0ff9ffffffe4600000000007fffe0000000ff003ffffffff8380000000000fffe00000007fc01ffffffffe1000000000000fff80000001fffffffffffffc0000000000003f020000000ffffdfbffffffe00000000000007e040000007ffffbf1ffffff80000000000002f000000003ffffeff87ffffc00000000000001c06000000fffffdff07e7fc000000000000007102000003fffff7f81f1f80000000000000007c0000000fffffefc0383f04000000000000003c0000007fffffb801c07c100000000000000010000000ffffff800300f8000000000000000047e00001ffffffc00c008000000000000000003fc00003ffffff000808030000000000000000ffc000071ffff8000020c00000000000000003ffc000001fffc000004780000000000000001fff000000fffe0000023d00000000000000003fff000001fff0000006642000000000000001ffff800007ff80000018307800000000000007ffff00000ffe0000001800780000000000000ffffc00003ff80000000000200000000000001fffe000007ff00000000020000000000000007fff000003ff88000000018000000000000000fffe00000ffe300000003fb000000000000001fff000003fe180000001ffc000000000000003ffc000007fc60000000fff800000000000001ffc000003fe10000000fffe000000000000003fe0000007f800000003fffe00000000000001ff0000001fc00000000ffff000000000000007fc0000003f000000001fffe00000000000001fe0000000f80000000078ff000000000000007f800000018000000001c0fc00000000000003f800000000000000000003e00000000000000fc000000000000000000000000800000000003e000000000000000000000000400000000000f00000000000000000000000020000000000038000000000000000000000001000000000000e00000000000000000000000000000000000078000000000000000000000000000000000000c00000000000000000000000000000000000070000000000000000000000000000000000000600000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"

    private val cells: BooleanArray by lazy {
        val out = BooleanArray(ROWS * COLUMNS)
        for (i in out.indices) {
            val nibble = Character.digit(HEX[i / 4], 16)
            out[i] = (nibble shr (3 - i % 4)) and 1 == 1
        }
        out
    }

    fun isLand(row: Int, column: Int): Boolean = cells[row * COLUMNS + column]
}

private val OriginTint = Color(0xFFDBE6F5)
private val DotColor = Color(0xFFA8C2E6).copy(alpha = 0.36f)
private val GridColor = Color.White.copy(alpha = 0.06f)

private fun mapRect(size: Size): Rect {
    val aspect = MillerProjection.aspect
    var width = size.width * 1.12f
    if (width * aspect > size.height * 0.94f) {
        width = size.height * 0.94f / aspect
    }
    val height = width * aspect
    val left = (size.width - width) / 2f
    val top = (size.height - height) / 2f
    return Rect(left, top, left + width, top + height)
}

private fun project(c: MapCoordinate, rect: Rect): Offset {
    val n = MillerProjection.normalized(c)
    return Offset(rect.left + n.x * rect.width, rect.top + n.y * rect.height)
}

/**
 * The dashboard hero: a dot-matrix world map that lights up the user's location and,
 * when connected, the egress location with an animated route between them.
 */
@Composable
fun VpnWorldMapBackground(
    origin: MapCoordinate?,
    destination: MapCoordinate?,
    originCountryCode: String?,
    destinationCountryCode: String?,
    isConnected: Boolean,
    isConnecting: Boolean,
    modifier: Modifier = Modifier
) {
    // Geography is not text: never mirror it under RTL.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier = modifier) {
            val density = LocalDensity.current
            val sizePx = with(density) { Size(maxWidth.toPx(), maxHeight.toPx()) }
            val rect = remember(sizePx) { mapRect(sizePx) }
            val originPoint = origin?.let { project(it, rect) }
            val destinationPoint = if (isConnected) destination?.let { project(it, rect) } else null
            val accent = AppColors.IranGreenBright
            val animate = destinationPoint != null || (isConnecting && originPoint != null)

            var seconds by remember { mutableFloatStateOf(0f) }
            LaunchedEffect(animate) {
                if (!animate) return@LaunchedEffect
                val start = withFrameNanos { it }
                while (true) {
                    withFrameNanos { now -> seconds = (now - start) / 1_000_000_000f }
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            ) {
                drawGraticule(rect)
                drawLand(rect, originPoint, destinationPoint, accent)
                // Edge fade: the dot field dissolves into the background.
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Transparent,
                        0.10f to Color.Black,
                        0.90f to Color.Black,
                        1f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.14f to Color.Black,
                        0.86f to Color.Black,
                        1f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                if (originPoint != null && destinationPoint != null) {
                    drawRoute(originPoint, destinationPoint, OriginTint, accent, seconds)
                }
                if (originPoint != null) {
                    drawOriginMarker(originPoint, OriginTint, isConnecting && !isConnected, seconds)
                }
                if (destinationPoint != null) {
                    drawDestinationMarker(destinationPoint, accent, seconds)
                }
            }

            if (originPoint != null) {
                val flag = WorldMapLocations.flagEmoji(originCountryCode)
                if (flag != null) {
                    WorldMapLabel(
                        flag = flag,
                        code = originCountryCode!!.trim().uppercase(),
                        tint = OriginTint,
                        center = Offset(originPoint.x, originPoint.y - with(density) { 24.dp.toPx() })
                    )
                }
            }
            if (destinationPoint != null) {
                val flag = WorldMapLocations.flagEmoji(destinationCountryCode)
                if (flag != null) {
                    WorldMapLabel(
                        flag = flag,
                        code = destinationCountryCode!!.trim().uppercase(),
                        tint = accent,
                        center = Offset(destinationPoint.x, destinationPoint.y - with(density) { 26.dp.toPx() })
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawGraticule(rect: Rect) {
    val effect = PathEffect.dashPathEffect(floatArrayOf(1.5.dp.toPx(), 4.dp.toPx()))
    val width = 0.6.dp.toPx()
    var longitude = -150.0
    while (longitude <= 150.0) {
        val x = project(MapCoordinate(0.0, longitude), rect).x
        drawLine(GridColor, Offset(x, rect.top), Offset(x, rect.bottom), width, pathEffect = effect)
        longitude += 30.0
    }
    for (latitude in doubleArrayOf(-30.0, 0.0, 30.0, 60.0)) {
        val y = project(MapCoordinate(latitude, 0.0), rect).y
        drawLine(GridColor, Offset(rect.left, y), Offset(rect.right, y), width, pathEffect = effect)
    }
}

private fun glowWeight(point: Offset, center: Offset, radius: Float): Float? {
    val distance = hypot(point.x - center.x, point.y - center.y)
    if (distance >= radius) return null
    val t = 1 - distance / radius
    return t * t
}

private fun DrawScope.drawLand(rect: Rect, origin: Offset?, destination: Offset?, accent: Color) {
    val columns = WorldLandMask.COLUMNS
    val rows = WorldLandMask.ROWS
    val spacingX = rect.width / columns
    val spacingY = rect.height / rows
    val diameter = min(spacingX, spacingY) * 0.54f
    val glowRadius = spacingX * 9

    val base = ArrayList<Offset>(3400)
    for (row in 0 until rows) {
        val offset = if (row % 2 == 0) 0f else 0.5f
        for (column in 0 until columns) {
            if (!WorldLandMask.isLand(row, column)) continue
            val center = Offset(
                rect.left + (column + 0.5f + offset) * spacingX,
                rect.top + (row + 0.5f) * spacingY
            )
            val destinationWeight = destination?.let { glowWeight(center, it, glowRadius) }
            if (destinationWeight != null) {
                drawCircle(
                    color = accent.copy(alpha = 0.22f + 0.68f * destinationWeight),
                    radius = diameter / 2 * (1 + 0.5f * destinationWeight),
                    center = center
                )
                continue
            }
            val originWeight = origin?.let { glowWeight(center, it, glowRadius * 0.8f) }
            if (originWeight != null) {
                drawCircle(
                    color = OriginTint.copy(alpha = 0.22f + 0.5f * originWeight),
                    radius = diameter / 2,
                    center = center
                )
                continue
            }
            base.add(center)
        }
    }
    drawPoints(
        points = base,
        pointMode = PointMode.Points,
        color = DotColor,
        strokeWidth = diameter,
        cap = StrokeCap.Round
    )
}

private fun quadPoint(start: Offset, control: Offset, end: Offset, t: Float): Offset {
    val u = 1 - t
    return Offset(
        u * u * start.x + 2 * u * t * control.x + t * t * end.x,
        u * u * start.y + 2 * u * t * control.y + t * t * end.y
    )
}

private fun DrawScope.drawRoute(start: Offset, end: Offset, startColor: Color, endColor: Color, seconds: Float) {
    val mid = Offset((start.x + end.x) / 2, (start.y + end.y) / 2)
    val distance = hypot(end.x - start.x, end.y - start.y)
    val lift = min(110.dp.toPx(), max(26.dp.toPx(), distance * 0.32f))
    val control = Offset(mid.x, mid.y - lift)
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(start.x, start.y)
        quadraticBezierTo(control.x, control.y, end.x, end.y)
    }
    val brush = Brush.linearGradient(listOf(startColor, endColor), start = start, end = end)
    drawPath(path, brush, alpha = 0.18f, style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round))
    drawPath(path, brush, alpha = 0.9f, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))

    // Comet: a bright head travelling origin → destination with a fading tail.
    val cycle = 2.4f
    val progress = (seconds % cycle) / cycle
    val tailSegments = 14
    val segmentLength = 0.014f
    for (index in 0 until tailSegments) {
        val to = progress - index * segmentLength
        val from = max(0f, to - segmentLength)
        if (to <= 0f) break
        val fade = 1 - index.toFloat() / tailSegments
        drawLine(
            color = endColor.copy(alpha = 0.85f * fade),
            start = quadPoint(start, control, end, from),
            end = quadPoint(start, control, end, to),
            strokeWidth = (2.6f * fade + 0.6f).dp.toPx(),
            cap = StrokeCap.Round
        )
    }
    if (progress > 0.002f) {
        val head = quadPoint(start, control, end, progress)
        drawCircle(endColor.copy(alpha = 0.25f), 7.dp.toPx(), head)
        drawCircle(Color.White, 2.6.dp.toPx(), head)
    }
}

private fun DrawScope.drawOriginMarker(center: Offset, tint: Color, searching: Boolean, seconds: Float) {
    if (searching) {
        val phase = (seconds % 1.6f) / 1.6f
        for (ring in 0 until 2) {
            val local = (phase + ring * 0.5f) % 1f
            drawCircle(
                color = tint.copy(alpha = 0.6f * (1 - local)),
                radius = (10 + 54 * local).dp.toPx() / 2,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
    }
    drawCircle(tint.copy(alpha = 0.14f), 11.dp.toPx(), center)
    drawCircle(tint.copy(alpha = 0.25f), 6.5.dp.toPx(), center)
    drawCircle(Color.White, 4.5.dp.toPx(), center)
    drawCircle(tint, 4.5.dp.toPx(), center, style = Stroke(width = 2.dp.toPx()))
}

private fun DrawScope.drawDestinationMarker(center: Offset, tint: Color, seconds: Float) {
    val phase = (seconds % 2f) / 2f
    drawCircle(
        color = tint.copy(alpha = 0.7f * (1 - phase)),
        radius = (14 + 40 * phase).dp.toPx() / 2,
        center = center,
        style = Stroke(width = 1.5.dp.toPx())
    )
    drawCircle(
        brush = Brush.radialGradient(
            listOf(tint.copy(alpha = 0.45f), Color.Transparent),
            center = center,
            radius = 16.dp.toPx()
        ),
        radius = 16.dp.toPx(),
        center = center
    )
    drawCircle(tint.copy(alpha = 0.22f), 13.dp.toPx(), center)
    drawCircle(tint, 5.5.dp.toPx(), center)
    drawCircle(Color.White, 5.5.dp.toPx(), center, style = Stroke(width = 2.dp.toPx()))
}

@Composable
private fun WorldMapLabel(flag: String, code: String, tint: Color, center: Offset) {
    Row(
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(
                        (center.x - placeable.width / 2f).roundToInt(),
                        (center.y - placeable.height / 2f).roundToInt()
                    )
                }
            }
            .clip(CircleShape)
            .background(Color(0xFF1B2230).copy(alpha = 0.88f))
            .border(0.75.dp, tint.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(flag, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1)
        Text(
            code,
            color = Color.White,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            maxLines = 1
        )
    }
}
