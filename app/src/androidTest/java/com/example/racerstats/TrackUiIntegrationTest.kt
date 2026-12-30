package com.example.racerstats

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.NavHostFragment
import androidx.test.filters.SdkSuppress
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.racerstats.maps.MapSupport
import com.example.racerstats.location.LocationManager
import com.example.racerstats.track.TrackFragment
import com.example.racerstats.track.TrackViewModel
import com.example.racerstats.timing.gpsDistance
import com.example.racerstats.track.db.RacerStatsDatabase
import com.example.racerstats.track.model.GpsPoint
import com.example.racerstats.track.model.Track
import com.example.racerstats.track.model.TrackLine
import com.example.racerstats.track.model.TrackPoint
import com.example.racerstats.track.ui.TrackListAdapter
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.navigation.NavigationBarView
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assume.assumeFalse
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** Exercises the real navigation, persisted Room data and optional Maps configuration. */
@RunWith(AndroidJUnit4::class)
class TrackUiIntegrationTest {
    @Test @SdkSuppress(minSdkVersion = 29)
    fun localGatePreviewSurvivesRotationAndSavesDisconnectedRoute(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeFalse(MapSupport.isConfigured(context))
        val name = "Local test ${UUID.randomUUID()}"
        val db = RacerStatsDatabase.open(context)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                selectTestOrientation(scenario)
                scenario.onActivity { it.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = R.id.nav_track }
                awaitUi(scenario, "Library not ready") { it.findViewById<View>(R.id.fabAddTrack)?.isShown == true }
                scenario.onActivity { it.findViewById<View>(R.id.fabAddTrack).performClick() }
                awaitUi(scenario, "Recording not ready") { it.findViewById<View>(R.id.btnStartFinish)?.isShown == true }
                scenario.onActivity { activity ->
                    val host = activity.supportFragmentManager.fragments.filterIsInstance<NavHostFragment>().single()
                    val fragment = host.childFragmentManager.primaryNavigationFragment as TrackFragment
                    val recorder = ViewModelProvider(fragment)[TrackViewModel::class.java].trackRecorder
                    val metres = 111194.92664455873
                    val path = listOf(0 to 0, 36 to 0, 60 to 8, 78 to 28, 80 to 53, 72 to 72,
                        52 to 89, 47 to 109, 55 to 124, 76 to 131, 102 to 130, 128 to 118,
                        149 to 95, 155 to 66, 170 to 48, 192 to 44, 215 to 44)
                    recorder.startRecording()
                    path.forEachIndexed { index, (x, y) ->
                        val time = 1_000L * (index + 1)
                        if (index == 6) {
                            recorder.pauseRecording()
                            recorder.resumeRecording(time)
                        }
                        assertTrue(recorder.addLocation(LocationManager.LocationData(time, y / metres,
                            x / metres, 22f, 1f, 0.0, 0f, LocationManager.Source.PHONE_GPS), time))
                    }
                }
                awaitUi(scenario, "Gate generation was unavailable") {
                    it.findViewById<TextView>(R.id.btnStartFinish).text.toString() == context.getString(R.string.recording_generate)
                }
                capturePreview("track-active.png")
                scenario.onActivity { it.findViewById<View>(R.id.btnStartFinish).performClick() }
                clickDialogPositiveButton(scenario)
                scenario.recreate()
                awaitUi(scenario, "Preview was lost after recreation") {
                    it.findViewById<TextView>(R.id.recordingState)?.text == context.getString(R.string.recording_preview_open)
                }
                scenario.onActivity {
                    assertEquals(context.getString(R.string.recording_segments, 17, 2), it.findViewById<TextView>(R.id.tvPointCount).text)
                    assertActionOnScreen(it, R.id.btnStartFinish)
                    assertActionOnScreen(it, R.id.btnSetLine)
                }
                capturePreview("track-local-gates.png")
                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                awaitUi(scenario, "Back did not protect the unsaved route") {
                    android.view.inspector.WindowInspector.getGlobalWindowViews()
                        .mapNotNull { window -> window.findViewById<View>(android.R.id.button2) }
                        .firstOrNull { button -> button.isShown }?.performClick() == true
                }
                scenario.onActivity { it.findViewById<View>(R.id.btnStartFinish).performClick() }
                awaitUi(scenario, "Save dialog missing") {
                    val field = android.view.inspector.WindowInspector.getGlobalWindowViews()
                        .mapNotNull { window -> window.findViewById<EditText>(R.id.etTrackName) }
                        .firstOrNull { input -> input.isShown }
                    field?.setText(name)
                    field != null
                }
                clickDialogPositiveButton(scenario)
                awaitUi(scenario, "Save did not return to library") { it.findViewById<View>(R.id.fabAddTrack)?.isShown == true }
                val saved = db.trackDao().getAllTracks().first().single { it.name == name }
                assertEquals(2, db.trackDao().getTrackPoints(saved.id).count { it.startsNewSegment })
                assertNotNull(db.trackDao().getTrackLine(saved.id)?.finishPoint1Lat)
            }
        } finally {
            db.trackDao().getAllTracks().first().filter { it.name == name }.forEach { db.trackDao().deleteTrackWithDetails(it) }
            db.close()
        }
    }

    @Test fun editingSurvivesRotationRefreshesDetailsAndDeletionCompletesBeforeReturning(): Unit = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val db = RacerStatsDatabase.open(context)
        val id = UUID.randomUUID().toString()
        val metresPerDegree = 111194.92664455873
        // Synthetic course near (0, 0); never use a person's actual location in repository previews.
        val offsets = listOf(
            -20.0 to 0.0, 0.0 to 0.0, 170.0 to 0.0, 290.0 to 20.0,
            350.0 to 70.0, 380.0 to 150.0, 355.0 to 215.0, 290.0 to 250.0,
            220.0 to 250.0, 180.0 to 195.0, 170.0 to 145.0, 115.0 to 125.0,
            60.0 to 165.0, 5.0 to 140.0, -25.0 to 65.0, -20.0 to 0.0
        )
        val points = offsets.map { (x, y) -> GpsPoint(y / metresPerDegree, x / metresPerDegree) }
        var distance = 0f
        val storedPoints = points.mapIndexed { index, point ->
            if (index > 0) distance += gpsDistance(points[index - 1], point).toFloat()
            TrackPoint(trackId = id, latitude = point.latitude, longitude = point.longitude,
                altitude = 0.0, distance = distance, sequence = index)
        }
        val track = Track(id = id, name = "示例环线 · 模拟数据", length = distance)
        val line = TrackLine(id, -12 / metresPerDegree, 0.0, 12 / metresPerDegree, 0.0)
        val renamed = "示例环线 · 模拟数据 V2"
        db.trackDao().saveTrackWithDetails(track, storedPoints, line)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                selectTestOrientation(scenario)
                scenario.onActivity { activity ->
                    activity.findViewById<NavigationBarView>(R.id.bottomNav).selectedItemId = R.id.nav_track
                }
                awaitUi(scenario, "Saved course did not appear in library") { activity ->
                    val list = activity.findViewById<RecyclerView>(R.id.rvTracks)
                    val adapter = list?.adapter as? TrackListAdapter
                    val index = adapter?.currentList?.indexOfFirst { it.id == id } ?: -1
                    index >= 0 && list.findViewHolderForAdapterPosition(index)?.itemView?.isShown == true
                }
                capturePreview("track-library.png")
                scenario.onActivity { activity ->
                    val list = activity.findViewById<RecyclerView>(R.id.rvTracks)
                    val adapter = list.adapter as TrackListAdapter
                    val index = adapter.currentList.indexOfFirst { it.id == id }
                    list.findViewHolderForAdapterPosition(index)!!.itemView.performClick()
                }
                awaitUi(scenario, "Course detail did not load") {
                    it.findViewById<TextView>(R.id.tvTrackName)?.text?.toString() == track.name &&
                        it.findViewById<View>(R.id.btnStartSession)?.isEnabled == true
                }
                scenario.onActivity { activity ->
                    assertActionOnScreen(activity, R.id.btnStartSession)
                    assertEquals(context.getString(R.string.track_created_short,
                        java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.getDefault()).format(java.util.Date(track.createdAt))),
                        activity.findViewById<TextView>(R.id.tvLastUsed).text.toString())
                    if (!MapSupport.isConfigured(context)) {
                        assertTrue(activity.findViewById<View>(R.id.routePreview).isShown)
                        assertTrue(activity.findViewById<View>(R.id.mapStatus).isShown)
                        assertEquals(View.GONE, activity.findViewById<View>(R.id.mapView).visibility)
                    }
                }
                capturePreview("track-detail.png")
                onView(withId(R.id.viewStart)).perform(click())
                onView(withText(R.string.map_start_disclosure)).check(matches(isDisplayed()))
                onView(withText(R.string.cancel)).perform(click())
                onView(withId(R.id.btnStartSession)).check(matches(isDisplayed()))
                scenario.onActivity {
                    assertTrue(it.findViewById<MaterialToolbar>(R.id.toolbar).menu.performIdentifierAction(R.id.action_edit, 0))
                }
                awaitUi(scenario, "Editor did not load the saved name") {
                    it.findViewById<EditText>(R.id.etName)?.let { field ->
                        field.isEnabled && field.text.toString() == track.name
                    } == true
                }
                scenario.onActivity { activity ->
                    if (!MapSupport.isConfigured(context)) {
                        assertTrue(activity.findViewById<View>(R.id.routePreviewStart).isShown)
                        assertFalse(activity.findViewById<View>(R.id.btnSetStartLine).isEnabled)
                        assertFalse(activity.findViewById<View>(R.id.btnSetFinishLine).isEnabled)
                        assertFalse(activity.findViewById<View>(R.id.cbSeparateFinishLine).isEnabled)
                    }
                    activity.findViewById<EditText>(R.id.etName).setText(renamed)
                }
                scenario.recreate()
                awaitUi(scenario, "Unsaved name was lost after activity recreation") {
                    it.findViewById<EditText>(R.id.etName)?.text?.toString() == renamed
                }
                scenario.onActivity { activity ->
                    val field = activity.findViewById<EditText>(R.id.etName)
                    field.clearFocus()
                    activity.getSystemService(InputMethodManager::class.java)
                        .hideSoftInputFromWindow(field.windowToken, 0)
                    assertTrue(activity.findViewById<View>(R.id.fabSave).isEnabled)
                    assertActionOnScreen(activity, R.id.fabSave)
                    if (!MapSupport.isConfigured(context) &&
                        activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    ) {
                        assertActionOnScreen(activity, R.id.tilName)
                        assertActionOnScreen(activity, R.id.routePreviewStart)
                        assertActionOnScreen(activity, R.id.startLineHint)
                    }
                }
                capturePreview("track-edit.png")
                scenario.onActivity { it.findViewById<View>(R.id.fabSave).performClick() }
                awaitUi(scenario, "Saved edit was not shown on returning to detail") {
                    it.findViewById<TextView>(R.id.tvTrackName)?.text?.toString() == renamed &&
                        it.findViewById<View>(R.id.btnStartSession)?.isShown == true
                }
                assertEquals(renamed, db.trackDao().getTrackById(id)?.name)
                assertEquals(storedPoints.size, db.trackDao().getTrackPoints(id).size)
                assertEquals(line, db.trackDao().getTrackLine(id))

                scenario.onActivity {
                    assertTrue(it.findViewById<MaterialToolbar>(R.id.toolbar).menu.performIdentifierAction(R.id.action_delete, 0))
                }
                clickDialogPositiveButton(scenario)
                awaitUi(scenario, "Successful deletion did not return to library") {
                    it.findViewById<View>(R.id.fabAddTrack)?.isShown == true
                }
                // Navigation must happen after the transaction, so these reads need no retry.
                assertNull(db.trackDao().getTrackById(id))
                assertTrue(db.trackDao().getTrackPoints(id).isEmpty())
                assertNull(db.trackDao().getTrackLine(id))

                scenario.onActivity { it.findViewById<View>(R.id.fabAddTrack).performClick() }
                awaitUi(scenario, "Recording screen did not appear") {
                    it.findViewById<View>(R.id.btnStartFinish)?.isShown == true
                }
                scenario.onActivity { activity ->
                    assertActionOnScreen(activity, R.id.btnStartFinish)
                    if (!MapSupport.isConfigured(context)) {
                        assertTrue(activity.findViewById<View>(R.id.routePreview).isShown)
                        assertTrue(activity.findViewById<View>(R.id.mapStatus).isShown)
                        assertFalse(activity.findViewById<View>(R.id.btnSetLine).isEnabled)
                    }
                }
                awaitUi(scenario, "Earlier confirmation still visible") {
                    it.findViewById<View>(com.google.android.material.R.id.snackbar_text)?.isShown != true
                }
                capturePreview("track-recording.png")
            }
        } finally {
            db.trackDao().deleteTrackWithDetails(track)
            db.close()
        }
    }

    private fun selectTestOrientation(scenario: ActivityScenario<MainActivity>) {
        // A portrait-only launcher can override the emulator's rotation lock between scenarios.
        if (InstrumentationRegistry.getArguments().getString("trackOrientation") != "landscape") return
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        awaitUi(scenario, "Could not rotate to landscape") {
            it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
    }

    private fun awaitUi(scenario: ActivityScenario<MainActivity>, message: String, predicate: (MainActivity) -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 7_000
        var ready = false
        while (!ready && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(30)
            scenario.onActivity { ready = predicate(it) }
        }
        assertTrue(message, ready)
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }

    private fun assertActionOnScreen(activity: MainActivity, id: Int) {
        val view = activity.findViewById<View>(id)
        val visible = android.graphics.Rect()
        assertTrue("Primary action is hidden", view.getGlobalVisibleRect(visible))
        assertEquals("Primary action is clipped vertically", view.height, visible.height())
        assertEquals("Primary action is clipped horizontally", view.width, visible.width())
    }

    private fun clickDialogPositiveButton(scenario: ActivityScenario<MainActivity>) {
        // Locate the app's actual dialog window without depending on accessibility snapshot timing.
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            var clicked = false
            awaitUi(scenario, "Dialog confirmation button was not available") {
                val button = android.view.inspector.WindowInspector.getGlobalWindowViews()
                    .mapNotNull { window -> window.findViewById<android.widget.Button>(android.R.id.button1) }
                    .firstOrNull { it.isShown && it.isEnabled }
                if (!clicked && button != null) clicked = button.performClick()
                clicked
            }
            return
        }
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val info = automation.serviceInfo
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        automation.serviceInfo = info
        val deadline = SystemClock.elapsedRealtime() + 5_000
        var clicked = false
        while (!clicked && SystemClock.elapsedRealtime() < deadline) {
            val root = automation.rootInActiveWindow
            val buttons = root?.findAccessibilityNodeInfosByViewId("android:id/button1").orEmpty()
            val positive = buttons.firstOrNull { it.isEnabled && it.isClickable }
            if (positive != null) clicked = positive.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            buttons.forEach { it.recycle() }
            root?.recycle()
            if (!clicked) SystemClock.sleep(30)
        }
        assertTrue("Dialog confirmation button was not available", clicked)
    }

    private fun capturePreview(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        SystemClock.sleep(250) // Let navigation and Material state animations finish before capture.
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        assertNotNull("Cannot capture rendered application", bitmap)
        File(instrumentation.targetContext.cacheDir, name).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }
}
