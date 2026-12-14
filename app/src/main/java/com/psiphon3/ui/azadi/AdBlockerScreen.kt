package com.psiphon3.ui.azadi

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.psiphon3.R
import com.psiphon3.azadi.AdBlockerEngine
import com.psiphon3.azadi.AdBlockerListService
import com.psiphon3.azadi.AzadiSettings
import com.psiphon3.azadi.ReconnectMode
import com.psiphon3.ui.theme.AppColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.grandcentrix.tray.AppPreferences

/** iOS `AdBlockerView`: DNS-level ad and tracker blocking inside the tunnel. */
@Composable
fun AdBlockerScreen(
    settings: AzadiSettings,
    vpnConnected: Boolean,
    onUpdate: (AzadiSettings, ReconnectMode) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = remember { FormToastState() }
    val locale = currentAppLocale()

    var allowlist by remember(settings.adBlockerAllowlist) { mutableStateOf(settings.adBlockerAllowlist) }
    var customBlocklist by remember(settings.adBlockerCustomBlocklist) { mutableStateOf(settings.adBlockerCustomBlocklist) }

    var ruleCount by remember { mutableIntStateOf(AdBlockerListService.effectiveRuleCount(context, settings.adBlockerBlockTrackers)) }
    var usingBundledList by remember { mutableStateOf(AdBlockerListService.downloadedCount(context) == 0) }
    var lastUpdatedAt by remember { mutableLongStateOf(AdBlockerListService.lastUpdatedAt(context)) }
    var sourceName by remember { mutableStateOf(AdBlockerListService.sourceName(context)) }
    var sessionBlocked by remember { mutableLongStateOf(AdBlockerEngine.sessionBlockedCount(context)) }
    var totalBlocked by remember { mutableLongStateOf(AdBlockerEngine.totalBlockedCount(context)) }
    var isUpdating by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val latestBlockTrackers by rememberUpdatedState(settings.adBlockerBlockTrackers)

    fun refreshListState() {
        ruleCount = AdBlockerListService.effectiveRuleCount(context, latestBlockTrackers)
        usingBundledList = AdBlockerListService.downloadedCount(context) == 0
        lastUpdatedAt = AdBlockerListService.lastUpdatedAt(context)
        sourceName = AdBlockerListService.sourceName(context)
    }

    suspend fun updateList(force: Boolean, silent: Boolean) {
        if (isUpdating) return
        isUpdating = true
        val success = try {
            withContext(Dispatchers.IO) { AdBlockerListService.refresh(context, force = force) }.success
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        } finally {
            isUpdating = false
        }
        refreshListState()
        if (silent) return
        toast.show(
            context.getString(
                if (success) R.string.ios_ad_blocker_list_updated_toast
                else R.string.ios_ad_blocker_list_failed_toast
            )
        )
    }

    LaunchedEffect(Unit) {
        // Still on the list bundled with the app: fetch the full list quietly, like iOS does on appear.
        if (settings.adBlockerEnabled && usingBundledList) {
            updateList(force = false, silent = true)
        }
    }

    LaunchedEffect(settings.adBlockerEnabled, settings.adBlockerBlockTrackers) {
        refreshListState()
    }

    LaunchedEffect(vpnConnected, settings.adBlockerEnabled) {
        while (true) {
            sessionBlocked = AdBlockerEngine.sessionBlockedCount(context)
            totalBlocked = AdBlockerEngine.totalBlockedCount(context)
            now = System.currentTimeMillis()
            delay(2000)
        }
    }

    val updatedText = if (lastUpdatedAt > 0L) {
        formatRelativeShort(lastUpdatedAt, now, locale)
    } else {
        stringResource(R.string.ios_bypass_never)
    }

    FormToastHost(toast, durationMs = 2500L) {
        AzadiSubScreenScaffold(title = stringResource(R.string.ios_ad_blocker_nav_title), onBack = onBack) {
            // Toggles
            FormSection(first = true) {
                toggle(
                    label = R.string.ios_ad_blocker_enable_title,
                    checked = settings.adBlockerEnabled,
                    testTag = "adBlockerToggle"
                ) { enabled ->
                    // Live: the engine picks the change up without a VPN reconnect.
                    onUpdate(settings.copy(adBlockerEnabled = enabled), ReconnectMode.NONE)
                    if (enabled) scope.launch { updateList(force = false, silent = true) }
                }
                note(R.string.ios_ad_blocker_enable_description)
                if (settings.adBlockerEnabled) {
                    toggle(
                        label = R.string.ios_ad_blocker_trackers_title,
                        checked = settings.adBlockerBlockTrackers,
                        testTag = "adBlockerTrackersToggle"
                    ) { blockTrackers ->
                        onUpdate(settings.copy(adBlockerBlockTrackers = blockTrackers), ReconnectMode.NONE)
                    }
                    note(R.string.ios_ad_blocker_trackers_description)
                }
            }

            // Status & blocklist
            FormSection(header = stringResource(R.string.ios_ad_blocker_status_section)) {
                value(
                    label = R.string.ios_ad_blocker_blocked_session,
                    value = formatDecimal(sessionBlocked, locale),
                    valueColor = if (settings.adBlockerEnabled) AppColors.IranGreen else AppColors.SubtitleText,
                    monospace = true,
                    testTag = "adBlockerBlockedSession"
                )
                value(
                    label = R.string.ios_ad_blocker_blocked_total,
                    value = formatDecimal(totalBlocked, locale),
                    monospace = true,
                    testTag = "adBlockerBlockedTotal"
                )
                value(
                    label = R.string.ios_ad_blocker_rule_count,
                    value = formatDecimal(ruleCount.toLong(), locale),
                    monospace = true,
                    testTag = "adBlockerRuleCount"
                )
                value(R.string.ios_ad_blocker_list_updated, updatedText)
                if (!usingBundledList && sourceName.isNotBlank()) {
                    // Android-only: which of the remote lists the downloaded rules came from.
                    value(R.string.azadi_ad_blocker_source, sourceName)
                }
                if (usingBundledList) note(R.string.ios_ad_blocker_list_source_bundled)
                button(
                    text = if (isUpdating) R.string.ios_ad_blocker_updating else R.string.ios_ad_blocker_update_list_now,
                    enabled = !isUpdating,
                    loading = isUpdating,
                    testTag = "adBlockerUpdateListButton"
                ) {
                    scope.launch { updateList(force = true, silent = false) }
                }
                if (totalBlocked > 0L) {
                    button(
                        text = R.string.ios_ad_blocker_reset_counter,
                        color = FormDanger,
                        testTag = "adBlockerResetStatsButton"
                    ) {
                        // Like iOS, only the lifetime total is cleared; the session count belongs to the running tunnel.
                        try {
                            AppPreferences(context.applicationContext).put(AdBlockerEngine.PREF_BLOCKED_TOTAL, 0L)
                        } catch (_: Exception) {
                        }
                        totalBlocked = 0L
                        toast.show(context.getString(R.string.ios_ad_blocker_counter_reset_toast))
                    }
                }
            }

            // Allowlist
            FormSection(header = stringResource(R.string.ios_ad_blocker_allowlist_section)) {
                editor(value = allowlist, minHeight = 80.dp, testTag = "adBlockerAllowlistEditor") { allowlist = it }
                note(R.string.ios_ad_blocker_allowlist_hint)
            }

            // Custom blocklist
            FormSection(header = stringResource(R.string.ios_ad_blocker_custom_block_section)) {
                editor(value = customBlocklist, minHeight = 80.dp, testTag = "adBlockerCustomBlocklistEditor") {
                    customBlocklist = it
                }
                note(R.string.ios_ad_blocker_custom_block_hint)
            }

            // Apply
            FormSection {
                button(
                    text = R.string.ios_ad_blocker_save_apply,
                    centered = true,
                    bold = true,
                    testTag = "adBlockerSaveListsButton"
                ) {
                    onUpdate(
                        settings.copy(
                            adBlockerAllowlist = allowlist,
                            adBlockerCustomBlocklist = customBlocklist
                        ),
                        ReconnectMode.NONE
                    )
                    toast.show(context.getString(R.string.ios_ad_blocker_saved_toast))
                }
            }

            // Notes
            FormSection {
                note(R.string.ios_ad_blocker_live_apply_note)
                note(R.string.ios_ad_blocker_limitation_note)
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}
