package com.psiphon3.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Troubleshoot
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.RemoveModerator
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psiphon3.R
import com.psiphon3.azadi.ConnectionErrorKind
import com.psiphon3.azadi.QualityReport
import com.psiphon3.psiphonlibrary.PsiphonConstants
import com.psiphon3.ui.theme.AppColors
import com.psiphon3.ui.theme.GrandHotel
import com.psiphon3.ui.theme.azadiSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.random.Random

/** Byte/speed/duration formatting, matching the iOS `ByteCountFormatter` helpers. */
object AzadiFormat {
    /** Keeps "12.5 KB/s" style values in left-to-right order inside right-to-left text. */
    fun ltr(value: String): String = "\u2066$value\u2069"

    fun speed(bytesPerSecond: Long): String = ltr(rawSpeed(bytesPerSecond))

    fun total(bytes: Long): String = ltr(rawTotal(bytes))

    fun duration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return ltr(String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60))
    }

    private fun rawSpeed(bytesPerSecond: Long): String {
        val b = bytesPerSecond.coerceAtLeast(0).toDouble()
        return when {
            b <= 0.0 -> "0 KB/s"
            b >= 1_000_000 -> String.format(Locale.US, "%.1f MB/s", b / 1_000_000)
            b >= 1_000 -> String.format(Locale.US, "%.1f KB/s", b / 1_000)
            else -> String.format(Locale.US, "%.0f B/s", b)
        }
    }

    private fun rawTotal(bytes: Long): String {
        val b = bytes.coerceAtLeast(0)
        val gib = 1024.0 * 1024.0 * 1024.0
        val mib = 1024.0 * 1024.0
        return when {
            b == 0L -> "0 KB"
            b >= gib -> String.format(Locale.US, "%.2f GB", b / gib)
            b >= mib -> String.format(Locale.US, "%.2f MB", b / mib)
            b >= 1024 -> String.format(Locale.US, "%.0f KB", b / 1024.0)
            else -> "$b B"
        }
    }

}

data class DashboardUiState(
    val status: VpnConnectionStatus = VpnConnectionStatus.DISCONNECTED,
    val statusText: String = "",
    val durationText: String = "00:00:00",
    val connectedProtocol: String? = null,
    val protocolSelection: String = "auto",
    val beastMode: Boolean = false,
    val conduitAllowed: Boolean = true,
    val selectedRegionCode: String = PsiphonConstants.REGION_CODE_ANY,
    val pingMs: Long = -1,
    val downloadSpeedBytes: Long = 0,
    val uploadSpeedBytes: Long = 0,
    val totalDownloadBytes: Long = 0,
    val totalUploadBytes: Long = 0,
    val publicIp: String? = null,
    val originIp: String? = null,
    val originCountryCode: String? = null,
    val originCoordinate: MapCoordinate? = null,
    val destinationCoordinate: MapCoordinate? = null,
    val destinationCountryCode: String? = null,
    val egressLocation: String? = null,
    val errorKind: ConnectionErrorKind? = null,
    val errorMessage: String? = null,
    val configMissing: Boolean = false,
    val showSlowConnectionHelp: Boolean = false,
    val proxyOnlyEnabled: Boolean = false,
    val proxyOnlyAddress: String? = null,
    val showConduit: Boolean = false,
    val conduitStatusLine: String = "",
    val conduitStatusHistory: List<String> = emptyList(),
    val quality: QualityReport? = null,
    val leakSummary: String? = null,
    val fallbackStepLabel: String? = null
)

private val SheetFill = Color(0xFF151C2A).copy(alpha = 0.90f)

private fun statusTint(status: VpnConnectionStatus): Color = when (status) {
    VpnConnectionStatus.CONNECTED -> AppColors.IranGreenBright
    VpnConnectionStatus.CONNECTING,
    VpnConnectionStatus.WAITING_FOR_NETWORK,
    VpnConnectionStatus.WAITING -> AppColors.IranWhite.copy(alpha = 0.9f)
    VpnConnectionStatus.ERROR -> AppColors.IranRed
    VpnConnectionStatus.DISCONNECTED -> Color.White.copy(alpha = 0.5f)
}

@Composable
fun protocolSelectionLabel(selection: String): String = stringResource(
    when (selection) {
        "direct" -> R.string.ios_protocol_direct
        "cdn_fronting" -> R.string.ios_protocol_cdn
        "conduit" -> R.string.ios_protocol_conduit
        else -> R.string.ios_protocol_auto
    }
)

/**
 * The VPN tab: a world-map hero with a glass control sheet, mirroring the iOS dashboard.
 *
 * @param bottomInset space reserved for the floating tab bar.
 */
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onToggleClick: () -> Unit,
    onProtocolSelected: (String) -> Unit,
    onRegionSelected: (String) -> Unit,
    onRefreshPing: suspend () -> Unit,
    onSupportClick: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 64.dp
) {
    val density = LocalDensity.current
    val tint by animateColorAsState(statusTint(state.status), tween(450), label = "statusTint")
    var expanded by rememberSaveable { mutableStateOf(false) }
    var collapsedSheetHeightPx by remember { mutableIntStateOf(0) }
    var showRegionPicker by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    val isConnected = state.status == VpnConnectionStatus.CONNECTED
    val isConnecting = state.status == VpnConnectionStatus.CONNECTING ||
        state.status == VpnConnectionStatus.WAITING_FOR_NETWORK

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2000)
            toast = null
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(AppColors.SurfaceTop, AppColors.SurfaceBottom)))
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(tint.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.32f),
                        radius = 360.dp.toPx()
                    )
                )
            }
            .testTag("dashboardScreen")
    ) {
        val totalHeight = maxHeight
        val collapsedSheetHeight = with(density) { collapsedSheetHeightPx.toDp() }
        val mapTop = 100.dp
        val mapHeight = (totalHeight - collapsedSheetHeight - bottomInset - mapTop - 12.dp)
            .coerceAtLeast(120.dp)

        VpnWorldMapBackground(
            origin = state.originCoordinate,
            destination = state.destinationCoordinate,
            originCountryCode = state.originCountryCode,
            destinationCountryCode = state.destinationCountryCode,
            isConnected = isConnected,
            isConnecting = isConnecting,
            modifier = Modifier
                .padding(top = mapTop)
                .fillMaxWidth()
                .height(mapHeight)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DashboardHeader(onSupportClick = onSupportClick)
            RouteCaption(state = state, isConnected = isConnected)
        }

        AnimatedVisibility(visible = expanded, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.40f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { expanded = false }
            )
        }

        ControlSheet(
            state = state,
            tint = tint,
            expanded = expanded,
            onExpandedChange = { expanded = it },
            maxHeight = totalHeight - bottomInset - 62.dp,
            onCollapsedHeight = { if (!expanded && it > 0) collapsedSheetHeightPx = it },
            onToggleClick = onToggleClick,
            onProtocolSelected = onProtocolSelected,
            onRegionClick = { showRegionPicker = true },
            onRefreshPing = onRefreshPing,
            onCopied = { toast = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp)
                .padding(bottom = bottomInset + 6.dp)
        )

        AnimatedVisibility(
            visible = toast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp)
        ) {
            AzadiToastBanner(text = toast.orEmpty())
        }
    }

    if (showRegionPicker) {
        val pickerContext = LocalContext.current
        // Same list as Settings: the regions Psiphon last reported, or the built-in list.
        val availableRegions = remember { com.psiphon3.azadi.PsiphonRegionList.getAvailable(pickerContext) }
        RegionPickerSheet(
            selectedRegionCode = state.selectedRegionCode,
            onRegionSelected = onRegionSelected,
            onDismiss = { showRegionPicker = false },
            regionCodes = availableRegions
        )
    }
}

@Composable
fun AzadiToastBanner(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .shadow(10.dp, CircleShape)
            .clip(CircleShape)
            .background(Color(0xFF242C3B))
            .border(1.dp, AppColors.IranGreenBright.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 18.dp, vertical = 11.dp)
    )
}

// region Header

@Composable
private fun DashboardHeader(onSupportClick: () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_app_logo),
                contentDescription = null,
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(10.dp))
            AzadiWordmark(fontSize = 32)
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, AppColors.IranGreen.copy(alpha = 0.25f), CircleShape)
                    .clickable(onClick = onSupportClick)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("dashboardSupportButton"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    Icons.Default.Favorite,
                    contentDescription = null,
                    tint = AppColors.IranGreenBright,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = stringResource(R.string.ios_support_button),
                    color = AppColors.IranGreenBright,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * The script "AzadiTunnel" wordmark with a lion that peeks out from behind the letters
 * every few seconds (as on iOS).
 */
@Composable
fun AzadiWordmark(fontSize: Int, modifier: Modifier = Modifier, color: Color = Color.White) {
    val peek = remember { Animatable(0f) }
    var spot by remember { mutableStateOf(0.5f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2500, 5000))
            spot = 0.12f + Random.nextFloat() * 0.76f
            peek.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
            delay(Random.nextLong(900, 1700))
            // A little hop before ducking back down.
            peek.animateTo(1.25f, tween(140))
            peek.animateTo(1f, tween(140))
            delay(350)
            peek.animateTo(0f, tween(260))
        }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier = modifier) {
            var widthPx by remember { mutableIntStateOf(0) }
            val density = LocalDensity.current
            var heightPx by remember { mutableIntStateOf(0) }
            val lionSize = (fontSize * 0.69f)
            // Only a strip from above the letters down to their upper half is visible, so the
            // lion rises from behind the word and ducks back out of sight.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset { IntOffset(0, -(heightPx * 0.60f).toInt()) }
                    .clipToBounds()
            ) {
                Text(
                    text = "🦁",
                    fontSize = lionSize.sp,
                    lineHeight = lionSize.sp,
                    modifier = Modifier.offset {
                        val lionPx = with(density) { lionSize.sp.toPx() }
                        IntOffset(
                            x = (widthPx * spot - lionPx / 2).toInt(),
                            y = (heightPx - lionPx * 0.92f * peek.value).toInt()
                        )
                    }
                )
            }
            Text(
                text = "AzadiTunnel",
                fontFamily = GrandHotel,
                fontSize = fontSize.sp,
                lineHeight = (fontSize * 1.15f).sp,
                color = color,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.onSizeChanged { widthPx = it.width; heightPx = it.height }
            )
        }
    }
}

@Composable
private fun RouteCaption(state: DashboardUiState, isConnected: Boolean) {
    val ip = when {
        isConnected -> state.publicIp
        state.status == VpnConnectionStatus.DISCONNECTED || state.status == VpnConnectionStatus.ERROR -> state.originIp
        else -> null
    }?.takeIf { it.isNotBlank() && it != "—" } ?: "—"

    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xFF1A2231).copy(alpha = 0.86f))
            .border(1.dp, AppColors.CardStroke, CircleShape)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (isConnected) Icons.Default.Shield else Icons.Outlined.RemoveModerator,
            contentDescription = null,
            tint = if (isConnected) AppColors.IranGreenBright else AppColors.SubtitleText,
            modifier = Modifier.size(15.dp)
        )
        if (isConnected) {
            Text(
                text = state.egressLocation?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.ios_dashboard_protected),
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        } else {
            WorldMapLocations.flagEmoji(state.originCountryCode)?.let {
                Text(it, fontSize = 13.sp, lineHeight = 16.sp)
            }
            Text(
                text = stringResource(R.string.ios_dashboard_unprotected),
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        Box(
            Modifier
                .width(1.dp)
                .height(14.dp)
                .background(AppColors.CardStroke)
        )
        Text(
            text = ip,
            color = AppColors.SubtitleText,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

// endregion

// region Control sheet

@Composable
private fun ControlSheet(
    state: DashboardUiState,
    tint: Color,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    maxHeight: Dp,
    onCollapsedHeight: (Int) -> Unit,
    onToggleClick: () -> Unit,
    onProtocolSelected: (String) -> Unit,
    onRegionClick: () -> Unit,
    onRefreshPing: suspend () -> Unit,
    onCopied: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(30.dp)
    val scroll = rememberScrollState()
    LaunchedEffect(expanded) { if (!expanded) scroll.scrollTo(0) }
    val dragThreshold = with(LocalDensity.current) { 36.dp.toPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(18.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(SheetFill)
            .border(1.dp, AppColors.CardStroke, shape)
            .onSizeChanged { onCollapsedHeight(it.height) }
            .animateContentSize(spring(dampingRatio = 0.86f, stiffness = 280f))
            .heightIn(max = maxHeight)
            .pointerInput(expanded) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total < -dragThreshold && !expanded) onExpandedChange(true)
                        if (total > dragThreshold && expanded && scroll.value == 0) onExpandedChange(false)
                    }
                ) { _, dragAmount -> total += dragAmount }
            }
            .testTag("dashboardControlSheet")
    ) {
        // Tricolor band along the top edge.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
            ) {
                Box(Modifier.weight(1f).height(4.dp).background(AppColors.IranGreen))
                Box(Modifier.weight(1f).height(4.dp).background(AppColors.IranWhite))
                Box(Modifier.weight(1f).height(4.dp).background(AppColors.IranRed))
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onExpandedChange(!expanded) },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(AppColors.SubtitleText.copy(alpha = 0.35f))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (expanded) Modifier.weight(1f, fill = false).verticalScroll(scroll) else Modifier)
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NoticeStack(state)
                StatusRow(state = state, tint = tint, expanded = expanded, onToggleExpanded = { onExpandedChange(!expanded) })
                ConnectPowerButton(
                    status = state.status,
                    isEnabled = state.status != VpnConnectionStatus.WAITING,
                    onClick = onToggleClick,
                    size = 124.dp,
                    modifier = Modifier.testTag("connectButton")
                )
                ControlChips(
                    state = state,
                    onProtocolSelected = onProtocolSelected,
                    onRegionClick = onRegionClick,
                    onRefreshPing = onRefreshPing
                )
                TrafficRow(state)
            }
            if (expanded) {
                DetailsContent(state = state, onCopied = onCopied)
            }
        }
    }
}

@Composable
private fun NoticeStack(state: DashboardUiState) {
    val hasError = state.status == VpnConnectionStatus.ERROR && !state.errorMessage.isNullOrBlank()
    val isConnecting = state.status == VpnConnectionStatus.CONNECTING ||
        state.status == VpnConnectionStatus.WAITING_FOR_NETWORK
    if (!state.configMissing && !hasError && !(state.showSlowConnectionHelp && isConnecting) &&
        !(state.proxyOnlyEnabled && state.status == VpnConnectionStatus.CONNECTED)
    ) return

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        if (state.configMissing) {
            DashboardNotice(
                icon = Icons.Default.Report,
                tint = AppColors.IranRed,
                title = stringResource(R.string.ios_setup_required),
                message = stringResource(R.string.ios_config_setup_banner)
            )
        }
        if (hasError) {
            val (titleRes, subRes) = when (state.errorKind) {
                ConnectionErrorKind.NO_CONFIG -> R.string.ios_error_no_config to R.string.ios_error_no_config_sub
                ConnectionErrorKind.CONDUIT_BLOCKED -> R.string.ios_error_conduit_blocked to R.string.ios_error_conduit_blocked_sub
                ConnectionErrorKind.VPN_PERMISSION -> R.string.ios_error_vpn_permission to R.string.ios_error_vpn_permission_sub
                ConnectionErrorKind.INTERNET_TEST_FAILED -> R.string.ios_error_internet_test to R.string.ios_error_internet_test_sub
                else -> R.string.ios_error_psiphon_failed to R.string.ios_error_psiphon_failed_sub
            }
            DashboardNotice(
                icon = Icons.Default.Report,
                tint = AppColors.IranRed,
                title = stringResource(titleRes),
                message = stringResource(subRes),
                detail = state.errorMessage,
                testTag = "dashboardErrorBanner"
            )
        }
        if (state.showSlowConnectionHelp && isConnecting) {
            DashboardNotice(
                icon = Icons.Default.HourglassEmpty,
                tint = AppColors.TintOrange,
                title = stringResource(R.string.ios_slow_connection_title),
                message = stringResource(R.string.ios_slow_connection_message)
            )
        }
        if (state.proxyOnlyEnabled && state.status == VpnConnectionStatus.CONNECTED) {
            DashboardNotice(
                icon = Icons.Default.Warning,
                tint = AppColors.TintOrange,
                title = stringResource(R.string.ios_proxy_only_status_connected),
                message = stringResource(R.string.ios_proxy_only_warning_dashboard)
            )
        }
    }
}

@Composable
private fun DashboardNotice(
    icon: ImageVector,
    tint: Color,
    title: String,
    message: String,
    detail: String? = null,
    testTag: String? = null
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tint.copy(alpha = 0.18f))
            .border(1.dp, tint.copy(alpha = 0.30f), shape)
            .padding(12.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold)
            Text(message, color = AppColors.SubtitleText, fontSize = 12.sp, lineHeight = 16.sp)
            if (!detail.isNullOrBlank() && detail != message) {
                Text(detail, color = AppColors.SubtitleText.copy(alpha = 0.8f), fontSize = 11.sp, lineHeight = 14.sp)
            }
        }
    }
}

@Composable
private fun StatusRow(
    state: DashboardUiState,
    tint: Color,
    expanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatusOrb(status = state.status, tint = tint)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = state.statusText,
                color = tint,
                fontSize = 20.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("dashboardStatusText")
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(
                    Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = AppColors.SubtitleText,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = AzadiFormat.ltr(state.durationText),
                    color = AppColors.SubtitleText,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace
                )
                if (state.status == VpnConnectionStatus.CONNECTED && !state.connectedProtocol.isNullOrBlank()) {
                    Text("·", color = AppColors.SubtitleText, fontSize = 12.sp, lineHeight = 15.sp)
                    Text(
                        text = state.connectedProtocol,
                        color = AppColors.IranGreen,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.07f))
                .clickable(onClick = onToggleExpanded)
                .testTag("dashboardDetailsToggle"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                contentDescription = stringResource(
                    if (expanded) R.string.ios_dashboard_hide_details else R.string.ios_dashboard_details
                ),
                tint = AppColors.SubtitleText,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun StatusOrb(status: VpnConnectionStatus, tint: Color) {
    val transition = rememberInfiniteTransition(label = "orb")
    val breathe by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "breathe"
    )
    val spin by transition.animateFloat(
        0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin"
    )
    val ripple by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "ripple"
    )
    val busy = status == VpnConnectionStatus.CONNECTING || status == VpnConnectionStatus.WAITING_FOR_NETWORK ||
        status == VpnConnectionStatus.WAITING
    val icon = when {
        status == VpnConnectionStatus.CONNECTED -> Icons.Default.Lock
        busy -> Icons.Default.Sync
        status == VpnConnectionStatus.ERROR -> Icons.Default.PriorityHigh
        else -> Icons.Default.LockOpen
    }
    Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, size.height / 2)
            if (status == VpnConnectionStatus.CONNECTED) {
                for (i in 0 until 2) {
                    val phase = (ripple + i * 0.5f) % 1f
                    drawCircle(
                        color = tint.copy(alpha = 0.45f * (1 - phase)),
                        radius = (12 + 10 * phase).dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
            }
            drawCircle(tint.copy(alpha = 0.14f + 0.08f * breathe), 21.dp.toPx(), center)
            if (busy) {
                drawArc(
                    color = tint.copy(alpha = 0.30f),
                    startAngle = spin,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(center.x - 17.dp.toPx(), center.y - 17.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(34.dp.toPx(), 34.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            drawCircle(
                brush = Brush.linearGradient(
                    listOf(tint, tint.copy(alpha = 0.72f)),
                    start = Offset(center.x - 12.dp.toPx(), center.y - 12.dp.toPx()),
                    end = Offset(center.x + 12.dp.toPx(), center.y + 12.dp.toPx())
                ),
                radius = 12.dp.toPx(),
                center = center
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (busy) Color(0xFF1B2230) else Color.White,
            modifier = Modifier
                .size(13.dp)
                .then(if (busy) Modifier.rotate(spin) else Modifier)
                .alpha(if (status == VpnConnectionStatus.ERROR) 0.6f + 0.4f * breathe else 1f)
        )
    }
}

@Composable
private fun ControlChips(
    state: DashboardUiState,
    onProtocolSelected: (String) -> Unit,
    onRegionClick: () -> Unit,
    onRefreshPing: suspend () -> Unit
) {
    val scope = rememberCoroutineScope()
    var protocolMenu by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val isConnected = state.status == VpnConnectionStatus.CONNECTED
    val spin by rememberInfiniteTransition(label = "pingSpin").animateFloat(
        0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "pingSpinValue"
    )

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.weight(1f)) {
            DashboardChip(
                title = stringResource(R.string.ios_settings_protocol),
                icon = Icons.Default.AltRoute,
                value = protocolSelectionLabel(state.protocolSelection),
                trailing = {
                    Icon(
                        Icons.Default.UnfoldMore,
                        contentDescription = null,
                        tint = AppColors.IranGreenBright,
                        modifier = Modifier.size(14.dp)
                    )
                },
                onClick = { protocolMenu = true },
                testTag = "dashboardProtocolChip"
            )
            DropdownMenu(
                expanded = protocolMenu,
                onDismissRequest = { protocolMenu = false },
                modifier = Modifier.background(AppColors.SheetBackground)
            ) {
                listOf("auto", "direct", "cdn_fronting", "conduit").forEach { option ->
                    val enabled = option != "conduit" || state.conduitAllowed
                    DropdownMenuItem(
                        text = {
                            Text(
                                protocolSelectionLabel(option),
                                color = if (enabled) Color.White else AppColors.SubtitleText.copy(alpha = 0.5f)
                            )
                        },
                        enabled = enabled,
                        trailingIcon = {
                            if (option == state.protocolSelection) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = AppColors.IranGreenBright)
                            }
                        },
                        onClick = {
                            protocolMenu = false
                            if (option != state.protocolSelection) onProtocolSelected(option)
                        }
                    )
                }
            }
        }
        DashboardChip(
            title = stringResource(R.string.ios_region),
            icon = Icons.Default.Public,
            value = if (state.selectedRegionCode.isBlank() || state.selectedRegionCode == PsiphonConstants.REGION_CODE_ANY) {
                stringResource(R.string.ios_region_any)
            } else {
                regionDisplayName(state.selectedRegionCode)
            },
            trailing = {
                Icon(
                    Icons.Default.UnfoldMore,
                    contentDescription = null,
                    tint = AppColors.IranGreenBright,
                    modifier = Modifier.size(14.dp)
                )
            },
            onClick = onRegionClick,
            modifier = Modifier.weight(1f),
            testTag = "dashboardRegionChip"
        )
        DashboardChip(
            title = stringResource(R.string.ios_vpn_ping),
            icon = Icons.Default.Sensors,
            value = when {
                !isConnected -> "—"
                refreshing && state.pingMs < 0 -> "…"
                state.pingMs >= 0 -> AzadiFormat.ltr("${state.pingMs} ms")
                else -> "—"
            },
            trailing = {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.ios_refresh_ping),
                    tint = if (isConnected) AppColors.IranGreenBright else AppColors.SubtitleText.copy(alpha = 0.5f),
                    modifier = Modifier
                        .size(14.dp)
                        .then(if (refreshing) Modifier.rotate(spin) else Modifier)
                )
            },
            enabled = isConnected && !refreshing,
            dimmed = !isConnected,
            onClick = {
                scope.launch {
                    refreshing = true
                    try {
                        onRefreshPing()
                    } finally {
                        refreshing = false
                    }
                }
            },
            modifier = Modifier.weight(1f),
            testTag = "dashboardPingChip"
        )
    }
}

@Composable
private fun DashboardChip(
    title: String,
    icon: ImageVector,
    value: String,
    trailing: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    dimmed: Boolean = false,
    testTag: String? = null
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, AppColors.CardStroke.copy(alpha = 0.10f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .alpha(if (dimmed) 0.7f else 1f)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, tint = AppColors.SubtitleText, modifier = Modifier.size(11.dp))
            Text(
                title,
                color = AppColors.SubtitleText,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Like SwiftUI's minimumScaleFactor: shrink long values before truncating.
            var scale by remember(value) { mutableStateOf(1f) }
            Text(
                value,
                color = Color.White,
                fontSize = (15 * scale).sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (it.hasVisualOverflow && scale > 0.68f) scale -= 0.08f },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            trailing()
        }
    }
}

@Composable
private fun TrafficRow(state: DashboardUiState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TrafficMeter(
            icon = Icons.Default.ArrowDownward,
            tint = AppColors.IranGreen,
            speed = AzadiFormat.speed(state.downloadSpeedBytes),
            total = AzadiFormat.total(state.totalDownloadBytes),
            testTag = "dashboardDownloadMeter"
        )
        Box(
            Modifier
                .width(1.dp)
                .height(34.dp)
                .background(AppColors.CardStroke)
        )
        TrafficMeter(
            icon = Icons.Default.ArrowUpward,
            tint = AppColors.IranRed,
            speed = AzadiFormat.speed(state.uploadSpeedBytes),
            total = AzadiFormat.total(state.totalUploadBytes),
            testTag = "dashboardUploadMeter"
        )
    }
}

@Composable
private fun RowScope.TrafficMeter(icon: ImageVector, tint: Color, speed: String, total: String, testTag: String) {
    Row(
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                speed,
                color = Color.White,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                "${stringResource(R.string.ios_dashboard_total)} $total",
                color = AppColors.SubtitleText,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

// endregion

// region Expanded details

@Composable
private fun DetailsContent(state: DashboardUiState, onCopied: (String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    val copiedText = stringResource(R.string.ios_copied_to_clipboard)
    val isConnected = state.status == VpnConnectionStatus.CONNECTED
    val copy: (String) -> Unit = { value ->
        clipboard.setText(AnnotatedString(value))
        onCopied(copiedText)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        if (state.showConduit) {
            DashboardSection(
                title = stringResource(R.string.ios_conduit_progress),
                icon = Icons.Default.Hub,
                tint = AppColors.IranGreenBright
            ) {
                Text(
                    stringResource(R.string.ios_conduit_progress_hint),
                    color = AppColors.SubtitleText,
                    fontSize = 11.sp,
                    lineHeight = 14.sp
                )
                if (state.conduitStatusLine.isNotBlank()) {
                    Text(
                        state.conduitStatusLine,
                        color = AppColors.IranGreenBright,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                state.conduitStatusHistory.take(4).forEach { line ->
                    Text(line, color = AppColors.SubtitleText, fontSize = 11.sp, lineHeight = 14.sp)
                }
            }
        }

        if (isConnected && state.proxyOnlyEnabled) {
            DashboardSection(
                title = stringResource(R.string.ios_proxy_only_status_connected),
                icon = Icons.Default.Warning,
                tint = AppColors.TintOrange
            ) {
                Text(
                    stringResource(R.string.ios_proxy_only_same_device_addresses),
                    color = AppColors.SubtitleText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                state.proxyOnlyAddress?.split(" · ")?.forEach { address ->
                    val parts = address.trim().split(" ", limit = 2)
                    if (parts.size == 2) {
                        CopyableRow(label = parts[0], value = parts[1], onCopy = { copy(parts[1]) })
                    }
                }
                Text(
                    stringResource(R.string.ios_proxy_only_loopback_not_reachable),
                    color = AppColors.SubtitleText,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
                Text(
                    stringResource(R.string.ios_proxy_only_warning_full),
                    color = AppColors.TintOrange,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }

        DashboardSection(
            title = stringResource(R.string.ios_public_ip),
            icon = Icons.Default.Language,
            tint = AppColors.IranGreenBright
        ) {
            val ip = (if (isConnected) state.publicIp else state.originIp)?.takeIf { it.isNotBlank() && it != "—" }
            CopyableRow(
                label = stringResource(R.string.ios_public_ip),
                value = ip ?: "—",
                onCopy = if (ip != null) ({ copy(ip) }) else null,
                testTag = "dashboardPublicIpRow"
            )
            if (isConnected && !state.egressLocation.isNullOrBlank()) {
                DetailRow(stringResource(R.string.ios_region), state.egressLocation)
            }
            if (isConnected && !state.connectedProtocol.isNullOrBlank()) {
                DetailRow(stringResource(R.string.ios_connected_protocol), state.connectedProtocol)
            }
        }

        val quality = state.quality
        if (isConnected && (quality != null || !state.leakSummary.isNullOrBlank())) {
            DashboardSection(
                title = stringResource(R.string.ios_diagnostics_section),
                icon = Icons.Default.Troubleshoot,
                tint = AppColors.IranGreenBright
            ) {
                if (!state.leakSummary.isNullOrBlank()) {
                    DetailSubtitle(stringResource(R.string.ios_leak_test_title))
                    DetailRow(stringResource(R.string.ios_leak_test_status), state.leakSummary)
                }
                if (quality != null) {
                    DetailSubtitle(stringResource(R.string.ios_quality_report_title))
                    if (!state.connectedProtocol.isNullOrBlank()) {
                        DetailRow(stringResource(R.string.ios_connected_protocol), state.connectedProtocol)
                    }
                    if (quality.publicIp.isNotBlank() && quality.publicIp != "—") {
                        CopyableRow(
                            label = stringResource(R.string.ios_public_ip),
                            value = quality.publicIp,
                            onCopy = { copy(quality.publicIp) }
                        )
                    }
                    if (!state.egressLocation.isNullOrBlank()) {
                        DetailRow(stringResource(R.string.ios_region), state.egressLocation)
                    }
                    if (state.pingMs >= 0) {
                        DetailRow(stringResource(R.string.ios_quality_latency), AzadiFormat.ltr("${state.pingMs} ms"))
                    }
                    DetailRow(
                        stringResource(R.string.ios_quality_https204),
                        stringResource(if (quality.https204Ok) R.string.ios_test_pass else R.string.ios_test_fail)
                    )
                    DetailRow(
                        stringResource(R.string.ios_quality_transport),
                        state.protocolSelection + if (state.beastMode) "+beast" else ""
                    )
                }
                if (!state.fallbackStepLabel.isNullOrBlank()) {
                    DetailSubtitle(stringResource(R.string.ios_fallback_title))
                    DetailRow(stringResource(R.string.ios_fallback_current), state.fallbackStepLabel)
                }
            }
        }

        Text(
            stringResource(R.string.ios_traffic_footnote),
            color = AppColors.SubtitleText,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun DashboardSection(
    title: String,
    icon: ImageVector,
    tint: Color,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.045f))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(title, color = Color.White, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
        }
        content()
    }
}

@Composable
private fun DetailSubtitle(text: String) {
    Text(
        text,
        color = Color.White.copy(alpha = 0.85f),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 2.dp)
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            color = AppColors.SubtitleText,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(100.dp)
        )
        Text(value, color = Color.White, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun CopyableRow(label: String, value: String, onCopy: (() -> Unit)?, testTag: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            label,
            color = AppColors.SubtitleText,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(100.dp)
        )
        Text(
            value,
            color = Color.White,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (onCopy != null) {
            Icon(
                Icons.Default.ContentCopy,
                contentDescription = stringResource(R.string.ios_accessibility_copy),
                tint = AppColors.IranGreenBright,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCopy)
                    .padding(6.dp)
            )
        }
    }
}

// endregion

@Composable
fun resolveConnectedLocationLine(
    city: String?,
    countryName: String?,
    clientRegionCode: String?
): String? {
    val cityTrim = city?.trim().orEmpty()
    val countryTrim = countryName?.trim().orEmpty()
    if (cityTrim.isNotEmpty() && countryTrim.isNotEmpty()) return "$cityTrim, $countryTrim"
    if (cityTrim.isNotEmpty()) return cityTrim
    if (countryTrim.isNotEmpty()) return countryTrim
    if (!clientRegionCode.isNullOrBlank()) {
        val region = ALL_REGIONS.find { it.code.equals(clientRegionCode, ignoreCase = true) }
        if (region != null) return stringResource(region.nameResId)
        return clientRegionCode
    }
    return null
}
