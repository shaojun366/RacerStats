package com.example.racerstats.obd

import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

/** Uses the same backup-excluded file and salted identity as the vehicle picker. */
internal class RunJournal(context: Context) {
    private val prefs = context.getSharedPreferences("vehicle_profiles", Context.MODE_PRIVATE)
    private var baseline: RunBook? = null
    private var current: RunBook? = null
    private var meter = RunMeter()
    private var startedAt = 0L
    private var lastSave = 0L

    fun records(): List<RunBook> = prefs.all.keys.asSequence()
        .filter { it.startsWith(PREFIX) }
        .map { read(it.removePrefix(PREFIX).ifEmpty { null }) }
        .filter { it.recent.isNotEmpty() }
        .sortedByDescending { it.recent.first().startedAt }
        .toList()

    fun observe(frame: Dashboard): RunBook? {
        if (frame.phase != Phase.LIVE) {
            if (frame.phase == Phase.SEARCHING) {
                if (meter.isRunning) current?.let(::save)
                meter.update(Readings())
            } else finish()
            return current
        }
        val key = (frame.vehicle as? VehicleId.Known)?.key?.takeIf { frame.profile != VehicleProfile() }
        val previous = baseline
        if (previous != null && previous.key != key) {
            if (previous.key == null) {
                // First confirmation during this connection moves the run, including pre-selection RPM.
                // Undo any anonymous checkpoint rather than leaving the same run in two books.
                save(previous)
                baseline = read(key)
                lastSave = 0L
            } else finish()
        }
        val base = baseline ?: read(key).also {
            baseline = it
            startedAt = System.currentTimeMillis()
        }
        val wasRunning = meter.isRunning
        meter.update(frame.readings)
        if (meter.runningMs == null && frame.ecuSeconds == null && meter.latest == null) return null
        val run = EngineRun(startedAt, frame.profile.engine, meter.runningMs, frame.ecuSeconds, meter.latest, meter.zero)
        val last = current?.recent?.firstOrNull()
        val stopped = wasRunning && !meter.isRunning
        val firstZero = run.latest?.zeroRpm == true && last?.latest?.zeroRpm != true
        if (!stopped && run == last && current?.key == key) return current
        // Every checkpoint starts with the pre-connection total, never the last checkpoint.
        val book = base.append(run)
        current = book
        val now = SystemClock.elapsedRealtime()
        if (lastSave == 0L || stopped || firstZero || now - lastSave >= 5_000) {
            save(book)
            lastSave = now
        }
        return book
    }

    fun finish() {
        current?.let(::save)
        current = null
        baseline = null
        lastSave = 0L
        meter = RunMeter()
    }

    /** Called only after confirming the binding removal. Don't re-save a deleted run on stop. */
    fun forgetConfirmed(key: String? = null) {
        val active = baseline?.key
        if (active != null && (key == null || active == key)) finish()
        prefs.edit {
            if (key != null) remove(PREFIX + key)
            else prefs.all.keys.filter { it.startsWith(PREFIX) && it != PREFIX }.forEach { remove(it) }
        }
    }

    private fun save(book: RunBook) {
        val name = PREFIX + book.key.orEmpty()
        prefs.edit {
            if (book.recent.isEmpty()) remove(name)
            else putString(name, JSONObject().put("totalMs", book.totalMs)
                .put("runs", JSONArray().apply { book.recent.forEach { put(it.toJson()) } }).toString())
        }
    }

    private fun read(key: String?): RunBook {
        val raw = prefs.getString(PREFIX + key.orEmpty(), null) ?: return RunBook(key)
        return runCatching {
            val data = JSONObject(raw)
            val runs = data.getJSONArray("runs")
            RunBook(key, data.optionalLong("totalMs"), List(runs.length()) { i ->
                val row = runs.getJSONObject(i)
                EngineRun(row.getLong("startedAt"), Engine.valueOf(row.getString("engine")),
                    row.optionalLong("runningMs"), row.optionalLong("ecuSeconds"),
                    row.voltage("latest"), row.voltage("zero"))
            })
        }.getOrElse { RunBook(key) }
    }

    private companion object { const val PREFIX = "runs_" }
}

private fun EngineRun.toJson() = JSONObject().put("startedAt", startedAt).put("engine", engine.name)
    .put("runningMs", runningMs).put("ecuSeconds", ecuSeconds)
    .put("latest", latest?.toJson()).put("zero", zero?.toJson())

private fun Voltage.toJson() = JSONObject().put("volts", volts).put("atMs", atMs)
    .put("adapter", adapter).put("zeroRpm", zeroRpm)

private fun JSONObject.optionalLong(name: String) = if (isNull(name)) null else getLong(name)
private fun JSONObject.voltage(name: String) = optJSONObject(name)?.let {
    Voltage(it.getDouble("volts"), it.getLong("atMs"), it.getBoolean("adapter"), it.getBoolean("zeroRpm"))
}
