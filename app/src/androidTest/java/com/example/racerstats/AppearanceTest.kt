package com.example.racerstats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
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
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.racerstats.maps.TrackRouteView
import com.example.racerstats.obd.ElmLink
import com.example.racerstats.obd.ObdViewModel
import com.example.racerstats.obd.Phase
import com.example.racerstats.track.model.GpsPoint
import com.google.android.material.navigation.NavigationBarView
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
        assertEquals("RED ARC", info.loadLabel(context.packageManager).toString())
        val icon = info.loadIcon(context.packageManager)
        assertTrue(icon is AdaptiveIconDrawable)
        if (Build.VERSION.SDK_INT >= 33) assertNotNull((icon as AdaptiveIconDrawable).monochrome)
    }

    @Test fun upgradeReplacesRetiredGoldWithCommandAndKeepsOtherChoices() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        val previous = prefs.getString("skin", null)
        try {
            for ((key, series) in listOf(
                "night" to "COMMAND", "gt" to "COMMAND",
                "asuka" to "EMBER", "unit01" to "PULSE", "zero" to "GLACIER"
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
            onView(withText("夜赛黑金")).check(doesNotExist())
            for (name in listOf("熔岩红", "脉冲紫", "冰川蓝", "指挥中枢")) {
                onView(withText(name)).check(matches(isEnabled()))
            }
        }
    }

    @Test fun commandSectorsFollowTheSelectedPageAndLeaveWithTheSkin() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            selectSkin("指挥中枢")
            val labels = listOf(R.string.sector_timing, R.string.sector_track, R.string.sector_log, R.string.sector_engine)
            for ((index, id) in listOf(R.id.nav_live, R.id.nav_track, R.id.nav_review, R.id.nav_obd).withIndex()) {
                scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = id }
                onView(withText(labels[index])).check(matches(isCompletelyDisplayed()))
            }
            selectSkin("熔岩红")
            onView(allOf(withText(R.string.sector_engine), isDisplayed())).check(doesNotExist())
            onView(withId(R.id.obdConnect)).check(matches(isCompletelyDisplayed()))
        }
    }

    @Test fun commandHighlightsTheClockWithoutChangingTheUnderlyingReading() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            selectSkin("指挥中枢")
            onView(withId(R.id.tvLapTime)).check(matches(withText("00:00.000")))
            scenario.onActivity { activity ->
                val clock = activity.findViewById<TextView>(R.id.tvLapTime)
                val active = activity.findViewById<TextView>(R.id.activeSeries)
                assertEquals(active.currentTextColor, clock.currentTextColor)
                assertTrue(clock.width > 0 && clock.height > 0)
            }
            selectSkin("熔岩红")
            scenario.onActivity { activity ->
                assertEquals(activity.getColor(R.color.text),
                    activity.findViewById<TextView>(R.id.tvLapTime).currentTextColor)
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
            selectSkin("指挥中枢")
            onView(withId(R.id.activeSeries)).check(matches(withText("COMMAND")))
            scenario.recreate()
            onView(withId(R.id.activeSeries)).check(matches(withText("COMMAND")))
            onView(allOf(withContentDescription("设置"), isDisplayed())).perform(click())
            onView(withText("指挥中枢")).perform(scrollTo()).check(matches(isDisplayed()))
            onView(withText("熔岩红")).perform(scrollTo(), click())
        }
    }

    @Test fun everyTabUsesTheChosenLivery() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val colors = mutableSetOf<Int>()
            for (name in listOf("指挥中枢", "脉冲紫", "冰川蓝", "熔岩红")) {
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
                    scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = tab }
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                    scenario.onActivity { activity ->
                        val control = activity.findViewById<TextView>(text)
                        val color = if (tab == R.id.nav_track) control.backgroundTintList?.getColorForState(control.drawableState, 0)
                            else control.currentTextColor
                        assertEquals(name + " " + activity.resources.getResourceEntryName(text), primary, color)
                    }
                }
                scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = R.id.nav_live }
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
                "0902" -> "NO DATA" // Vehicle matching may already be enabled after an upgrade.
                else -> error("Unexpected command $command")
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = R.id.nav_obd }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            lateinit var monitor: ObdViewModel
            scenario.onActivity {
                monitor = ViewModelProvider(it)[ObdViewModel::class.java]
                monitor.connect { adapter }
            }
            withTimeout(5_000) { monitor.state.first { it.phase == Phase.LIVE } }
            for (skin in listOf("指挥中枢", "脉冲紫", "熔岩红")) {
                selectSkin(skin)
                onView(withId(R.id.obdRpm)).check(matches(withText("3000")))
                onView(withId(R.id.obdStatus)).check(matches(withText(R.string.obd_live)))
                assertFalse(adapter.closed)
            }
        }
    }

    @Test fun commandRouteSeparatesStartTraceAndFinish() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            selectSkin("指挥中枢")
            scenario.onActivity { activity ->
                val density = activity.resources.displayMetrics.density
                val w = (300 * density).toInt()
                val h = (180 * density).toInt()
                val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                fun gate(x: Double) = GpsPoint(-0.0004, x) to GpsPoint(0.0004, x)
                TrackRouteView(activity).apply {
                    layout(0, 0, w, h)
                    setRoute(listOf(GpsPoint(0.0, 0.0), GpsPoint(0.0, 0.004)), gate(0.0), gate(0.004))
                    draw(Canvas(image))
                }
                val middle = (0 until w).map { image.getPixel(it, h / 2) }
                assertTrue("Yellow start missing", 0xFFFFDD14.toInt() in middle.take(w / 2))
                assertEquals("Trace must stay clear of the red finish", 0xFFC3C5C7.toInt(), middle[w / 2])
                assertTrue("Red finish missing", 0xFFFF493D.toInt() in middle.takeLast(w / 2))
            }
            selectSkin("熔岩红")
        }
    }

    @Test fun commandBestLapUsesTheSameHighlightAsTheSummary() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            selectSkin("指挥中枢")
            scenario.onActivity { ViewModelProvider(it)[SessionViewModel::class.java].start() }
            // Starting directly on the model bypasses the start button's immediate render.
            awaitUi(scenario, "Lap button did not become available") {
                it.findViewById<View>(R.id.btnLap)?.isEnabled == true
            }
            onView(withId(R.id.btnLap)).check(matches(isEnabled())).perform(click())
            scenario.onActivity {
                val model = ViewModelProvider(it)[SessionViewModel::class.java]
                val recorded = model.sessionLaps.value.orEmpty().single()
                assertEquals(recorded, model.history.value.orEmpty().last())
                model.stop()
            }
            onView(withId(R.id.nav_review)).perform(click())
            awaitUi(scenario, "Saved lap was not laid out") {
                it.findViewById<android.view.ViewGroup>(R.id.recyclerLaps)?.getChildAt(0) != null
            }
            onView(withId(R.id.recyclerLaps)).check { list, _ ->
                val row = (list as android.view.ViewGroup).getChildAt(0)
                assertNotNull("Missing saved lap", row)
                val accent = list.rootView.findViewById<TextView>(R.id.tvHistoryBest).currentTextColor
                assertEquals(accent, row.findViewById<TextView>(R.id.tvTime).currentTextColor)
                assertEquals(accent, row.findViewById<TextView>(R.id.tvDelta).currentTextColor)
            }
            selectSkin("熔岩红")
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
                scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = tab }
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
            scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = R.id.nav_review }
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
            selectSkin("指挥中枢")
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
