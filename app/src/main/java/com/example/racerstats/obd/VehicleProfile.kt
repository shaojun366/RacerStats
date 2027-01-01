package com.example.racerstats.obd

/** Markings read from a dial are independent of the manufacturer maximum or ECU cut-off. */
internal data class Dial(val redStart: Int, val fullScale: Int)

/** See docs/vehicle-profiles.md for factory references and dial provenance. */
internal enum class Engine(
    val torqueBand: IntRange? = null,
    val peakPowerRpm: Int? = null,
    val maxRpm: Int? = null,
    val dial: Dial? = null
) {
    GENERIC,
    GHIBLI_330(1750..4500, 5000, dial = Dial(6500, 8000)), // Torque band in overboost.
    CARRERA_S_1(2300..5000, 6500, 7500),
    CARRERA_S_2(2200..6000, 6500, 7500);

    val markRange get() = 1500..(maxRpm ?: 16000)
}

internal data class VehicleProfile(val engine: Engine = Engine.GENERIC, val redline: Int? = null) {
    init {
        require(redline == null || redline in engine.markRange)
    }

    val limit = redline ?: engine.dial?.redStart ?: engine.maxRpm

    fun scaleThousands(peaks: Peaks): Int {
        if (engine == Engine.GENERIC && redline == null) return peaks.scaleThousands
        engine.dial?.let {
            // Preserve marks beyond the dial that were allowed in earlier versions.
            if (redline == null || redline <= it.fullScale) return it.fullScale / 1000
        }
        // Leave at least half a division above an entered mark. Keep model references visible.
        val minimum = if (engine == Engine.GENERIC) 0 else 8
        val markedScale = ((limit ?: 0) + 1499) / 1000
        return peaks.scaleAtLeast(maxOf(minimum, markedScale))
    }

    fun inTorqueBand(rpm: Double?): Boolean {
        val band = engine.torqueBand ?: return false
        return rpm != null && rpm >= band.first && rpm <= band.last
    }

    fun atLimit(rpm: Double?): Boolean = rpm != null && limit != null && rpm >= limit

    companion object {
        fun fromInput(engine: Engine, mark: String): VehicleProfile? {
            if (mark.isBlank()) return VehicleProfile(engine)
            val rpm = mark.trim().toIntOrNull() ?: return null
            return if (rpm in engine.markRange) VehicleProfile(engine, rpm) else null
        }
    }
}
