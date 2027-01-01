package com.example.racerstats

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.racerstats.obd.Dashboard
import com.example.racerstats.obd.ElmLink
import com.example.racerstats.obd.Engine
import com.example.racerstats.obd.ObdViewModel
import com.example.racerstats.obd.Phase
import com.example.racerstats.obd.VehicleProfile
import com.google.android.material.navigation.NavigationBarView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.hamcrest.CoreMatchers.containsString
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RunIntegrationTest {
    @Test fun turningOffMatchingPreservesRecordsAndForgettingRemovesOnlyConfirmedCars() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            connect(model, "NO DATA")
            app.onActivity { model.stop(); model.setAutomatic(true) }
            connect(model, carA)
            app.onActivity { model.applyProfile(porsche); model.setAutomatic(false); model.stop() }
            assertTrue(model.records().any { it.key != null })
            app.onActivity { model.setAutomatic(true) }
            connect(model, carA)
            app.onActivity { model.forgetAll(); model.stop() }
            assertTrue(model.records().none { it.key != null })
            assertTrue(model.records().any { it.key == null })
            connect(model, carB)
            app.onActivity { model.applyProfile(ghibli); model.applyProfile(VehicleProfile()); model.stop() }
            assertTrue(model.records().none { it.key != null })
        }
    }

    @Test fun stoppingTheEngineImmediatelyCheckpointsElapsedTimeAndZeroRpmVoltage() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            app.onActivity { model.setAutomatic(true) }
            connect(model, carA)
            app.onActivity { model.applyProfile(porsche) }
            awaitFrame(model) { (it.book?.totalMs ?: 0) > 300L }
            rpm = "410C0000"
            volts = "41423200"
            val stopped = awaitFrame(model) { it.book?.recent?.first()?.zero?.volts == 12.8 }
            val saved = model.records().single()
            assertEquals(stopped.book?.totalMs, saved.totalMs)
            assertEquals(12.8, saved.recent.single().zero?.volts)
            app.onActivity { model.stop() }
            assertEquals(saved.totalMs, model.records().single().totalMs)
        }
    }

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val carA = "4902013144344750303052353542313233343536"
    private val carB = carA.dropLast(1) + "7"
    private val porsche = VehicleProfile(Engine.CARRERA_S_1)
    private val ghibli = VehicleProfile(Engine.GHIBLI_330)
    @Volatile private var rpm = "410C0C80"
    @Volatile private var volts = "414236B0"

    @Before @After fun clearTestData() {
        instrumentation.targetContext.getSharedPreferences("vehicle_profiles", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun open(scenario: ActivityScenario<MainActivity>): ObdViewModel {
        lateinit var model: ObdViewModel
        scenario.onActivity {
            it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = R.id.nav_obd
            model = ViewModelProvider(it)[ObdViewModel::class.java]
        }
        instrumentation.waitForIdleSync()
        return model
    }

    private fun connect(model: ObdViewModel, vin: String) {
        val socket = object : ElmLink {
            override suspend fun open() = Unit
            override fun close() = Unit
            override suspend fun request(command: String) = when (command) {
                "ATZ" -> "ELM327"
                "ATE0", "ATL0", "ATH0", "ATSP0" -> "OK"
                "0100" -> "410000100001"
                "0120" -> "412000000001"
                "0140" -> "414040000001"
                "0160" -> "416000000002"
                "017F" -> "417F010036EE800000000000000000"
                "0902" -> vin
                "010C" -> if (rpm == "EOF") throw java.io.EOFException() else rpm
                "0142" -> volts
                else -> error("Unexpected request $command")
            }
        }
        instrumentation.runOnMainSync { model.connect { socket } }
        awaitFrame(model) { it.phase == Phase.LIVE }
    }

    private fun awaitFrame(model: ObdViewModel, matches: (Dashboard) -> Boolean): Dashboard =
        runBlocking { withTimeout(5000) { model.state.first { matches(it) } } }

    @Test fun batteryInfoIsAvailableOfflineFromBothScreensWithoutStartingAConnection() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            fun guide(id: Int) {
                onView(withId(id)).check(matches(isCompletelyDisplayed())).perform(click())
                onView(withId(R.id.batteryTarget)).check(matches(withText(containsString("13.2 V"))))
                onView(withId(R.id.batterySoc)).check(matches(withText(containsString("40%"))))
                onView(withId(R.id.batteryUse)).check(matches(withText(containsString("13.3–14.5 V"))))
                onView(withId(R.id.batteryCaution)).check(matches(withText(containsString("OBD"))))
                onView(withId(R.id.batteryBack)).perform(click())
            }
            guide(R.id.obdBatteryInfo)
            onView(withId(R.id.obdVoltage)).perform(click())
            guide(R.id.runBatteryInfo)
            assertEquals(Phase.IDLE, model.state.value.phase)
            assertTrue(model.records().isEmpty())
        }
    }

    @Test fun voltageTileOpensLiveHoursAndDisconnectOnlyShowsDatedHistory() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            app.onActivity { model.setAutomatic(true) }
            rpm = "410C0000"
            volts = "41423390"
            connect(model, carA)
            app.onActivity { model.applyProfile(porsche) }
            awaitFrame(model) { it.book?.recent?.first()?.zero != null }
            onView(withId(R.id.obdVoltage)).perform(click())
            onView(withId(R.id.runDuration)).check(matches(withText("00:00:00")))
            onView(withId(R.id.runTotal)).check(matches(withText("0 h 00 m 00 s")))
            onView(withId(R.id.runEcu)).check(matches(withText(containsString("1000 h"))))
            onView(withId(R.id.runVolts)).check(matches(withText("13.20 V")))
            onView(withId(R.id.runZero)).check(matches(withText("13.20 V")))
            onView(withId(R.id.runVoltTime)).check(matches(withText(containsString("ECU"))))
            onView(withId(R.id.runPicker)).check(matches(withText(containsString("992.1"))))
            app.onActivity { model.stop() }
            onView(withId(R.id.runVoltTitle)).check(matches(withText(containsString("末次"))))
            onView(withId(R.id.runZeroTime)).check(matches(isCompletelyDisplayed()))
            app.recreate()
            onView(withId(R.id.runZero)).check(matches(withText("13.20 V")))
            onView(withId(R.id.runVoltTime)).check(matches(withText(containsString("/"))))
        }
    }

    @Test fun twoCarsSharingAnAdapterKeepHoursAndZeroRpmVoltageAcrossRestarts() {
        var savedMs = 0L
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            app.onActivity { model.setAutomatic(true) }
            connect(model, carA)
            awaitFrame(model) { (it.book?.recent?.first()?.runningMs ?: 0) > 250L }
            app.onActivity { model.applyProfile(porsche) }
            rpm = "410C0000"
            volts = "41423390"
            val off = awaitFrame(model) { it.book?.recent?.first()?.zero?.volts == 13.2 }
            savedMs = requireNotNull(off.book?.totalMs)
            assertTrue(savedMs > 250L)
            app.onActivity { model.resetPeaks() }
            volts = "41423200"
            awaitFrame(model) { it.book?.recent?.first()?.zero?.volts == 12.8 }
            rpm = "EOF"
            awaitFrame(model) { it.phase == Phase.ERROR }
            rpm = "410C0000"
            connect(model, carB)
            app.onActivity {
                model.applyProfile(ghibli)
                model.stop()
                model.demo(porsche)
                model.stop()
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            val records = model.records()
            assertEquals(2, records.size)
            val a = records.single { it.recent.first().engine == porsche.engine }
            assertEquals(savedMs, a.totalMs)
            assertEquals(savedMs, a.recent.single().runningMs)
            assertEquals(3600000L, a.recent.single().ecuSeconds)
            assertEquals(12.8, a.recent.single().zero?.volts)
            assertEquals(0L, records.single { it.recent.first().engine == ghibli.engine }.totalMs)
            connect(model, carA)
            assertEquals(savedMs, model.state.value.book?.totalMs)
            app.onActivity { model.stop() }
            assertEquals(2, model.records().single { it.key == a.key }.recent.size)
        }
    }
}
