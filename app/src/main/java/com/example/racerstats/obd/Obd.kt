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
            VOLTAGE -> raw.takeIf { it in 1L..65534L }?.div(1000.0)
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

/** J1979-DA B107. Bit zero authorizes the first unsigned counter. Ignore idle and PTO time. */
internal fun decodeEngineSeconds(reply: String): Long? {
    val data = longPayload(replyLines(reply, "017F"), 15) ?: return null
    if (!data.startsWith("417F") || data.substring(4, 6).toInt(16) !in setOf(1, 3, 5, 7)) return null
    return data.substring(6, 14).toLong(16)
}

internal fun replyLines(reply: String, command: String) = reply.lineSequence()
    .map { it.trim().replace(" ", "").replace("\t", "").uppercase().removePrefix("SEARCHING...") }
    .filter { it.isNotEmpty() }.dropWhile { it == command }.toList()

private val canFrame = Regex("(7E[89A-F]|18DAF1[0-9A-F]{2})([0-9A-F]{6,16})")

/** Both VIN and the engine counters fit three ISO-TP frames. Reject mixed ECUs or missing bytes. */
internal fun longPayload(lines: List<String>, bytes: Int): String? {
    val size = bytes.toString(16).uppercase().padStart(3, '0')
    val frames = if (lines.firstOrNull() == size) lines.drop(1) else lines
    val data = when {
        frames.size == 1 -> frames.single()
        frames.size == 3 && frames[0].startsWith("0:") -> {
            val lengths = listOf(6, 7, bytes - 13)
            if (frames.indices.any { !frames[it].startsWith("$it:") || frames[it].length != 2 + lengths[it] * 2 }) return null
            frames.joinToString("") { it.drop(2) }
        }
        frames.size == 3 -> {
            val raw = frames.map { canFrame.matchEntire(it)?.groupValues ?: return null }
            if (raw.any { it[1] != raw.first()[1] }) return null
            val starts = listOf("1$size", "21", "22")
            if (raw.indices.any { !raw[it][2].startsWith(starts[it]) }) return null
            if (raw[0][2].length != 16 || raw[1][2].length != 16) return null
            val tail = raw[2][2].drop(2)
            val needed = (bytes - 13) * 2
            if (tail.length != 14 && tail.length != needed) return null
            raw[0][2].drop(4) + raw[1][2].drop(2) + tail.take(needed)
        }
        else -> return null
    }
    return data.takeIf { it.length == bytes * 2 && it.all { c -> c in "0123456789ABCDEF" } }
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
