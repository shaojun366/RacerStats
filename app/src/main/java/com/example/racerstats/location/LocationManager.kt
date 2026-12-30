package com.example.racerstats.location

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager as AndroidGps
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

data class ReceiverState(
    val mode: GpsMode,
    val hasDevice: Boolean,
    val running: Boolean = false,
    val link: DragyLink = DragyLink.OFF,
    val source: LocationManager.Source? = null,
    val phoneError: Boolean = false
)

/** Main-thread owner of one GPS stream shared by timing and recording, never by the OBD transport. */
@Singleton
class LocationManager @Inject constructor(@ApplicationContext private val context: Context) {
    enum class Owner { LIVE, RECORDING }
    enum class Source { DRAGY_PRO, PHONE_GPS }

    data class LocationData(
        val timestamp: Long, // Android elapsedRealtime, milliseconds
        val latitude: Double,
        val longitude: Double,
        val speed: Float, // m/s
        val accuracy: Float, // metres
        val altitude: Double,
        val bearing: Float,
        val source: Source,
        val satellites: Int? = null,
        val stream: Long = 0
    )

    private val prefs = context.getSharedPreferences("gps_receiver", Context.MODE_PRIVATE)
    private val phone = context.getSystemService(Context.LOCATION_SERVICE) as AndroidGps
    private var address = prefs.getString("address", null)?.takeIf { BluetoothAdapter.checkBluetoothAddress(it) }
    private var mode = GpsMode.entries.firstOrNull { it.name == prefs.getString("mode", null) && address != null }
        ?: GpsMode.PHONE
    val allowFallback: Boolean get() = prefs.getBoolean("fallback", true)
    val rememberedDevice: String? get() = address?.takeLast(5)
    val inUseByRecorder: Boolean get() = Owner.RECORDING in owners
    private val selector = FixSelector(mode)
    private val owners = mutableSetOf<Owner>()
    private val handler = Handler(Looper.getMainLooper())
    private var radio: DragyBle? = null
    private var link = DragyLink.OFF
    private var retryMs = 3_000L
    private var distinctName = prefs.getString("name", null)
    private var lookup: ReceiverScan? = null
    private val reconnect = Runnable { rediscover() }
    private var phoneStarted = false
    private var phoneError = false
    private var gnssRegistered = false
    private var visible = 0
    private var used = 0
    private var previous: LocationData? = null
    private val times = ArrayDeque<Long>()
    private var lastStatsAt = 0L
    private val _receiver = MutableLiveData(ReceiverState(mode, address != null))
    val receiver: LiveData<ReceiverState> = _receiver
    private val _gnssData = MutableLiveData(GnssData(0, 0, 0f, 0f))
    val gnssData: LiveData<GnssData> = _gnssData
    private val fixes = MutableSharedFlow<LocationData>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val locationUpdates = fixes.asSharedFlow()

    private val gnssCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            if (!phoneStarted) return
            visible = status.satelliteCount
            used = (0 until visible).count { status.usedInFix(it) }
            if (selector.active != Source.DRAGY_PRO) publishStats()
        }
    }

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (!phoneStarted) return
            receive(LocationData(
                location.elapsedRealtimeNanos / 1_000_000, location.latitude, location.longitude,
                if (location.hasSpeed()) location.speed else Float.NaN, location.accuracy,
                location.altitude, location.bearing, Source.PHONE_GPS
            ))
        }
        override fun onProviderDisabled(provider: String) {
            if (phoneStarted) { phoneError = true; publishState() }
        }
        override fun onProviderEnabled(provider: String) {
            if (phoneStarted) { phoneError = false; publishState() }
        }
        @Deprecated("Required on API 26")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    private val checkFreshness = object : Runnable {
        override fun run() {
            if (owners.isEmpty()) return
            selector.expire(SystemClock.elapsedRealtime())
            publishState()
            handler.postDelayed(this, 250)
        }
    }

    fun startUpdates(owner: Owner = Owner.LIVE) {
        if (owner in owners) return
        check(hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) && phone.isProviderEnabled(AndroidGps.GPS_PROVIDER))
        owners += owner
        if (owners.size > 1) return
        try {
            startProviders()
            check(mode != GpsMode.PHONE || phoneStarted)
            handler.postDelayed(checkFreshness, 250)
        } catch (error: RuntimeException) {
            stopLocationUpdates(owner)
            throw error
        }
    }

    fun stopLocationUpdates(owner: Owner = Owner.LIVE) {
        if (!owners.remove(owner) || owners.isNotEmpty()) return
        handler.removeCallbacks(checkFreshness)
        stopProviders()
        publishState()
    }

    fun setFallback(enabled: Boolean) {
        val changes = prefs.edit().putBoolean("fallback", enabled)
        if (mode != GpsMode.PHONE) {
            mode = if (enabled) GpsMode.AUTO else GpsMode.DRAGY
            changes.putString("mode", mode.name)
            selector.setFallback(enabled)
            if (owners.isNotEmpty()) {
                if (enabled) startPhone() else stopPhone()
            }
            publishState()
        }
        changes.apply()
    }

    /** A new device is only supplied after selecting it in a foreground scan. */
    fun select(mode: GpsMode, deviceAddress: String? = address, name: String? = distinctName) {
        require(deviceAddress == null || BluetoothAdapter.checkBluetoothAddress(deviceAddress))
        require(mode == GpsMode.PHONE || deviceAddress != null)
        if (this.mode == mode && address == deviceAddress && (radio != null || mode == GpsMode.PHONE)) return
        stopProviders()
        this.mode = mode
        address = deviceAddress
        distinctName = ReceiverIdentity(name).distinctName.takeIf { address != null }
        prefs.edit().putString("mode", mode.name).putString("address", address)
            .putString("name", distinctName).apply()
        if (owners.isNotEmpty()) startProviders() else publishState()
    }

    private fun startProviders() {
        selector.reset(mode)
        if (mode != GpsMode.DRAGY) startPhone()
        if (mode != GpsMode.PHONE) connect()
        publishState()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun startPhone() {
        if (phoneStarted) return
        phoneStarted = runCatching {
            // Stationary fixes count for freshness and for failover too.
            phone.requestLocationUpdates(AndroidGps.GPS_PROVIDER, 10L, 0f, listener, Looper.getMainLooper())
            true
        }.getOrDefault(false)
        phoneError = !phoneStarted
        if (phoneStarted) gnssRegistered = runCatching {
            phone.registerGnssStatusCallback(gnssCallback, handler)
        }.getOrDefault(false)
    }

    private fun stopProviders() {
        handler.removeCallbacks(reconnect)
        lookup?.close()
        lookup = null
        radio?.close()
        radio = null
        retryMs = 3_000
        link = DragyLink.OFF
        stopPhone()
        selector.reset(mode)
        resetStats()
    }

    private fun stopPhone() {
        if (phoneStarted) runCatching { phone.removeUpdates(listener) }
        if (gnssRegistered) runCatching { phone.unregisterGnssStatusCallback(gnssCallback) }
        phoneStarted = false
        gnssRegistered = false
        phoneError = false
        visible = 0
        used = 0
    }

    private fun hasPermission(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun rediscover() {
        val identity = ReceiverIdentity(distinctName)
        if (identity.distinctName == null || (Build.VERSION.SDK_INT >= 31 &&
                !hasPermission(Manifest.permission.BLUETOOTH_SCAN))) return connect()
        val scanner = runCatching { context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner }
            .getOrNull() ?: return connect()
        val scan = ReceiverScan(scanner, identity) { found ->
            lookup = null
            if (found != null && address != found) {
                address = found
                prefs.edit().putString("address", found).apply()
            }
            connect()
        }
        lookup = scan
        scan.start()
    }

    @SuppressLint("MissingPermission")
    private fun connect() {
        val deviceAddress = address ?: return
        if (owners.isEmpty() || mode == GpsMode.PHONE || radio != null) return
        if (Build.VERSION.SDK_INT >= 31 && !hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
            updateLink(DragyLink.PERMISSION)
            return
        }
        try {
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            if (adapter == null || !adapter.isEnabled) return updateLink(DragyLink.DISABLED)
            updateLink(DragyLink.CONNECTING)
            val next = DragyBle(::receive, ::updateLink)
            radio = next
            next.start(context, adapter.getRemoteDevice(deviceAddress))
        } catch (_: SecurityException) {
            updateLink(DragyLink.PERMISSION)
        } catch (_: RuntimeException) {
            updateLink(DragyLink.LOST)
        }
    }

    private fun updateLink(next: DragyLink) {
        link = next
        if (next != DragyLink.CONNECTING && next != DragyLink.STREAMING) {
            radio?.close()
            radio = null
            selector.disconnectDragy()
            if (next == DragyLink.LOST || next == DragyLink.DISABLED) {
                handler.removeCallbacks(reconnect)
                handler.postDelayed(reconnect, retryMs)
                retryMs = minOf(retryMs * 2, 30_000L)
            }
        }
        publishState()
    }

    private fun publishState() {
        if (selector.active == null && previous != null) resetStats()
        val state = ReceiverState(mode, address != null, owners.isNotEmpty(), link, selector.active, phoneError)
        if (_receiver.value != state) _receiver.value = state
    }

    private fun receive(raw: LocationData) {
        if (owners.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        val fix = selector.receive(raw, now) ?: return
        if (fix.source == Source.DRAGY_PRO) retryMs = 3_000
        if (fix.stream != previous?.stream) resetStats()
        val sample = if (fix.speed.isFinite()) fix.copy(speed = fix.speed.coerceAtLeast(0f))
            else fix.copy(speed = estimateSpeed(fix))
        previous = sample
        times.addLast(sample.timestamp)
        while (times.first() < sample.timestamp - 5_000) times.removeFirst()
        publishState()
        fixes.tryEmit(sample)
        if (lastStatsAt == 0L || now - lastStatsAt >= 200) {
            lastStatsAt = now
            publishStats()
        }
    }

    private fun estimateSpeed(fix: LocationData): Float {
        val before = previous ?: return 0f
        val dt = fix.timestamp - before.timestamp
        if (dt !in 1..3000) return 0f
        val distance = FloatArray(1)
        Location.distanceBetween(before.latitude, before.longitude, fix.latitude, fix.longitude, distance)
        return if (distance[0] > max(before.accuracy, fix.accuracy)) distance[0] * 1000 / dt else 0f
    }

    private fun resetStats() {
        times.clear()
        lastStatsAt = 0
        previous = null
        publishStats()
    }

    private fun publishStats() {
        val rate = if (times.size > 1) (times.size - 1) * 1000f / (times.last() - times.first()) else 0f
        val external = previous?.satellites
        // NAV-PVT reports satellites used, not all satellites in view.
        _gnssData.value = GnssData(if (external != null) 0 else visible, external ?: used,
            previous?.accuracy ?: 0f, rate)
    }
}
