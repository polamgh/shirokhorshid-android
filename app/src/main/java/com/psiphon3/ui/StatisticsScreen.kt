package com.psiphon3.ui

import android.text.format.DateUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.filled.AccessTimeFilled
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.ArrowCircleDown
import androidx.compose.material.icons.filled.ArrowCircleUp
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psiphon3.R
import com.psiphon3.azadi.ConnectedTunnelProtocolParser
import com.psiphon3.azadi.ConnectionSessionRecord
import com.psiphon3.azadi.DailyUsage
import com.psiphon3.azadi.LatencySample
import com.psiphon3.azadi.SpeedSample
import com.psiphon3.azadi.StatsHistoryStore
import com.psiphon3.azadi.StatsSnapshot
import com.psiphon3.azadi.StatsStatus
import com.psiphon3.ui.theme.AppColors
import com.psiphon3.ui.theme.azadiSurface
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The Stats tab — a port of the iOS `StatisticsView`. */
@Composable
fun StatisticsScreen(stats: StatsSnapshot, modifier: Modifier = Modifier, bottomInset: androidx.compose.ui.unit.Dp = 72.dp) {
    val isConnected = stats.status == StatsStatus.CONNECTED
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 120f)) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .azadiSurface()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = bottomInset + 32.dp)
            .testTag("statisticsScreen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.ios_statistics_title),
            color = Color.White,
            fontSize = 34.sp,
            lineHeight = 41.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 36.dp)
        )
        StatusPill(stats, isConnected)
        LiveSpeedCard(stats)
        SessionTiles(stats, isConnected)
        if (stats.latencySamples.isNotEmpty()) LatencyCard(stats)
        WeeklyCard(stats)
        ConnectionsCard(stats)
        if (stats.protocolBreakdown.isNotEmpty()) ProtocolsCard(stats, appear.value)
        RecentCard(stats)
        AllTimeCard(stats)
    }
}

@Composable
private fun StatusPill(stats: StatsSnapshot, isConnected: Boolean) {
    val tint = when (stats.status) {
        StatsStatus.CONNECTED -> AppColors.IranGreenBright
        StatsStatus.CONNECTING -> AppColors.IranWhite.copy(alpha = 0.9f)
        StatsStatus.ERROR -> AppColors.IranRed
        StatsStatus.DISCONNECTED -> Color.White.copy(alpha = 0.5f)
    }
    val text = stringResource(
        when (stats.status) {
            StatsStatus.CONNECTED -> R.string.ios_connected
            StatsStatus.CONNECTING -> R.string.ios_connecting
            StatsStatus.ERROR -> R.string.ios_failed
            StatsStatus.DISCONNECTED -> R.string.ios_disconnected
        }
    )
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, AppColors.CardStroke.copy(alpha = 0.10f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(tint)
        )
        Text(text, color = Color.White, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
        if (isConnected) {
            Text("·", color = AppColors.SubtitleText, fontSize = 13.sp, lineHeight = 17.sp)
            Text(
                AzadiFormat.duration(stats.sessionDurationSeconds),
                color = AppColors.SubtitleText,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

// region Cards

@Composable
private fun StatsCard(
    title: String,
    icon: ImageVector,
    trailing: String? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, AppColors.CardStroke.copy(alpha = 0.10f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = AppColors.IranGreenBright, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                title,
                color = Color.White,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (trailing != null) {
                Text(trailing, color = AppColors.SubtitleText, fontSize = 11.sp, lineHeight = 14.sp)
            }
        }
        content()
    }
}

@Composable
private fun LiveSpeedCard(stats: StatsSnapshot) {
    val latest = stats.speedSamples.lastOrNull()
    StatsCard(
        title = stringResource(R.string.ios_stats_live_speed),
        icon = Icons.Default.MonitorHeart,
        trailing = stringResource(R.string.ios_stats_last_two_minutes)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            SpeedReadout(
                Icons.Default.ArrowDownward,
                AppColors.IranGreenBright,
                stringResource(R.string.ios_download),
                AzadiFormat.speed(latest?.down ?: 0)
            )
            SpeedReadout(
                Icons.Default.ArrowUpward,
                AppColors.IranRed,
                stringResource(R.string.ios_upload),
                AzadiFormat.speed(latest?.up ?: 0)
            )
        }
        SpeedAreaChart(
            samples = stats.speedSamples,
            scaleMax = stats.speedChartScale,
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .padding(top = 4.dp)
        )
    }
}

@Composable
private fun SpeedReadout(icon: ImageVector, tint: Color, title: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            Text(title, color = AppColors.SubtitleText, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(value, color = Color.White, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SessionTiles(stats: StatsSnapshot, isConnected: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatsTile(
                icon = Icons.Default.AccessTimeFilled,
                tint = AppColors.TintBlue,
                title = stringResource(R.string.ios_stats_session_time),
                value = if (isConnected) AzadiFormat.duration(stats.sessionDurationSeconds) else "—"
            )
            StatsTile(
                icon = Icons.Default.SwapVert,
                tint = AppColors.IranGreen,
                title = stringResource(R.string.ios_stats_session_data),
                value = if (isConnected) AzadiFormat.total(stats.currentSessionDown + stats.currentSessionUp) else "—",
                detail = if (isConnected) {
                    "↓ ${AzadiFormat.total(stats.currentSessionDown)}  ↑ ${AzadiFormat.total(stats.currentSessionUp)}"
                } else null
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatsTile(
                icon = Icons.Default.Speed,
                tint = AppColors.TintOrange,
                title = stringResource(R.string.ios_stats_peak_speed),
                value = AzadiFormat.speed(stats.sessionPeakDown),
                detail = "↑ ${AzadiFormat.speed(stats.sessionPeakUp)}"
            )
            StatsTile(
                icon = Icons.Default.Sensors,
                tint = AppColors.TintPurple,
                title = stringResource(R.string.ios_stats_avg_ping),
                value = stats.averageLatency?.let { AzadiFormat.ltr("$it ms") } ?: "—"
            )
        }
    }
}

@Composable
private fun RowScope.StatsTile(icon: ImageVector, tint: Color, title: String, value: String, detail: String? = null) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 126.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, AppColors.CardStroke.copy(alpha = 0.10f), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AzadiIconTile(icon = icon, tint = tint)
        Text(
            title,
            color = AppColors.SubtitleText,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            value,
            color = Color.White,
            fontSize = 20.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (detail != null) {
            Text(detail, color = AppColors.SubtitleText, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
        }
    }
}

@Composable
private fun LatencyCard(stats: StatsSnapshot) {
    val values = stats.latencySamples.map { it.milliseconds }
    StatsCard(title = stringResource(R.string.ios_stats_latency), icon = Icons.Default.Timer) {
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            MiniStat(stringResource(R.string.ios_stats_now), values.lastOrNull()?.let { AzadiFormat.ltr("$it ms") } ?: "—", AppColors.TintOrange)
            MiniStat(stringResource(R.string.ios_stats_min), values.minOrNull()?.let { AzadiFormat.ltr("$it ms") } ?: "—", AppColors.IranGreenBright)
            MiniStat(stringResource(R.string.ios_stats_avg), stats.averageLatency?.let { AzadiFormat.ltr("$it ms") } ?: "—", AppColors.TintBlue)
        }
        LatencyLineChart(
            samples = stats.latencySamples,
            modifier = Modifier
                .fillMaxWidth()
                .height(90.dp)
        )
    }
}

@Composable
private fun MiniStat(title: String, value: String, tint: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = AppColors.SubtitleText, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = tint, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun WeeklyCard(stats: StatsSnapshot) {
    val week = stats.lastSevenDays
    val total = week.sumOf { it.bytesDown + it.bytesUp }
    StatsCard(title = stringResource(R.string.ios_stats_daily_usage), icon = Icons.Default.BarChart) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(AzadiFormat.total(total), color = Color.White, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.ios_stats_this_week),
                color = AppColors.SubtitleText,
                fontSize = 12.sp,
                lineHeight = 22.sp
            )
            Spacer(Modifier.weight(1f))
            LegendDot(AppColors.IranGreenBright, stringResource(R.string.ios_download))
            LegendDot(AppColors.IranRed, stringResource(R.string.ios_upload))
        }
        WeeklyUsageBars(
            days = week,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, color = AppColors.SubtitleText, fontSize = 11.sp, lineHeight = 14.sp)
    }
}

@Composable
private fun ConnectionsCard(stats: StatsSnapshot) {
    StatsCard(title = stringResource(R.string.ios_stats_connections), icon = Icons.Default.Hub) {
        val rate = stats.successRate
        if (rate == null) {
            EmptyHint()
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RatioRing(ratio = rate, modifier = Modifier.size(92.dp))
                    Text(
                        stringResource(R.string.ios_stats_success_rate),
                        color = AppColors.SubtitleText,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ConnectionFact(Icons.Default.Tag, stringResource(R.string.ios_stats_total_sessions), "${stats.sessions.size}")
                    ConnectionFact(
                        Icons.Default.Bolt,
                        stringResource(R.string.ios_stats_avg_connect),
                        stats.averageTimeToConnect?.let { String.format(Locale.US, "%.0f s", it) } ?: "—"
                    )
                    val total = stats.totalProtectedSeconds
                    val hours = total / 3600
                    val minutes = (total % 3600) / 60
                    ConnectionFact(
                        Icons.Default.Security,
                        stringResource(R.string.ios_stats_protected_time),
                        if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionFact(icon: ImageVector, title: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, contentDescription = null, tint = AppColors.IranGreenBright, modifier = Modifier.size(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, color = AppColors.SubtitleText, fontSize = 11.sp, lineHeight = 14.sp)
            Text(value, color = Color.White, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ProtocolsCard(stats: StatsSnapshot, appear: Float) {
    val breakdown = stats.protocolBreakdown.take(5)
    val total = max(breakdown.sumOf { it.second }, 1)
    val palette = listOf(AppColors.IranGreenBright, AppColors.TintBlue, AppColors.TintOrange, AppColors.TintPurple, AppColors.TintPink)
    StatsCard(title = stringResource(R.string.ios_stats_protocols), icon = Icons.Default.AltRoute) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            breakdown.forEachIndexed { index, (name, count) ->
                val share = count.toFloat() / total
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row {
                        Text(
                            name,
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${(share * 100).roundToInt()}%  ·  $count",
                            color = AppColors.SubtitleText,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.07f))
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(fraction = (share * appear).coerceIn(0f, 1f))
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(palette[index % palette.size])
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentCard(stats: StatsSnapshot) {
    StatsCard(title = stringResource(R.string.ios_stats_recent), icon = Icons.Default.History) {
        if (stats.sessions.isEmpty()) {
            EmptyHint()
        } else {
            Column {
                stats.sessions.take(6).forEachIndexed { index, session ->
                    if (index > 0) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(AppColors.CardStroke.copy(alpha = 0.10f))
                        )
                    }
                    SessionRow(session)
                }
            }
        }
    }
}

@Composable
private fun SessionRow(session: ConnectionSessionRecord) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (session.succeeded) WorldMapLocations.flagEmoji(session.countryCode) ?: "🌐" else "⚠️",
                fontSize = 18.sp,
                lineHeight = 22.sp
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (session.succeeded) {
                    ConnectedTunnelProtocolParser.displayName(session.tunnelProtocol).ifBlank { "—" }
                } else {
                    stringResource(R.string.ios_stats_failed)
                },
                color = if (session.succeeded) Color.White else AppColors.IranRed,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                DateUtils.getRelativeTimeSpanString(
                    session.attemptStartedAt,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS,
                    DateUtils.FORMAT_ABBREV_RELATIVE
                ).toString(),
                color = AppColors.SubtitleText,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
        }
        if (session.succeeded) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    AzadiFormat.duration(session.durationSeconds),
                    color = Color.White,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    AzadiFormat.total(session.bytesDown + session.bytesUp),
                    color = AppColors.SubtitleText,
                    fontSize = 11.sp,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

@Composable
private fun AllTimeCard(stats: StatsSnapshot) {
    StatsCard(title = stringResource(R.string.ios_stats_all_time), icon = Icons.Default.AllInclusive) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TotalBlock(Icons.Default.ArrowCircleDown, AppColors.IranGreenBright, stringResource(R.string.ios_total_download), stats.lifetimeDown)
            TotalBlock(Icons.Default.ArrowCircleUp, AppColors.IranRed, stringResource(R.string.ios_total_upload), stats.lifetimeUp)
        }
    }
}

@Composable
private fun RowScope.TotalBlock(icon: ImageVector, tint: Color, title: String, value: Long) {
    Row(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, color = AppColors.SubtitleText, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(AzadiFormat.total(value), color = Color.White, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun EmptyHint() {
    Text(
        stringResource(R.string.ios_stats_no_data),
        color = AppColors.SubtitleText,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    )
}

// endregion

// region Charts (hand-drawn, like the iOS StatsCharts)

private fun smoothLine(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points[0].x, points[0].y)
    for (i in 0 until points.size - 1) {
        val p0 = points[max(i - 1, 0)]
        val p1 = points[i]
        val p2 = points[i + 1]
        val p3 = points[min(i + 2, points.size - 1)]
        path.cubicTo(
            p1.x + (p2.x - p0.x) / 6, p1.y + (p2.y - p0.y) / 6,
            p2.x - (p3.x - p1.x) / 6, p2.y - (p3.y - p1.y) / 6,
            p2.x, p2.y
        )
    }
    return path
}

private fun areaPath(points: List<Offset>, baseline: Float): Path {
    val path = smoothLine(points)
    if (points.isEmpty()) return path
    path.lineTo(points.last().x, baseline)
    path.lineTo(points.first().x, baseline)
    path.close()
    return path
}

@Composable
private fun SpeedAreaChart(samples: List<SpeedSample>, scaleMax: Double, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = AppColors.SubtitleText, fontSize = 9.sp, fontWeight = FontWeight.Medium)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(modifier = modifier) {
            val labelWidth = 58.dp.toPx()
            val plot = Rect(0f, 6.dp.toPx(), size.width - labelWidth, size.height - 6.dp.toPx())
            val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
            for (line in 0 until 3) {
                val fraction = (line + 1) / 3f
                val y = plot.bottom - plot.height * fraction
                drawLine(
                    AppColors.SubtitleText.copy(alpha = 0.18f),
                    Offset(plot.left, y),
                    Offset(plot.right, y),
                    strokeWidth = 0.6.dp.toPx(),
                    pathEffect = dash
                )
                val layout = measurer.measure(AzadiFormat.speed((scaleMax * fraction).toLong()), labelStyle)
                drawText(
                    layout,
                    topLeft = Offset(size.width - layout.size.width - 3.dp.toPx(), y - layout.size.height / 2f)
                )
            }
            if (samples.size < 2) return@Canvas
            val step = plot.width / (samples.size - 1)
            fun points(selector: (SpeedSample) -> Long): List<Offset> = samples.mapIndexed { index, sample ->
                Offset(
                    plot.left + index * step,
                    plot.bottom - plot.height * min(selector(sample) / max(scaleMax, 1.0), 1.04).toFloat()
                )
            }
            val down = points { it.down }
            val up = points { it.up }
            clipRect(plot.left, 0f, plot.right, size.height) {
                drawPath(
                    areaPath(down, plot.bottom),
                    Brush.verticalGradient(
                        listOf(AppColors.IranGreenBright.copy(alpha = 0.45f), AppColors.IranGreenBright.copy(alpha = 0.02f)),
                        startY = plot.top,
                        endY = plot.bottom
                    )
                )
                drawPath(
                    smoothLine(down),
                    AppColors.IranGreenBright,
                    style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    areaPath(up, plot.bottom),
                    Brush.verticalGradient(
                        listOf(AppColors.IranRed.copy(alpha = 0.22f), Color.Transparent),
                        startY = plot.top,
                        endY = plot.bottom
                    )
                )
                drawPath(
                    smoothLine(up),
                    AppColors.IranRed,
                    style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            val head = down.last()
            drawCircle(AppColors.IranGreenBright.copy(alpha = 0.35f), 7.dp.toPx(), head)
            drawCircle(AppColors.IranGreenBright, 4.dp.toPx(), head)
            drawCircle(Color.White, 4.dp.toPx(), head, style = Stroke(1.5.dp.toPx()))
        }
    }
}

@Composable
private fun LatencyLineChart(samples: List<LatencySample>, modifier: Modifier = Modifier) {
    val tint = AppColors.TintOrange
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(modifier = modifier) {
            if (samples.size < 2) return@Canvas
            val values = samples.map { it.milliseconds }
            val low = values.min().toFloat()
            val high = values.max().toFloat()
            val span = max(high - low, 20f)
            val plot = Rect(4.dp.toPx(), 6.dp.toPx(), size.width - 4.dp.toPx(), size.height - 6.dp.toPx())
            val points = samples.mapIndexed { index, sample ->
                Offset(
                    plot.left + plot.width * index / (samples.size - 1),
                    plot.bottom - plot.height * ((sample.milliseconds - low + span * 0.1f) / (span * 1.2f))
                )
            }
            drawPath(
                areaPath(points, plot.bottom),
                Brush.verticalGradient(listOf(tint.copy(alpha = 0.28f), Color.Transparent), startY = plot.top, endY = plot.bottom)
            )
            drawPath(smoothLine(points), tint, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            points.forEachIndexed { index, point ->
                val last = index == points.size - 1
                drawCircle(if (last) tint else tint.copy(alpha = 0.55f), (if (last) 3.5f else 1.75f).dp.toPx(), point)
            }
        }
    }
}

@Composable
private fun WeeklyUsageBars(days: List<DailyUsage>, modifier: Modifier = Modifier) {
    val grown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 110f)) }
    val locale = LocalConfiguration.current.locales[0]
    val weekdayFormat = remember(locale) { SimpleDateFormat("EEE", locale) }
    val peak = max(days.maxOfOrNull { (it.bytesDown + it.bytesUp).toDouble() } ?: 0.0, 1.0)

    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        days.forEachIndexed { index, day ->
            val isToday = index == days.size - 1
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val total = (day.bytesDown + day.bytesUp).toDouble()
                    val full = max(if (total > 0) 6.dp.toPx() else 3.dp.toPx(), size.height * (total / peak).toFloat())
                    val barHeight = 3.dp.toPx() + (full - 3.dp.toPx()) * grown.value
                    val upShare = if (total > 0) (day.bytesUp / total).toFloat() else 0f
                    val top = size.height - barHeight
                    val clip = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                Rect(0f, top, size.width, size.height),
                                CornerRadius(6.dp.toPx())
                            )
                        )
                    }
                    clipPath(clip) {
                        drawRect(
                            Brush.verticalGradient(
                                listOf(
                                    AppColors.IranGreenBright.copy(alpha = if (isToday) 1f else 0.65f),
                                    AppColors.IranGreen.copy(alpha = if (isToday) 1f else 0.55f)
                                ),
                                startY = top,
                                endY = size.height
                            ),
                            topLeft = Offset(0f, top),
                            size = Size(size.width, barHeight)
                        )
                        drawRect(
                            AppColors.IranRed.copy(alpha = if (isToday) 0.95f else 0.6f),
                            topLeft = Offset(0f, top),
                            size = Size(size.width, barHeight * upShare)
                        )
                    }
                }
                Text(
                    text = StatsHistoryStore.dateForDay(day.day)?.let { weekdayFormat.format(it) }.orEmpty(),
                    color = if (isToday) Color.White else AppColors.SubtitleText,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun RatioRing(ratio: Double, modifier: Modifier = Modifier) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(ratio) { shown.animateTo(ratio.toFloat(), spring(dampingRatio = 0.8f, stiffness = 40f)) }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                Color.White.copy(alpha = 0.08f),
                0f,
                360f,
                false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke)
            )
            rotate(-90f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(AppColors.IranGreen, AppColors.IranGreenBright, AppColors.IranGreen)),
                    startAngle = 0f,
                    sweepAngle = 360f * shown.value,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            "${(ratio * 100).roundToInt()}%",
            color = Color.White,
            fontSize = 20.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// endregion
