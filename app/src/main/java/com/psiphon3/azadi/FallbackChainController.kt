package com.psiphon3.azadi

import com.psiphon3.TunnelState
import com.psiphon3.psiphonlibrary.TunnelServiceInteractor
import kotlinx.coroutines.delay
import net.grandcentrix.tray.AppPreferences

data class FallbackStep(
    val protocolSelection: String,
    val beastMode: Boolean,
    val timeoutSeconds: Long,
    /** Only tried after a tunnel came up but the internet check failed (iOS smart recovery). */
    val recoveryOnly: Boolean = false
)

object FallbackChainController {
    private fun autoBeast(recovery: Boolean = false) = FallbackStep("auto", beastMode = true, timeoutSeconds = 120, recoveryOnly = recovery)
    private fun cdn(recovery: Boolean = false) = FallbackStep("cdn_fronting", beastMode = true, timeoutSeconds = 120, recoveryOnly = recovery)
    private fun direct(recovery: Boolean = false) = FallbackStep("direct", beastMode = false, timeoutSeconds = 120, recoveryOnly = recovery)

    /** Transport chain per selection, in the same order as the iOS app. */
    fun stepsFor(protocolSelection: String): List<FallbackStep> = when (protocolSelection) {
        "auto" -> listOf(autoBeast(), cdn(), direct())
        "cdn_fronting" -> listOf(cdn(), autoBeast(), direct())
        "direct" -> listOf(direct())
        else -> emptyList()
    }

    /**
     * Ordered connection attempts.
     *
     * - Smart fallback on (and not Conduit): the transport chain for the selection.
     * - Otherwise: only the user's own selection.
     * - Smart recovery on: extra routes that are tried only when a tunnel connected but the
     *   internet check failed (transport chain, Auto+Beast, Direct).
     */
    fun internetAwareAttemptsFor(settings: AzadiSettings): List<FallbackStep> {
        val seen = LinkedHashSet<Pair<String, Boolean>>()
        val out = ArrayList<FallbackStep>()

        fun add(step: FallbackStep) {
            val key = step.protocolSelection to step.beastMode
            if (seen.add(key)) out.add(step)
        }

        val isConduit = settings.protocolSelection == "conduit"
        val chain = if (settings.smartFallbackChainEnabled && !isConduit) stepsFor(settings.protocolSelection) else emptyList()
        if (chain.isEmpty()) {
            add(FallbackStep(settings.protocolSelection, settings.beastModeEnabled, 120))
        } else {
            chain.forEach(::add)
        }

        if (settings.autoRetryOnNoInternet && !isConduit) {
            stepsFor(settings.protocolSelection).forEach { add(it.copy(recoveryOnly = true)) }
            add(autoBeast(recovery = true))
            add(direct(recovery = true))
        }
        return out
    }

    fun shouldUseChain(settings: AzadiSettings): Boolean {
        if (!settings.smartFallbackChainEnabled) return false
        if (settings.protocolSelection == "conduit") return false
        return stepsFor(settings.protocolSelection).isNotEmpty()
    }

    suspend fun connectWithChain(
        settingsStore: AzadiSettingsStore,
        interactor: TunnelServiceInteractor,
        prefs: AppPreferences,
        protocolKey: String,
        beastKey: String,
        startTunnel: () -> Unit,
        stopTunnel: () -> Unit,
        awaitTunnelState: suspend () -> TunnelState
    ): Boolean {
        val original = settingsStore.load()
        val chain = stepsFor(original.protocolSelection)
        for (step in chain) {
            val trial = original.copy(
                protocolSelection = step.protocolSelection,
                beastModeEnabled = step.beastMode
            )
            settingsStore.save(trial)
            prefs.put(protocolKey, step.protocolSelection)
            prefs.put(beastKey, step.beastMode)

            val stateBeforeStart = awaitTunnelState()
            if (stateBeforeStart.isRunning) {
                stopTunnel()
                delay(1000)
            }
            startTunnel()

            val deadline = System.currentTimeMillis() + step.timeoutSeconds * 1000
            var connected = false
            while (System.currentTimeMillis() < deadline) {
                val state = awaitTunnelState()
                if (state.isRunning && state.connectionData()?.isConnected == true) {
                    connected = true
                    break
                }
                delay(2000)
            }
            if (connected) {
                return true
            }
        }
        settingsStore.save(original)
        prefs.put(protocolKey, original.protocolSelection)
        prefs.put(beastKey, original.beastModeEnabled)
        return false
    }
}
