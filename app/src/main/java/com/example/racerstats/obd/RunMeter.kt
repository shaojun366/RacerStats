package com.example.racerstats.obd

internal data class EngineRun(
    val startedAt: Long,
    val engine: Engine,
    val runningMs: Long?,
    val ecuSeconds: Long?,
    val latest: Voltage?,
    val zero: Voltage?
)

/** Only a confirmed vehicle may aggregate multiple runs. Keep individual unbound runs separate. */
internal data class RunBook(
    val key: String?,
    val totalMs: Long? = null,
    val recent: List<EngineRun> = emptyList()
) {
    fun append(run: EngineRun): RunBook {
        val total = if (key != null && run.runningMs != null) (totalMs ?: 0L) + run.runningMs else totalMs
        return copy(totalMs = total, recent = listOf(run) + recent.take(11))
    }
}

/** One real connection. Only deltas between consecutive fresh running samples count. */
internal class RunMeter {
    var runningMs: Long? = null
        private set
    var latest: Voltage? = null
        private set
    var zero: Voltage? = null
        private set
    private var previous: Long? = null
    val isRunning get() = previous != null

    fun update(readings: Readings) {
        readings.supply?.let {
            latest = it
            if (it.zeroRpm) zero = it
        }
        val rpm = readings.values[Pid.RPM]
        val at = readings.rpmAtMs
        if (at != null && rpm != null && runningMs == null) runningMs = 0L
        // Conservative passenger-car estimate to ignore cranking and ignition-only time.
        val running = at?.takeIf { rpm != null && rpm >= RUNNING_RPM }
        val last = previous
        if (last != null && running != null && running - last in 1..Samples.FAST_TTL_MS) {
            runningMs = (runningMs ?: 0L) + (running - last)
        }
        previous = running
    }

    companion object { const val RUNNING_RPM = 400 }
}
