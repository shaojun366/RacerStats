package com.example.racerstats.obd

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.racerstats.R

/** A manually selected instrument configuration. The ECU supplies the actual PID list. */
internal enum class VehicleProfile(
    val key: String,
    @StringRes val label: Int,
    @StringRes val manufacturer: Int,
    @StringRes val model: Int,
    @DrawableRes val artwork: Int
) {
    GHIBLI(
        "ghibli_2015", R.string.vehicle_ghibli, R.string.obd_vehicle,
        R.string.obd_model, R.drawable.skin_gt
    ),
    TURBO_992(
        "992_turbo", R.string.vehicle_992_turbo, R.string.vehicle_porsche,
        R.string.vehicle_911_turbo, R.drawable.skin_gt_992
    ),
    NA_992(
        "992_na", R.string.vehicle_992_na, R.string.vehicle_porsche,
        R.string.vehicle_911_na, R.drawable.skin_gt_992
    );

    val naturallyAspirated get() = this == NA_992
    val scaleThousands get() = if (this == GHIBLI) 8 else 9

    fun pressure(readings: Readings): Double? =
        if (naturallyAspirated) readings.values[Pid.MAP] else readings.boostBar

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: GHIBLI
    }
}
