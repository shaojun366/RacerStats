package com.example.racerstats.obd

import java.io.Closeable
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeoutOrNull

internal enum class Phase { IDLE, CONNECTING, SEARCHING, LIVE, DEMO, ERROR }

internal data class Dashboard(
    val phase: Phase = Phase.IDLE,
    val readings: Readings = Readings(),
    val supported: Set<Pid> = emptySet(),
    val issue: Issue? = null,
    val peaks: Peaks = Peaks()
) {
    val isConnectedOrConnecting get() = phase == Phase.LIVE || phase == Phase.SEARCHING || phase == Phase.CONNECTING
}

internal interface ElmLink : Closeable {
    suspend fun open()
    suspend fun request(command: String): String
}

internal class StreamLink(
    private val socket: Closeable,
    private val connect: () -> ElmStreams
) : ElmLink {
    private lateinit var streams: ElmStreams

    override suspend fun open() {
        streams = connect()
    }

    override suspend fun request(command: String) = streams.request(command)
    override fun close() = socket.close()
}

// Cancelling a coroutine alone cannot unblock a BluetoothSocket.connect() or read().
// Close from the waiting coroutine so the IO worker can return before the scope joins it.
private suspend fun <T : Any> ElmLink.bounded(timeoutMs: Long, action: suspend () -> T): T =
    withTimeoutOrNull(timeoutMs) {
        val io = async(Dispatchers.IO) { runCatching { action() } }
        try {
            io.await().getOrThrow()
        } finally {
            if (!io.isCompleted) runCatching { close() }
        }
    } ?: throw ElmFailure(Issue.TIMEOUT)

internal fun monitor(createLink: () -> ElmLink, nowMs: () -> Long): Flow<Dashboard> = flow {
    emit(Dashboard(Phase.CONNECTING))
    val link = try {
        createLink()
    } catch (_: IOException) {
        throw ElmFailure(Issue.CONNECTION)
    }
    link.use {
        try {
            link.bounded(15_000) { link.open() }
        } catch (failure: ElmFailure) {
            throw failure
        } catch (_: IOException) {
            throw ElmFailure(Issue.CONNECTION)
        }
        emit(Dashboard(Phase.SEARCHING))
        val session = ElmSession { command ->
            val timeout = when (command) {
                "ATZ" -> 6_000L
                "0100" -> 25_000L // Initial protocol search can take several seconds.
                else -> 2_500L
            }
            link.bounded(timeout) { link.request(command) }
        }
        val supported = session.initialize()
        session.poll(supported, nowMs).collect { readings ->
            val phase = if (readings.values.isEmpty()) Phase.SEARCHING else Phase.LIVE
            emit(Dashboard(phase, readings, supported))
        }
    }
}.catch { failure ->
    val issue = when (failure) {
        is ElmFailure -> failure.issue
        is SecurityException -> Issue.PERMISSION
        is IOException -> Issue.DISCONNECTED
        else -> throw failure
    }
    emit(Dashboard(Phase.ERROR, issue = issue))
}.flowOn(Dispatchers.IO)
