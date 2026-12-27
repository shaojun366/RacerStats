package com.example.racerstats.obd

internal sealed interface Pressure {
    data class Boost(val bar: Double) : Pressure
    data class Manifold(val kpa: Double) : Pressure
}

internal data class Readings(
    val values: Map<Pid, Double> = emptyMap(),
    val adapterVolts: Double? = null
) {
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

internal class Samples {
    private data class Sample(val value: Double, val atMs: Long)
    private val samples = mutableMapOf<Pid, Sample>()

    fun record(pid: Pid, value: Double?, nowMs: Long) {
        if (value == null) samples.remove(pid) else samples[pid] = Sample(value, nowMs)
    }

    fun snapshot(nowMs: Long): Readings = Readings(
        samples.filter { (pid, sample) ->
            val maxAge = if (pid.fast) 3_000L else 15_000L
            nowMs - sample.atMs in 0..maxAge
        }.mapValues { it.value.value }
    )
}
