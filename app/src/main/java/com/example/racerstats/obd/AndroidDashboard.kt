package com.example.racerstats.obd

import android.content.Context
import android.widget.TextView
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt
import com.example.racerstats.R
import com.example.racerstats.databinding.FragmentObdBinding
import com.example.racerstats.databinding.ItemObdMetricBinding
import java.util.Locale

private fun ItemObdMetricBinding.setup(title: Int, symbol: Int, suffix: String, color: Int) {
    label.setText(title)
    val glyph = ContextCompat.getDrawable(root.context, symbol)?.mutate()
    val side = (16 * root.resources.displayMetrics.density).roundToInt()
    glyph?.setBounds(0, 0, side, side)
    glyph?.setTint(root.context.getColor(color))
    label.setCompoundDrawablesRelative(glyph, null, null, null)
    unit.text = suffix
}

internal fun FragmentObdBinding.setupMetrics() {
    metrics.obdBoost.setup(R.string.obd_boost, R.drawable.ic_obd_boost, "bar", R.color.obd_green)
    metrics.obdThrottle.setup(R.string.obd_throttle, R.drawable.ic_obd_throttle, "%", R.color.obd_green)
    metrics.obdCoolant.setup(R.string.obd_coolant, R.drawable.ic_obd_coolant, "°C", R.color.obd_orange)
    metrics.obdOil.setup(R.string.obd_oil, R.drawable.ic_obd_oil, "°C", R.color.obd_orange)
    metrics.obdIntake.setup(R.string.obd_intake, R.drawable.ic_obd_intake, "°C", R.color.obd_violet)
    metrics.obdVoltage.setup(R.string.obd_voltage, R.drawable.ic_obd_voltage, "V", R.color.obd_violet)
}

private fun TextView.show(value: String) {
    if (text.toString() != value) text = value
}

private fun TextView.number(value: Double?, format: String = "%.0f") {
    show(if (value == null) context.getString(R.string.obd_missing) else String.format(Locale.US, format, value))
}

internal fun FragmentObdBinding.render(state: Dashboard) {
    val ctx = root.context
    val values = state.readings.values
    val demo = state.phase == Phase.DEMO
    val active = state.phase == Phase.CONNECTING || state.phase == Phase.SEARCHING || state.phase == Phase.LIVE
    val status = when (state.phase) {
        Phase.IDLE -> R.string.obd_idle
        Phase.DEMO -> R.string.obd_demo_status
        Phase.CONNECTING -> R.string.obd_connecting
        Phase.SEARCHING -> R.string.obd_searching
        Phase.LIVE -> R.string.obd_live
        Phase.ERROR -> R.string.obd_error
    }
    val color = when (state.phase) {
        Phase.DEMO -> R.color.obd_orange
        Phase.LIVE -> R.color.obd_green
        Phase.ERROR -> R.color.bad
        Phase.IDLE -> R.color.obd_muted
        else -> R.color.obd_violet
    }
    cluster.obdStatus.show(ctx.getString(status))
    cluster.obdStatus.setTextColor(ctx.getColor(color))
    obdHint.show(ctx.hintFor(state))
    obdHint.setTextColor(ctx.getColor(if (demo || state.issue != null) color else R.color.obd_muted))
    actions.obdConnect.show(ctx.getString(if (active) R.string.obd_disconnect else R.string.obd_connect))
    actions.obdDemo.show(ctx.getString(if (demo) R.string.obd_stop_demo else R.string.obd_demo))
    actions.obdDemo.isEnabled = !active
    actions.obdDemo.alpha = if (active) 0.4f else 1f
    root.keepScreenOn = state.phase == Phase.LIVE
    cluster.tach.showRpm(values[Pid.RPM])
    cluster.obdSpeed.number(values[Pid.SPEED])
    cluster.obdRpm.number(values[Pid.RPM])
    metrics.obdBoost.value.number(state.readings.boostBar, "%+.2f")
    metrics.obdThrottle.value.number(values[Pid.THROTTLE])
    metrics.obdCoolant.value.number(values[Pid.COOLANT])
    metrics.obdOil.value.number(values[Pid.OIL])
    metrics.obdIntake.value.number(values[Pid.INTAKE])
    val adapter = state.readings.adapterVolts
    metrics.obdVoltage.label.show(ctx.getString(if (adapter == null) R.string.obd_voltage else R.string.obd_adapter_voltage))
    if (adapter == null) metrics.obdVoltage.value.number(values[Pid.VOLTAGE], "%.2f")
    else metrics.obdVoltage.value.number(adapter, "%.1f")
}

private fun Context.hintFor(state: Dashboard): String = when (state.phase) {
    Phase.IDLE -> getString(R.string.obd_hint)
    Phase.DEMO -> getString(R.string.obd_demo_hint)
    Phase.LIVE -> getString(R.string.obd_live_hint, state.readings.values.size, state.supported.size)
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
