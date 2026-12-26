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
