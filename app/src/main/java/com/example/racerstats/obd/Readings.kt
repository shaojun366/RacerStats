package com.example.racerstats.obd

internal sealed interface Pressure {
    data class Boost(val bar: Double) : Pressure
    data class Manifold(val kpa: Double) : Pressure
}

internal data class Voltage(val volts: Double, val atMs: Long, val adapter: Boolean, val zeroRpm: Boolean)

internal data class Readings(
    val values: Map<Pid, Double> = emptyMap(),
    val supply: Voltage? = null,
    val rpmAtMs: Long? = null
) {
    val adapterVolts get() = supply?.takeIf { it.adapter }?.volts
    val pressure: Pressure?
        get() = boostBar?.let { Pressure.Boost(it) } ?: values[Pid.MAP]?.let { Pressure.Manifold(it) }

    // Gauge pressure in bar. Vacuum is a valid negative reading. Never assume sea level.
    val boostBar: Double?
        get() {
            val manifold = values[Pid.MAP] ?: return null
            val ambient = values[Pid.BARO]?.takeIf { it > 0 } ?: return null
            return (manifold - ambient) / 100.0
        }
}

internal class Samples(private val wallClock: () -> Long = System::currentTimeMillis) {
    private data class Sample(val value: Double, val atMs: Long)
    private val samples = mutableMapOf<Pid, Sample>()
    private var voltage: Voltage? = null
    private var voltageMs = 0L

    fun record(pid: Pid, value: Double?, nowMs: Long) {
        if (value == null) samples.remove(pid) else samples[pid] = Sample(value, nowMs)
        if (pid == Pid.VOLTAGE && (value != null || voltage?.adapter != true)) {
            recordVoltage(value, nowMs, adapter = false)
        }
    }

    fun recordAdapter(value: Double?, nowMs: Long) = recordVoltage(value, nowMs, adapter = true)

    private fun recordVoltage(value: Double?, nowMs: Long, adapter: Boolean) {
        // Associate RPM when voltage was read. A later ignition change must not relabel cached values.
        val rpm = samples[Pid.RPM]?.takeIf { nowMs - it.atMs in 0..FAST_TTL_MS }
        voltage = value?.let { Voltage(it, wallClock(), adapter, rpm?.value == 0.0) }
        voltageMs = nowMs
    }

    fun snapshot(nowMs: Long): Readings {
        val fresh = samples.filter { (pid, sample) ->
            val maxAge = if (pid.fast) FAST_TTL_MS else 15_000L
            nowMs - sample.atMs in 0..maxAge
        }
        val supply = voltage?.takeIf { nowMs - voltageMs in 0..15_000L && fresh.isNotEmpty() }
        return Readings(fresh.mapValues { it.value.value }, supply, fresh[Pid.RPM]?.atMs)
    }

    companion object { const val FAST_TTL_MS = 3_000L }
}
