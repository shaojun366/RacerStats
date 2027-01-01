package com.example.racerstats

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isChecked
import androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.racerstats.appearance.skinBad
import com.example.racerstats.obd.Dashboard
import com.example.racerstats.obd.ElmLink
import com.example.racerstats.obd.Engine
import com.example.racerstats.obd.ObdViewModel
import com.example.racerstats.obd.Phase
import com.example.racerstats.obd.Pid
import com.example.racerstats.obd.VehicleId
import com.example.racerstats.obd.VehicleProfile
import com.google.android.material.navigation.NavigationBarView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.not
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VehicleIntegrationTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val carA = "4902013144344750303052353542313233343536"
    private val carB = carA.dropLast(1) + "7"
    private val ghibli = VehicleProfile(Engine.GHIBLI_330, 6250)
    private val porsche = VehicleProfile(Engine.CARRERA_S_1)

    @Before @After fun resetProfiles() {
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

    @Volatile private var rpmReply = "410C4E20"
    private fun adapter(vin: String) = object : ElmLink {
        override suspend fun open() = Unit
        override fun close() = Unit
        override suspend fun request(command: String) = when (command) {
            "ATZ" -> "ELM327"
            "ATE0", "ATL0", "ATH0", "ATSP0" -> "OK"
            "0100" -> "410000180000"
            "0902" -> vin
            "010C" -> rpmReply
            "010D" -> "410D46"
            "ATRV" -> "13.8V"
            else -> error("Unexpected request")
        }
    }

    private fun connect(model: ObdViewModel, vin: String): Dashboard {
        instrumentation.runOnMainSync { model.connect { adapter(vin) } }
        return runBlocking { withTimeout(5000) { model.state.first { it.phase == Phase.LIVE } } }
    }

    @Test fun noVinManualChoiceAndDemoStaySeparateFromConfirmedVehicles() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            app.onActivity { model.setAutomatic(true) }
            connect(model, carA)
            app.onActivity { model.applyProfile(ghibli) }
            assertEquals(VehicleProfile(), connect(model, "NO DATA").profile)
            app.onActivity { assertTrue(model.applyProfile(porsche)) }
            assertEquals(porsche, model.state.value.profile)
            assertEquals(VehicleProfile(), connect(model, "?").profile)
            assertEquals(ghibli, connect(model, carA).profile)
            app.onActivity {
                model.demo(porsche)
                assertEquals(porsche, model.state.value.profile)
                assertTrue(model.applyProfile(VehicleProfile(Engine.CARRERA_S_2)))
                assertEquals(Engine.CARRERA_S_2, model.state.value.profile.engine)
            }
            assertEquals(ghibli, connect(model, carA).profile)
            app.onActivity {
                model.setAutomatic(false)
                assertEquals(VehicleProfile(), model.state.value.profile)
                assertTrue(model.applyProfile(porsche))
            }
            assertEquals(VehicleId.NotRead, connect(model, carA).vehicle)
            assertEquals(VehicleProfile(), model.state.value.profile)
            app.onActivity { model.setAutomatic(true) }
            runBlocking { withTimeout(5000) { model.state.first { it.profile == ghibli } } }
        }
    }

    @Test fun forgetRemovesVehicleReferencesWithoutChangingLiveData() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            app.onActivity { model.setAutomatic(true) }
            val original = connect(model, carA)
            app.onActivity { model.applyProfile(ghibli) }
            assertTrue(model.hasBindings)
            val stored = instrumentation.targetContext.getSharedPreferences("vehicle_profiles", Context.MODE_PRIVATE).all
            assertFalse(stored.toString().contains("1D4GP00R55B123456"))
            assertFalse(stored.toString().contains(carA))
            app.onActivity { model.forgetAll() }
            assertFalse(model.hasBindings)
            assertEquals(VehicleProfile(), model.state.value.profile)
            assertEquals(Phase.LIVE, model.state.value.phase)
            assertEquals(original.readings.values[Pid.RPM], model.state.value.readings.values[Pid.RPM])
            assertEquals(VehicleProfile(), connect(model, carA).profile)
            app.onActivity {
                model.applyProfile(porsche)
                model.applyProfile(VehicleProfile())
            }
            assertFalse(model.hasBindings)
            assertEquals(VehicleProfile(), connect(model, carA).profile)
        }
    }

    @Test fun previewIsAccessibleFromTheDashboardWithoutAnAdapter() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            onView(withId(R.id.vehicleEntry)).check(matches(isCompletelyDisplayed())).perform(click())
            onView(withId(R.id.engineCarrera2)).perform(click())
            onView(withId(R.id.vehicleTorque)).check(matches(withText(containsString("2200–6000"))))
            onView(withId(R.id.vehicleMax)).check(matches(withText(containsString("7500"))))
            onView(withId(R.id.applyVehicle)).perform(click())
            assertEquals(Phase.DEMO, model.state.value.phase)
            assertEquals(Engine.CARRERA_S_2, model.state.value.profile.engine)
            onView(withId(R.id.vehicleName)).check(matches(withText(containsString("992.2"))))
            onView(withId(R.id.tach)).perform(click())
            onView(withId(R.id.engineGhibli)).perform(click())
            onView(withId(R.id.vehicleMax)).check(matches(withText(containsString("6500"))))
            onView(withId(R.id.vehicleMax)).check(matches(withText(containsString("8000"))))
            onView(withId(R.id.vehicleCaution)).check(matches(withText(containsString("ECU 限转未确认"))))
            onView(withId(R.id.applyVehicle)).perform(click())
            assertEquals(Engine.GHIBLI_330, model.state.value.profile.engine)
            onView(withId(R.id.tach)).check(matches(withContentDescription(containsString("表盘红区 6500"))))
            assertFalse(model.hasBindings)
            onView(withId(R.id.obdDemo)).perform(click())
            assertEquals(VehicleProfile(), model.state.value.profile)
        }
    }

    @Test fun warningUsesCurrentRpmOnlyAndMissingRpmLeavesThePeakMarker() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            connect(model, "NO DATA")
            app.onActivity { model.applyProfile(VehicleProfile(Engine.GHIBLI_330, 4800)) }
            instrumentation.waitForIdleSync()
            app.onActivity {
                val digits = it.findViewById<TextView>(R.id.obdRpm)
                assertEquals("5000", digits.text.toString())
                assertEquals(it.skinBad, digits.currentTextColor)
                assertTrue(it.findViewById<View>(R.id.tach).contentDescription.contains("4800"))
            }
            rpmReply = "NO DATA"
            val gap = runBlocking { withTimeout(3000) { model.state.first {
                it.phase == Phase.LIVE && it.readings.values[Pid.RPM] == null
            } } }
            assertEquals(5000.0, gap.peaks.rpm)
            instrumentation.waitForIdleSync()
            app.onActivity {
                val digits = it.findViewById<TextView>(R.id.obdRpm)
                assertEquals(it.getString(R.string.obd_missing), digits.text.toString())
                assertFalse(it.skinBad == digits.currentTextColor)
            }
        }
    }

    @Test fun firstConnectionPromptsForConfirmationAndOnlySavesAValidChoice() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            connect(model, carA)
            onView(withId(R.id.vehicleEntry)).perform(click())
            onView(withId(R.id.vehicleAuto)).perform(click())
            runBlocking { withTimeout(5000) { model.state.first { it.vehicle is VehicleId.Known } } }
            onView(withId(R.id.applyVehicle)).check(matches(withText(containsString("通用仪表"))))
            onView(withId(R.id.engineCarrera1)).perform(click())
            onView(withId(R.id.applyVehicle)).check(matches(withText(R.string.vehicle_save)))
            onView(withId(R.id.vehicleMark)).perform(replaceText("8500"), closeSoftKeyboard())
            onView(withId(R.id.applyVehicle)).check(matches(not(isEnabled())))
            assertFalse(model.hasBindings)
            onView(withId(R.id.vehicleMark)).perform(replaceText("7150"), closeSoftKeyboard())
            onView(withId(R.id.applyVehicle)).perform(click())
            val saved = VehicleProfile(Engine.CARRERA_S_1, 7150)
            assertEquals(saved, model.state.value.profile)
            connect(model, carB)
            onView(withId(R.id.vehicleName)).check(matches(withText(containsString("确认车型"))))
            connect(model, "NO DATA")
            onView(withId(R.id.vehicleName)).check(matches(withText(containsString("手动选车"))))
            assertEquals(saved, connect(model, carA).profile)
            onView(withId(R.id.vehicleEntry)).perform(click())
            onView(withId(R.id.vehicleAuto)).perform(click())
            assertEquals(VehicleId.NotRead, model.state.value.vehicle)
        }
    }

    @Test fun rotatingAnUnconfirmedDraftDoesNotSaveItOrCopyItsRedlineToAnotherModel() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            onView(withId(R.id.tach)).perform(click())
            onView(withId(R.id.engineGhibli)).perform(click())
            onView(withId(R.id.vehicleMark)).perform(replaceText("6100"), closeSoftKeyboard())
            app.recreate()
            onView(withId(R.id.engineGhibli)).check(matches(isChecked()))
            onView(withId(R.id.vehicleMark)).check(matches(withText("6100")))
            assertFalse(model.hasBindings)
            onView(withId(R.id.engineCarrera1)).perform(click())
            onView(withId(R.id.vehicleMark)).check(matches(withText("")))
            onView(withId(R.id.applyVehicle)).perform(click())
            assertEquals(porsche, model.state.value.profile)
        }
    }

    @Test fun dialAlertNeverClaimsTheGhibliHasReachedAnEcuLimit() {
        rpmReply = "410C6590" // 6500 rpm
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            connect(model, "NO DATA")
            app.onActivity { model.applyProfile(VehicleProfile(Engine.GHIBLI_330)) }
            onView(withId(R.id.obdHint)).check(matches(withText(containsString("表盘红区 6500"))))
            app.onActivity { model.applyProfile(VehicleProfile(Engine.GHIBLI_330, 6750)) }
            onView(withId(R.id.obdHint)).check(matches(withText(containsString("最大功率转速 5000"))))
        }
    }

    @Test fun liveHintFollowsSelectedEngineAtTheSameRpm() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            connect(model, "NO DATA")
            fun select(profile: VehicleProfile, expected: String) {
                app.onActivity { assertTrue(model.applyProfile(profile)) }
                onView(withId(R.id.obdHint)).check(matches(withText(containsString(expected))))
            }
            select(ghibli, "最大功率转速 5000")
            select(porsche, "2300–5000")
            select(VehicleProfile(Engine.CARRERA_S_2), "2200–6000")
            select(VehicleProfile(Engine.GENERIC, 4800), "红区 4800")
            select(VehicleProfile(), "已收到")
        }
    }

    @Test fun enablingLookupKeepsAnUnconfirmedDraftForANewVinButNeverOverwritesASavedCar() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            connect(model, carA)
            onView(withId(R.id.vehicleEntry)).perform(click())
            onView(withId(R.id.engineGhibli)).perform(click())
            onView(withId(R.id.vehicleMark)).perform(replaceText("6250"), closeSoftKeyboard())
            onView(withId(R.id.vehicleAuto)).perform(click())
            runBlocking { withTimeout(5000) { model.state.first { it.vehicle is VehicleId.Known } } }
            onView(withId(R.id.engineGhibli)).check(matches(isChecked()))
            onView(withId(R.id.vehicleMark)).check(matches(withText("6250")))
            assertFalse(model.hasBindings)
            assertEquals(VehicleProfile(), model.state.value.profile)
            onView(withId(R.id.applyVehicle)).perform(click())
            assertEquals(ghibli, model.state.value.profile)
            app.onActivity { model.setAutomatic(false) }
            onView(withId(R.id.vehicleEntry)).perform(click())
            onView(withId(R.id.engineCarrera2)).perform(click())
            onView(withId(R.id.vehicleAuto)).perform(click())
            runBlocking { withTimeout(5000) { model.state.first { it.profile == ghibli } } }
            onView(withId(R.id.engineGhibli)).check(matches(isChecked()))
            onView(withId(R.id.vehicleMark)).check(matches(withText("6250")))
        }
    }

    @Test fun onlyAnExplicitlyBoundCarRecallsItsOwnSettingsAfterRestart() {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            assertFalse(model.automatic)
            app.onActivity { model.setAutomatic(true) }
            val first = connect(model, carA)
            assertTrue(first.vehicle is VehicleId.Known)
            assertEquals(VehicleProfile(), first.profile)
            app.onActivity { model.applyProfile(ghibli) }
            assertEquals(ghibli, model.state.value.profile)
            assertEquals(VehicleProfile(), connect(model, carB).profile)
            app.onActivity { model.applyProfile(porsche) }
        }
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val model = open(app)
            assertTrue(model.automatic)
            assertEquals(porsche, connect(model, carB).profile)
            assertEquals(ghibli, connect(model, carA).profile)
            app.onActivity { model.stop() }
            assertEquals(VehicleProfile(), model.state.value.profile)
        }
    }
}
