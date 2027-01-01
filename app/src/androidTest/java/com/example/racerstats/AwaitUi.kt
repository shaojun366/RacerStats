package com.example.racerstats

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue

internal fun awaitUi(scenario: ActivityScenario<MainActivity>, message: String, predicate: (MainActivity) -> Boolean) {
    val deadline = SystemClock.elapsedRealtime() + 7_000
    var ready = false
    while (!ready && SystemClock.elapsedRealtime() < deadline) {
        SystemClock.sleep(30)
        scenario.onActivity { ready = predicate(it) }
    }
    assertTrue(message, ready)
    InstrumentationRegistry.getInstrumentation().waitForIdleSync()
}
