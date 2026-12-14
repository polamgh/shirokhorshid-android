package com.psiphon3.ui.azadi

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import com.psiphon3.BuildConfig
import com.psiphon3.ui.theme.azadiSurface
import kotlinx.coroutines.delay
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psiphon3.R
import com.psiphon3.MainActivityViewModel
import com.psiphon3.TunnelState
import com.psiphon3.azadi.*
import com.psiphon3.psiphonlibrary.PsiphonConstants
import com.psiphon3.ui.*
import com.psiphon3.ui.theme.AppColors
import java.io.BufferedReader
import java.io.InputStreamReader

@Composable
fun AzadiSettingsScreen(
    viewModel: MainActivityViewModel,
    settingsStore: AzadiSettingsStore,
    settings: AzadiSettings,
    destination: SettingsDestination,
    vpnConnected: Boolean,
    tunnelState: TunnelState,
    connectionUi: ConnectionUiState,
    onDestinationChange: (SettingsDestination) -> Unit,
    onSettingsChanged: (AzadiSettings, ReconnectMode) -> Unit,
    onExportDebug: () -> Unit,
    onLanguageSelected: (String) -> Unit
) {
    var localSettings by remember { mutableStateOf(settings) }
    LaunchedEffect(settings) {
        localSettings = settings
    }

    fun persist(updated: AzadiSettings, reconnect: ReconnectMode = ReconnectMode.HARD, logKey: String = "settings") {
        localSettings = updated
        settingsStore.updateAppSettings(updated, logKey)
        onSettingsChanged(updated, reconnect)

        if (logKey == "protocol") {
            FirebaseAnalyticsManager.logConnectionModeSelected(updated.protocolSelection)
        }
    }

    // iOS pushes Privacy/Legal on top of About, so Back returns to About, not to the settings root.
    var openedFromAbout by remember { mutableStateOf(false) }
    LaunchedEffect(destination) {
        if (destination == SettingsDestination.ROOT) openedFromAbout = false
    }
    val backFromAboutChild: () -> Unit = {
        onDestinationChange(if (openedFromAbout) SettingsDestination.ABOUT else SettingsDestination.ROOT)
    }
    BackHandler(
        enabled = openedFromAbout &&
            (destination == SettingsDestination.PRIVACY || destination == SettingsDestination.LEGAL)
    ) { onDestinationChange(SettingsDestination.ABOUT) }
    BackHandler(enabled = destination == SettingsDestination.FULL_LICENSE) {
        onDestinationChange(SettingsDestination.LEGAL)
    }

    when (destination) {
        SettingsDestination.LOGS -> { }
        SettingsDestination.BYPASS_IRAN -> BypassIranScreen(
            settings = localSettings,
            vpnConnected = vpnConnected,
            onUpdate = { updated, mode -> persist(updated, mode, "bypassIran") },
            onBack = { onDestinationChange(SettingsDestination.ROOT) }
        )
        SettingsDestination.AD_BLOCKER -> AdBlockerScreen(
            settings = localSettings,
            vpnConnected = vpnConnected,
            onUpdate = { updated, mode -> persist(updated, mode, "adBlocker") },
            onBack = { onDestinationChange(SettingsDestination.ROOT) }
        )
        SettingsDestination.SECURE_DNS -> SecureDnsScreen(
            settings = localSettings,
            vpnConnected = vpnConnected,
            onUpdate = { updated, mode -> persist(updated, mode) },
            onBack = { onDestinationChange(SettingsDestination.ROOT) }
        )
        SettingsDestination.PROXY_ONLY -> ProxyOnlyScreen(
            settings = localSettings,
            vpnConnected = vpnConnected,
            onUpdate = { updated, mode -> persist(updated, mode) },
            onBack = { onDestinationChange(SettingsDestination.ROOT) }
        )
        SettingsDestination.SHARE_PROXY -> ShareProxyScreen(
            settings = localSettings,
            vpnConnected = vpnConnected,
            onUpdate = { updated, mode -> persist(updated, mode) },
            onBack = { onDestinationChange(SettingsDestination.ROOT) }
        )
        SettingsDestination.UPSTREAM_PROXY -> UpstreamProxyScreen(
            settings = localSettings,
            onUpdate = { updated, mode -> persist(updated, mode) },
            onBack = { onDestinationChange(SettingsDestination.ROOT) }
        )
        SettingsDestination.ABOUT -> AboutScreen(
            onBack = { onDestinationChange(SettingsDestination.ROOT) },
            onNavigatePrivacy = {
                openedFromAbout = true
                onDestinationChange(SettingsDestination.PRIVACY)
            },
            onNavigateLegal = {
                openedFromAbout = true
                onDestinationChange(SettingsDestination.LEGAL)
            },
            onNavigateSupport = { onDestinationChange(SettingsDestination.SUPPORT) }
        )
        SettingsDestination.LEGAL -> LegalScreen(
            onBack = backFromAboutChild,
            onNavigateFullLicense = { onDestinationChange(SettingsDestination.FULL_LICENSE) }
        )
        SettingsDestination.PRIVACY -> PrivacyScreen(onBack = backFromAboutChild)
        SettingsDestination.FULL_LICENSE -> FullLicenseNoticesScreen(
            onBack = { onDestinationChange(SettingsDestination.LEGAL) }
        )
        SettingsDestination.SUPPORT -> AzadiSupportScreen(
            onBack = { onDestinationChange(SettingsDestination.ROOT) }
        )
        SettingsDestination.ROOT -> AzadiSettingsRoot(
            settings = localSettings,
            settingsStore = settingsStore,
            vpnConnected = vpnConnected,
            onPersist = { updated, reconnect, logKey -> persist(updated, reconnect, logKey) },
            onNavigate = onDestinationChange,
            onExportDebug = onExportDebug,
            onLanguageSelected = onLanguageSelected
        )
    }
}

/** Scroll offset of the settings root list, kept while a sub-screen is open. */
private var savedSettingsRootScroll = 0

@Composable
private fun AzadiSettingsRoot(
    settings: AzadiSettings,
    settingsStore: AzadiSettingsStore,
    vpnConnected: Boolean,
    onPersist: (AzadiSettings, ReconnectMode, String) -> Unit,
    onNavigate: (SettingsDestination) -> Unit,
    onExportDebug: () -> Unit,
    onLanguageSelected: (String) -> Unit
) {
    val context = LocalContext.current
    var showResetDialog by remember { mutableStateOf(false) }
    var showRegionPicker by remember { mutableStateOf(false) }
    var showProtocolPicker by remember { mutableStateOf(false) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showConduitModePicker by remember { mutableStateOf(false) }
    var showConduitTimeoutPicker by remember { mutableStateOf(false) }
    var showVpnOnDemandModePicker by remember { mutableStateOf(false) }
    var cdnCustomIps by remember(settings.cdnFrontingCustomIpList) { mutableStateOf(settings.cdnFrontingCustomIpList) }
    var cdnCustomSni by remember(settings.cdnFrontingCustomSni) { mutableStateOf(settings.cdnFrontingCustomSni) }

    val availableRegions = remember(showRegionPicker) {
        if (showRegionPicker) com.psiphon3.azadi.PsiphonRegionList.getAvailable(context) else emptyList()
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val text = context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream)).readText()
            }.orEmpty()
            val result = ConfigManager.importConfig(context, text)
            if (result.success) {
                Toast.makeText(context, R.string.azadi_config_imported, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, result.error ?: context.getString(R.string.azadi_import_failed), Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, e.message ?: context.getString(R.string.azadi_import_failed), Toast.LENGTH_LONG).show()
        }
    }

    var proxyHost by remember(settings.upstreamProxyHost) { mutableStateOf(settings.upstreamProxyHost) }
    var proxyPort by remember(settings.upstreamProxyPort) { mutableStateOf(settings.upstreamProxyPort.toString()) }
    var proxyUser by remember(settings.upstreamProxyUsername) { mutableStateOf(settings.upstreamProxyUsername) }
    var proxyPass by remember(settings.upstreamProxyPassword) { mutableStateOf(settings.upstreamProxyPassword) }
    val latestSettings by rememberUpdatedState(settings)
    // Text fields save shortly after typing stops (iOS binds them directly to settings).
    LaunchedEffect(proxyHost, proxyPort, proxyUser, proxyPass) {
        delay(700)
        val current = latestSettings
        val port = (proxyPort.toIntOrNull() ?: current.upstreamProxyPort).coerceIn(1, 65535)
        if (proxyHost != current.upstreamProxyHost || port != current.upstreamProxyPort ||
            proxyUser != current.upstreamProxyUsername || proxyPass != current.upstreamProxyPassword
        ) {
            onPersist(
                current.copy(
                    upstreamProxyHost = proxyHost.trim(),
                    upstreamProxyPort = port,
                    upstreamProxyUsername = proxyUser,
                    upstreamProxyPassword = proxyPass
                ),
                ReconnectMode.NONE,
                "upstreamProxy"
            )
        }
    }
    LaunchedEffect(cdnCustomIps, cdnCustomSni) {
        delay(700)
        val current = latestSettings
        if (cdnCustomIps.trim() != current.cdnFrontingCustomIpList || cdnCustomSni.trim() != current.cdnFrontingCustomSni) {
            onPersist(
                current.copy(
                    cdnFrontingCustomIpList = cdnCustomIps.trim(),
                    cdnFrontingCustomSni = cdnCustomSni.trim()
                ),
                ReconnectMode.NONE,
                "cdnCustomOverrides"
            )
        }
    }
    val conduitAllowed = remember { settingsStore.conduitConnectAllowed() }
    // Returning from a sub-screen lands where the user left the list, like an iOS navigation stack.
    val rootScroll = rememberScrollState(initial = savedSettingsRootScroll)
    DisposableEffect(rootScroll) {
        onDispose { savedSettingsRootScroll = rootScroll.value }
    }
    val regionCode = settings.egressRegion.ifEmpty { PsiphonConstants.REGION_CODE_ANY }
    val regionLabel = if (regionCode == PsiphonConstants.REGION_CODE_ANY) {
        stringResource(R.string.ios_region_any)
    } else {
        stringResource((ALL_REGIONS.find { it.code == regionCode } ?: ALL_REGIONS.first()).nameResId)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .azadiSurface(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .testTag("settingsScreen")
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rootScroll)
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 80.dp)
        ) {
        Text(
            text = stringResource(R.string.ios_settings_title),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            lineHeight = 41.sp,
            modifier = Modifier.padding(top = 36.dp, bottom = 12.dp, start = 4.dp)
        )

        SettingsHeroCard(
            protocolLabel = protocolSelectionLabel(settings.protocolSelection),
            regionLabel = regionLabel
        )

        // Connection (read-only)
        AzadiSectionHeader(stringResource(R.string.ios_settings_connection), icon = Icons.Default.Bolt)
        AzadiSettingsGroup {
            AzadiValueRow(
                label = stringResource(R.string.ios_settings_config_source),
                value = stringResource(
                    if (ConfigManager.hasCustomConfig(context)) R.string.ios_settings_custom else R.string.ios_settings_bundled
                ),
                icon = Icons.Default.Description,
                tint = AppColors.TintGray
            )
            AzadiDivider()
            AzadiValueRow(
                label = stringResource(R.string.ios_settings_server_entries),
                value = java.text.NumberFormat.getIntegerInstance(
                    androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                ).format(ConfigManager.serverEntriesLineCount(context)),
                icon = Icons.Default.Dns,
                tint = AppColors.TintTeal,
                monospace = true
            )
        }

        // Region
        AzadiSectionHeader(stringResource(R.string.ios_settings_region), icon = Icons.Default.Place)
        AzadiSettingsGroup {
            AzadiPickerRow(
                label = stringResource(R.string.ios_settings_egress_region),
                value = regionLabel,
                onClick = { showRegionPicker = true },
                icon = Icons.Default.Public,
                tint = AppColors.TintBlue,
                testTag = "settingsRegionRow",
                navigation = true
            )
            AzadiDivider()
            AzadiFooterNote(stringResource(R.string.ios_settings_region_hint))
        }

        // Transport
        AzadiSectionHeader(stringResource(R.string.ios_settings_transport), icon = Icons.Default.Route)
        AzadiSettingsGroup {
            AzadiPickerRow(
                label = stringResource(R.string.ios_settings_protocol),
                value = protocolSelectionLabel(settings.protocolSelection),
                onClick = { showProtocolPicker = true },
                icon = Icons.Default.AltRoute,
                tint = AppColors.IranGreen,
                testTag = "settingsProtocolRow"
            )
            AzadiDivider()
            AzadiToggleRow(
                label = stringResource(R.string.ios_settings_beast_mode),
                checked = settings.beastModeEnabled,
                onCheckedChange = { onPersist(settings.copy(beastModeEnabled = it), ReconnectMode.NONE, "beastMode") },
                testTag = "beastModeToggle",
                icon = Icons.Default.Bolt,
                tint = AppColors.TintOrange
            )
            if (settings.protocolSelection == "conduit" && conduitAllowed) {
                AzadiDivider()
                AzadiPickerRow(
                    label = stringResource(R.string.ios_settings_conduit_mode),
                    value = conduitModeDisplayName(settings.conduitMode),
                    onClick = { showConduitModePicker = true },
                    icon = Icons.Default.Hub,
                    tint = AppColors.TintPurple
                )
                AzadiDivider()
                AzadiToggleRow(
                    label = stringResource(R.string.ios_settings_block_censored),
                    checked = settings.rejectCensoredCountryProxies,
                    onCheckedChange = {
                        onPersist(settings.copy(rejectCensoredCountryProxies = it), ReconnectMode.NONE, "conduit_reject_countries")
                    },
                    icon = Icons.Default.PanTool,
                    tint = AppColors.TintRed
                )
                AzadiDivider()
                AzadiPickerRow(
                    label = stringResource(R.string.ios_settings_conduit_timeout),
                    value = conduitTimeoutLabel(settings.conduitTimeoutSeconds),
                    onClick = { showConduitTimeoutPicker = true },
                    icon = Icons.Default.Timer,
                    tint = AppColors.TintTeal
                )
            }
            AzadiDivider()
            AzadiFooterNote(transportHint(settings))
            if (!conduitAllowed && settings.protocolSelection == "conduit") {
                AzadiWarningBlock(stringResource(R.string.azadi_conduit_blocked))
            }
        }

        if (settings.protocolSelection == "cdn_fronting") {
            AzadiSectionHeader(stringResource(R.string.ios_settings_cdn_fronting), icon = Icons.Default.Cloud)
            AzadiSettingsGroup {
                AzadiFooterNote(stringResource(R.string.ios_settings_cdn_expert))
                AzadiDivider()
                AzadiToggleRow(
                    label = stringResource(R.string.ios_settings_cdn_builtin_scan),
                    checked = settings.cdnFrontingUseBuiltInScan,
                    onCheckedChange = {
                        onPersist(settings.copy(cdnFrontingUseBuiltInScan = it), ReconnectMode.NONE, "cdnBuiltInScan")
                    },
                    icon = Icons.Default.Sensors,
                    tint = AppColors.TintIndigo
                )
                AzadiDivider()
                SettingsTextField(
                    value = cdnCustomIps,
                    onValueChange = { cdnCustomIps = it },
                    placeholder = stringResource(R.string.ios_settings_cdn_edge_i_ps),
                    singleLine = false
                )
                AzadiDivider()
                SettingsTextField(
                    value = cdnCustomSni,
                    onValueChange = { cdnCustomSni = it },
                    placeholder = stringResource(R.string.ios_settings_cdnsni),
                    singleLine = false
                )
                AzadiDivider()
                AzadiFooterNote(cdnSummaryNote(cdnCustomIps, cdnCustomSni, settings.cdnFrontingUseBuiltInScan))
            }
        }

        // Upstream proxy (inline fields, like iOS)
        AzadiSectionHeader(stringResource(R.string.ios_settings_proxy), icon = Icons.Default.SwapHoriz)
        AzadiSettingsGroup {
            AzadiToggleRow(
                label = stringResource(R.string.ios_settings_proxy_enable),
                checked = settings.upstreamProxyEnabled,
                onCheckedChange = { onPersist(settings.copy(upstreamProxyEnabled = it), ReconnectMode.NONE, "upstreamProxy") },
                icon = Icons.Default.Language,
                tint = AppColors.TintBlue,
                testTag = "upstreamProxyToggle"
            )
            if (settings.upstreamProxyEnabled) {
                AzadiDivider()
                SettingsTextField(
                    value = proxyHost,
                    onValueChange = { proxyHost = it },
                    placeholder = stringResource(R.string.ios_settings_proxy_host),
                    keyboardType = KeyboardType.Uri
                )
                AzadiDivider()
                SettingsStepperRow(
                    label = stringResource(R.string.ios_settings_proxy_port),
                    value = proxyPort,
                    onValueChange = { proxyPort = it.filter(Char::isDigit).take(5) },
                    onStep = { delta ->
                        proxyPort = ((proxyPort.toIntOrNull() ?: 8080) + delta).coerceIn(1, 65535).toString()
                    }
                )
                AzadiDivider()
                AzadiToggleRow(
                    label = stringResource(R.string.ios_settings_proxy_system),
                    checked = settings.upstreamProxyUseSystem,
                    onCheckedChange = { onPersist(settings.copy(upstreamProxyUseSystem = it), ReconnectMode.NONE, "upstreamProxySystem") },
                    icon = Icons.Default.SettingsSuggest,
                    tint = AppColors.TintGray
                )
                AzadiDivider()
                SettingsTextField(
                    value = proxyUser,
                    onValueChange = { proxyUser = it },
                    placeholder = stringResource(R.string.ios_settings_proxy_username)
                )
                AzadiDivider()
                SettingsTextField(
                    value = proxyPass,
                    onValueChange = { proxyPass = it },
                    placeholder = stringResource(R.string.ios_settings_proxy_password),
                    isPassword = true
                )
            }
        }

        // Proxy Only
        AzadiSectionHeader(stringResource(R.string.ios_proxy_only_row_title), icon = Icons.Default.Cable)
        AzadiSettingsGroup {
            AzadiToggleRow(
                label = stringResource(R.string.ios_proxy_only_enable_title),
                checked = settings.proxyOnlyModeEnabled,
                onCheckedChange = { onPersist(settings.copy(proxyOnlyModeEnabled = it), ReconnectMode.HARD, "proxyOnly") },
                testTag = "proxyOnlySettingsToggle",
                icon = Icons.Default.SwapHorizontalCircle,
                tint = AppColors.TintOrange
            )
            AzadiDivider()
            AzadiFooterNote(stringResource(R.string.ios_proxy_only_enable_description))
            AzadiWarningBlock(stringResource(R.string.ios_proxy_only_warning_short))
            AzadiDivider()
            AzadiNavRow(
                title = stringResource(R.string.ios_proxy_only_nav_title),
                subtitle = stringResource(R.string.ios_proxy_only_row_subtitle),
                onClick = { onNavigate(SettingsDestination.PROXY_ONLY) },
                testTag = "proxyOnlySettingsLink",
                icon = Icons.Default.Smartphone,
                tint = AppColors.TintOrange
            )
        }

        // Network tools
        AzadiSectionHeader(stringResource(R.string.ios_settings_network_tools), icon = Icons.Default.AdminPanelSettings)
        AzadiSettingsGroup {
            AzadiNavRow(
                title = stringResource(R.string.ios_ad_blocker_row_title),
                subtitle = stringResource(
                    if (settings.adBlockerEnabled) R.string.ios_ad_blocker_row_subtitle_on
                    else R.string.ios_ad_blocker_row_subtitle_off
                ),
                onClick = { onNavigate(SettingsDestination.AD_BLOCKER) },
                testTag = "adBlockerRow",
                icon = if (settings.adBlockerEnabled) Icons.Default.VerifiedUser else Icons.Default.RemoveModerator,
                tint = if (settings.adBlockerEnabled) AppColors.IranGreen else AppColors.TintPink
            )
            AzadiDivider()
            AzadiNavRow(
                title = stringResource(R.string.ios_share_proxy_row_title),
                subtitle = stringResource(R.string.ios_share_proxy_row_subtitle),
                onClick = { onNavigate(SettingsDestination.SHARE_PROXY) },
                testTag = "shareProxyRow",
                icon = Icons.Default.WifiTethering,
                tint = AppColors.IranGreen
            )
            AzadiDivider()
            AzadiNavRow(
                title = stringResource(R.string.ios_bypass_row_title),
                subtitle = stringResource(R.string.ios_bypass_row_subtitle),
                onClick = { onNavigate(SettingsDestination.BYPASS_IRAN) },
                testTag = "bypassIranRow",
                icon = Icons.Default.Directions,
                tint = AppColors.TintTeal
            )
            AzadiDivider()
            AzadiNavRow(
                title = stringResource(R.string.ios_secure_dns_row_title),
                subtitle = stringResource(R.string.ios_secure_dns_row_subtitle),
                onClick = { onNavigate(SettingsDestination.SECURE_DNS) },
                testTag = "secureDnsRow",
                icon = Icons.Default.EnhancedEncryption,
                tint = AppColors.TintIndigo
            )
        }

        // Behavior
        AzadiSectionHeader(stringResource(R.string.ios_settings_behavior), icon = Icons.Default.Tune)
        AzadiSettingsGroup {
            AzadiToggleRow(
                label = stringResource(R.string.ios_settings_smart_fallback),
                checked = settings.smartFallbackChainEnabled,
                onCheckedChange = { onPersist(settings.copy(smartFallbackChainEnabled = it), ReconnectMode.NONE, "smartFallback") },
                icon = Icons.Default.Sync,
                tint = AppColors.IranGreen
            )
            AzadiDivider()
            AzadiToggleRow(
                label = stringResource(R.string.ios_settings_auto_retry_no_internet),
                checked = settings.autoRetryOnNoInternet,
                onCheckedChange = { onPersist(settings.copy(autoRetryOnNoInternet = it), ReconnectMode.NONE, "auto_retry_no_internet") },
                icon = Icons.Default.Refresh,
                tint = AppColors.TintBlue,
                testTag = "autoRetryNoInternetToggle"
            )
            AzadiFooterNote(stringResource(R.string.ios_settings_auto_retry_no_internet_help))
            AzadiDivider()
            AzadiToggleRow(
                label = stringResource(R.string.ios_settings_auto_reconnect),
                checked = settings.autoReconnect,
                onCheckedChange = { onPersist(settings.copy(autoReconnect = it), ReconnectMode.NONE, "autoReconnect") },
                icon = Icons.Default.Link,
                tint = AppColors.TintTeal
            )
            AzadiDivider()
            AzadiToggleRow(
                label = stringResource(R.string.ios_settings_connect_on_launch),
                checked = settings.connectOnLaunch,
                onCheckedChange = { onPersist(settings.copy(connectOnLaunch = it), ReconnectMode.NONE, "connectOnLaunch") },
                icon = Icons.Default.PowerSettingsNew,
                tint = AppColors.TintRed
            )
            AzadiDivider()
            AzadiToggleRow(
                label = stringResource(R.string.ios_settings_vpn_on_demand),
                checked = settings.vpnOnDemandEnabled,
                onCheckedChange = { enabled ->
                    onPersist(settings.copy(vpnOnDemandEnabled = enabled), ReconnectMode.NONE, "vpnOnDemand")
                    if (enabled) {
                        runCatching { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) }
                    }
                },
                testTag = "vpnOnDemandToggle",
                icon = Icons.Default.OfflineBolt,
                tint = AppColors.TintPurple
            )
            if (settings.vpnOnDemandEnabled) {
                AzadiDivider()
                AzadiPickerRow(
                    label = stringResource(R.string.ios_settings_vpn_on_demand_mode),
                    value = vpnOnDemandModeLabel(settings.vpnOnDemandMode),
                    onClick = { showVpnOnDemandModePicker = true },
                    icon = Icons.Default.Wifi,
                    tint = AppColors.TintBlue
                )
            }
            AzadiFooterNote(stringResource(R.string.preference_navigate_to_vpn_setting_summary))
            AzadiDivider()
            AzadiPickerRow(
                label = stringResource(R.string.ios_language),
                value = languageDisplayName(settings.preferredLanguage),
                onClick = { showLanguagePicker = true },
                icon = Icons.Default.Translate,
                tint = AppColors.TintPink
            )
        }

        // Advanced
        AzadiSectionHeader(stringResource(R.string.ios_settings_advanced), icon = Icons.Default.Build)
        AzadiSettingsGroup {
            AzadiFooterNote(stringResource(R.string.ios_settings_advanced_hint))
            AzadiDivider()
            AzadiActionLink(
                text = stringResource(R.string.ios_settings_retry_bundled),
                testTag = "retry_bundled_install_button",
                icon = Icons.Default.ArrowCircleDown,
                tint = AppColors.TintBlue,
                onClick = {
                    val ok = ConfigManager.retryBundledInstall(context)
                    Toast.makeText(
                        context,
                        if (ok) R.string.ios_settings_bundled_install_success else R.string.ios_settings_retry_bundled_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
            AzadiDivider()
            AzadiActionLink(
                text = stringResource(R.string.ios_settings_import_config),
                testTag = "import_config_button",
                icon = Icons.Default.FileDownload,
                tint = AppColors.TintIndigo,
                onClick = {
                    try {
                        importLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                    } catch (e: Exception) {
                        Toast.makeText(context, R.string.ios_settings_config_import_failed, Toast.LENGTH_SHORT).show()
                    }
                }
            )
            AzadiDivider()
            AzadiActionLink(
                text = stringResource(R.string.ios_settings_export_debug),
                testTag = "export_debug_report_button",
                icon = Icons.Default.BugReport,
                tint = AppColors.TintOrange,
                onClick = { onExportDebug() }
            )
            AzadiDivider()
            AzadiActionLink(
                text = stringResource(R.string.ios_settings_reset_defaults),
                color = AzadiDestructiveRed,
                testTag = "reset_settings_defaults_button",
                icon = Icons.Default.RestartAlt,
                tint = AppColors.TintRed,
                onClick = { showResetDialog = true }
            )
        }

        // Logs
        AzadiSectionHeader(stringResource(R.string.ios_settings_logs), icon = Icons.Default.ManageSearch)
        AzadiSettingsGroup {
            AzadiNavRow(
                title = stringResource(R.string.ios_logs_title),
                onClick = { onNavigate(SettingsDestination.LOGS) },
                testTag = "logsSettingsLink",
                icon = Icons.Default.ListAlt,
                tint = AppColors.TintGray
            )
        }

        // Legal
        AzadiSectionHeader(stringResource(R.string.ios_settings_legal), icon = Icons.Default.Verified)
        AzadiSettingsGroup {
            AzadiNavRow(
                title = stringResource(R.string.ios_legal_open_source_title),
                onClick = { onNavigate(SettingsDestination.LEGAL) },
                testTag = "legalOpenSourceLink",
                icon = Icons.Default.Code,
                tint = AppColors.TintGray
            )
            AzadiDivider()
            AzadiNavRow(
                title = stringResource(R.string.ios_settings_privacy),
                onClick = { onNavigate(SettingsDestination.PRIVACY) },
                testTag = "privacyNoticeLink",
                icon = Icons.Default.PanTool,
                tint = AppColors.TintBlue
            )
            AzadiDivider()
            AzadiNavRow(
                title = stringResource(R.string.ios_settings_about),
                onClick = { onNavigate(SettingsDestination.ABOUT) },
                icon = Icons.Default.Info,
                tint = AppColors.TintTeal
            )
            AzadiDivider()
            AzadiNavRow(
                title = stringResource(R.string.ios_settings_support),
                onClick = { onNavigate(SettingsDestination.SUPPORT) },
                testTag = "settingsSupportLink",
                icon = Icons.Default.Favorite,
                tint = AppColors.TintRed
            )
        }

        Spacer(Modifier.height(76.dp))
    }
    }

    if (showRegionPicker) {
        RegionPickerSheet(
            selectedRegionCode = settings.egressRegion.ifEmpty { PsiphonConstants.REGION_CODE_ANY },
            onRegionSelected = { onPersist(settings.copy(egressRegion = it), ReconnectMode.NONE, "egressRegion") },
            onDismiss = { showRegionPicker = false },
            regionCodes = availableRegions
        )
    }
    if (showProtocolPicker) {
        ProtocolPickerSheet(
            current = settings.protocolSelection,
            conduitAllowed = settingsStore.conduitConnectAllowed(),
            onSelect = { onPersist(settings.copy(protocolSelection = it), ReconnectMode.NONE, "protocolSelection") },
            onDismiss = { showProtocolPicker = false }
        )
    }
    if (showLanguagePicker) {
        LanguagePickerSheet(
            current = settings.preferredLanguage,
            onSelect = { code ->
                showLanguagePicker = false
                onLanguageSelected(code)
            },
            onDismiss = { showLanguagePicker = false }
        )
    }
    if (showConduitModePicker) {
        ConduitModePickerSheet(
            current = settings.conduitMode,
            onSelect = {
                onPersist(settings.copy(conduitMode = it), ReconnectMode.NONE, "conduitMode")
                showConduitModePicker = false
            },
            onDismiss = { showConduitModePicker = false }
        )
    }
    if (showConduitTimeoutPicker) {
        ConduitTimeoutPickerSheet(
            current = settings.conduitTimeoutSeconds,
            onSelect = {
                onPersist(settings.copy(conduitTimeoutSeconds = it), ReconnectMode.NONE, "conduitTimeout")
                showConduitTimeoutPicker = false
            },
            onDismiss = { showConduitTimeoutPicker = false }
        )
    }
    if (showVpnOnDemandModePicker) {
        VpnOnDemandModePickerSheet(
            current = settings.vpnOnDemandMode,
            onSelect = {
                onPersist(settings.copy(vpnOnDemandMode = it), ReconnectMode.NONE, "vpnOnDemandMode")
                showVpnOnDemandModePicker = false
            },
            onDismiss = { showVpnOnDemandModePicker = false }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.azadi_reset_defaults)) },
            text = { Text(stringResource(R.string.azadi_reset_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    onPersist(settingsStore.resetToDefaults(settings), ReconnectMode.HARD, "resetDefaults")
                    showResetDialog = false
                }) { Text(stringResource(R.string.lbl_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text(stringResource(R.string.lbl_no)) }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProtocolPickerSheet(
    current: String,
    conduitAllowed: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf("auto", "direct", "cdn_fronting", "conduit")
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF1C1C1E)) {
        options.forEach { protocol ->
            val enabled = protocol != "conduit" || conduitAllowed
            TextButton(
                onClick = { if (enabled) { onSelect(protocol); onDismiss() } },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(protocolDisplayName(protocol), color = if (enabled) Color.White else AppColors.SubtitleText)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguagePickerSheet(
    current: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        "system" to stringResource(R.string.azadi_lang_system),
        "en" to stringResource(R.string.azadi_lang_english),
        "fa" to stringResource(R.string.azadi_lang_persian)
    )
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF1C1C1E)) {
        options.forEach { (code, label) ->
            TextButton(
                onClick = { onSelect(code); onDismiss() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(label, color = Color.White)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun protocolDisplayName(protocol: String): String = when (protocol) {
    "auto" -> stringResource(R.string.azadi_protocol_auto)
    "direct" -> stringResource(R.string.azadi_protocol_direct)
    "cdn_fronting" -> stringResource(R.string.azadi_protocol_cdn)
    "conduit" -> stringResource(R.string.azadi_protocol_conduit)
    else -> protocol.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

@Composable
private fun languageDisplayName(code: String): String = when (code) {
    "en" -> stringResource(R.string.azadi_lang_english)
    "fa" -> stringResource(R.string.azadi_lang_persian)
    else -> stringResource(R.string.azadi_lang_system)
}

@Composable
private fun transportHint(settings: AzadiSettings): String = when {
    settings.beastModeEnabled && settings.protocolSelection == "auto" ->
        stringResource(R.string.azadi_transport_hint_beast_auto)
    settings.protocolSelection == "direct" -> stringResource(R.string.azadi_transport_hint_direct)
    settings.protocolSelection == "cdn_fronting" -> stringResource(R.string.azadi_transport_hint_cdn)
    settings.protocolSelection == "conduit" -> stringResource(R.string.azadi_transport_hint_conduit)
    else -> stringResource(R.string.azadi_transport_hint_auto)
}

@Composable
private fun conduitModeDisplayName(mode: String): String = when (mode) {
    "auto" -> stringResource(R.string.azadi_conduit_mode_auto)
    "azaditunnel" -> stringResource(R.string.azadi_conduit_mode_community)
    "public" -> stringResource(R.string.azadi_conduit_mode_public)
    else -> mode
}

@Composable
private fun conduitTimeoutLabel(seconds: Int): String = when (seconds) {
    120 -> stringResource(R.string.azadi_conduit_timeout_2m)
    180 -> stringResource(R.string.azadi_conduit_timeout_3m)
    300 -> stringResource(R.string.azadi_conduit_timeout_5m)
    600 -> stringResource(R.string.azadi_conduit_timeout_10m)
    else -> "${seconds / 60} min"
}

@Composable
private fun vpnOnDemandModeLabel(mode: String): String = when (mode) {
    "wifi" -> stringResource(R.string.azadi_vpn_on_demand_wifi)
    "cellular" -> stringResource(R.string.azadi_vpn_on_demand_cellular)
    else -> stringResource(R.string.azadi_vpn_on_demand_always)
}

@Composable
private fun cdnSummaryNote(customIps: String, customSni: String, builtIn: Boolean): String {
    val ipCount = customIps.lines().count { it.isNotBlank() }
    val sniCount = customSni.lines().count { it.isNotBlank() }
    return stringResource(
        R.string.azadi_cdn_summary,
        if (builtIn) stringResource(R.string.azadi_yes) else stringResource(R.string.azadi_no),
        ipCount,
        sniCount
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConduitModePickerSheet(
    current: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf("auto", "azaditunnel", "public")
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF1C1C1E)) {
        options.forEach { mode ->
            TextButton(onClick = { onSelect(mode) }, modifier = Modifier.fillMaxWidth()) {
                Text(conduitModeDisplayName(mode), color = if (mode == current) AppColors.NavBlue else Color.White)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConduitTimeoutPickerSheet(
    current: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(120, 180, 300, 600)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF1C1C1E)) {
        options.forEach { seconds ->
            TextButton(onClick = { onSelect(seconds) }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    conduitTimeoutLabel(seconds),
                    color = if (seconds == current) AppColors.NavBlue else Color.White
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VpnOnDemandModePickerSheet(
    current: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf("always", "wifi", "cellular")
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF1C1C1E)) {
        options.forEach { mode ->
            TextButton(onClick = { onSelect(mode) }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    vpnOnDemandModeLabel(mode),
                    color = if (mode == current) AppColors.NavBlue else Color.White
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun proxySubtitle(settings: AzadiSettings): String {
    if (settings.upstreamProxyUseSystem) return stringResource(R.string.azadi_upstream_system_proxy)
    if (settings.upstreamProxyHost.isNotBlank()) {
        return "${settings.upstreamProxyHost}:${settings.upstreamProxyPort}"
    }
    return stringResource(R.string.azadi_upstream_configure)
}


/** iOS `SettingsHeroCard`: app icon, script wordmark, version and the current protocol/region. */
@Composable
private fun SettingsHeroCard(protocolLabel: String, regionLabel: String) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardBackground)
            .border(1.dp, AppColors.CardStroke, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // App icon tile, as on the iOS home screen icon.
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF05070B))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_app_logo),
                    contentDescription = null,
                    modifier = Modifier.size(46.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AzadiWordmark(fontSize = 30)
                Text(
                    text = AzadiFormat.ltr("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"),
                    color = AppColors.SubtitleText,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroPill(Icons.Default.AltRoute, protocolLabel)
            HeroPill(Icons.Default.Public, regionLabel)
        }
        IranFlagStripe()
    }
}

@Composable
private fun HeroPill(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.07f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, tint = AppColors.IranGreenBright, modifier = Modifier.size(13.dp))
        Text(text, color = Color.White, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A borderless in-row text field, like a SwiftUI `TextField` inside a `Form`. */
@Composable
private fun SettingsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean = true,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = AppColors.SubtitleText.copy(alpha = 0.6f), fontSize = 16.sp) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (isPassword) KeyboardType.Password else keyboardType,
            autoCorrect = false
        ),
        textStyle = TextStyle(fontSize = 16.sp, color = Color.White),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = AppColors.IranGreenBright
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Port row: label, editable value and −/+ buttons (iOS `Stepper`). */
@Composable
private fun SettingsStepperRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onStep: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 16.sp)
        TextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = TextStyle(fontSize = 16.sp, color = AppColors.SubtitleText, fontFamily = FontFamily.Monospace),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = AppColors.IranGreenBright
            ),
            modifier = Modifier.weight(1f)
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(Color.White.copy(alpha = 0.10f)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Remove,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .clickable { onStep(-1) }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
                    .size(18.dp)
            )
            Box(
                Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(Color.White.copy(alpha = 0.18f))
            )
            Icon(
                Icons.Default.Add,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .clickable { onStep(1) }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
                    .size(18.dp)
            )
        }
    }
}
