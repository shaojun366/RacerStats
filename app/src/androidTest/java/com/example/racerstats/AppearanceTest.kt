package com.example.racerstats

import android.content.Context
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.view.View
import android.widget.TextView
import androidx.core.content.edit
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.racerstats.obd.ElmLink
import com.example.racerstats.obd.ObdViewModel
import com.example.racerstats.obd.Phase
import com.google.android.material.bottomnavigation.BottomNavigationView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.hamcrest.Matchers.allOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppearanceTest {
    @Test fun launcherUsesRedArcNameAndThemedIcon() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = context.applicationInfo
        assertEquals("赤弧", info.loadLabel(context.packageManager).toString())
        val icon = info.loadIcon(context.packageManager)
        assertTrue(icon is AdaptiveIconDrawable)
        if (Build.VERSION.SDK_INT >= 33) assertNotNull((icon as AdaptiveIconDrawable).monochrome)
    }

    @Test fun upgradeKeepsTheSelectedColorFamily() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        val previous = prefs.getString("skin", null)
        try {
            for ((key, series) in listOf(
                "asuka" to "EMBER", "unit01" to "PULSE", "zero" to "GLACIER", "gt" to "NIGHT"
            )) {
                prefs.edit { putString("skin", key) }
                ActivityScenario.launch(MainActivity::class.java).use {
                    onView(withId(R.id.activeSeries)).check(matches(withText(series)))
                }
            }
        } finally {
            prefs.edit { putString("skin", previous) }
        }
    }

    @Test fun settingsOffersAllFourSkins() {
        ActivityScenario.launch(MainActivity::class.java).use {
            onView(allOf(withContentDescription("设置"), isDisplayed())).perform(click())
            onView(withText("界面皮肤")).check(matches(isDisplayed()))
            for (name in listOf("熔岩红", "脉冲紫", "冰川蓝", "夜赛黑金")) {
                onView(withText(name)).check(matches(isEnabled()))
            }
        }
    }

    @Test fun changingSkinUpdatesTheBrandAndSurvivesRelaunch() {
        ActivityScenario.launch(MainActivity::class.java).use {
            selectSkin("脉冲紫")
            onView(withId(R.id.activeSeries)).check(matches(withText("PULSE")))
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            onView(withId(R.id.activeSeries)).check(matches(withText("PULSE")))
            selectSkin("熔岩红")
            onView(withId(R.id.activeSeries)).check(matches(withText("EMBER")))
        }
    }

    @Test fun settingsAndHeaderShareTheSelectedInstrumentPalette() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            selectSkin("夜赛黑金")
            onView(withId(R.id.activeSeries)).check(matches(withText("NIGHT")))
            scenario.recreate()
            onView(withId(R.id.activeSeries)).check(matches(withText("NIGHT")))
            onView(allOf(withContentDescription("设置"), isDisplayed())).perform(click())
            onView(withText("夜赛黑金")).perform(scrollTo()).check(matches(isDisplayed()))
            onView(withText("熔岩红")).perform(scrollTo(), click())
        }
    }

    @Test fun everyTabUsesTheChosenLivery() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val colors = mutableSetOf<Int>()
            for (name in listOf("夜赛黑金", "脉冲紫", "冰川蓝", "熔岩红")) {
                selectSkin(name)
                var primary = 0
                scenario.onActivity {
                    primary = it.findViewById<TextView>(R.id.activeSeries).currentTextColor
                    assertTrue("Expected distinct livery for $name", colors.add(primary))
                }
                for ((tab, text) in listOf(
                    R.id.nav_live to R.id.tvSessionState,
                    R.id.nav_track to R.id.fabAddTrack,
                    R.id.nav_review to R.id.tvHistoryBest,
                    R.id.nav_obd to R.id.obdSpeed
                )) {
                    scenario.onActivity { it.findViewById<BottomNavigationView>(R.id.bottomNav).selectedItemId = tab }
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                    scenario.onActivity { activity ->
                        val control = activity.findViewById<TextView>(text)
                        val color = if (tab == R.id.nav_track) control.backgroundTintList?.getColorForState(control.drawableState, 0)
                            else control.currentTextColor
                        assertEquals(name + " " + activity.resources.getResourceEntryName(text), primary, color)
                    }
                }
                scenario.onActivity { it.findViewById<BottomNavigationView>(R.id.bottomNav).selectedItemId = R.id.nav_live }
            }
        }
    }

    @Test fun settingsOnTheDashboardPreservesLiveTelemetry(): Unit = runBlocking {
        val adapter = object : ElmLink {
            @Volatile var closed = false
            override suspend fun open() = Unit
            override fun close() { closed = true }
            override suspend fun request(command: String) = when (command) {
                "ATZ" -> "ELM327"
                "ATE0", "ATL0", "ATH0", "ATSP0" -> "OK"
                "0100" -> "41 00 00 10 00 00"
                "010C" -> "41 0C 2E E0"
                "ATRV" -> "13.8V"
                else -> error("Unexpected command $command")
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.findViewById<BottomNavigationView>(R.id.bottomNav).selectedItemId = R.id.nav_obd }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            lateinit var monitor: ObdViewModel
            scenario.onActivity {
                monitor = ViewModelProvider(it)[ObdViewModel::class.java]
                monitor.connect { adapter }
            }
            withTimeout(5_000) { monitor.state.first { it.phase == Phase.LIVE } }
            for (skin in listOf("脉冲紫", "熔岩红")) {
                selectSkin(skin)
                onView(withId(R.id.obdRpm)).check(matches(withText("3000")))
                onView(withId(R.id.obdStatus)).check(matches(withText(R.string.obd_live)))
                assertFalse(adapter.closed)
            }
        }
    }

    @Test fun brandedHeaderLeavesSpaceForTimingAndHistory() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            onView(withId(R.id.btnStart)).check(matches(isDisplayed()))
            onView(withId(R.id.tvLapTime)).check(matches(isDisplayed()))
            val config = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration
            if (config.screenHeightDp >= 730 && config.fontScale <= 1f) {
                onView(withId(R.id.tvSpeed)).check(matches(isCompletelyDisplayed()))
                onView(withId(R.id.vmaxContainer)).check(matches(isCompletelyDisplayed()))
            }
            for ((tab, list) in listOf(R.id.nav_review to R.id.recyclerLaps, R.id.nav_track to R.id.rvTracks)) {
                scenario.onActivity { it.findViewById<BottomNavigationView>(R.id.bottomNav).selectedItemId = tab }
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                scenario.onActivity { activity ->
                    val content = activity.findViewById<View>(list).parent as View
                    assertTrue("No room for list on tab $tab", content.height >= 48 * activity.resources.displayMetrics.density)
                }
            }
        }
    }

    @Test fun mainActionsFitWithoutClippingTheirText() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun checkLabels(vararg ids: Int) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                scenario.onActivity { activity ->
                    ids.forEach { id ->
                        val text = activity.findViewById<TextView>(id)
                        val height = text.height - text.compoundPaddingTop - text.compoundPaddingBottom
                        assertTrue("Clipped " + text.text, text.layout.height <= height)
                    }
                }
            }
            checkLabels(R.id.btnStart, R.id.btnLap, R.id.btnStop)
            scenario.onActivity { it.findViewById<BottomNavigationView>(R.id.bottomNav).selectedItemId = R.id.nav_review }
            checkLabels(R.id.btnFilterTrack, R.id.btnClearHistory)
        }
    }

    @Test fun changingSkinWhileTimingKeepsElapsedTimeAndPreviousLaps() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            var previous: List<RecordedLap> = emptyList()
            scenario.onActivity {
                val session = ViewModelProvider(it)[SessionViewModel::class.java]
                previous = session.history.value.orEmpty().toList()
                session.start()
            }
            selectSkin("冰川蓝")
            onView(withId(R.id.btnStart)).check(matches(withText(R.string.pause)))
            var elapsed = 0L
            scenario.onActivity {
                elapsed = ViewModelProvider(it)[SessionViewModel::class.java].timer.lapElapsed
                assertTrue(elapsed > 0)
            }
            selectSkin("熔岩红")
            scenario.onActivity {
                val session = ViewModelProvider(it)[SessionViewModel::class.java]
                assertTrue(session.timer.isRunning)
                assertTrue(session.timer.lapElapsed > elapsed)
                assertEquals(previous, session.history.value)
                session.stop()
            }
        }
    }

    private fun selectSkin(name: String) {
        onView(allOf(withContentDescription("设置"), isDisplayed())).perform(click())
        onView(withText(name)).perform(scrollTo(), click())
    }
}
