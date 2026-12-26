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

    fun connect(createLink: () -> ElmLink) {
        stop()
        job = viewModelScope.launch {
            monitor(createLink, SystemClock::elapsedRealtime).collect { dashboard.value = it }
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
                val data = mapOf(
                    Pid.SPEED to speed, Pid.RPM to speed * 36,
                    Pid.THROTTLE to 47 + 39 * load, Pid.MAP to 129 + 76 * load, Pid.BARO to 101.0,
                    Pid.COOLANT to 91 + 2 * sin(t / 14), Pid.OIL to 103 + 3 * sin(t / 11),
                    Pid.INTAKE to 34 + 4 * sin(t / 7), Pid.VOLTAGE to 13.9 + 0.2 * sin(t)
                )
                dashboard.value = Dashboard(Phase.DEMO, Readings(data), data.keys)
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
