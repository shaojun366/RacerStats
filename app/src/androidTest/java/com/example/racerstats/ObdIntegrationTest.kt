package com.example.racerstats

import android.view.View
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.racerstats.obd.ElmLink
import com.example.racerstats.obd.ObdFragment
import com.example.racerstats.obd.ObdViewModel
import com.example.racerstats.obd.Phase
import com.google.android.material.bottomnavigation.BottomNavigationView
import java.io.EOFException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ObdIntegrationTest {
    @Test fun demoIsOptInSurvivesRotationAndStopsOnTabChange() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun tab(id: Int) {
                scenario.onActivity { it.findViewById<BottomNavigationView>(R.id.bottomNav).selectedItemId = id }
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
                        val meters = listOf(R.id.obdBoost, R.id.obdThrottle, R.id.obdCoolant,
                            R.id.obdOil, R.id.obdIntake, R.id.obdVoltage)
                        for (id in meters) {
                            val tile = it.findViewById<View>(id)
                            val value = tile.findViewById<TextView>(R.id.value)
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
                else -> error("Unsupported request $command")
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            lateinit var model: ObdViewModel
            scenario.onActivity { it.findViewById<BottomNavigationView>(R.id.bottomNav).selectedItemId = R.id.nav_obd }
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                val page = it.supportFragmentManager.fragments.filterIsInstance<ObdFragment>().single()
                model = ViewModelProvider(page)[ObdViewModel::class.java]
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
                assertEquals("40", metric(R.id.obdThrottle))
                assertEquals("--", metric(R.id.obdBoost))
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
