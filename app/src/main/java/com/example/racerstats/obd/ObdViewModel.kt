package com.example.racerstats.obd

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.sin

internal class ObdViewModel(app: Application) : AndroidViewModel(app) {
    private val preferences = app.getSharedPreferences("dashboard", Context.MODE_PRIVATE)
    private val selection = MutableLiveData(VehicleProfile.fromKey(preferences.getString("vehicle", null)))
    val vehicle: LiveData<VehicleProfile> = selection
    val currentVehicle get() = checkNotNull(selection.value)

    private val dashboard = MutableStateFlow(Dashboard())
    val state = dashboard.asStateFlow()
    private var job: Job? = null

    fun selectVehicle(profile: VehicleProfile) {
        if (currentVehicle == profile || dashboard.value.isConnectedOrConnecting) return
        val demoActive = dashboard.value.phase == Phase.DEMO
        stop()
        preferences.edit { putString("vehicle", profile.key) }
        selection.value = profile
        if (demoActive) demo()
    }

    fun connect(createLink: () -> ElmLink) {
        stop()
        dashboard.value = Dashboard(Phase.CONNECTING)
        job = viewModelScope.launch {
            monitor(createLink, SystemClock::elapsedRealtime).collect { dashboard.value = it }
        }
    }

    fun demo() {
        stop()
        job = viewModelScope.launch {
            val profile = currentVehicle
            val rpmFactor = when (profile) {
                VehicleProfile.GHIBLI -> 36
                VehicleProfile.TURBO_992 -> 48
                VehicleProfile.NA_992 -> 68
            }
            val start = SystemClock.elapsedRealtime()
            while (true) {
                val t = (SystemClock.elapsedRealtime() - start) / 1000.0
                val speed = 98 + 28 * sin(t / 3)
                val load = sin(t / 3 + 0.85)
                val manifold = if (profile.naturallyAspirated) 65 + 34 * load else 129 + 76 * load
                val data = mapOf(
                    Pid.SPEED to speed, Pid.RPM to speed * rpmFactor,
                    Pid.THROTTLE to 47 + 39 * load, Pid.MAP to manifold, Pid.BARO to 101.0,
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
