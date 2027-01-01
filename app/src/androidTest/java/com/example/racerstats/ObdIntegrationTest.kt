package com.example.racerstats

import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.pressKey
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
import com.google.android.material.navigation.NavigationBarView
import java.io.EOFException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.hamcrest.Matchers.containsString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ObdIntegrationTest {
    @Test fun pairingHintsAreAvailableBeforeSelectingAnyDevice() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = R.id.nav_obd }
            onView(withId(R.id.obdConnect)).perform(click())
            val names = onView(withText(R.string.obd_pair_names)).check(matches(isDisplayed()))
            for (term in listOf("KONNWEI OBDII", "OBD2", "ELM327")) {
                names.check(matches(withText(containsString(term))))
            }
            val codes = onView(withText(R.string.obd_pair_code)).check(matches(isDisplayed()))
            for (code in listOf("1234", "0000")) codes.check(matches(withText(containsString(code))))
            onView(withText(R.string.obd_pair_note)).check(matches(withText(containsString("KW901"))))
            onView(withText(R.string.obd_settings)).check(matches(isDisplayed()))
            for (action in listOf(R.id.classic, R.id.ble, R.id.wifi)) {
                onView(withId(action)).check(matches(isCompletelyDisplayed()))
            }
            onView(withText(R.string.obd_wifi)).perform(click())
            onView(withId(R.id.obdIp)).check(matches(isDisplayed()))
            pressBack()
            onView(withId(R.id.obdStatus)).check(matches(withText(R.string.obd_idle)))
        }
    }

    @Test fun editingWifiAddressDoesNotTintTheWholeDashboard() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = R.id.nav_obd }
            fun dashboardMargin(): Int {
                instrumentation.waitForIdleSync()
                val position = IntArray(2)
                scenario.onActivity {
                    val page = it.findViewById<View>(R.id.viewPager)
                    page.getLocationOnScreen(position)
                    position[0] += (page.resources.displayMetrics.density * 6).toInt()
                    position[1] += page.height / 2
                }
                val screenshot = instrumentation.uiAutomation.takeScreenshot()
                return try {
                    screenshot.getPixel(position[0], position[1])
                } finally {
                    screenshot.recycle()
                }
            }

            val original = dashboardMargin()
            onView(withId(R.id.obdConnect)).perform(click())
            onView(withText(R.string.obd_wifi)).perform(click())
            onView(withId(R.id.obdIp)).perform(click(), pressKey(KeyEvent.KEYCODE_MOVE_END), closeSoftKeyboard())
            onView(withText(R.string.cancel)).perform(click())
            onView(withId(R.id.obdStatus)).check(matches(withText(R.string.obd_idle)))
            assertEquals(original, dashboardMargin())
        }
    }

    @Test fun demoIsOptInSurvivesRotationAndStopsOnTabChange() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun tab(id: Int) {
                scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = id }
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            }
            fun checkDemo(active: Boolean) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                scenario.onActivity {
                    val rpm = it.findViewById<TextView>(R.id.obdRpm).text.toString()
                    val status = it.findViewById<TextView>(R.id.obdStatus).text.toString()
                    if (active) {
                        assertEquals(it.getString(R.string.obd_demo_status), status)
                        assertNotEquals("--", rpm)
                        val meters = listOf(R.id.obdBoost, R.id.obdPressurePeak, R.id.obdCoolant,
                            R.id.obdOil, R.id.obdIntake, R.id.obdVoltage, R.id.obdFlow, R.id.obdAdvance,
                            R.id.obdThrottle, R.id.obdLoad)
                        for (id in meters) {
                            val tile = it.findViewById<View>(id)
                            val band = id == R.id.obdThrottle || id == R.id.obdLoad
                            val value = tile.findViewById<TextView>(if (band) R.id.bandValue else R.id.value)
                            assertTrue("Metric row collapsed", tile.height >= value.bottom && value.height > 0)
                            assertTrue("Missing metric width", value.width > 0)
                            assertNotEquals("--", value.text.toString())
                        }
                    } else {
                        assertEquals(it.getString(R.string.obd_idle), status)
                        assertEquals("--", rpm)
                    }
                }
            }
            tab(R.id.nav_obd)
            checkDemo(false)
            scenario.onActivity { it.findViewById<View>(R.id.obdDemo).performClick() }
            checkDemo(true)
            scenario.recreate()
            checkDemo(true)
            tab(R.id.nav_review)
            tab(R.id.nav_obd)
            checkDemo(false)
            scenario.onActivity { it.findViewById<View>(R.id.obdDemo).performClick() }
            checkDemo(true)
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            checkDemo(false)
        }
    }

    @Test fun partialVehicleDataAndLostLinkAreClearlyDistinguished(): Unit = runBlocking {
        val release = CompletableDeferred<Unit>()
        val sampled = CompletableDeferred<Unit>()
        val adapter = object : ElmLink {
            var rpmRequests = 0
            override suspend fun open() = Unit
            override fun close() = Unit
            override suspend fun request(command: String) = when (command) {
                "ATZ" -> "ELM327"
                "ATE0", "ATL0", "ATH0", "ATSP0" -> "OK"
                "0100" -> "41 00 00 30 80 00"
                "010C" -> {
                    if (++rpmRequests == 3) {
                        sampled.complete(Unit)
                        release.await()
                        throw EOFException()
                    }
                    "41 0C 2E E0"
                }
                "010B" -> "41 0B A2"
                "0111" -> "41 11 66"
                "ATRV" -> "12.7V"
                "0902" -> "NO DATA"
                else -> error("Unsupported request $command")
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            lateinit var model: ObdViewModel
            scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = R.id.nav_obd }
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                model = ViewModelProvider(it)[ObdViewModel::class.java]
                model.connect { adapter }
            }
            withTimeout(5_000) {
                sampled.await()
                model.state.first { it.readings.adapterVolts == 12.7 }
            }
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                fun metric(id: Int) = activity.findViewById<View>(id).findViewById<TextView>(R.id.value).text.toString()
                assertEquals("3000", activity.findViewById<TextView>(R.id.obdRpm).text.toString())
                assertEquals("40", activity.findViewById<View>(R.id.obdThrottle).findViewById<TextView>(R.id.bandValue).text.toString())
                assertEquals("162", metric(R.id.obdBoost))
                val pressure = activity.findViewById<View>(R.id.obdBoost)
                assertEquals("kPa", pressure.findViewById<TextView>(R.id.unit).text.toString())
                assertEquals("--", metric(R.id.obdOil))
                assertEquals("12.7", metric(R.id.obdVoltage))
                val label = activity.findViewById<View>(R.id.obdVoltage).findViewById<TextView>(R.id.label)
                assertEquals(activity.getString(R.string.obd_adapter_voltage), label.text.toString())
            }
            release.complete(Unit)
            withTimeout(5_000) { model.state.first { it.phase == Phase.ERROR } }
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                assertEquals("--", it.findViewById<TextView>(R.id.obdRpm).text.toString())
                assertEquals(it.getString(R.string.obd_err_lost), it.findViewById<TextView>(R.id.obdHint).text.toString())
            }
        }
    }
}
