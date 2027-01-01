package com.example.racerstats.obd

import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class EngineHoursTest {
    @Test fun localCounterSurvivesHistoryRotationWithoutAddingTheEcuOrMergingUnboundCars() {
        fun run(i: Long, ms: Long?) = EngineRun(i, Engine.CARRERA_S_1, ms, 3600000L, null, null)
        var book = RunBook("confirmed")
        repeat(20) { book = book.append(run(it.toLong(), 180000L)) }
        assertEquals(3600000L, book.totalMs)
        assertEquals(12, book.recent.size)
        assertEquals(19L, book.recent.first().startedAt)
        assertEquals(3600000L, book.append(run(21, null)).totalMs)
        val unbound = RunBook(null).append(run(1, 36000L)).append(run(2, 44000L))
        assertEquals(null, unbound.totalMs)
        assertEquals(listOf(44000L, 36000L), unbound.recent.map { it.runningMs })
        assertEquals(null, RunBook("other").append(run(2, null)).totalMs)
    }

    @Test fun aFalseVoltageSupportBitUsesAdapterUntilAValidControlModuleReadingArrives() = runBlocking {
        var queries = 0
        val requests = mutableListOf<String>()
        val session = ElmSession { command ->
            requests += command
            when (command) {
                "010C" -> "410C0000"
                "0142" -> when (++queries) {
                    1 -> "4142FFFF"
                    2 -> "NO DATA"
                    else -> "41423390"
                }
                "ATRV" -> "13.1V"
                else -> error("Unexpected request")
            }
        }
        val frames = session.poll(setOf(Pid.RPM, Pid.VOLTAGE)) { 100L }.take(6).toList()
        assertEquals(null, frames[1].values[Pid.VOLTAGE])
        assertEquals(13.1, frames[2].adapterVolts)
        assertEquals(true, frames[3].supply?.zeroRpm)
        assertEquals(1, requests.count { it == "ATRV" })
        assertEquals(13.2, frames.last().values[Pid.VOLTAGE])
        assertEquals(null, frames.last().adapterVolts)
    }

    @Test fun voltageKeepsItsOriginalSourceTimeAndRpmStateAfterTheEngineStops() {
        var wall = 1_000_000L
        val samples = Samples { wall }
        val meter = RunMeter()
        samples.record(Pid.RPM, 850.0, 0)
        samples.record(Pid.VOLTAGE, 14.31, 10)
        meter.update(samples.snapshot(10))
        samples.record(Pid.RPM, 0.0, 200)
        wall += 800
        meter.update(samples.snapshot(800))
        assertEquals(Voltage(14.31, 1_000_000L, adapter = false, zeroRpm = false), meter.latest)
        assertEquals(null, meter.zero)
        samples.record(Pid.VOLTAGE, 13.15, 805)
        meter.update(samples.snapshot(805))
        assertEquals(Voltage(13.15, wall, adapter = false, zeroRpm = true), meter.zero)
        val stopped = meter.zero
        samples.record(Pid.VOLTAGE, null, 1200)
        wall += 4000
        samples.recordAdapter(12.9, 5000)
        assertEquals(null, samples.snapshot(5000).supply) // Adapter alone cannot keep an ECU live.
        samples.record(Pid.SPEED, 0.0, 5000)
        meter.update(samples.snapshot(5000))
        assertEquals(Voltage(12.9, wall, adapter = true, zeroRpm = false), meter.latest)
        assertEquals(stopped, meter.zero)
        assertEquals(null, samples.snapshot(22000).adapterVolts)
        samples.record(Pid.RPM, 0.0, 22500)
        samples.recordAdapter(12.8, 23000)
        samples.record(Pid.RPM, 950.0, 23050)
        meter.update(samples.snapshot(23050))
        assertEquals(Voltage(12.8, wall, adapter = true, zeroRpm = true), meter.zero)
    }

    @Test fun loggedTimeRequiresTwoFreshRunningRpmSamplesAndNeverBridgesGaps() {
        val meter = RunMeter()
        val samples = Samples()
        fun read(ms: Long, rpm: Double?) {
            samples.record(Pid.RPM, rpm, ms)
            meter.update(samples.snapshot(ms))
        }
        assertEquals(null, meter.runningMs)
        read(0, 0.0)
        read(250, 200.0)
        read(500, 800.0)
        assertEquals(0L, meter.runningMs)
        read(1500, 850.0)
        meter.update(samples.snapshot(2500)) // A cached RPM while polling speed.
        assertEquals(1000L, meter.runningMs)
        read(2600, null)
        read(3000, 800.0)
        read(4500, 0.0)
        read(5100, 800.0)
        read(8101, 850.0)
        assertEquals(1000L, meter.runningMs)
        read(10101, 820.0)
        assertEquals(3000L, meter.runningMs)
        read(9999, 850.0)
        assertEquals(3000L, meter.runningMs)
    }

    @Test fun aHungOptionalCounterReopensOnceAndStillIdentifiesTheCar() = runBlocking {
        var opens = 0
        val commands = mutableListOf<String>()
        val frames = monitor({
            object : ElmLink {
                override suspend fun open() { opens++ }
                override fun close() = Unit
                override suspend fun request(command: String): String {
                    commands += command
                    return when (command) {
                        "0100" -> "410000100001"
                        "0120" -> "412000000001"
                        "0140" -> "414000000001"
                        "0160" -> "416000000002"
                        "017F" -> throw ElmFailure(Issue.TIMEOUT)
                        "0902" -> "4902013144344750303052353542313233343536"
                        "010C" -> "410C0FA0"
                        "ATRV" -> throw java.io.EOFException()
                        else -> "OK"
                    }
                }
            }
        }, { "local" }) { 200L }.toList()
        assertEquals(2, opens)
        assertEquals(1, commands.count { it == "017F" })
        val live = frames.single { it.phase == Phase.LIVE }
        assertEquals(1000.0, live.readings.values[Pid.RPM])
        assertEquals(null, live.ecuSeconds)
        assertEquals(true, live.vehicle is VehicleId.Known)
    }

    @Test fun totalCounterMustBeSupportedAndComeFromOneCompleteOrderedReply() {
        val bare = "417F01800000120000000000000000"
        val segments = "00F\r0:417F01800000\r1:12000000000000\r2:0000"
        val can = "7E8100F417F01800000\r7E82112000000000000\r7E8220000AAAAAAAAAA"
        for (reply in listOf(bare, "01 7F\rSEARCHING...\r$segments", can, can.replace("7E8", "18DAF110"))) {
            assertEquals(2147483666L, decodeEngineSeconds(reply))
        }
        assertEquals(0L, decodeEngineSeconds("417F01" + "00".repeat(12)))
        for (bad in listOf(bare.replace("417F01", "417F02"), bare.replace("417F01", "417F81"),
            bare.dropLast(2), "411F000F", "$bare\r$bare", "NO DATA", can.replace("7E821", "7E921"),
            segments.replace("2:", "1:"), segments.replace("1:12", "121:"), segments.replace("00F", "014"),
            segments.replace("1:12", "1:1Z"), segments.dropLast(2))) {
            assertEquals(bad, null, decodeEngineSeconds(bad))
        }
    }

    @Test fun readsOnlyTheEcuTotalOnceWhenAdvertisedAndKeepsPollingRpm() = runBlocking {
        val output = java.io.ByteArrayOutputStream()
        val intro = "ELM327>OK>OK>OK>OK>410000100001>412000000001>414000000001>416000000002>"
        val total = "00F\r0: 41 7F 03 00 36 EE\r1: 80 00 00 0E 10 00 00\r2: 00 00"
        val link = StreamLink(java.io.Closeable {}) {
            ElmStreams((intro + total + ">410C0C80>?>410C0C80>").byteInputStream(), output)
        }
        val frames = monitor({ link }) { 100L }.toList()
        val live = frames.filter { it.phase == Phase.LIVE }
        assertEquals(listOf(3600000L, 3600000L), live.map { it.ecuSeconds })
        assertEquals(800.0, live.last().readings.values[Pid.RPM])
        assertEquals(1, output.toString("US-ASCII").split('\r').count { it == "017F" })
        assertEquals(null, frames.last().ecuSeconds)
    }
}
