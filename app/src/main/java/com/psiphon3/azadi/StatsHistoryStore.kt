package com.psiphon3.azadi

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/** One finished (or failed) connection attempt, kept for the Stats tab. */
data class ConnectionSessionRecord(
    val id: String = UUID.randomUUID().toString(),
    val attemptStartedAt: Long,
    /** Null when the attempt never reached connected. */
    val connectedAt: Long?,
    val endedAt: Long,
    val tunnelProtocol: String,
    val countryCode: String,
    val bytesDown: Long,
    val bytesUp: Long
) {
    val succeeded: Boolean get() = connectedAt != null
    val durationSeconds: Long get() = connectedAt?.let { ((endedAt - it) / 1000).coerceAtLeast(0) } ?: 0
    val timeToConnectSeconds: Double? get() = connectedAt?.let { ((it - attemptStartedAt) / 1000.0).coerceAtLeast(0.0) }
}

data class DailyUsage(val day: String, val bytesDown: Long, val bytesUp: Long)

data class SpeedSample(val time: Long, val down: Long, val up: Long)

data class LatencySample(val time: Long, val milliseconds: Int)

enum class StatsStatus { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

data class StatsSnapshot(
    val status: StatsStatus = StatsStatus.DISCONNECTED,
    val speedSamples: List<SpeedSample> = emptyList(),
    val latencySamples: List<LatencySample> = emptyList(),
    val dailyUsage: List<DailyUsage> = emptyList(),
    val sessions: List<ConnectionSessionRecord> = emptyList(),
    val sessionPeakDown: Long = 0,
    val sessionPeakUp: Long = 0,
    val speedChartScale: Double = 50_000.0,
    val sessionDurationSeconds: Long = 0,
    val currentSessionDown: Long = 0,
    val currentSessionUp: Long = 0,
    val lifetimeDown: Long = 0,
    val lifetimeUp: Long = 0
) {
    val averageLatency: Int?
        get() = if (latencySamples.isEmpty()) null else latencySamples.sumOf { it.milliseconds } / latencySamples.size

    val successRate: Double?
        get() = if (sessions.isEmpty()) null else sessions.count { it.succeeded }.toDouble() / sessions.size

    val averageTimeToConnect: Double?
        get() {
            val values = sessions.mapNotNull { it.timeToConnectSeconds }
            return if (values.isEmpty()) null else values.sum() / values.size
        }

    val totalProtectedSeconds: Long
        get() = sessions.sumOf { it.durationSeconds } +
            (if (status == StatsStatus.CONNECTED) sessionDurationSeconds else 0)

    /** Successful sessions per tunnel protocol, most used first. */
    val protocolBreakdown: List<Pair<String, Int>>
        get() = sessions.filter { it.succeeded }
            .groupingBy {
                if (it.tunnelProtocol.isBlank()) "—" else ConnectedTunnelProtocolParser.displayName(it.tunnelProtocol)
            }
            .eachCount()
            .toList()
            .sortedByDescending { it.second }

    val lastSevenDays: List<DailyUsage>
        get() {
            val calendar = Calendar.getInstance()
            return (6 downTo 0).map { offset ->
                val day = (calendar.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
                val key = StatsHistoryStore.dayKey(day.time)
                dailyUsage.firstOrNull { it.day == key } ?: DailyUsage(key, 0, 0)
            }
        }
}

/**
 * Records live speed, ping, per-day usage and connection sessions once per second for the
 * Stats tab (port of the iOS `StatsHistoryStore`). History is persisted; live samples are
 * kept in memory only.
 */
object StatsHistoryStore {
    private const val PREFS = "azadi_stats_history"
    private const val DAILY_KEY = "stats_daily_usage_json"
    private const val SESSIONS_KEY = "stats_sessions_json"
    private const val MAX_SPEED_SAMPLES = 120
    private const val MAX_LATENCY_SAMPLES = 60
    private const val MAX_SESSIONS = 100
    private const val MAX_DAYS = 30
    private const val SPEED_WINDOW = 3
    private const val SCALE_WINDOW = 20
    private const val MINIMUM_CHART_SCALE = 4_000.0

    private val _state = MutableStateFlow(StatsSnapshot())
    val state: StateFlow<StatsSnapshot> = _state.asStateFlow()

    private var prefs: SharedPreferences? = null
    private val speedSamples = ArrayDeque<SpeedSample>()
    private val latencySamples = ArrayDeque<LatencySample>()
    private var dailyUsage = mutableListOf<DailyUsage>()
    private var sessions = mutableListOf<ConnectionSessionRecord>()
    private var status = StatsStatus.DISCONNECTED
    private var sessionPeakDown = 0L
    private var sessionPeakUp = 0L
    private var speedChartScale = 50_000.0
    private var lastBytesDown: Long? = null
    private var lastBytesUp: Long? = null
    private var speedBaselineDown: Long? = null
    private var speedBaselineUp: Long? = null
    private val recentDeltas = ArrayDeque<Pair<Long, Long>>()
    private var attemptStartedAt: Long? = null
    private var openSession: ConnectionSessionRecord? = null
    private var ticksSincePersist = 0

    private val dayFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    @Synchronized
    fun dayKey(date: Date): String = dayFormatter.format(date)

    @Synchronized
    fun dateForDay(day: String): Date? = runCatching { dayFormatter.parse(day) }.getOrNull()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        dailyUsage = loadDaily(p.getString(DAILY_KEY, null))
        sessions = loadSessions(p.getString(SESSIONS_KEY, null))
        publish(0, 0, 0)
    }

    /**
     * Called once per second from the UI process.
     *
     * @param lifetimeDown cumulative download bytes (never decreases except on reset)
     * @param sessionSeconds seconds since the tunnel connected (0 when not connected)
     */
    @Synchronized
    fun tick(
        newStatus: StatsStatus,
        lifetimeDown: Long,
        lifetimeUp: Long,
        sessionSeconds: Long,
        tunnelProtocol: String,
        countryCode: String
    ) {
        val now = System.currentTimeMillis()
        trackSession(status, newStatus, lifetimeDown, lifetimeUp, now, sessionSeconds, tunnelProtocol, countryCode)
        status = newStatus
        val connected = newStatus == StatsStatus.CONNECTED

        val (down, up) = smoothedSpeed(lifetimeDown, lifetimeUp, connected)
        speedSamples.addLast(SpeedSample(now, down, up))
        while (speedSamples.size > MAX_SPEED_SAMPLES) speedSamples.removeFirst()
        updateSpeedChartScale()
        if (connected) {
            sessionPeakDown = maxOf(sessionPeakDown, down)
            sessionPeakUp = maxOf(sessionPeakUp, up)
        }

        accumulateDailyUsage(lifetimeDown, lifetimeUp, now)
        ticksSincePersist++
        if (ticksSincePersist >= 15) {
            ticksSincePersist = 0
            saveDaily()
        }
        publish(lifetimeDown, lifetimeUp, sessionSeconds)
    }

    @Synchronized
    fun recordLatency(milliseconds: Long) {
        if (milliseconds < 0 || status != StatsStatus.CONNECTED) return
        latencySamples.addLast(LatencySample(System.currentTimeMillis(), milliseconds.toInt()))
        while (latencySamples.size > MAX_LATENCY_SAMPLES) latencySamples.removeFirst()
        _state.value = _state.value.copy(latencySamples = latencySamples.toList())
    }

    private fun publish(lifetimeDown: Long, lifetimeUp: Long, sessionSeconds: Long) {
        val session = openSession
        _state.value = StatsSnapshot(
            status = status,
            speedSamples = speedSamples.toList(),
            latencySamples = latencySamples.toList(),
            dailyUsage = dailyUsage.toList(),
            sessions = sessions.toList(),
            sessionPeakDown = sessionPeakDown,
            sessionPeakUp = sessionPeakUp,
            speedChartScale = speedChartScale,
            sessionDurationSeconds = sessionSeconds,
            currentSessionDown = session?.let { (lifetimeDown - it.bytesDown).coerceAtLeast(0) } ?: 0,
            currentSessionUp = session?.let { (lifetimeUp - it.bytesUp).coerceAtLeast(0) } ?: 0,
            lifetimeDown = lifetimeDown,
            lifetimeUp = lifetimeUp
        )
    }

    /** Byte counters arrive in bursts; speed is the delta averaged over the last few seconds. */
    private fun smoothedSpeed(bytesDown: Long, bytesUp: Long, connected: Boolean): Pair<Long, Long> {
        val baseDown = speedBaselineDown
        val baseUp = speedBaselineUp
        speedBaselineDown = bytesDown
        speedBaselineUp = bytesUp
        if (!connected || baseDown == null || baseUp == null) {
            recentDeltas.clear()
            return 0L to 0L
        }
        recentDeltas.addLast((bytesDown - baseDown).coerceAtLeast(0) to (bytesUp - baseUp).coerceAtLeast(0))
        while (recentDeltas.size > SPEED_WINDOW) recentDeltas.removeFirst()
        val count = recentDeltas.size
        return recentDeltas.sumOf { it.first } / count to recentDeltas.sumOf { it.second } / count
    }

    private fun updateSpeedChartScale() {
        val recentPeak = speedSamples.toList().takeLast(SCALE_WINDOW)
            .maxOfOrNull { maxOf(it.down, it.up).toDouble() } ?: 0.0
        val target = maxOf(recentPeak * 1.25, MINIMUM_CHART_SCALE)
        speedChartScale = if (target > speedChartScale) target else speedChartScale * 0.8 + target * 0.2
    }

    /** Cumulative counters only grow; a decrease means a reset, which is skipped. */
    private fun accumulateDailyUsage(bytesDown: Long, bytesUp: Long, now: Long) {
        val lastDown = lastBytesDown
        val lastUp = lastBytesUp
        lastBytesDown = bytesDown
        lastBytesUp = bytesUp
        if (lastDown == null || lastUp == null) return
        val down = (bytesDown - lastDown).coerceAtLeast(0)
        val up = (bytesUp - lastUp).coerceAtLeast(0)
        if (down == 0L && up == 0L) return
        val key = dayFormatter.format(Date(now))
        val index = dailyUsage.indexOfFirst { it.day == key }
        if (index >= 0) {
            val current = dailyUsage[index]
            dailyUsage[index] = current.copy(bytesDown = current.bytesDown + down, bytesUp = current.bytesUp + up)
        } else {
            dailyUsage.add(DailyUsage(key, down, up))
            dailyUsage.sortBy { it.day }
            while (dailyUsage.size > MAX_DAYS) dailyUsage.removeAt(0)
        }
    }

    private fun trackSession(
        old: StatsStatus,
        new: StatsStatus,
        bytesDown: Long,
        bytesUp: Long,
        now: Long,
        sessionSeconds: Long,
        tunnelProtocol: String,
        countryCode: String
    ) {
        when (new) {
            StatsStatus.CONNECTING -> {
                if (attemptStartedAt == null && openSession == null) attemptStartedAt = now
            }
            StatsStatus.CONNECTED -> {
                val session = openSession
                if (session == null) {
                    val connectedAt = now - sessionSeconds * 1000
                    openSession = ConnectionSessionRecord(
                        attemptStartedAt = attemptStartedAt ?: connectedAt,
                        connectedAt = connectedAt,
                        endedAt = now,
                        tunnelProtocol = tunnelProtocol,
                        countryCode = countryCode,
                        // Counters at connect; replaced by the difference when the session ends.
                        bytesDown = bytesDown,
                        bytesUp = bytesUp
                    )
                    attemptStartedAt = null
                    sessionPeakDown = 0
                    sessionPeakUp = 0
                    latencySamples.clear()
                } else if (session.tunnelProtocol.isBlank() || session.countryCode.isBlank()) {
                    openSession = session.copy(
                        tunnelProtocol = session.tunnelProtocol.ifBlank { tunnelProtocol },
                        countryCode = session.countryCode.ifBlank { countryCode }
                    )
                }
            }
            StatsStatus.DISCONNECTED, StatsStatus.ERROR -> {
                val session = openSession
                val started = attemptStartedAt
                if (session != null) {
                    record(
                        session.copy(
                            bytesDown = (bytesDown - session.bytesDown).coerceAtLeast(0),
                            bytesUp = (bytesUp - session.bytesUp).coerceAtLeast(0),
                            endedAt = now
                        )
                    )
                    openSession = null
                } else if (started != null && old == StatsStatus.CONNECTING) {
                    record(
                        ConnectionSessionRecord(
                            attemptStartedAt = started,
                            connectedAt = null,
                            endedAt = now,
                            tunnelProtocol = "",
                            countryCode = "",
                            bytesDown = 0,
                            bytesUp = 0
                        )
                    )
                    attemptStartedAt = null
                } else if (old != StatsStatus.CONNECTING) {
                    attemptStartedAt = null
                }
            }
        }
    }

    private fun record(session: ConnectionSessionRecord) {
        sessions.add(0, session)
        while (sessions.size > MAX_SESSIONS) sessions.removeAt(sessions.size - 1)
        saveSessions()
        saveDaily()
    }

    // region Persistence

    private fun saveDaily() {
        val array = JSONArray()
        dailyUsage.forEach {
            array.put(JSONObject().put("day", it.day).put("bytesDown", it.bytesDown).put("bytesUp", it.bytesUp))
        }
        prefs?.edit()?.putString(DAILY_KEY, array.toString())?.apply()
    }

    private fun saveSessions() {
        val array = JSONArray()
        sessions.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id)
                    .put("attemptStartedAt", it.attemptStartedAt)
                    .put("connectedAt", it.connectedAt ?: JSONObject.NULL)
                    .put("endedAt", it.endedAt)
                    .put("tunnelProtocol", it.tunnelProtocol)
                    .put("countryCode", it.countryCode)
                    .put("bytesDown", it.bytesDown)
                    .put("bytesUp", it.bytesUp)
            )
        }
        prefs?.edit()?.putString(SESSIONS_KEY, array.toString())?.apply()
    }

    private fun loadDaily(raw: String?): MutableList<DailyUsage> {
        val out = mutableListOf<DailyUsage>()
        if (raw.isNullOrBlank()) return out
        runCatching {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                out.add(DailyUsage(o.getString("day"), o.optLong("bytesDown"), o.optLong("bytesUp")))
            }
        }
        return out
    }

    private fun loadSessions(raw: String?): MutableList<ConnectionSessionRecord> {
        val out = mutableListOf<ConnectionSessionRecord>()
        if (raw.isNullOrBlank()) return out
        runCatching {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                out.add(
                    ConnectionSessionRecord(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        attemptStartedAt = o.optLong("attemptStartedAt"),
                        connectedAt = if (o.isNull("connectedAt")) null else o.optLong("connectedAt"),
                        endedAt = o.optLong("endedAt"),
                        tunnelProtocol = o.optString("tunnelProtocol"),
                        countryCode = o.optString("countryCode"),
                        bytesDown = o.optLong("bytesDown"),
                        bytesUp = o.optLong("bytesUp")
                    )
                )
            }
        }
        return out
    }

    // endregion
}
