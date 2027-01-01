package com.example.racerstats.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class VehicleIdTest {
    // ELM327 data sheet VIN example. Same car through different adapter formats.
    private val single = "4902013144344750303052353542313233343536"
    private fun key(reply: String, salt: String = "phone-a") =
        (identifyVehicle(reply, salt) as? VehicleId.Known)?.key

    @Test fun partialConflictingOrPlaceholderRepliesCannotSelectACar() {
        val a = "7E81014490201314434\r7E82147503030523535\r7E82242313233343536"
        val bad = listOf(
            "NO DATA", "7F0912", "?", single.dropLast(2), single + "FF", "$single\r$single",
            single.replace("44", "49"), single.replace("49", "41"), single.dropLast(2) + "5A",
            a.replace("7E821", "7E921"), a.replace("7E822", "7E821"),
            "014\r0:490201314434\r2:47503030523535\r1:42313233343536",
            "490201" + "30".repeat(17), "490201" + "31".repeat(17)
        )
        for (reply in bad) assertEquals(VehicleId.Unavailable, identifyVehicle(reply, "local"))
    }

    @Test fun differentAdaptersYieldTheSameLocalKeyForOneCarOnly() {
        val formatted = "014\r0:490201314434\r1:47503030523535\r2:42313233343536"
        val rawCan = "7E8 10 14 49 02 01 31 44 34\r7E8 21 47 50 30 30 52 35 35\r7E8 22 42 31 32 33 34 35 36"
        val legacy = "49020100000031\r49020244344750\r49020330305235\r49020435423132\r49020533343536"
        val expected = requireNotNull(key(formatted))
        for (reply in listOf(single, "09 02\rSEARCHING...\r" + formatted.substringAfter('\r'),
            rawCan, rawCan.replace("7E8", "18DAF110"), legacy)) {
            assertEquals(expected, key(reply))
        }
        assertNotEquals(expected, key(single.dropLast(1) + "7"))
        assertNotEquals(expected, key(single, "phone-b"))
    }
}
