package com.example.racerstats.obd

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ElmTest {
    @Test fun negotiatesRelativeThrottleOnlyWhenAbsoluteThrottleIsMissing() = runBlocking {
        suspend fun detect(page: String): Set<Pid> = ElmSession { command ->
            when (command) {
                "ATZ" -> "ELM327"
                "0100" -> page
                "0120" -> "41 20 00 00 00 01"
                "0140" -> "41 40 08 00 00 00"
                else -> "OK"
            }
        }.initialize()

        val fallback = detect("41 00 10 05 00 01")
        assertEquals(setOf(Pid.LOAD, Pid.MAF, Pid.ADVANCE, Pid.RELATIVE_THROTTLE), fallback)
        assertEquals(60.0, Pid.RELATIVE_THROTTLE.decode("414599"))
        assertEquals(setOf(Pid.THROTTLE), detect("41 00 00 00 80 01"))
    }

    @Test fun framesOneRequestPerPromptAndFailsOnTruncation() {
        val input = ByteArrayInputStream("010D\r41 0D 42\r>\r\n41 05 72\r>410D41".toByteArray())
        val output = ByteArrayOutputStream()
        val elm = ElmStreams(input, output)
        assertEquals(66.0, Pid.SPEED.decode(elm.request("010D")))
        assertEquals(74.0, Pid.COOLANT.decode(elm.request("0105")))
        assertEquals("010D\r0105\r", output.toString("US-ASCII"))
        assertThrows(IOException::class.java) { elm.request("010D") }
    }

    @Test fun initializesInAutoModeAndDiscoversOnlyReportedSensors() = runBlocking {
        val commands = mutableListOf<String>()
        val session = ElmSession { command ->
            commands += command
            when (command) {
                "ATZ" -> "ATZ\rELM327 v1.5"
                "0100" -> "410008188001"
                "0120" -> "412000002001"
                "0140" -> "414040000010"
                else -> "OK"
            }
        }
        assertEquals(
            setOf(Pid.COOLANT, Pid.RPM, Pid.SPEED, Pid.THROTTLE, Pid.BARO, Pid.OIL, Pid.VOLTAGE),
            session.initialize()
        )
        assertEquals(listOf("ATZ", "ATE0", "ATL0", "ATH0", "ATSP0", "0100", "0120", "0140"), commands)
    }

    @Test fun pollsOnlyAvailableSensorsAndDropsMissingValues() = runBlocking {
        val commands = mutableListOf<String>()
        val replies = listOf("410C0FA0", "410D60", "?", "NO DATA", "410D00")
        val session = ElmSession { command ->
            commands += command
            replies[commands.lastIndex]
        }
        val frames = session.poll(setOf(Pid.SPEED, Pid.RPM)) { 0L }.take(4).toList()
        assertEquals(listOf("010C", "010D", "ATRV", "010C", "010D"), commands)
        assertEquals(mapOf(Pid.RPM to 1000.0, Pid.SPEED to 96.0), frames[1].values)
        assertEquals(mapOf(Pid.SPEED to 96.0), frames[2].values)
        assertEquals(mapOf(Pid.SPEED to 0.0), frames[3].values)
    }

    @Test fun wifiAdapterUsesOnlyExplicitLocalAddressesAndValidPorts() {
        val address = wifiAddress(" 192.168.0.10 ", "35000")!!
        assertEquals("192.168.0.10", address.address.hostAddress)
        assertEquals(35000, address.port)
        assertEquals(23, wifiAddress("10.0.2.2", "23")?.port)
        for (invalid in listOf("192.168.1", "10.0.0.256", "127.0.0.1", "8.8.8.8", "example.org", "172.32.0.2")) {
            assertEquals(null, wifiAddress(invalid, "35000"))
        }
        assertEquals(null, wifiAddress("192.168.0.10", "65536"))
        assertEquals(null, wifiAddress("192.168.0.10", "0"))
    }

    @Test fun reassemblesFragmentedNotificationsAndBoundsIncompleteReplies() {
        val reply = ElmPrompt()
        assertEquals(null, reply.append("SEARCH".toByteArray()))
        assertEquals(null, reply.append("ING...\r41 0C 1".toByteArray()))
        assertEquals(1726.0, Pid.RPM.decode(reply.append("A F8\r>\r".toByteArray())!!))
        assertThrows(IOException::class.java) { ElmPrompt().append(ByteArray(4_097)) }
    }

    @Test fun adapterVoltageStaysDistinctWhenTheVehicleOmitsPid42() = runBlocking {
        val commands = mutableListOf<String>()
        val session = ElmSession { command ->
            commands += command
            when (command) {
                "010D" -> "41 0D 00"
                "ATRV" -> "ATRV\r12.6V\r"
                else -> "?"
            }
        }
        val frames = session.poll(setOf(Pid.SPEED)) { 100L }.take(3).toList()
        assertEquals(listOf("010D", "ATRV", "010D", "010D"), commands)
        assertEquals(12.6, frames.last().adapterVolts)
        assertEquals(null, frames.last().values[Pid.VOLTAGE])
    }

    @Test fun loneSlowSensorDoesNotDisconnectWhenFastQueriesReturnNoData() = runBlocking {
        val session = ElmSession { command ->
            if (command == "0105") "41 05 82" else "NO DATA"
        }
        val frames = session.poll(Pid.entries.toSet()) { 0L }.take(25).toList()
        assertEquals(90.0, frames.last().values[Pid.COOLANT])
    }
}
