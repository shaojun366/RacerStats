package com.example.racerstats

import android.view.View
import android.widget.TextView
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onData
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.racerstats.obd.ElmLink
import com.example.racerstats.obd.ObdViewModel
import com.example.racerstats.obd.Pid
import com.example.racerstats.obd.VehicleProfile
import com.google.android.material.bottomnavigation.BottomNavigationView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.equalTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VehicleProfileTest {
    @Test fun switchingToThe992InSettingsUpdatesTheDashboardAndPersists() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            onView(allOf(withContentDescription("设置"), isDisplayed())).perform(click())
            onView(withText("车况车型")).perform(click())
            onData(equalTo("保时捷 911 (992) · 涡轮增压")).perform(click())
            pressBack()
            showDashboard(scenario)
            onView(withText("PORSCHE / 992")).check(matches(isDisplayed()))
            onView(withText("增压估算")).check(matches(isDisplayed()))
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            showDashboard(scenario)
            onView(withText("PORSCHE / 992")).check(matches(isDisplayed()))
            onView(withText("911 · 涡轮")).perform(click())
            onData(equalTo("玛莎拉蒂 Ghibli · 2015")).perform(click())
            onView(withText("GHIBLI")).check(matches(isDisplayed()))
        }
    }

    @Test fun naturallyAspiratedDemoShowsManifoldPressureAndSwitchesBackToBoost() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            showDashboard(scenario)
            onView(withId(R.id.vehiclePicker)).perform(click())
            onData(equalTo("保时捷 911 (992) · 自然吸气")).perform(click())
            scenario.onActivity { it.findViewById<View>(R.id.obdDemo).performClick() }
            onView(withText("911 · 自吸")).check(matches(isDisplayed()))
            scenario.onActivity {
                val name = it.findViewById<TextView>(R.id.modelName)
                val available = name.width - name.compoundPaddingLeft - name.compoundPaddingRight
                assertTrue("Clipped " + name.text, name.paint.measureText(name.text.toString()) <= available + 1)
                assertEquals(name.text.length, name.layout.getLineEnd(0))
                assertEquals(0, name.layout.getEllipsisCount(0))
            }
            onView(withText("歧管绝压")).check(matches(isDisplayed()))
            onView(withText("kPa")).check(matches(isDisplayed()))
            scenario.onActivity {
                val meter = it.findViewById<View>(R.id.obdBoost)
                assertTrue(meter.findViewById<TextView>(R.id.value).text.toString().toInt() in 1..101)
            }
            onView(withId(R.id.vehiclePicker)).perform(click())
            onData(equalTo("玛莎拉蒂 Ghibli · 2015")).perform(click())
            onView(withId(R.id.obdStatus)).check(matches(withText(R.string.obd_demo_status)))
            onView(withText("增压估算")).check(matches(isDisplayed()))
            onView(withText("bar")).check(matches(isDisplayed()))
        }
    }

    @Test fun paddedCanRepliesFeedThe992WithoutBarometricPressureAndLockTheSelection(): Unit = runBlocking {
        val adapter = object : ElmLink {
            override suspend fun open() = Unit
            override fun close() = Unit
            override suspend fun request(command: String) = when (command) {
                "ATZ" -> "ELM327"
                "ATE0", "ATL0", "ATH0", "ATSP0" -> "OK"
                "0100" -> "7E8 06 41 00 00 30 00 00 55"
                "010B" -> "7E8 03 41 0B 5F 00 00 00 00"
                "010C" -> "7E8 04 41 0C 8C A0 00 00 00"
                "ATRV" -> "13.7V"
                else -> error("Unexpected command $command")
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            showDashboard(scenario)
            lateinit var model: ObdViewModel
            scenario.onActivity {
                model = ViewModelProvider(it)[ObdViewModel::class.java]
                model.selectVehicle(VehicleProfile.NA_992)
                model.connect { adapter }
                model.selectVehicle(VehicleProfile.GHIBLI)
                assertEquals(VehicleProfile.NA_992, model.currentVehicle)
            }
            try {
                withTimeout(5_000) { model.state.first { it.readings.values[Pid.MAP] == 95.0 } }
                onView(withId(R.id.obdRpm)).check(matches(withText("9000")))
                onView(withText("95")).check(matches(isDisplayed()))
                onView(withId(R.id.vehiclePicker)).perform(click())
                onView(withText(R.string.vehicle_disconnect)).check(matches(isDisplayed()))
                pressBack()
                onView(withId(R.id.obdStatus)).check(matches(withText(R.string.obd_live)))
            } finally {
                scenario.onActivity {
                    model.stop()
                    model.selectVehicle(VehicleProfile.GHIBLI)
                }
            }
            onView(withId(R.id.obdRpm)).check(matches(withText("--")))
        }
    }

    private fun showDashboard(scenario: ActivityScenario<MainActivity>) {
        scenario.onActivity { it.findViewById<BottomNavigationView>(R.id.bottomNav).selectedItemId = R.id.nav_obd }
        onView(withId(R.id.obdStatus)).check(matches(isDisplayed()))
    }
}
