package com.example.racerstats

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.SystemClock
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.racerstats.obd.ElmLink
import com.example.racerstats.obd.ObdViewModel
import com.example.racerstats.obd.Phase
import com.example.racerstats.obd.Pid
import com.google.android.material.navigation.NavigationBarView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.EOFException
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class InstrumentsIntegrationTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private fun open(scenario: ActivityScenario<MainActivity>): ObdViewModel {
        lateinit var model: ObdViewModel
        scenario.onActivity {
            it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = R.id.nav_obd
            model = ViewModelProvider(it)[ObdViewModel::class.java]
        }
        instrumentation.waitForIdleSync()
        return model
    }

    private fun adapter(reply: (String) -> String) = object : ElmLink {
        override suspend fun open() = Unit
        override fun close() = Unit
        override suspend fun request(command: String) = when (command) {
            "ATZ" -> "ELM327"
            "ATE0", "ATL0", "ATH0", "ATSP0" -> "OK"
            "ATRV" -> "13.7V"
            "0902" -> "NO DATA"
            else -> reply(command)
        }
    }

    private fun rotate(scenario: ActivityScenario<MainActivity>, request: Int, orientation: Int) {
        scenario.onActivity { it.requestedOrientation = request }
        var current = Configuration.ORIENTATION_UNDEFINED
        val deadline = SystemClock.elapsedRealtime() + 5_000
        while (current != orientation && SystemClock.elapsedRealtime() < deadline) {
            instrumentation.waitForIdleSync()
            scenario.onActivity { current = it.resources.configuration.orientation }
            if (current != orientation) SystemClock.sleep(35)
        }
        assertEquals(orientation, current)
    }

    @Test fun demoControlsStayOnOneLineInCompactLayouts() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val model = open(scenario)
            scenario.onActivity { model.demo() }
            rotate(scenario, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_LANDSCAPE)
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                for (id in listOf(R.id.obdConnect, R.id.obdDemo)) {
                    val button = activity.findViewById<TextView>(id)
                    assertEquals(button.text.toString(), 1, button.lineCount)
                    assertEquals(0, button.layout.getEllipsisCount(0))
                    assertEquals(button.text.length, button.layout.getLineEnd(0))
                }
            }
        }
    }

    @Test fun theDemoLabelAndActionsFitOnStandardPhoneScreens() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val model = open(scenario)
            scenario.onActivity { model.demo() }
            val screen = instrumentation.targetContext.resources.configuration
            assumeTrue(minOf(screen.screenHeightDp, screen.screenWidthDp) >= 350 &&
                maxOf(screen.screenHeightDp, screen.screenWidthDp) >= 710 && screen.fontScale <= 1f)
            for ((request, orientation) in listOf(
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT to Configuration.ORIENTATION_PORTRAIT,
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE to Configuration.ORIENTATION_LANDSCAPE
            )) {
                rotate(scenario, request, orientation)
                onView(withText(R.string.obd_demo_hint)).check(matches(isCompletelyDisplayed()))
                for (id in listOf(R.id.obdHint, R.id.obdStatus, R.id.obdConnect, R.id.obdDemo, R.id.obdVoltage)) {
                    onView(withId(id)).check(matches(isCompletelyDisplayed()))
                }
            }
        }
    }

    @Test fun realAdapterStaysConnectedAcrossTabsAndStopsWhenBackgrounded(): Unit = runBlocking {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val model = open(scenario)
            val engine = adapter { if (it == "0100") "410000100000" else "410C2EE0" }
            scenario.onActivity { model.connect { engine } }
            withTimeout(6000) { model.state.first { it.phase == Phase.LIVE } }
            for (id in listOf(R.id.nav_live, R.id.nav_track, R.id.nav_obd)) {
                scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = id }
                instrumentation.waitForIdleSync()
                onView(withId(when (id) {
                    R.id.nav_live -> R.id.btnStart
                    R.id.nav_track -> R.id.fabAddTrack
                    else -> R.id.obdRpm
                })).check(matches(isDisplayed()))
                assertEquals(Phase.LIVE, model.state.value.phase)
            }
            scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = R.id.nav_live }
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            assertEquals(Phase.IDLE, model.state.value.phase)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        }
    }

    @Test fun loadAndThrottleMoveIndependentlyAndInvalidSamplesClear(): Unit = runBlocking {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val model = open(scenario)
            val valid = AtomicBoolean(true)
            val source = adapter {
                when (it) {
                    "0100" -> "41 00 10 05 80 00"
                    "0104" -> if (valid.get()) "4104CC" else "NO DATA"
                    "0111" -> "411199"
                    "010E" -> "410EA3"
                    "0110" -> if (valid.get()) "41103039" else "NO DATA"
                    else -> error("Unexpected command $it")
                }
            }
            scenario.onActivity { model.connect { source } }
            withTimeout(5_000) { model.state.first { it.readings.values[Pid.MAF] == 123.45 } }
            fun checkMeter(id: Int, number: String, percent: Int? = null) {
                instrumentation.waitForIdleSync()
                scenario.onActivity {
                    val tile = it.findViewById<View>(id)
                    val idOfValue = if (percent == null) R.id.value else R.id.bandValue
                    assertEquals(number, tile.findViewById<TextView>(idOfValue).text.toString())
                    if (percent != null) assertEquals(percent, tile.findViewById<ProgressBar>(R.id.level).progress)
                }
            }
            checkMeter(R.id.obdThrottle, "60", 60)
            checkMeter(R.id.obdLoad, "80", 80)
            checkMeter(R.id.obdAdvance, "+17.5")
            checkMeter(R.id.obdFlow, "123.45")
            valid.set(false)
            withTimeout(5_000) {
                model.state.first { Pid.LOAD !in it.readings.values && Pid.MAF !in it.readings.values }
            }
            checkMeter(R.id.obdLoad, "--", 0)
            checkMeter(R.id.obdThrottle, "60", 60)
            checkMeter(R.id.obdFlow, "--")
            assertEquals(Phase.LIVE, model.state.value.phase)
        }
    }

    @Test fun sessionPeaksSurviveRotationAndClearOnResetAndDisconnect(): Unit = runBlocking {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val model = open(scenario)
            val disconnect = AtomicBoolean(false)
            var count = 0
            val source = adapter {
                when (it) {
                    "0100" -> "410000180000"
                    "010C" -> when {
                        disconnect.get() -> throw EOFException()
                        count++ == 0 -> "410C8CA0"
                        else -> "410C2EE0"
                    }
                    "010D" -> if (count == 1) "410D78" else "410D50"
                    else -> error("Unexpected command $it")
                }
            }
            scenario.onActivity { model.connect { source } }
            withTimeout(5_000) { model.state.first { it.readings.values[Pid.SPEED] == 80.0 } }
            scenario.recreate()
            onView(withId(R.id.obdRpm)).check(matches(withText("3000")))
            onView(withText("峰值 9000")).check(matches(isDisplayed()))
            onView(withText("峰值 120")).check(matches(isDisplayed()))
            onView(withText("重置峰值")).perform(click())
            onView(withText("峰值 3000")).check(matches(isDisplayed()))
            onView(withText("峰值 80")).check(matches(isDisplayed()))
            disconnect.set(true)
            withTimeout(5_000) { model.state.first { it.phase == Phase.ERROR } }
            onView(withText("峰值 3000")).check(doesNotExist())
            onView(withId(R.id.obdSpeed)).check(matches(withText("--")))
        }
    }

    @Test fun reconnectingDiscoversAnotherEngineAndChangesPressureUnits(): Unit = runBlocking {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val model = open(scenario)
            val turbo = adapter {
                when (it) {
                    "0100" -> "410000308001"
                    "0111" -> "411199"
                    "0120" -> "412000002000"
                    "010B" -> "410BA2"
                    "010C" -> "410C2EE0"
                    "0133" -> "413364"
                    else -> error("Unexpected command $it")
                }
            }
            val limited = adapter {
                when (it) {
                    "0100" -> "7E8 06 41 00 00 30 00 01 55"
                    "0120" -> "412000000001"
                    "0140" -> "414008000000"
                    "0145" -> "414533"
                    "010B" -> "7E8 03 41 0B 5F 00 00 00 00"
                    "010C" -> "7E8 04 41 0C 8C A0 00 00 00"
                    else -> error("Unexpected command $it")
                }
            }
            fun pressure(id: Int, label: String, number: String, unit: String) {
                instrumentation.waitForIdleSync()
                scenario.onActivity { activity ->
                    val tile = activity.findViewById<View>(id)
                    assertEquals(label, tile.findViewById<TextView>(R.id.label).text.toString())
                    assertEquals(number, tile.findViewById<TextView>(R.id.value).text.toString())
                    assertEquals(unit, tile.findViewById<TextView>(R.id.unit).text.toString())
                }
            }
            scenario.onActivity { model.connect { turbo } }
            withTimeout(5_000) { model.state.first { it.readings.boostBar == 0.62 } }
            pressure(R.id.obdBoost, "增压估算", "+0.62", "bar")
            pressure(R.id.obdPressurePeak, "增压峰值", "+0.62", "bar")
            onView(withText("节气门开度")).check(matches(isDisplayed()))
            scenario.onActivity { model.stop() }
            onView(withId(R.id.obdRpm)).check(matches(withText("--")))
            pressure(R.id.obdPressurePeak, "增压峰值", "--", "bar")
            scenario.onActivity { model.connect { limited } }
            withTimeout(5_000) { model.state.first { it.readings.values[Pid.RELATIVE_THROTTLE] == 20.0 } }
            pressure(R.id.obdBoost, "歧管绝压", "95", "kPa")
            pressure(R.id.obdPressurePeak, "绝压峰值", "95", "kPa")
            onView(withText("相对节气门")).check(matches(isDisplayed()))
            scenario.onActivity {
                val tile = it.findViewById<View>(R.id.obdThrottle)
                assertEquals(20, tile.findViewById<ProgressBar>(R.id.level).progress)
            }
            onView(withId(R.id.obdRpm)).check(matches(withText("9000")))
            onView(withText("+0.62")).check(doesNotExist())
            assertEquals(Phase.LIVE, model.state.value.phase)
        }
    }
}
