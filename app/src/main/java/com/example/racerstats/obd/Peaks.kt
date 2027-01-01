package com.example.racerstats.obd

import kotlin.math.ceil

/** One connection or demo run. Keep absolute and relative pressure in separate units. */
internal data class Peaks(
    val rpm: Double? = null,
    val speed: Double? = null,
    val boostBar: Double? = null,
    val manifoldKpa: Double? = null
) {
    // Grow the scale for high-revving engines, and keep it steady when the driver lifts.
    val scaleThousands get() = scaleAtLeast(9)
    fun scaleAtLeast(minimum: Int) = maxOf(minimum, ceil((rpm ?: 0.0) / 1000.0).toInt())

    fun include(readings: Readings) = Peaks(
        maximum(rpm, readings.values[Pid.RPM]),
        maximum(speed, readings.values[Pid.SPEED]),
        maximum(boostBar, readings.boostBar),
        maximum(manifoldKpa, readings.values[Pid.MAP])
    )

    private fun maximum(previous: Double?, current: Double?): Double? = when {
        previous == null -> current
        current == null -> previous
        else -> maxOf(previous, current)
    }
}
