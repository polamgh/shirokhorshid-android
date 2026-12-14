package com.psiphon3.ui.azadi

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.icu.text.DisplayContext
import android.icu.text.RelativeDateTimeFormatter
import android.icu.util.ULocale
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psiphon3.R
import com.psiphon3.azadi.AzadiEventLogger
import com.psiphon3.azadi.AzadiSettings
import com.psiphon3.azadi.BypassDomainResolver
import com.psiphon3.azadi.BypassRoutes
import com.psiphon3.azadi.IranBypassListService
import com.psiphon3.azadi.LanProxyRuntimeState
import com.psiphon3.azadi.LanProxyRuntimeStatus
import com.psiphon3.azadi.LanProxyRuntimeStore
import com.psiphon3.azadi.NetworkUtils
import com.psiphon3.azadi.ReconnectMode
import com.psiphon3.azadi.SecureDNSConfiguration
import com.psiphon3.azadi.SecureDNSWarningStore
import com.psiphon3.ui.AzadiFormat
import com.psiphon3.ui.AzadiToastBanner
import com.psiphon3.ui.theme.AppColors
import com.psiphon3.ui.theme.azadiSurface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AzadiSubScreenScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().azadiSurface()) {
        TopAppBar(
            title = { Text(title, color = Color.White, fontWeight = FontWeight.SemiBold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                content = content
            )
        }
    }
}


// region iOS grouped-form building blocks (shared by the network-tool sub-screens)

/** iOS `AppTheme.accent`: the tint of buttons, ticks and copy icons inside the settings stack. */
internal val FormAccent = AppColors.IranGreenBright

/** iOS `.orange` / `.red` footnotes (dark appearance). */
internal val FormWarning = AppColors.Warning
internal val FormDanger = AzadiDestructiveRed

/** Collects the rows of one iOS `Section`; [FormSection] draws the separators between them. */
internal class FormSectionScope {
    internal val rows = mutableListOf<Pair<Any?, @Composable () -> Unit>>()

    fun row(key: Any? = null, content: @Composable () -> Unit) {
        rows += key to content
    }
}

/** One iOS `Form` section: optional header, a grouped card and hairlines between rows. */
@Composable
internal fun FormSection(
    header: String? = null,
    first: Boolean = false,
    content: FormSectionScope.() -> Unit
) {
    val rows = FormSectionScope().apply(content).rows
    if (rows.isEmpty()) return
    when {
        header != null -> AzadiSectionHeader(header)
        first -> Spacer(Modifier.height(4.dp))
        else -> Spacer(Modifier.height(24.dp))
    }
    AzadiSettingsGroup {
        rows.forEachIndexed { index, (rowKey, row) ->
            key(rowKey ?: index) {
                if (index > 0) AzadiDivider()
                row()
            }
        }
    }
}

/** Footnote row (`.font(.footnote)`): secondary by default, orange/red for warnings. */
@Composable
internal fun FormNote(
    text: String,
    color: Color = AppColors.SubtitleText,
    selectable: Boolean = false,
    testTag: String? = null
) {
    val body = @Composable {
        Text(
            text = text,
            color = color,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
    if (selectable) SelectionContainer { body() } else body()
}

internal fun FormSectionScope.note(
    @StringRes text: Int,
    color: Color = AppColors.SubtitleText,
    testTag: String? = null
) = row { FormNote(stringResource(text), color, testTag = testTag) }

internal fun FormSectionScope.note(
    text: String,
    color: Color = AppColors.SubtitleText,
    selectable: Boolean = false
) = row { FormNote(text, color, selectable) }

/** `HStack { Text(label); Spacer(); Text(value) }`. */
@Composable
internal fun FormValueRow(
    label: String,
    value: String,
    valueColor: Color = AppColors.SubtitleText,
    monospace: Boolean = false,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 16.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 16.sp,
            lineHeight = 21.sp,
            fontFamily = if (monospace) FontFamily.Monospace else null,
            textAlign = TextAlign.End,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

internal fun FormSectionScope.value(
    @StringRes label: Int,
    value: String,
    valueColor: Color = AppColors.SubtitleText,
    monospace: Boolean = false,
    testTag: String? = null
) = row { FormValueRow(stringResource(label), value, valueColor, monospace, testTag) }

internal fun FormSectionScope.toggle(
    @StringRes label: Int,
    checked: Boolean,
    testTag: String? = null,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) = row {
    AzadiToggleRow(
        label = stringResource(label),
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = if (enabled) Modifier else Modifier.alpha(0.5f),
        testTag = testTag,
        enabled = enabled
    )
}

/** A `Button` inside a form row: accent text, optional glyph, trailing spinner while busy. */
@Composable
internal fun FormButtonRow(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    loading: Boolean = false,
    color: Color = FormAccent,
    centered: Boolean = false,
    bold: Boolean = false,
    icon: ImageVector? = null,
    testTag: String? = null
) {
    val tint = if (enabled) color else AppColors.SubtitleText.copy(alpha = 0.5f)
    Row(
        modifier = Modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = tint,
            fontSize = 16.sp,
            lineHeight = 21.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            modifier = if (centered) Modifier else Modifier.weight(1f)
        )
        if (loading) {
            Spacer(Modifier.width(8.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = AppColors.SubtitleText
            )
        }
    }
}

internal fun FormSectionScope.button(
    @StringRes text: Int,
    enabled: Boolean = true,
    loading: Boolean = false,
    color: Color = FormAccent,
    centered: Boolean = false,
    bold: Boolean = false,
    icon: ImageVector? = null,
    testTag: String? = null,
    onClick: () -> Unit
) = row { FormButtonRow(stringResource(text), onClick, enabled, loading, color, centered, bold, icon, testTag) }

/** iOS `TextEditor`: borderless multi-line monospaced field for IP / domain lists. */
@Composable
internal fun FormEditor(
    value: String,
    onValueChange: (String) -> Unit,
    minHeight: Dp,
    testTag: String? = null
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = TextStyle(
            color = Color.White,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            fontFamily = FontFamily.Monospace,
            textDirection = TextDirection.Ltr
        ),
        cursorBrush = SolidColor(FormAccent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrect = false,
            keyboardType = KeyboardType.Ascii
        ),
        modifier = Modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minHeight)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) { inner() }
        }
    )
}

internal fun FormSectionScope.editor(
    value: String,
    minHeight: Dp,
    testTag: String? = null,
    onValueChange: (String) -> Unit
) = row(key = testTag) { FormEditor(value, onValueChange, minHeight, testTag) }

/** iOS inline `TextField` / `SecureField`: borderless, placeholder only. */
@Composable
internal fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    testTag: String? = null
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = AppColors.SubtitleText.copy(alpha = 0.6f), fontSize = 16.sp) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrect = false,
            keyboardType = if (password) KeyboardType.Password else keyboardType
        ),
        textStyle = TextStyle(fontSize = 16.sp, color = Color.White),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = FormAccent
        ),
        modifier = Modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .fillMaxWidth()
    )
}

internal fun FormSectionScope.textField(
    value: String,
    @StringRes placeholder: Int,
    key: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    testTag: String? = null,
    onValueChange: (String) -> Unit
) = row(key = key) {
    FormTextField(value, onValueChange, stringResource(placeholder), keyboardType, password, testTag)
}

/** iOS port row: label on the leading side, a 110pt trailing-aligned number field. */
@Composable
private fun FormPortRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String
) {
    // "Trailing" inside a left-to-right number field: right in LTR layouts, left in RTL ones.
    val align = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.Left else TextAlign.Right
    val style = TextStyle(color = Color.White, fontSize = 16.sp, textAlign = align, textDirection = TextDirection.Ltr)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 16.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(it.filter(Char::isDigit).take(5)) },
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(FormAccent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(110.dp).testTag(testTag),
            decorationBox = { inner ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = style.copy(color = AppColors.SubtitleText.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    inner()
                }
            }
        )
    }
}

/** iOS private `addressRow`: title, selectable value and a borderless copy button. */
@Composable
private fun FormAddressRow(
    title: String,
    value: String,
    enabled: Boolean,
    onCopy: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(start = 16.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = Color.White, fontSize = 16.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        SelectionContainer {
            Text(AzadiFormat.ltr(value), color = AppColors.SubtitleText, fontSize = 15.sp, maxLines = 1)
        }
        IconButton(onClick = { onCopy(value) }, enabled = enabled, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = Icons.Outlined.ContentCopy,
                contentDescription = stringResource(R.string.ios_copy) + " " + title,
                tint = if (enabled) FormAccent else AppColors.SubtitleText.copy(alpha = 0.4f),
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

private fun FormSectionScope.address(
    @StringRes title: Int,
    value: String,
    enabled: Boolean,
    onCopy: (String) -> Unit
) = row { FormAddressRow(stringResource(title), value, enabled, onCopy) }

/** iOS `DisclosureGroup` with a footnote body. */
@Composable
private fun FormDisclosure(title: String, body: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = Color.White, fontSize = 16.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = FormAccent,
                modifier = Modifier.size(20.dp)
            )
        }
        AnimatedVisibility(visible = expanded) {
            Text(
                text = body,
                color = AppColors.SubtitleText,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
            )
        }
    }
}

/** State for the iOS `AppToastBanner` overlay (bottom capsule that hides itself). */
@Stable
internal class FormToastState {
    var message by mutableStateOf("")
        private set
    var visible by mutableStateOf(false)
        internal set
    var token by mutableIntStateOf(0)
        private set

    fun show(text: String) {
        message = text
        visible = true
        token++
    }
}

/** Wraps a sub-screen and floats the toast capsule 28dp above its bottom edge, like iOS. */
@Composable
internal fun FormToastHost(
    state: FormToastState,
    durationMs: Long = 1800L,
    content: @Composable () -> Unit
) {
    LaunchedEffect(state.token) {
        if (state.visible) {
            delay(durationMs)
            state.visible = false
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        content()
        AnimatedVisibility(
            visible = state.visible,
            enter = slideInVertically(animationSpec = spring()) { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp)
        ) {
            AzadiToastBanner(
                text = state.message,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

/** The locale the app is currently shown in (it can differ from the device locale). */
@Composable
internal fun currentAppLocale(): Locale {
    val locales = LocalContext.current.resources.configuration.locales
    return if (locales.isEmpty) Locale.getDefault() else locales[0]
}

/** iOS `NumberFormatter(.decimal)` in the app locale (Persian digits in Persian). */
internal fun formatDecimal(value: Long, locale: Locale): String =
    NumberFormat.getIntegerInstance(locale).format(value)

/** iOS `DateFormatter` with short date and short time in the app locale. */
internal fun formatShortDateTime(timeMs: Long, locale: Locale): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale).format(Date(timeMs))

/** iOS `RelativeDateTimeFormatter` with `.short` units, e.g. "2 hr. ago". */
internal fun formatRelativeShort(timeMs: Long, nowMs: Long, locale: Locale): String {
    val seconds = ((nowMs - timeMs) / 1000L).coerceAtLeast(0L)
    val (quantity, unit) = when {
        seconds < 60L -> seconds to RelativeDateTimeFormatter.RelativeUnit.SECONDS
        seconds < 3_600L -> seconds / 60L to RelativeDateTimeFormatter.RelativeUnit.MINUTES
        seconds < 86_400L -> seconds / 3_600L to RelativeDateTimeFormatter.RelativeUnit.HOURS
        seconds < 7L * 86_400L -> seconds / 86_400L to RelativeDateTimeFormatter.RelativeUnit.DAYS
        seconds < 30L * 86_400L -> seconds / (7L * 86_400L) to RelativeDateTimeFormatter.RelativeUnit.WEEKS
        seconds < 365L * 86_400L -> seconds / (30L * 86_400L) to RelativeDateTimeFormatter.RelativeUnit.MONTHS
        else -> seconds / (365L * 86_400L) to RelativeDateTimeFormatter.RelativeUnit.YEARS
    }
    return try {
        RelativeDateTimeFormatter.getInstance(
            ULocale.forLocale(locale),
            null,
            RelativeDateTimeFormatter.Style.SHORT,
            DisplayContext.CAPITALIZATION_NONE
        ).format(quantity.toDouble(), RelativeDateTimeFormatter.Direction.LAST, unit)
    } catch (_: Exception) {
        formatShortDateTime(timeMs, locale)
    }
}

/** Copies [value] and shows the iOS "Copied to clipboard" capsule instead of a system toast. */
private fun copyWithBanner(context: Context, toast: FormToastState, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
    toast.show(context.getString(R.string.ios_copied_to_clipboard))
}

// endregion

// region LAN proxy runtime (shared by Proxy Only and Share Proxy)

private data class SocksProbeResult(
    val handshakeOk: Boolean,
    val speaksSocks5: Boolean,
    val logDetail: String,
    val userMessage: String
)

/** Minimal RFC 1928 greeting (no CONNECT), the same probe as iOS `ProxyOnlySocksSelfTest`. */
private fun probeSocks5(host: String, port: Int, timeoutMs: Int): SocksProbeResult {
    if (port !in 1..65535) {
        return SocksProbeResult(false, false, "host=$host port=$port status=invalid_port", "Invalid port")
    }
    return try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            socket.soTimeout = timeoutMs
            socket.getOutputStream().apply {
                write(byteArrayOf(0x05, 0x01, 0x00))
                flush()
            }
            val reply = ByteArray(2)
            var read = 0
            val input = socket.getInputStream()
            while (read < reply.size) {
                val n = input.read(reply, read, reply.size - read)
                if (n < 0) break
                read += n
            }
            val ok = read == 2 && reply[0] == 0x05.toByte() && reply[1] == 0x00.toByte()
            val replyText = reply.take(read).joinToString(",") { (it.toInt() and 0xFF).toString() }
            SocksProbeResult(
                handshakeOk = ok,
                speaksSocks5 = read >= 1 && reply[0] == 0x05.toByte(),
                logDetail = "host=$host port=$port status=${if (ok) "handshake_ok" else "bad_reply"} reply=$replyText",
                userMessage = if (ok) "SOCKS5 handshake OK" else "SOCKS5 handshake failed (bad reply)"
            )
        }
    } catch (e: Exception) {
        val reason = e.message ?: e.javaClass.simpleName
        SocksProbeResult(false, false, "host=$host port=$port status=failed error=$reason", "Connection failed: $reason")
    }
}

private class LanRuntime(
    val wifiIp: String?,
    /** null = not checked (feature off / VPN down / no Wi-Fi), otherwise whether the SOCKS listener answers. */
    val listening: Boolean?,
    val store: LanProxyRuntimeState
)

/**
 * iOS re-reads the extension's runtime status every 1.5 s. On Android the tunnel runs in its own
 * process, so [LanProxyRuntimeStore] is never updated in the UI process; the listener is therefore
 * also checked directly with a SOCKS5 greeting on the Wi-Fi address.
 */
@Composable
private fun rememberLanRuntime(shouldProbe: Boolean, socksPort: Int): LanRuntime {
    val context = LocalContext.current
    val store by LanProxyRuntimeStore.state.collectAsState()
    var wifiIp by remember { mutableStateOf(NetworkUtils.wifiIpv4Address(context)) }
    var listening by remember { mutableStateOf<Boolean?>(null) }
    val probePort = if (store.socksPort > 0) store.socksPort else socksPort

    LaunchedEffect(shouldProbe, probePort) {
        while (true) {
            val ip = withContext(Dispatchers.IO) { NetworkUtils.wifiIpv4Address(context) }
            wifiIp = ip
            listening = if (shouldProbe && ip != null) {
                withContext(Dispatchers.IO) { probeSocks5(ip, probePort, 700).speaksSocks5 }
            } else {
                null
            }
            delay(1500)
        }
    }
    return LanRuntime(wifiIp, listening, store)
}

/** Host other apps should use: the bound host unless it is loopback / wildcard, else the Wi-Fi IP. */
private fun LanRuntime.reachableHost(): String? {
    val bound = store.boundHost
    return if (bound.isNotBlank() && bound != "127.0.0.1" && bound != "0.0.0.0") bound else wifiIp
}

private fun LanRuntime.isRunning(): Boolean =
    store.status == LanProxyRuntimeStatus.RUNNING || listening == true

// endregion

/**
 * Android-only sub-screen (iOS edits the upstream proxy inline on the root settings page);
 * styled as the same grouped form as the other network-tool screens.
 */
@Composable
fun UpstreamProxyScreen(
    settings: AzadiSettings,
    onUpdate: (AzadiSettings, ReconnectMode) -> Unit,
    onBack: () -> Unit
) {
    var host by remember(settings.upstreamProxyHost) { mutableStateOf(settings.upstreamProxyHost) }
    var port by remember(settings.upstreamProxyPort) { mutableStateOf(settings.upstreamProxyPort.toString()) }
    var user by remember(settings.upstreamProxyUsername) { mutableStateOf(settings.upstreamProxyUsername) }
    var pass by remember(settings.upstreamProxyPassword) { mutableStateOf(settings.upstreamProxyPassword) }

    AzadiSubScreenScaffold(title = stringResource(R.string.ios_settings_proxy), onBack = onBack) {
        FormSection(first = true) {
            toggle(
                label = R.string.ios_settings_proxy_system,
                checked = settings.upstreamProxyUseSystem,
                onCheckedChange = {
                    onUpdate(settings.copy(upstreamProxyUseSystem = it, upstreamProxyEnabled = true), ReconnectMode.SOFT)
                }
            )
        }
        if (!settings.upstreamProxyUseSystem) {
            FormSection(header = stringResource(R.string.azadi_upstream_custom)) {
                textField(
                    value = host,
                    placeholder = R.string.ios_settings_proxy_host,
                    key = "host",
                    keyboardType = KeyboardType.Uri
                ) { host = it }
                textField(
                    value = port,
                    placeholder = R.string.ios_settings_proxy_port,
                    key = "port",
                    keyboardType = KeyboardType.Number
                ) { port = it.filter(Char::isDigit).take(5) }
                textField(
                    value = user,
                    placeholder = R.string.ios_settings_proxy_username,
                    key = "user"
                ) { user = it }
                textField(
                    value = pass,
                    placeholder = R.string.ios_settings_proxy_password,
                    key = "pass",
                    password = true
                ) { pass = it }
            }
            FormSection {
                button(text = R.string.azadi_save_proxy, centered = true, bold = true) {
                    onUpdate(
                        settings.copy(
                            upstreamProxyEnabled = true,
                            upstreamProxyHost = host,
                            upstreamProxyPort = port.toIntOrNull() ?: 8080,
                            upstreamProxyUsername = user,
                            upstreamProxyPassword = pass
                        ),
                        ReconnectMode.SOFT
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** iOS `BypassIranView`. */
@Composable
fun BypassIranScreen(
    settings: AzadiSettings,
    vpnConnected: Boolean,
    onUpdate: (AzadiSettings, ReconnectMode) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = remember { FormToastState() }
    val locale = currentAppLocale()
    val latestSettings by rememberUpdatedState(settings)

    var customRoutes by remember(settings.bypassCustomRoutes) { mutableStateOf(settings.bypassCustomRoutes) }
    var domains by remember(settings.bypassDomains) { mutableStateOf(settings.bypassDomains) }
    // null until the list has been read off the main thread.
    var listCount by remember { mutableStateOf<Int?>(null) }
    var lastUpdatedAt by remember { mutableLongStateOf(0L) }
    var isUpdating by remember { mutableStateOf(false) }
    var isResolving by remember { mutableStateOf(false) }
    var isApplying by remember { mutableStateOf(false) }

    suspend fun refreshStatus() {
        val (count, updatedAt) = withContext(Dispatchers.IO) {
            IranBypassListService.listCount(context) to IranBypassListService.lastUpdatedAt(context)
        }
        listCount = count
        lastUpdatedAt = updatedAt
    }

    suspend fun updateList(force: Boolean, silent: Boolean) {
        if (isUpdating) return
        isUpdating = true
        val before = lastUpdatedAt
        try {
            withContext(Dispatchers.IO) { IranBypassListService.refresh(context, force) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        } finally {
            isUpdating = false
        }
        refreshStatus()
        if (silent) return
        // The service only moves the timestamp forward when a remote source answered.
        toast.show(
            context.getString(
                if (lastUpdatedAt > before) R.string.ios_bypass_list_updated_toast
                else R.string.ios_bypass_list_failed_toast
            )
        )
    }

    LaunchedEffect(Unit) {
        refreshStatus()
        // Pull a fresh list on first open (throttled by the service) so count and date populate.
        updateList(force = false, silent = true)
    }

    val never = stringResource(R.string.ios_bypass_never)
    val updatedText = if (lastUpdatedAt > 0L) formatShortDateTime(lastUpdatedAt, locale) else never
    // No downloaded update yet: the service is serving the list bundled with the app.
    val usingBundledList = listCount != null && lastUpdatedAt == 0L

    FormToastHost(toast) {
        AzadiSubScreenScaffold(title = stringResource(R.string.ios_bypass_nav_title), onBack = onBack) {
            FormSection(first = true) {
                toggle(
                    label = R.string.ios_bypass_enable_title,
                    checked = settings.bypassIranIPsEnabled,
                    testTag = "bypassIranToggle"
                ) { enabled ->
                    // HARD reconnect is required so Android VpnService.Builder re-establishes excludeRoutes.
                    onUpdate(settings.copy(bypassIranIPsEnabled = enabled), ReconnectMode.HARD)
                    if (enabled) scope.launch { updateList(force = false, silent = true) }
                }
                note(R.string.ios_bypass_enable_description)
                if (settings.bypassIranIPsEnabled) {
                    note(R.string.ios_bypass_best_effort_warning, color = FormWarning)
                }
            }

            FormSection(header = stringResource(R.string.ios_bypass_status_section)) {
                value(R.string.ios_bypass_list_count, listCount?.toString() ?: "…", testTag = "bypassListCount")
                value(R.string.ios_bypass_list_updated, updatedText)
                if (settings.bypassIranIPsEnabled && listCount == 0) {
                    note(R.string.ios_bypass_no_list_warning, color = FormWarning, testTag = "bypassNoListWarning")
                } else if (usingBundledList) {
                    note(R.string.ios_bypass_list_source_bundled)
                }
                button(
                    text = if (isUpdating) R.string.ios_bypass_updating else R.string.ios_bypass_update_list_now,
                    enabled = !isUpdating,
                    loading = isUpdating,
                    testTag = "updateBypassListButton"
                ) {
                    scope.launch { updateList(force = true, silent = false) }
                }
            }

            FormSection(header = stringResource(R.string.ios_bypass_custom_section)) {
                editor(value = customRoutes, minHeight = 90.dp, testTag = "bypassCustomEditor") { customRoutes = it }
                note(R.string.ios_bypass_custom_hint)
            }

            FormSection(header = stringResource(R.string.ios_bypass_domain_section)) {
                editor(value = domains, minHeight = 70.dp, testTag = "bypassDomainEditor") { domains = it }
                note(R.string.ios_bypass_domain_hint)
                button(
                    text = if (isResolving) R.string.ios_bypass_resolving else R.string.ios_bypass_resolve_now,
                    enabled = !isResolving,
                    loading = isResolving,
                    testTag = "resolveDomainsButton"
                ) {
                    scope.launch {
                        if (isResolving) return@launch
                        val text = domains
                        // Persist the edited domains first so the resolver and the tunnel read the latest text.
                        onUpdate(latestSettings.copy(bypassDomains = text), ReconnectMode.NONE)
                        isResolving = true
                        try {
                            withContext(Dispatchers.IO) { BypassDomainResolver.resolveAndCache(context, text) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                        } finally {
                            isResolving = false
                        }
                        toast.show(context.getString(R.string.ios_bypass_saved_toast))
                    }
                }
                note(R.string.ios_bypass_domain_warning, color = FormWarning)
            }

            FormSection {
                button(
                    text = R.string.ios_bypass_save_apply,
                    enabled = !isApplying,
                    testTag = "bypassSaveButton"
                ) {
                    scope.launch {
                        if (isApplying) return@launch
                        isApplying = true
                        try {
                            val routesText = customRoutes
                            val domainText = domains
                            onUpdate(
                                latestSettings.copy(bypassCustomRoutes = routesText, bypassDomains = domainText),
                                ReconnectMode.NONE
                            )
                            toast.show(context.getString(R.string.ios_bypass_saved_toast))
                            if (BypassRoutes.tokenize(domainText).isNotEmpty()) {
                                try {
                                    withContext(Dispatchers.IO) { BypassDomainResolver.resolveAndCache(context, domainText) }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                }
                            }
                            // Reconnects only when the tunnel is running, so the new routes are installed.
                            onUpdate(
                                latestSettings.copy(bypassCustomRoutes = routesText, bypassDomains = domainText),
                                ReconnectMode.HARD
                            )
                        } finally {
                            isApplying = false
                        }
                    }
                }
            }

            FormSection(header = stringResource(R.string.ios_bypass_strict_section)) {
                toggle(
                    label = R.string.ios_bypass_strict_toggle,
                    checked = settings.bypassStrictModeEnabled,
                    testTag = "bypassStrictToggle"
                ) { onUpdate(settings.copy(bypassStrictModeEnabled = it), ReconnectMode.HARD) }
                note(R.string.ios_bypass_strict_description, color = FormWarning)
            }

            FormSection {
                note(R.string.ios_bypass_effective_note)
                note(R.string.ios_bypass_reconnect_note)
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

private val SecureDnsModes = listOf("off", "doh", "dot")
private val SecureDnsProviders = listOf("cloudflare", "google", "quad9", "adguard", "custom")

/** iOS `SecureDNSSettingsView`. */
@Composable
fun SecureDnsScreen(
    settings: AzadiSettings,
    vpnConnected: Boolean,
    onUpdate: (AzadiSettings, ReconnectMode) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = remember { FormToastState() }
    var testRunning by remember { mutableStateOf(false) }
    var testSummary by remember { mutableStateOf("") }
    var secureDnsWarning by remember { mutableStateOf(SecureDNSWarningStore.get(context)) }
    var customDoH by remember { mutableStateOf(settings.customDoHURL) }
    var customDoT by remember { mutableStateOf(settings.customDoTHost) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1500)
            secureDnsWarning = SecureDNSWarningStore.get(context)
        }
    }

    // iOS `persist`: every change also clears the stored warning.
    fun persist(updated: AzadiSettings, reconnect: ReconnectMode) {
        SecureDNSWarningStore.set(context, null)
        secureDnsWarning = null
        onUpdate(updated, reconnect)
    }

    val active = SecureDNSConfiguration.isActive(settings)
    val selectionSummary = if (active) {
        "${secureDnsModeTitle(settings.secureDNSMode)} · ${secureDnsProviderLabel(settings.secureDNSProvider)}"
    } else {
        secureDnsModeTitle("off")
    }

    FormToastHost(toast) {
        AzadiSubScreenScaffold(title = stringResource(R.string.ios_secure_dns_nav_title), onBack = onBack) {
            FormSection(first = true) {
                note(R.string.ios_secure_dns_default_off_note)
                note(R.string.ios_secure_dns_proxy_only_note)
                if (vpnConnected) note(R.string.ios_secure_dns_reconnect_note)
            }

            FormSection(header = stringResource(R.string.ios_secure_dns_mode_section)) {
                value(R.string.ios_secure_dns_active_selection, selectionSummary, valueColor = FormAccent)
                SecureDnsModes.forEachIndexed { index, mode ->
                    row(key = "mode-$mode") {
                        val selected = settings.secureDNSMode == mode
                        SecureDnsOptionRow(
                            title = secureDnsModeTitle(mode),
                            detail = secureDnsModeDetail(mode),
                            selected = selected,
                            badgeSize = 40.dp,
                            verticalPadding = 10.dp,
                            testTag = if (index == 0) "secureDnsModePicker" else null,
                            onClick = {
                                if (!selected) persist(settings.copy(secureDNSMode = mode), ReconnectMode.HARD)
                            }
                        ) { tint ->
                            Icon(
                                imageVector = if (mode == "off") Icons.Default.PowerSettingsNew else Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (active) {
                FormSection(header = stringResource(R.string.ios_secure_dns_provider_section)) {
                    SecureDnsProviders.forEachIndexed { index, provider ->
                        row(key = "provider-$provider") {
                            val selected = settings.secureDNSProvider == provider
                            SecureDnsOptionRow(
                                title = secureDnsProviderLabel(provider),
                                detail = null,
                                selected = selected,
                                badgeSize = 34.dp,
                                verticalPadding = 8.dp,
                                testTag = if (index == 0) "secureDnsProviderPicker" else null,
                                onClick = {
                                    if (!selected) persist(settings.copy(secureDNSProvider = provider), ReconnectMode.HARD)
                                }
                            ) { tint -> SecureDnsProviderGlyph(provider, tint) }
                        }
                    }
                }

                if (settings.secureDNSProvider == "custom") {
                    FormSection {
                        if (settings.secureDNSMode == "dot") {
                            // Android-only: DoT with a custom resolver host.
                            textField(
                                value = customDoT,
                                placeholder = R.string.ios_secure_dns_custom_do_t_host,
                                key = "customDoT",
                                keyboardType = KeyboardType.Uri
                            ) {
                                customDoT = it
                                persist(settings.copy(customDoTHost = it), ReconnectMode.NONE)
                            }
                        } else {
                            textField(
                                value = customDoH,
                                placeholder = R.string.ios_secure_dns_custom_do_hurl,
                                key = "customDoH",
                                keyboardType = KeyboardType.Uri
                            ) {
                                customDoH = it
                                persist(settings.copy(customDoHURL = it), ReconnectMode.NONE)
                            }
                        }
                    }
                }

                FormSection {
                    note(R.string.ios_secure_dns_test_hint)
                    button(
                        text = if (testRunning) R.string.ios_secure_dns_test_running else R.string.ios_secure_dns_test_button,
                        enabled = !testRunning,
                        icon = Icons.Outlined.GppGood,
                        testTag = "secureDnsTestButton"
                    ) {
                        if (!vpnConnected) {
                            val message = context.getString(R.string.ios_secure_dns_test_connect_first)
                            testSummary = message
                            toast.show(message)
                            return@button
                        }
                        scope.launch {
                            testRunning = true
                            try {
                                AzadiEventLogger.logSync("SECURE_DNS_TEST_STARTED")
                                val resolver = SecureDNSConfiguration.dnsServerAddress(settings) ?: "none"
                                val startedAt = SystemClock.elapsedRealtime()
                                // Real lookup of example.com through the tunnel's resolver.
                                val lookup = scope.async(Dispatchers.IO) {
                                    runCatching {
                                        InetAddress.getAllByName("example.com").mapNotNull { it.hostAddress }
                                    }
                                }
                                val result = withTimeoutOrNull(8_000L) { lookup.await() }
                                val elapsed = SystemClock.elapsedRealtime() - startedAt
                                val addresses = result?.getOrNull().orEmpty()
                                if (addresses.isNotEmpty()) {
                                    AzadiEventLogger.logSync("SECURE_DNS_TEST_OK", resolver)
                                    if (settings.secureDNSMode == "doh") {
                                        AzadiEventLogger.logSync("SECURE_DNS_DOH_QUERY_OK")
                                    } else if (settings.secureDNSMode == "dot") {
                                        AzadiEventLogger.logSync("SECURE_DNS_DOT_QUERY_OK")
                                    }
                                    testSummary = AzadiFormat.ltr(
                                        "ok: example.com → ${addresses.first()} · DNS $resolver · $elapsed ms"
                                    )
                                    toast.show(context.getString(R.string.ios_secure_dns_test_ok))
                                } else {
                                    val reason = when {
                                        result == null -> "timeout"
                                        else -> result.exceptionOrNull()?.message
                                    }
                                    AzadiEventLogger.logSync("SECURE_DNS_TEST_FAILED", reason)
                                    val failed = context.getString(R.string.ios_secure_dns_test_failed)
                                    testSummary = if (reason.isNullOrBlank()) failed else "$failed ($reason)"
                                    toast.show(failed)
                                }
                            } finally {
                                testRunning = false
                            }
                            secureDnsWarning = SecureDNSWarningStore.get(context)
                        }
                    }
                    if (testSummary.isNotEmpty()) note(testSummary, selectable = true)
                }
            }

            val warning = secureDnsWarning
            if (!warning.isNullOrEmpty()) {
                FormSection(header = stringResource(R.string.ios_secure_dns_warning_section)) {
                    if (warning == "blocked") {
                        note(R.string.ios_secure_dns_blocked_warning, color = FormWarning)
                    } else {
                        note(warning, color = FormWarning)
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** iOS `modeOptionRow` / `providerOptionRow`: round badge, title (+ detail) and a trailing tick. */
@Composable
private fun SecureDnsOptionRow(
    title: String,
    detail: String?,
    selected: Boolean,
    badgeSize: Dp,
    verticalPadding: Dp,
    testTag: String?,
    onClick: () -> Unit,
    glyph: @Composable (tint: Color) -> Unit
) {
    Row(
        modifier = Modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(badgeSize)
                .clip(CircleShape)
                .background(if (selected) FormAccent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            glyph(if (selected) FormAccent else AppColors.SubtitleText)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = if (selected || detail != null) FontWeight.SemiBold else FontWeight.Normal
            )
            if (detail != null) {
                Spacer(Modifier.height(3.dp))
                Text(detail, color = AppColors.SubtitleText, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = if (selected) Icons.Default.CheckCircle else Icons.Outlined.Circle,
            contentDescription = null,
            tint = if (selected) FormAccent else Color.White.copy(alpha = 0.25f),
            modifier = Modifier.size(24.dp)
        )
    }
}

/** Material stand-ins for `cloud.fill`, `globe`, `9.circle.fill`, `shield.lefthalf.filled`, `slider.horizontal.3`. */
@Composable
private fun SecureDnsProviderGlyph(provider: String, tint: Color) {
    if (provider == "quad9") {
        Box(
            modifier = Modifier.size(16.dp).clip(CircleShape).background(tint),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "9",
                color = AppColors.SurfaceBottom,
                fontSize = 11.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }
    val icon = when (provider) {
        "cloudflare" -> Icons.Default.Cloud
        "google" -> Icons.Default.Language
        "adguard" -> Icons.Default.Security
        else -> Icons.Default.Tune
    }
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
}

@Composable
private fun secureDnsModeTitle(mode: String): String = when (mode) {
    "off" -> stringResource(R.string.ios_secure_dns_mode_off)
    "doh" -> stringResource(R.string.ios_secure_dns_mode_doh)
    "dot" -> stringResource(R.string.ios_secure_dns_mode_dot)
    else -> mode
}

@Composable
private fun secureDnsModeDetail(mode: String): String = when (mode) {
    "off" -> stringResource(R.string.ios_secure_dns_mode_off_detail)
    "dot" -> stringResource(R.string.ios_secure_dns_mode_dot_detail)
    else -> stringResource(R.string.ios_secure_dns_mode_doh_detail)
}

@Composable
private fun secureDnsProviderLabel(provider: String): String = when (provider) {
    "cloudflare" -> stringResource(R.string.ios_secure_dns_provider_cloudflare)
    "google" -> stringResource(R.string.ios_secure_dns_provider_google)
    "quad9" -> stringResource(R.string.ios_secure_dns_provider_quad9)
    "adguard" -> stringResource(R.string.ios_secure_dns_provider_adguard)
    "custom" -> stringResource(R.string.ios_secure_dns_provider_custom)
    else -> provider.replaceFirstChar { it.uppercase() }
}

/** iOS `ProxyOnlySettingsView`. */
@Composable
fun ProxyOnlyScreen(
    settings: AzadiSettings,
    vpnConnected: Boolean,
    onUpdate: (AzadiSettings, ReconnectMode) -> Unit,
    onBack: () -> Unit,
    /** Opens the Share Proxy page; when null it is pushed on top of this screen, like the iOS NavigationLink. */
    onOpenShareProxy: (() -> Unit)? = null
) {
    var showShareProxy by rememberSaveable { mutableStateOf(false) }
    if (showShareProxy) {
        BackHandler { showShareProxy = false }
        ShareProxyScreen(
            settings = settings,
            vpnConnected = vpnConnected,
            onUpdate = onUpdate,
            onBack = { showShareProxy = false }
        )
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = remember { FormToastState() }
    var selfTestRunning by remember { mutableStateOf(false) }
    var selfTestSummary by remember { mutableStateOf("") }

    val proxyExposed = settings.proxyOnlyModeEnabled || settings.shareProxyOnLocalNetworkEnabled
    val runtime = rememberLanRuntime(
        shouldProbe = proxyExposed && vpnConnected,
        socksPort = settings.lanSocksProxyPort
    )
    val sameDeviceHost = runtime.reachableHost()
    val wifiAvailable = runtime.wifiIp != null
    val httpPort = if (runtime.store.httpPort > 0) runtime.store.httpPort else settings.lanHttpProxyPort
    val socksPort = if (runtime.store.socksPort > 0) runtime.store.socksPort else settings.lanSocksProxyPort
    val isProxyLive = settings.proxyOnlyModeEnabled && vpnConnected && runtime.isRunning() &&
        sameDeviceHost != null && wifiAvailable
    val addressCardsEnabled = isProxyLive && wifiAvailable
    val copy: (String) -> Unit = { value -> copyWithBanner(context, toast, "proxy", value) }

    FormToastHost(toast) {
        AzadiSubScreenScaffold(title = stringResource(R.string.ios_proxy_only_nav_title), onBack = onBack) {
            FormSection(first = true) {
                toggle(
                    label = R.string.ios_proxy_only_enable_title,
                    checked = settings.proxyOnlyModeEnabled,
                    testTag = "proxyOnlyToggle"
                ) { enabled ->
                    AzadiEventLogger.logSync(if (enabled) "PROXY_ONLY_MODE_ENABLED" else "PROXY_ONLY_MODE_DISABLED")
                    if (enabled) AzadiEventLogger.logSync("PROXY_ONLY_WARNING_NOT_FULL_VPN")
                    // Same full reconnect as iOS and as the toggle on the root settings page.
                    onUpdate(settings.copy(proxyOnlyModeEnabled = enabled), ReconnectMode.HARD)
                }
                note(R.string.ios_proxy_only_enable_description)
                note(R.string.ios_proxy_only_warning_short, color = FormWarning)
                if (vpnConnected) note(R.string.ios_proxy_only_reconnect_hint)
            }

            FormSection(header = stringResource(R.string.ios_proxy_only_mode_section)) {
                value(
                    label = R.string.ios_status,
                    value = context.getString(
                        if (settings.proxyOnlyModeEnabled) R.string.ios_proxy_only_mode_proxy_only
                        else R.string.ios_proxy_only_mode_full_vpn
                    ),
                    valueColor = if (settings.proxyOnlyModeEnabled) FormWarning else Color.White,
                    testTag = "proxyOnlyModeLabel"
                )
            }

            FormSection(header = stringResource(R.string.ios_proxy_only_same_device_addresses)) {
                if (settings.proxyOnlyModeEnabled && !wifiAvailable) {
                    note(R.string.ios_proxy_only_not_available_on_cellular, color = FormWarning)
                }
                note(R.string.ios_proxy_only_loopback_not_reachable, color = FormWarning)
                if (sameDeviceHost != null && wifiAvailable) {
                    address(R.string.ios_share_proxy_http_address_title, "$sameDeviceHost:$httpPort", addressCardsEnabled, copy)
                    address(R.string.ios_share_proxy_socks_address_title, "$sameDeviceHost:$socksPort", addressCardsEnabled, copy)
                } else if (settings.proxyOnlyModeEnabled) {
                    address(R.string.ios_share_proxy_http_address_title, "—", false, copy)
                    address(R.string.ios_share_proxy_socks_address_title, "—", false, copy)
                    note(R.string.ios_proxy_only_no_wifi_same_device, color = FormDanger)
                } else {
                    note(R.string.ios_proxy_only_no_wifi_same_device, color = FormDanger)
                }
            }

            if (settings.shareProxyOnLocalNetworkEnabled) {
                FormSection(header = stringResource(R.string.ios_proxy_only_lan_addresses)) {
                    if (sameDeviceHost != null) {
                        note(R.string.ios_share_proxy_enable_description)
                        address(R.string.ios_share_proxy_http_address_title, "$sameDeviceHost:$httpPort", isProxyLive, copy)
                        address(R.string.ios_share_proxy_socks_address_title, "$sameDeviceHost:$socksPort", isProxyLive, copy)
                    } else {
                        note(R.string.ios_share_proxy_no_wifi_hint)
                    }
                }
            }

            FormSection(header = stringResource(R.string.ios_proxy_only_socks_self_test_title)) {
                button(
                    text = if (selfTestRunning) R.string.ios_proxy_only_socks_self_test_running
                    else R.string.ios_proxy_only_socks_self_test_button,
                    enabled = !selfTestRunning && vpnConnected && wifiAvailable,
                    testTag = "proxyOnlySocksSelfTestButton"
                ) {
                    scope.launch {
                        if (selfTestRunning) return@launch
                        selfTestRunning = true
                        try {
                            val host = sameDeviceHost
                            if (host == null) {
                                val message = context.getString(R.string.ios_proxy_only_socks_self_test_no_wifi)
                                selfTestSummary = message
                                toast.show(message)
                                return@launch
                            }
                            val port = socksPort
                            val wifiResult = withContext(Dispatchers.IO) { probeSocks5(host, port, 6_000) }
                            AzadiEventLogger.logSync("PROXY_ONLY_SOCKS_SELF_TEST_WIFI", wifiResult.logDetail)
                            AzadiEventLogger.logSync(
                                if (wifiResult.handshakeOk) "PROXY_ONLY_SOCKS_HANDSHAKE_OK" else "PROXY_ONLY_SOCKS_HANDSHAKE_FAILED",
                                "source=app_self_test_wifi " + wifiResult.logDetail
                            )
                            selfTestSummary = AzadiFormat.ltr("$host:$port — ${wifiResult.userMessage}")
                            toast.show(
                                context.getString(
                                    if (wifiResult.handshakeOk) R.string.ios_proxy_only_socks_self_test_wifi_ok
                                    else R.string.ios_proxy_only_socks_self_test_wifi_failed
                                )
                            )
                            // Internal diagnostics only, not shown in the result.
                            val loopback = withContext(Dispatchers.IO) { probeSocks5("127.0.0.1", port, 3_000) }
                            AzadiEventLogger.logSync("PROXY_ONLY_SOCKS_SELF_TEST_LOOPBACK", loopback.logDetail)
                        } finally {
                            selfTestRunning = false
                        }
                    }
                }
                if (selfTestSummary.isNotEmpty()) note(selfTestSummary, selectable = true)
            }

            FormSection {
                note(R.string.ios_proxy_only_warning_full, color = FormDanger)
            }

            FormSection {
                note(R.string.ios_proxy_only_configured_apps_hint)
                note(R.string.ios_proxy_only_telegram_hint)
                row {
                    AzadiNavRow(
                        title = stringResource(R.string.ios_share_proxy_nav_title),
                        onClick = { if (onOpenShareProxy != null) onOpenShareProxy() else showShareProxy = true },
                        testTag = "proxyOnlyShareProxyLink"
                    )
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** iOS `ShareProxyView`. */
@Composable
fun ShareProxyScreen(
    settings: AzadiSettings,
    vpnConnected: Boolean,
    onUpdate: (AzadiSettings, ReconnectMode) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val toast = remember { FormToastState() }
    var httpPortText by remember(settings.lanHttpProxyPort) { mutableStateOf(settings.lanHttpProxyPort.toString()) }
    var socksPortText by remember(settings.lanSocksProxyPort) { mutableStateOf(settings.lanSocksProxyPort.toString()) }
    var portValidationError by remember { mutableStateOf<String?>(null) }
    var username by remember { mutableStateOf(settings.lanProxyUsername) }
    var password by remember { mutableStateOf(settings.lanProxyPassword) }

    LaunchedEffect(Unit) { AzadiEventLogger.logSync("LAN_PROXY_SETTING_OPENED") }

    val shareEnabled = settings.shareProxyOnLocalNetworkEnabled
    val runtime = rememberLanRuntime(
        shouldProbe = shareEnabled && vpnConnected,
        socksPort = settings.lanSocksProxyPort
    )
    // iOS `readRuntime`: off means stopped, VPN down means "VPN disconnected", whatever the store still says.
    val status = when {
        !shareEnabled -> LanProxyRuntimeStatus.STOPPED
        !vpnConnected -> LanProxyRuntimeStatus.VPN_DISCONNECTED
        runtime.store.status == LanProxyRuntimeStatus.PORT_IN_USE ||
            runtime.store.status == LanProxyRuntimeStatus.FAILED_TO_START -> runtime.store.status
        runtime.wifiIp == null -> LanProxyRuntimeStatus.NO_WIFI_IP
        runtime.isRunning() -> LanProxyRuntimeStatus.RUNNING
        else -> LanProxyRuntimeStatus.STOPPED
    }
    val statusText = stringResource(
        when (status) {
            LanProxyRuntimeStatus.RUNNING -> R.string.ios_share_proxy_status_running
            LanProxyRuntimeStatus.STOPPED -> R.string.ios_share_proxy_status_stopped
            LanProxyRuntimeStatus.VPN_DISCONNECTED -> R.string.ios_share_proxy_status_vpn_disconnected
            LanProxyRuntimeStatus.NO_WIFI_IP -> R.string.ios_share_proxy_status_no_wifi
            LanProxyRuntimeStatus.PORT_IN_USE -> R.string.ios_share_proxy_status_port_in_use
            LanProxyRuntimeStatus.FAILED_TO_START -> R.string.ios_share_proxy_status_failed
        }
    )
    val statusColor = when (status) {
        LanProxyRuntimeStatus.RUNNING -> AppColors.Success
        LanProxyRuntimeStatus.STOPPED, LanProxyRuntimeStatus.VPN_DISCONNECTED -> AppColors.SubtitleText
        else -> FormDanger
    }

    val displayHost = runtime.store.boundHost.ifBlank { runtime.wifiIp.orEmpty() }.ifBlank { null }
    val displayHttpPort = if (runtime.store.httpPort > 0) runtime.store.httpPort else settings.lanHttpProxyPort
    val displaySocksPort = if (runtime.store.socksPort > 0) runtime.store.socksPort else settings.lanSocksProxyPort
    val isProxyReachable = status == LanProxyRuntimeStatus.RUNNING && displayHost != null
    val unavailable = stringResource(R.string.ios_share_proxy_address_unavailable)
    val copy: (String) -> Unit = { value -> copyWithBanner(context, toast, "proxy", value) }

    FormToastHost(toast) {
        AzadiSubScreenScaffold(title = stringResource(R.string.ios_share_proxy_nav_title), onBack = onBack) {
            // 1. Toggle
            FormSection(first = true) {
                toggle(
                    label = R.string.ios_share_proxy_enable_title,
                    checked = shareEnabled,
                    testTag = "shareProxyToggle"
                ) {
                    // Android has no "start/stop listeners" message: a tunnel restart re-binds them.
                    onUpdate(settings.copy(shareProxyOnLocalNetworkEnabled = it), ReconnectMode.SOFT)
                }
                note(R.string.ios_share_proxy_enable_description)
                note(R.string.ios_share_proxy_trusted_network_warning, color = FormWarning)
            }

            // 2. Status
            FormSection(header = stringResource(R.string.ios_share_proxy_status_section)) {
                value(R.string.ios_status, statusText, valueColor = statusColor)
                value(
                    label = R.string.ios_share_proxy_wifi_ip,
                    value = displayHost?.let { AzadiFormat.ltr(it) }
                        ?: context.getString(R.string.ios_share_proxy_no_wifi_ip),
                    testTag = "wifiIPValue"
                )
                if (runtime.wifiIp == null) note(R.string.ios_share_proxy_no_wifi_hint)
            }

            // 3. Proxy addresses
            FormSection(header = stringResource(R.string.ios_share_proxy_address_section)) {
                address(
                    R.string.ios_share_proxy_http_address_title,
                    displayHost?.let { "$it:$displayHttpPort" } ?: unavailable,
                    isProxyReachable,
                    copy
                )
                address(
                    R.string.ios_share_proxy_socks_address_title,
                    displayHost?.let { "$it:$displaySocksPort" } ?: unavailable,
                    isProxyReachable,
                    copy
                )
            }

            // 4. Ports
            FormSection(header = stringResource(R.string.ios_share_proxy_ports_section)) {
                row(key = "httpPort") {
                    FormPortRow(
                        label = stringResource(R.string.ios_share_proxy_http_port),
                        value = httpPortText,
                        onValueChange = { httpPortText = it },
                        placeholder = "8087",
                        testTag = "lanHttpPortField"
                    )
                }
                row(key = "socksPort") {
                    FormPortRow(
                        label = stringResource(R.string.ios_share_proxy_socks_port),
                        value = socksPortText,
                        onValueChange = { socksPortText = it },
                        placeholder = "1088",
                        testTag = "lanSocksPortField"
                    )
                }
                portValidationError?.let { note(it, color = FormDanger) }
                button(text = R.string.ios_share_proxy_save_ports, testTag = "savePortsButton") {
                    portValidationError = null
                    val hp = httpPortText.toIntOrNull()
                    val sp = socksPortText.toIntOrNull()
                    if (hp == null || sp == null || hp !in 1024..65535 || sp !in 1024..65535) {
                        portValidationError = context.getString(R.string.ios_share_proxy_port_out_of_range)
                        return@button
                    }
                    if (hp == sp) {
                        portValidationError = context.getString(R.string.ios_share_proxy_ports_must_differ)
                        return@button
                    }
                    val changed = settings.lanHttpProxyPort != hp || settings.lanSocksProxyPort != sp
                    if (changed) AzadiEventLogger.logSync("LAN_PROXY_PORTS_CHANGED", "http=$hp socks=$sp")
                    // SOFT restart re-binds the listeners on the new ports (iOS restarts only its LAN bridge).
                    onUpdate(
                        settings.copy(lanHttpProxyPort = hp, lanSocksProxyPort = sp),
                        if (changed) ReconnectMode.SOFT else ReconnectMode.NONE
                    )
                    toast.show(context.getString(R.string.ios_share_proxy_ports_saved))
                }
                note(R.string.ios_share_proxy_port_hint)
            }

            // 5. Authentication (the toggle is disabled on iOS too)
            FormSection(header = stringResource(R.string.ios_share_proxy_auth_section)) {
                toggle(
                    label = R.string.ios_share_proxy_auth_toggle,
                    checked = settings.lanProxyAuthEnabled,
                    enabled = false
                ) { }
                if (settings.lanProxyAuthEnabled) {
                    textField(
                        value = username,
                        placeholder = R.string.ios_share_proxy_username,
                        key = "lanUser"
                    ) {
                        username = it
                        onUpdate(settings.copy(lanProxyUsername = it), ReconnectMode.NONE)
                    }
                    textField(
                        value = password,
                        placeholder = R.string.ios_share_proxy_password,
                        key = "lanPass",
                        password = true
                    ) {
                        password = it
                        onUpdate(settings.copy(lanProxyPassword = it), ReconnectMode.NONE)
                    }
                }
                note(R.string.ios_share_proxy_no_auth_warning, color = FormWarning)
            }

            // 6. Instructions (Android copies of the iOS texts: they say "this phone" instead of "this iPhone")
            FormSection(header = stringResource(R.string.ios_share_proxy_instructions_section)) {
                row {
                    FormDisclosure(
                        stringResource(R.string.ios_share_proxy_how_toi_phone),
                        stringResource(R.string.share_proxy_instructions_iphone).trim()
                    )
                }
                row {
                    FormDisclosure(
                        stringResource(R.string.ios_share_proxy_how_to_android),
                        stringResource(R.string.ios_share_proxy_instructions_android).trim()
                    )
                }
                row {
                    FormDisclosure(
                        stringResource(R.string.ios_share_proxy_how_to_windows),
                        stringResource(R.string.ios_share_proxy_instructions_windows).trim()
                    )
                }
                row {
                    FormDisclosure(
                        stringResource(R.string.ios_share_proxy_how_to_android_tv),
                        stringResource(R.string.ios_share_proxy_instructions_android_tv).trim()
                    )
                }
                row {
                    FormDisclosure(
                        stringResource(R.string.ios_share_proxy_socks_note_title),
                        stringResource(R.string.ios_share_proxy_socks_note_body).trim()
                    )
                }
            }

            // 7. Security
            FormSection(header = stringResource(R.string.ios_share_proxy_security_section)) {
                note(R.string.ios_share_proxy_security_warning, color = FormDanger)
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}
