package com.example.racerstats.obd

import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

internal enum class Issue { ADAPTER, NO_ECU, NO_SENSORS, NO_WIFI, BLE_PROFILE, NO_DATA, TIMEOUT, CONNECTION, DISCONNECTED, PERMISSION }
internal class ElmFailure(val issue: Issue) : IOException(issue.name)

private val voltageLine = Regex("""(\d{1,2}(?:\.\d{1,2})?)\s*V""", RegexOption.IGNORE_CASE)

internal class ElmSession(private val request: suspend (String) -> String) {
    private var extended = false

    suspend fun initialize(): Set<Pid> {
        request("ATZ")
        for (command in listOf("ATE0", "ATL0", "ATH0", "ATSP0")) {
            if (request(command).lineSequence().none { it.trim().equals("OK", ignoreCase = true) }) {
                throw ElmFailure(Issue.ADAPTER)
            }
        }
        val codes = mutableSetOf<Int>()
        for (base in listOf(0, 0x20, 0x40)) {
            if (base != 0 && base !in codes) break
            val page = supportedCodes(base, request(mode01(base)))
            if (page == null) {
                if (base == 0) throw ElmFailure(Issue.NO_ECU)
                break // Some adapters report continuation but cannot read the higher page.
            }
            codes += page
        }
        extended = 0x60 in codes
        // Poll a single throttle channel. The relative signal has a different zero point.
        if (Pid.THROTTLE.code in codes) codes.remove(Pid.RELATIVE_THROTTLE.code)
        return Pid.entries.filterTo(mutableSetOf()) { it.code in codes }
            .ifEmpty { throw ElmFailure(Issue.NO_SENSORS) }
    }

    suspend fun identify(salt: String): VehicleId = identifyVehicle(request("0902"), salt)

    /** Snapshot at connection. Never add this counter to locally observed running time. */
    suspend fun engineSeconds(): Long? {
        if (!extended || 0x7F !in supportedCodes(0x60, request("0160")).orEmpty()) return null
        return decodeEngineSeconds(request("017F"))
    }

    fun poll(supported: Set<Pid>, nowMs: () -> Long): Flow<Readings> = flow {
        require(supported.isNotEmpty())
        val samples = Samples()
        val (fast, slow) = Pid.entries.filter { it in supported }.partition { it.fast }
        var nextSlow = 0
        var failed = 0
        val missing = mutableSetOf<Pid>()
        var hasEcuVoltage = false
        var nextVoltageMs = 0L
        // Prime the display once, then share one slow slot per sweep of the fast signals.
        var sweep = fast + slow
        while (true) {
            var hasData = false
            for (pid in sweep) {
                val value = pid.decode(request(mode01(pid.code)))
                val now = nowMs()
                samples.record(pid, value, now)
                if (pid == Pid.VOLTAGE) hasEcuVoltage = value != null
                if (value != null) {
                    hasData = true
                    failed = 0
                    missing.clear()
                } else {
                    // A fast PID may be polled more than once before a slow one gets a turn.
                    missing += pid
                    if (++failed >= 4 && missing.size == supported.size) throw ElmFailure(Issue.NO_DATA)
                }
                emit(samples.snapshot(now))
                delay(50)
            }
            if (!hasEcuVoltage && hasData && nowMs() >= nextVoltageMs) {
                // Adapter supply is independent of ECU data and never counts as a live PID.
                val adapterVolts = request("ATRV").lineSequence().firstNotNullOfOrNull { line ->
                    voltageLine.matchEntire(line.trim())?.groupValues?.get(1)?.toDoubleOrNull()
                        ?.takeIf { it > 0.0 && it < 65.535 }
                }
                val adapterReadMs = nowMs()
                samples.recordAdapter(adapterVolts, adapterReadMs)
                nextVoltageMs = if (adapterVolts == null) Long.MAX_VALUE else adapterReadMs + 5_000
                delay(50)
            }
            if (slow.isNotEmpty()) {
                sweep = fast + slow[nextSlow]
                nextSlow = (nextSlow + 1) % slow.size
            }
        }
    }

    private fun mode01(code: Int) = "01" + code.toString(16).uppercase().padStart(2, '0')
}
