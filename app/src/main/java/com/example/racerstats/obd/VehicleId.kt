package com.example.racerstats.obd

import java.security.MessageDigest

/** A session can carry a local lookup key, never the original VIN. */
internal sealed interface VehicleId {
    data object NotRead : VehicleId
    data object Unavailable : VehicleId
    class Known(val key: String) : VehicleId
}

private val vinPattern = Regex("[A-HJ-NPR-Z0-9]{13}[0-9]{4}")
private fun vinPayload(reply: String): String? {
    val frames = replyLines(reply, "0902")
    if (frames.size != 5) return longPayload(frames, 20)
    // Pre-CAN uses five numbered records and three leading NUL bytes.
    if (!frames.first().startsWith("490201000000")) return null
    return buildString {
        append("490201")
        for ((i, line) in frames.withIndex()) {
            if (!line.startsWith("49020${i + 1}") || line.length != 14) return null
            append(line.drop(if (i == 0) 12 else 6))
        }
    }
}

internal fun identifyVehicle(reply: String, salt: String): VehicleId {
    val hex = vinPayload(reply) ?: return VehicleId.Unavailable
    if (hex.length != 40 || !hex.startsWith("490201") || hex.any { it !in "0123456789ABCDEF" }) {
        return VehicleId.Unavailable
    }
    val vin = hex.drop(6).chunked(2).map { it.toInt(16).toChar() }.joinToString("")
    if (!vinPattern.matches(vin) || vin.all { it == vin.first() }) return VehicleId.Unavailable
    val digest = MessageDigest.getInstance("SHA-256").digest("$salt:$vin".toByteArray())
    return VehicleId.Known(digest.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') })
}
