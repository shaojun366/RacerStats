package com.example.racerstats.location

/** Public model names alone are never enough to follow a rotating BLE address. */
internal class ReceiverIdentity(name: String?) {
    val distinctName = name?.takeIf { it.matches(Regex("DRG[0-9]{2}[A-Z]?-[a-zA-Z0-9]{4,24}")) }
    private val matching = mutableSetOf<String>()
    val uniqueAddress get() = matching.singleOrNull()

    fun see(address: String, advertised: String?, offersTelemetry: Boolean) {
        if (distinctName != null && advertised == distinctName && offersTelemetry) matching += address
    }
}
