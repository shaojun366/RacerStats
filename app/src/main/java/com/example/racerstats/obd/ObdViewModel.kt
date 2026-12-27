package com.example.racerstats.obd

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.sin

internal class ObdViewModel : ViewModel() {
    private val dashboard = MutableStateFlow(Dashboard())
    val state = dashboard.asStateFlow()
    private var job: Job? = null

    private fun display(frame: Dashboard) {
        dashboard.value = when (frame.phase) {
            Phase.DEMO, Phase.SEARCHING, Phase.LIVE ->
                frame.copy(peaks = dashboard.value.peaks.include(frame.readings))
            else -> frame
        }
    }

    fun resetPeaks() {
        val current = dashboard.value
        dashboard.value = current.copy(peaks = Peaks().include(current.readings))
    }

    fun connect(createLink: () -> ElmLink) {
        stop()
        dashboard.value = Dashboard(Phase.CONNECTING)
        job = viewModelScope.launch {
            monitor(createLink, SystemClock::elapsedRealtime).collect { display(it) }
        }
    }

    fun demo() {
        stop()
        job = viewModelScope.launch {
            val start = SystemClock.elapsedRealtime()
            while (true) {
                val t = (SystemClock.elapsedRealtime() - start) / 1000.0
                val speed = 98 + 28 * sin(t / 3)
                val load = sin(t / 3 + 0.85)
                val manifold = 129 + 76 * load
                val rpm = speed * 49 + 620 * sin(t / 1.5)
                val engineLoad = 59 + 36 * sin(t / 3 + 0.58)
                val data = mapOf(
                    Pid.SPEED to speed, Pid.RPM to rpm,
                    Pid.LOAD to engineLoad, Pid.ADVANCE to 21 - 12 * load,
                    Pid.MAF to 12.0 + rpm * engineLoad / 2900.0,
                    Pid.THROTTLE to 47 + 39 * load, Pid.MAP to manifold, Pid.BARO to 101.0,
                    Pid.COOLANT to 91 + 2 * sin(t / 14), Pid.OIL to 103 + 3 * sin(t / 11),
                    Pid.INTAKE to 34 + 4 * sin(t / 7), Pid.VOLTAGE to 13.9 + 0.2 * sin(t)
                )
                display(Dashboard(Phase.DEMO, Readings(data), data.keys))
                delay(150)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        dashboard.value = Dashboard()
    }
}
