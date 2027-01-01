package com.example.racerstats.obd

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.sin

internal class ObdViewModel(application: Application) : AndroidViewModel(application) {
    private val profiles = VehicleProfiles(application)
    private val journal = RunJournal(application)
    fun records() = journal.records()
    val automatic get() = profiles.vinSalt != null
    val hasBindings get() = profiles.hasBindings
    private val dashboard = MutableStateFlow(Dashboard())
    val state = dashboard.asStateFlow()
    private var job: Job? = null

    private fun display(frame: Dashboard) {
        val previous = dashboard.value
        val vehicle = if (automatic) frame.vehicle else VehicleId.NotRead
        val next = when (frame.phase) {
            Phase.DEMO, Phase.SEARCHING, Phase.LIVE ->
                frame.copy(
                    peaks = previous.peaks.include(frame.readings),
                    vehicle = vehicle,
                    profile = if (vehicle === previous.vehicle) previous.profile else profiles.find(vehicle)
                )
            else -> frame
        }
        dashboard.value = if (next.phase == Phase.DEMO) next else next.copy(book = journal.observe(next))
    }

    fun setAutomatic(enabled: Boolean) {
        if (automatic == enabled) return
        profiles.enable(enabled)
        val current = dashboard.value
        if (current.isConnectedOrConnecting) {
            if (!enabled) journal.finish()
            dashboard.value = current.copy(vehicle = VehicleId.NotRead, profile = VehicleProfile(),
                book = if (enabled) current.book else null)
        }
    }

    fun forgetAll() {
        journal.forgetConfirmed()
        profiles.forgetAll()
        val current = dashboard.value
        if (automatic && current.vehicle is VehicleId.Known) {
            dashboard.value = current.copy(profile = VehicleProfile(), book = null)
        }
    }

    fun applyProfile(profile: VehicleProfile): Boolean {
        val current = dashboard.value
        if (current.phase == Phase.LIVE) {
            if (automatic && current.vehicle == VehicleId.NotRead) return false
            profiles.remember(current.vehicle, profile)
            if (current.vehicle is VehicleId.Known && current.profile != VehicleProfile() && profile == VehicleProfile()) {
                journal.forgetConfirmed(current.vehicle.key)
                dashboard.value = current.copy(profile = profile, book = null)
                return true
            }
        } else if (current.phase != Phase.DEMO) return false
        val next = current.copy(profile = profile)
        dashboard.value = if (next.phase == Phase.LIVE) next.copy(book = journal.observe(next)) else next
        return true
    }

    fun resetPeaks() {
        val current = dashboard.value
        dashboard.value = current.copy(peaks = Peaks().include(current.readings))
    }

    fun connect(createLink: () -> ElmLink) {
        stop()
        dashboard.value = Dashboard(Phase.CONNECTING)
        job = viewModelScope.launch {
            monitor(createLink, { profiles.vinSalt }, SystemClock::elapsedRealtime).collect { display(it) }
        }
    }

    fun demo(profile: VehicleProfile = VehicleProfile()) {
        stop()
        dashboard.value = Dashboard(Phase.DEMO, profile = profile)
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
        journal.finish()
        dashboard.value = Dashboard()
    }

    override fun onCleared() {
        journal.finish()
        super.onCleared()
    }
}
