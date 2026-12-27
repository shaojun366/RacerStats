package com.example.racerstats.obd

/** SAE J1979 current data. Keep the command set closed to vehicle writes. */
internal enum class Pid(val code: Int, private val bytes: Int = 1) {
    RPM(0x0C, 2), SPEED(0x0D), MAP(0x0B), THROTTLE(0x11), LOAD(0x04),
    BARO(0x33), COOLANT(0x05), OIL(0x5C), VOLTAGE(0x42, 2), INTAKE(0x0F),
    ADVANCE(0x0E), MAF(0x10, 2), RELATIVE_THROTTLE(0x45);

    val fast: Boolean get() = when (this) {
        RPM, SPEED, MAP, THROTTLE, RELATIVE_THROTTLE, LOAD -> true
        else -> false
    }

    fun decode(reply: String): Double? {
        val raw = payloads(reply, code, bytes).firstOrNull() ?: return null
        return when (this) {
            RPM -> raw / 4.0
            SPEED, BARO, MAP -> raw.toDouble()
            COOLANT, INTAKE, OIL -> raw - 40.0
            VOLTAGE -> raw / 1000.0
            THROTTLE, RELATIVE_THROTTLE, LOAD -> raw * 100.0 / 255.0
            ADVANCE -> raw / 2.0 - 64.0
            MAF -> raw / 100.0
        }
    }
}

/** Bit 31 denotes base + 1. A vehicle can report masks from more than one ECU. */
internal fun supportedCodes(base: Int, reply: String): Set<Int>? {
    val mask = payloads(reply, base, 4).reduceOrNull(Long::or) ?: return null
    return (1..32).filter { mask and (1L shl (32 - it)) != 0L }.mapTo(mutableSetOf()) { base + it }
}

private val header = Regex("^(?:7E[89A-F]|18DAF1[0-9A-F]{2})0([3-6])")

private fun payloads(reply: String, code: Int, bytes: Int): Sequence<Long> {
    val prefix = "41" + code.toString(16).padStart(2, '0').uppercase()
    return reply.lineSequence().mapNotNull { line ->
        val frame = line.trim().removeSuffix(">").replace(" ", "").replace("\t", "").uppercase()
            .removePrefix("SEARCHING...")
        // Some clones still include the CAN ID and PCI byte after ATH0.
        val can = header.find(frame)
        if (can != null && can.groupValues[1].toInt() != bytes + 2) return@mapNotNull null
        val hex = frame.drop(can?.value?.length ?: 0)
        val end = 4 + bytes * 2
        // An 8-byte CAN frame leaves seven bytes after PCI. Ignore padding only with
        // an explicit header and a matching payload length, never on bare replies.
        val padded = can != null && hex.length == 14
        if ((!padded && hex.length != end) || !hex.startsWith(prefix) ||
            hex.any { it !in "0123456789ABCDEF" }) return@mapNotNull null
        hex.substring(4, end).toLongOrNull(16)
    }
}
