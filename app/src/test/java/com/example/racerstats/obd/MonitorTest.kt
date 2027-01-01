package com.example.racerstats.obd

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorTest {
    @Test fun onlyVinTimeoutRetriesWithANewLinkAndNoMoreVinRequests() = runBlocking {
        var opens = 0
        var closed = 0
        var queries = 0
        val frames = monitor({
            object : ElmLink {
                override suspend fun open() {
                    assertEquals(opens, closed)
                    opens++
                }
                override fun close() { closed++ }
                override suspend fun request(command: String) = when (command) {
                    "0100" -> "410000100000"
                    "0902" -> { queries++; throw ElmFailure(Issue.TIMEOUT) }
                    "010C" -> "410C2000"
                    "ATRV" -> throw ElmFailure(Issue.TIMEOUT)
                    else -> "OK"
                }
            }
        }, vinSalt = { "local" }) { 123L }.toList()
        assertEquals(2, opens)
        assertEquals(2, closed)
        assertEquals(1, queries)
        val live = frames.single { it.phase == Phase.LIVE }
        assertEquals(VehicleId.Unavailable, live.vehicle)
        assertEquals(2048.0, live.readings.values[Pid.RPM])
        assertEquals(Issue.TIMEOUT, frames.last().issue)
    }

    @Test fun enablingMatchingMidSessionDoesNotStopRpmWhenVinIsUnsupported() = runBlocking {
        var enabled = false
        val commands = mutableListOf<String>()
        val link = object : ElmLink {
            override suspend fun open() = Unit
            override fun close() = Unit
            override suspend fun request(command: String): String {
                commands += command
                return when (command) {
                    "0100" -> "410000100000"
                    "010C" -> when (commands.count { it == command }) {
                        1 -> { enabled = true; "410C1AF8" }
                        2 -> "410C2000"
                        else -> throw java.io.EOFException()
                    }
                    "0902" -> "NO DATA"
                    else -> "OK"
                }
            }
        }
        val frames = monitor({ link }, vinSalt = { if (enabled) "local" else null }) { 10L }.toList()
        assertEquals(1, commands.count { it == "0902" })
        val last = frames.last { it.phase == Phase.LIVE }
        assertEquals(VehicleId.Unavailable, last.vehicle)
        assertEquals(2048.0, last.readings.values[Pid.RPM])
    }

    @Test fun optedInConnectionIdentifiesOnceAndDropsIdentityOnDisconnect() = runBlocking {
        val out = ByteArrayOutputStream()
        val vin = "014\r0: 49 02 01 31 44 34\r1: 47 50 30 30 52 35 35\r2: 42 31 32 33 34 35 36"
        val script = "ELM327>OK>OK>OK>OK>410000100000>$vin>410C1AF8>?>410C2000>"
        val link = StreamLink(Closeable {}) { ElmStreams(script.byteInputStream(), out) }
        val states = monitor({ link }, vinSalt = { "local" }) { 100L }.toList()
        val live = states.filter { it.phase == Phase.LIVE }
        assertEquals(listOf(1726.0, 2048.0), live.map { it.readings.values[Pid.RPM] })
        assertTrue(live.first().vehicle is VehicleId.Known)
        assertEquals(live.first().vehicle, live.last().vehicle)
        assertEquals(VehicleId.NotRead, states.last().vehicle)
        assertEquals(1, out.toString("US-ASCII").split('\r').count { it == "0902" })
    }

    @Test fun connectsReadsAndClearsOnSocketEof() = runBlocking {
        val input = ByteArrayInputStream("ELM327 v1.5>OK>OK>OK>OK>410000100000>410C1AF8>?>".toByteArray())
        val output = ByteArrayOutputStream()
        var closed = false
        val link = StreamLink(Closeable { closed = true }) { ElmStreams(input, output) }
        val states = monitor({ link }) { 100L }.toList()
        assertEquals(listOf(Phase.CONNECTING, Phase.SEARCHING, Phase.LIVE, Phase.ERROR), states.map { it.phase })
        assertEquals(mapOf(Pid.RPM to 1726.0), states[2].readings.values)
        assertEquals(Issue.DISCONNECTED, states.last().issue)
        assertTrue(states.last().readings.values.isEmpty())
        assertTrue(closed)
        assertEquals("ATZ\rATE0\rATL0\rATH0\rATSP0\r0100\r010C\rATRV\r010C\r", output.toString("US-ASCII"))
    }

    @Test fun emptyRepliesClearTheLastVisibleValueBeforeFailure() = runBlocking {
        val script = "ELM327>OK>OK>OK>OK>410000080000>410D60>?>" + "NO DATA>".repeat(4)
        val link = StreamLink(Closeable {}) {
            ElmStreams(script.byteInputStream(), ByteArrayOutputStream())
        }
        val states = monitor({ link }) { 100L }.toList()
        assertEquals(96.0, states[2].readings.values[Pid.SPEED])
        assertTrue(states[3].readings.values.isEmpty())
        assertEquals(Phase.SEARCHING, states[3].phase)
        assertEquals(Issue.NO_DATA, states.last().issue)
    }

    @Test fun cancellingAPendingConnectionClosesTheBlockingSocket() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val closed = CountDownLatch(1)
        val link = StreamLink(Closeable { closed.countDown() }) {
            started.complete(Unit)
            closed.await(3, TimeUnit.SECONDS)
            throw java.io.IOException("socket closed")
        }
        val job = launch { monitor({ link }) { 0L }.toList() }
        withTimeout(1_000) { started.await() }
        withTimeout(1_000) { job.cancelAndJoin() }
        assertEquals(0L, closed.count)
    }

    @Test fun noVehicleIsNotAConnectionAndNeverStartsPolling() = runBlocking {
        val out = ByteArrayOutputStream()
        val link = StreamLink(Closeable {}) {
            ElmStreams("ELM327>OK>OK>OK>OK>UNABLE TO CONNECT>".byteInputStream(), out)
        }
        val states = monitor({ link }) { 1L }.toList()
        assertEquals(Issue.NO_ECU, states.last().issue)
        assertEquals("ATZ\rATE0\rATL0\rATH0\rATSP0\r0100\r", out.toString("US-ASCII"))
        assertTrue(states.none { it.phase == Phase.LIVE })
    }
}
