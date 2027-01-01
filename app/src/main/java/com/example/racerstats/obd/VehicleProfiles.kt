package com.example.racerstats.obd

import android.content.Context
import androidx.core.content.edit
import java.util.UUID

/** Only confirmed choices are persisted. A dongle address is never a vehicle identity. */
internal class VehicleProfiles(context: Context) {
    private val prefs = context.getSharedPreferences("vehicle_profiles", Context.MODE_PRIVATE)

    @Volatile
    var vinSalt: String? = if (prefs.getBoolean("enabled", false)) prefs.getString("salt", null) else null
        private set

    private val bindingKeys get() = prefs.all.keys.filter { it.startsWith("car_") }
    val hasBindings get() = bindingKeys.isNotEmpty()

    fun forgetAll() {
        prefs.edit { bindingKeys.forEach { remove(it) } }
    }

    fun enable(enabled: Boolean) {
        val salt = if (enabled) prefs.getString("salt", null) ?: UUID.randomUUID().toString() else null
        prefs.edit {
            putBoolean("enabled", enabled)
            if (salt != null) putString("salt", salt)
        }
        vinSalt = salt
    }

    fun find(vehicle: VehicleId): VehicleProfile {
        val generic = VehicleProfile()
        if (vinSalt == null || vehicle !is VehicleId.Known) return generic
        val value = prefs.getString("car_${vehicle.key}", null) ?: return generic
        val engine = Engine.entries.find { it.name == value.substringBefore(':') } ?: return generic
        return VehicleProfile.fromInput(engine, value.substringAfter(':')) ?: generic
    }

    fun remember(vehicle: VehicleId, profile: VehicleProfile) {
        if (vinSalt == null || vehicle !is VehicleId.Known) return
        val key = "car_${vehicle.key}"
        prefs.edit {
            if (profile == VehicleProfile()) remove(key)
            else putString(key, "${profile.engine.name}:${profile.redline ?: ""}")
        }
    }
}
