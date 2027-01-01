package com.example.racerstats.obd

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import com.example.racerstats.R
import com.example.racerstats.appearance.skinBad
import com.example.racerstats.appearance.skinGood
import com.example.racerstats.appearance.skinMuted
import com.example.racerstats.appearance.skinPrimary
import com.example.racerstats.appearance.skinSecondary
import com.example.racerstats.appearance.skinWarning
import com.example.racerstats.databinding.FragmentObdBinding
import com.example.racerstats.databinding.ItemObdBandBinding
import com.example.racerstats.databinding.ItemObdMetricBinding
import java.util.Locale
import kotlin.math.roundToInt

private fun ItemObdMetricBinding.setup(title: Int, symbol: Int, suffix: String, @ColorInt color: Int) {
    label.setText(title)
    val glyph = ContextCompat.getDrawable(root.context, symbol)?.mutate()
    val side = (16 * root.resources.displayMetrics.density).roundToInt()
    glyph?.setBounds(0, 0, side, side)
    glyph?.setTint(color)
    label.setCompoundDrawablesRelative(glyph, null, null, null)
    unit.text = suffix
}

private val FragmentObdBinding.narrowVoltage: Boolean get() = root.resources.configuration.run {
    screenWidthDp < if (orientation == Configuration.ORIENTATION_LANDSCAPE) 640 else 360
}

internal fun FragmentObdBinding.setupMetrics() {
    val ctx = root.context
    metrics.obdBoost.setup(R.string.obd_boost, R.drawable.ic_obd_boost, "bar", ctx.skinPrimary)
    metrics.obdPressurePeak.setup(R.string.obd_boost_peak, R.drawable.ic_obd_peak, "bar", ctx.skinPrimary)
    metrics.obdFlow.setup(R.string.obd_flow, R.drawable.ic_obd_flow, "g/s", ctx.skinSecondary)
    metrics.obdAdvance.setup(R.string.obd_advance, R.drawable.ic_obd_spark, "°", ctx.skinSecondary)
    metrics.obdThrottle.level.progressTintList = ColorStateList.valueOf(ctx.skinPrimary)
    metrics.obdLoad.level.progressTintList = ColorStateList.valueOf(ctx.skinSecondary)
    metrics.obdLoad.bandLabel.setText(R.string.obd_load)
    metrics.obdCoolant.setup(R.string.obd_coolant, R.drawable.ic_obd_coolant, "°C", ctx.skinWarning)
    metrics.obdOil.setup(R.string.obd_oil, R.drawable.ic_obd_oil, "°C", ctx.skinWarning)
    metrics.obdIntake.setup(R.string.obd_intake, R.drawable.ic_obd_intake, "°C", ctx.skinSecondary)
    metrics.obdVoltage.setup(R.string.obd_voltage, R.drawable.ic_obd_voltage, "V", ctx.skinSecondary)
    metrics.obdVoltage.label.setTextColor(ctx.skinPrimary)
    if (narrowVoltage) {
        metrics.obdVoltage.label.setCompoundDrawablesRelative(null, null, null, null)
        metrics.obdVoltage.root.setPaddingRelative((6 * root.resources.displayMetrics.density).roundToInt(), 0, 0, 0)
    }
}

private fun TextView.show(value: String) {
    if (text.toString() != value) text = value
}

private fun TextView.number(value: Double?, format: String = "%.0f") {
    show(if (value == null) context.getString(R.string.obd_missing) else String.format(Locale.US, format, value))
}

private fun ItemObdBandBinding.update(sample: Double?) {
    bandValue.number(sample)
    level.progress = sample?.roundToInt()?.coerceIn(0, 100) ?: 0
}

private fun TextView.peak(value: Double?) {
    val text = value?.roundToInt()?.toString() ?: context.getString(R.string.obd_missing)
    show(context.getString(R.string.obd_peak, text))
}

internal fun FragmentObdBinding.render(state: Dashboard) {
    val ctx = root.context
    val values = state.readings.values
    val demo = state.phase == Phase.DEMO
    val active = state.isConnectedOrConnecting
    val status = when (state.phase) {
        Phase.IDLE -> R.string.obd_idle
        Phase.DEMO -> R.string.obd_demo_status
        Phase.CONNECTING -> R.string.obd_connecting
        Phase.SEARCHING -> R.string.obd_searching
        Phase.LIVE -> R.string.obd_live
        Phase.ERROR -> R.string.obd_error
    }
    val color = when (state.phase) {
        Phase.DEMO -> ctx.skinWarning
        Phase.LIVE -> ctx.skinGood
        Phase.ERROR -> ctx.skinBad
        Phase.IDLE -> ctx.skinMuted
        else -> ctx.skinSecondary
    }
    cluster.obdStatus.show(ctx.getString(status))
    cluster.vehicleName.show(ctx.getString(state.profileLabel))
    cluster.obdStatus.setTextColor(color)
    obdHint.show(ctx.hintFor(state))
    obdHint.setTextColor(when {
        state.profile.atLimit(values[Pid.RPM]) -> ctx.skinBad
        demo || state.issue != null -> color
        else -> ctx.skinMuted
    })
    actions.obdConnect.show(ctx.getString(if (active) R.string.obd_disconnect else R.string.obd_connect))
    actions.obdDemo.show(ctx.getString(if (demo) R.string.obd_stop_demo else R.string.obd_demo))
    actions.obdDemo.isEnabled = !active
    actions.obdDemo.alpha = if (active) 0.4f else 1f
    root.keepScreenOn = state.phase == Phase.LIVE
    cluster.resetPeaks.isEnabled = demo || state.phase == Phase.LIVE
    cluster.resetPeaks.alpha = if (cluster.resetPeaks.isEnabled) 1f else 0.45f
    cluster.tach.showRpm(values[Pid.RPM], state.peaks, state.profile)
    if (cluster.obdRpm.currentTextColor != cluster.tach.rpmColor) {
        cluster.obdRpm.setTextColor(cluster.tach.rpmColor)
    }
    cluster.speedPeak.peak(state.peaks.speed)
    cluster.rpmPeak.peak(state.peaks.rpm)
    cluster.obdSpeed.number(values[Pid.SPEED])
    cluster.obdRpm.number(values[Pid.RPM])
    val pressure = state.readings.pressure
    val absolute = pressure is Pressure.Manifold ||
        (pressure == null && Pid.MAP in state.supported && Pid.BARO !in state.supported)
    metrics.obdBoost.label.show(ctx.getString(if (absolute) R.string.obd_manifold else R.string.obd_boost))
    val unit = if (absolute) "kPa" else "bar"
    metrics.obdBoost.unit.show(unit)
    metrics.obdPressurePeak.unit.show(unit)
    metrics.obdPressurePeak.label.show(ctx.getString(
        if (absolute) R.string.obd_manifold_peak else R.string.obd_boost_peak
    ))
    when (pressure) {
        is Pressure.Boost -> metrics.obdBoost.value.number(pressure.bar, "%+.2f")
        is Pressure.Manifold -> metrics.obdBoost.value.number(pressure.kpa)
        null -> metrics.obdBoost.value.number(null)
    }
    if (absolute) metrics.obdPressurePeak.value.number(state.peaks.manifoldKpa)
    else metrics.obdPressurePeak.value.number(state.peaks.boostBar, "%+.2f")
    val relative = Pid.RELATIVE_THROTTLE in state.supported
    metrics.obdThrottle.bandLabel.show(ctx.getString(if (relative) R.string.obd_relative_throttle else R.string.obd_throttle))
    metrics.obdThrottle.update(values[if (relative) Pid.RELATIVE_THROTTLE else Pid.THROTTLE])
    metrics.obdLoad.update(values[Pid.LOAD])
    metrics.obdAdvance.value.number(values[Pid.ADVANCE], "%+.1f")
    metrics.obdFlow.value.number(values[Pid.MAF], "%.2f")
    metrics.obdCoolant.value.number(values[Pid.COOLANT])
    metrics.obdOil.value.number(values[Pid.OIL])
    metrics.obdIntake.value.number(values[Pid.INTAKE])
    val adapter = state.readings.adapterVolts
    val voltageLabel = when {
        narrowVoltage && adapter != null -> R.string.obd_short_adapter_voltage
        narrowVoltage -> R.string.obd_short_voltage
        adapter != null -> R.string.obd_adapter_voltage
        else -> R.string.obd_voltage
    }
    metrics.obdVoltage.label.show(ctx.getString(voltageLabel))
    if (adapter == null) metrics.obdVoltage.value.number(values[Pid.VOLTAGE], "%.2f")
    else metrics.obdVoltage.value.number(adapter, "%.1f")
}

private fun Context.hintFor(state: Dashboard): String = when (state.phase) {
    Phase.IDLE -> getString(R.string.obd_hint)
    Phase.DEMO -> rpmReference(state)?.let { getString(R.string.vehicle_demo_hint, it) }
        ?: getString(R.string.obd_demo_hint)
    Phase.LIVE -> rpmReference(state)?.let {
        getString(R.string.vehicle_live_hint, state.readings.values.size, state.supported.size, it)
    } ?: getString(R.string.obd_live_hint, state.readings.values.size, state.supported.size)
    Phase.CONNECTING -> getString(R.string.obd_connect_hint)
    Phase.SEARCHING -> getString(if (state.supported.isEmpty()) R.string.obd_search_hint else R.string.obd_wait_hint)
    Phase.ERROR -> getString(when (state.issue) {
        Issue.ADAPTER -> R.string.obd_err_adapter
        Issue.NO_ECU -> R.string.obd_err_ecu
        Issue.NO_SENSORS -> R.string.obd_err_sensors
        Issue.NO_DATA -> R.string.obd_err_data
        Issue.BLE_PROFILE -> R.string.obd_err_ble_profile
        Issue.NO_WIFI -> R.string.obd_err_wifi
        Issue.TIMEOUT -> R.string.obd_err_timeout
        Issue.PERMISSION -> R.string.obd_err_permission
        Issue.DISCONNECTED -> R.string.obd_err_lost
        else -> R.string.obd_err_connect
    })
}

/** Only reference RPM ranges here. Throttle and measured engine torque may be unknown. */
private fun Context.rpmReference(state: Dashboard): String? {
    val rpm = state.readings.values[Pid.RPM] ?: return null
    val profile = state.profile
    val engine = profile.engine
    if (profile.atLimit(rpm)) {
        val message = when {
            profile.redline != null -> R.string.vehicle_in_red
            engine.dial != null -> R.string.vehicle_in_dial
            else -> R.string.vehicle_at_max
        }
        return getString(message, profile.limit)
    }
    val band = engine.torqueBand ?: return profile.redline?.let { getString(R.string.vehicle_manual_hint, it) }
    if (rpm > band.last) return getString(R.string.vehicle_power_hint, engine.peakPowerRpm)
    val label = if (engine == Engine.GHIBLI_330) R.string.vehicle_overboost_hint else R.string.vehicle_torque_hint
    return getString(label, band.first, band.last)
}
