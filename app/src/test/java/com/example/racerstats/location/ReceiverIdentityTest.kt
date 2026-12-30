package com.example.racerstats.location

import org.junit.Assert.*
import org.junit.Test

class ReceiverIdentityTest {
    @Test fun rotatingAddressRequiresOneMatchingDistinctReceiverAndService() {
        val selection = ReceiverIdentity("DRG70-ABC123")
        selection.see("other", "DRG70-ACB123", true)
        selection.see("fake", "DRG70-ABC123", false)
        assertNull(selection.uniqueAddress)
        selection.see("new", "DRG70-ABC123", true)
        selection.see("new", "DRG70-ABC123", true)
        assertEquals("new", selection.uniqueAddress)
        selection.see("conflicting", "DRG70-ABC123", true)
        assertNull(selection.uniqueAddress)
    }

    @Test fun genericNamesNeverIdentifyADifferentRadio() {
        for (name in listOf("Dragy", "DRG70", "Dragy Pro", "OBDII", "DRG70-12", null)) {
            val selection = ReceiverIdentity(name)
            selection.see("any", name, true)
            assertNull(selection.uniqueAddress)
        }
    }
}
