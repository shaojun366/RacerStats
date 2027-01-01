package com.example.racerstats

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.SystemClock
import android.widget.TextView
import androidx.core.content.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CockpitTest {
    @Test fun voltageTileKeepsItsLabelAndValueBesideTheBatteryInfoButton() = landscape { scenario ->
        onView(withId(R.id.nav_obd)).perform(click())
        onView(withId(R.id.obdDemo)).perform(click())
        visible(R.id.obdVoltage, R.id.obdBatteryInfo)
        scenario.onActivity { activity ->
            val tile = activity.findViewById<android.view.View>(R.id.obdVoltage)
            for (id in listOf(R.id.label, R.id.value, R.id.unit)) {
                val text = tile.findViewById<TextView>(id)
                val width = text.width - text.compoundPaddingLeft - text.compoundPaddingRight
                assertTrue("Clipped ${text.text} in $width px", text.paint.measureText(text.text.toString()) <= width + 1)
            }
            assertTrue(activity.findViewById<android.view.View>(R.id.obdBatteryInfo).width >=
                48 * activity.resources.displayMetrics.density - 1)
        }
    }

    private fun ActivityScenario<MainActivity>.rotate(landscape: Boolean) {
        val expected = if (landscape) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
        onActivity {
            it.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        val deadline = SystemClock.elapsedRealtime() + 5_000
        var ready = false
        while (!ready && SystemClock.elapsedRealtime() < deadline) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            onActivity { ready = it.resources.configuration.orientation == expected }
            if (!ready) SystemClock.sleep(30)
        }
        assertTrue("Activity did not rotate to $expected", ready)
    }

    private fun landscape(block: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.rotate(landscape = true)
            block(scenario)
        }
    }

    @Test fun rotatingBackToPortraitRestoresReadoutsAndSelectedPage() = landscape { scenario ->
        onView(withId(R.id.tvGpsStatus)).perform(click())
        androidx.test.espresso.Espresso.pressBack()
        scenario.rotate(landscape = false)
        visible(R.id.chipHz, R.id.chipSats, R.id.chipAcc)
        onView(withId(R.id.nav_obd)).perform(click())
        scenario.rotate(landscape = true)
        visible(R.id.obdRpm, R.id.obdConnect)
        scenario.rotate(landscape = false)
        visible(R.id.obdRpm, R.id.obdConnect)
        onView(withId(R.id.nav_live)).perform(click())
        visible(R.id.tvGpsStatus, R.id.chipAcc)
    }

    private fun visible(vararg ids: Int) = ids.forEach { onView(withId(it)).check(matches(isCompletelyDisplayed())) }

    @Test fun runtimeAndBatteryGuideFitInLandscape() = landscape {
        onView(withId(R.id.nav_obd)).perform(click())
        visible(R.id.obdVoltage, R.id.obdBatteryInfo)
        onView(withId(R.id.obdVoltage)).perform(click())
        visible(R.id.runDuration, R.id.runTotal, R.id.runEcu, R.id.runBatteryInfo, R.id.runZeroTime, R.id.runCompare)
        onView(withId(R.id.runBatteryInfo)).perform(click())
        visible(R.id.batteryTarget, R.id.batteryUse, R.id.batterySoc, R.id.batteryCaution)
        onView(withId(R.id.batteryBack)).perform(click())
        visible(R.id.runDuration)
    }

    @Test fun profilePickerAndAllReferenceValuesFitInLandscape() = landscape {
        onView(withId(R.id.nav_obd)).perform(click())
        onView(withId(R.id.vehicleEntry)).perform(click())
        visible(R.id.vehicleStatus, R.id.vehicleAuto, R.id.engineGeneric, R.id.engineGhibli,
            R.id.engineCarrera1, R.id.engineCarrera2, R.id.applyVehicle)
        onView(withId(R.id.engineCarrera2)).perform(click())
        visible(R.id.profileTach, R.id.vehicleTorque, R.id.vehiclePower, R.id.vehicleMax,
            R.id.vehicleMark, R.id.vehicleCaution)
        onView(withId(R.id.applyVehicle)).perform(click())
        visible(R.id.vehicleName, R.id.tach, R.id.obdRpm, R.id.obdVoltage, R.id.obdDemo)
    }

    @Test fun commandHeadersKeepStatusAndLapCountReadable() {
        val prefs = InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("appearance", 0)
        val previous = prefs.getString("skin", null)
        try {
            prefs.edit { putString("skin", "command") }
            landscape { scenario ->
                fun fits(vararg ids: Int) {
                    visible(*ids)
                    scenario.onActivity { activity ->
                        for (id in ids) {
                            val label = activity.findViewById<TextView>(id)
                            val width = label.width - label.compoundPaddingLeft - label.compoundPaddingRight
                            val text = label.text.toString()
                            assertTrue("Clipped label $text in $width px", label.paint.measureText(text) <= width + 1)
                            if (id == R.id.vehicleName) {
                                assertTrue("Vehicle entry too small", label.textSize >= 11 * label.resources.displayMetrics.density - 1)
                            }
                        }
                    }
                }
                fits(R.id.tvSessionState, R.id.tvLapCount)
                onView(withId(R.id.nav_obd)).perform(click())
                onView(withId(R.id.obdDemo)).perform(click())
                fits(R.id.obdStatus, R.id.vehicleName, R.id.resetPeaks)
                scenario.rotate(landscape = false)
                fits(R.id.obdStatus, R.id.vehicleName, R.id.resetPeaks)
            }
        } finally {
            prefs.edit { putString("skin", previous) }
        }
    }

    @Test fun fallbackIsSelectableSavedAcrossRecreationAndDoesNotSilentlyStartGps() = landscape { scenario ->
        val prefs = InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("gps_receiver", 0)
        val initial = prefs.getBoolean("fallback", true)
        onView(withId(R.id.tvGpsStatus)).perform(click())
        visible(R.id.usePhone, R.id.findDragy, R.id.fallback, R.id.currentReceiver)
        onView(withId(R.id.fallback)).perform(click())
        scenario.recreate()
        onView(withId(R.id.fallback)).check { view, _ ->
            assertTrue((view as android.widget.CompoundButton).isChecked != initial)
        }
        onView(withId(R.id.fallback)).perform(click())
        scenario.onActivity {
            val state = androidx.lifecycle.ViewModelProvider(it)[SessionViewModel::class.java].location.receiver.value!!
            assertTrue(!state.running && state.source == null)
        }
    }

    @Test fun landscapeRecorderShowsTheRouteStatisticsAndStartActionTogether() = landscape {
        onView(withId(R.id.nav_track)).perform(click())
        onView(withId(R.id.fabAddTrack)).perform(click())
        visible(R.id.recordGps, R.id.recordingState, R.id.tvDistance, R.id.tvPointCount, R.id.btnStartFinish,
            R.id.btnTolerance, R.id.lineInstructions)
        if (!com.example.racerstats.maps.MapSupport.isConfigured(InstrumentationRegistry.getInstrumentation().targetContext)) {
            visible(R.id.routePreview, R.id.mapStatus)
        }
    }

    @Test fun settingsAndPositioningAreOneTapAwayInLandscape() = landscape {
        onView(withId(R.id.settings)).perform(click())
        visible(R.id.gpsSettings, R.id.skinList)
        onView(withId(R.id.gpsSettings)).perform(click())
        visible(R.id.usePhone, R.id.findDragy, R.id.fallback, R.id.receiverHelp)
    }

    @Test fun pairingMethodsAreVisibleWithoutScrolling() = landscape {
        onView(withId(R.id.nav_obd)).perform(click())
        onView(withId(R.id.obdConnect)).perform(click())
        visible(R.id.classic, R.id.ble, R.id.wifi)
        onView(androidx.test.espresso.matcher.ViewMatchers.withText(R.string.obd_pair_names))
            .check(matches(isCompletelyDisplayed()))
        onView(androidx.test.espresso.matcher.ViewMatchers.withText(R.string.obd_pair_code))
            .check(matches(isCompletelyDisplayed()))
    }

    @Test fun landscapeTelemetryNeedsNoSwipe() = landscape {
        visible(R.id.tvLapTime, R.id.tvDelta, R.id.tvPredicted, R.id.tvSpeed, R.id.tvVmax,
            R.id.tvLapCount, R.id.tvBestLap, R.id.tvLastLap, R.id.tvGpsStatus, R.id.chipHz,
            R.id.chipSats, R.id.chipAcc, R.id.btnSelectTrack, R.id.btnStart, R.id.btnLap, R.id.btnStop)
        onView(withId(R.id.nav_obd)).perform(click())
        onView(withId(R.id.obdDemo)).perform(click())
        visible(R.id.obdSpeed, R.id.obdRpm, R.id.tach, R.id.speedPeak, R.id.rpmPeak, R.id.resetPeaks,
            R.id.obdThrottle, R.id.obdLoad, R.id.obdBoost, R.id.obdPressurePeak, R.id.obdCoolant,
            R.id.obdOil, R.id.obdIntake, R.id.obdFlow, R.id.obdAdvance, R.id.obdVoltage, R.id.obdHint,
            R.id.obdConnect, R.id.obdDemo)
    }
}
