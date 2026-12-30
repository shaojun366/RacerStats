package com.example.racerstats

import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.navigation.fragment.NavHostFragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.example.racerstats.appearance.Skin
import com.example.racerstats.appearance.installCommandGrid
import com.example.racerstats.appearance.openAppearance
import com.example.racerstats.obd.ObdFragment
import com.example.racerstats.obd.ObdViewModel
import com.example.racerstats.obd.Phase
import com.example.racerstats.track.TrackFragment
import com.google.android.material.navigation.NavigationBarView
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val session: SessionViewModel by viewModels()
    private val instruments: ObdViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val skin = Skin.current(this)
        setTheme(skin.theme)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<View>(R.id.settings).setOnClickListener { openAppearance() }
        val pager = findViewById<ViewPager2>(R.id.viewPager)
        pager.installCommandGrid()
        val navigation = findViewById<NavigationBarView>(R.id.bottomNav)
        val brand = findViewById<View>(R.id.brandBar)
        pager.adapter = PagerAdapter(this)
        pager.isUserInputEnabled = false
        // Keyboard focus can return to ViewPager2's page list after a dialog.
        // Highlight individual controls only, without tinting the entire page.
        pager.getChildAt(0)?.defaultFocusHighlightEnabled = false
        val destinations = listOf(R.id.nav_live, R.id.nav_track, R.id.nav_review, R.id.nav_obd)
        navigation.setOnItemSelectedListener { item ->
            val position = destinations.indexOf(item.itemId)
            if (position < 0) false else {
                pager.setCurrentItem(position, false)
                true
            }
        }
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val destination = destinations[position]
                navigation.menu.findItem(destination).isChecked = true
                if (destination != R.id.nav_obd && instruments.state.value.phase == Phase.DEMO) instruments.stop()
                brand.isVisible = navigation is com.google.android.material.navigationrail.NavigationRailView ||
                    destination != R.id.nav_obd
            }
        })
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val host = supportFragmentManager.fragments.filterIsInstance<NavHostFragment>().firstOrNull()
                val recording = host?.childFragmentManager?.primaryNavigationFragment as? TrackFragment
                if (pager.currentItem == 1 && recording != null) {
                    recording.requestExit()
                    return
                }
                if (pager.currentItem == 1 && host?.navController?.previousBackStackEntry != null &&
                    host.navController.popBackStack()) return
                if (pager.currentItem != 0) pager.setCurrentItem(0, false) else finish()
            }
        })
    }

    override fun onStart() {
        super.onStart()
        session.onForeground()
    }

    override fun onStop() {
        if (!isChangingConfigurations) {
            session.onBackground()
            instruments.stop()
        }
        super.onStop()
    }

    // FragmentStateAdapter restores its own instances after configuration changes.
    private class PagerAdapter(activity: FragmentActivity) : FragmentStateAdapter(activity) {
        override fun getItemCount() = 4
        override fun createFragment(position: Int): Fragment = when (position) {
            0 -> LiveFragment()
            1 -> NavHostFragment.create(R.navigation.nav_graph)
            2 -> ReviewFragment()
            else -> ObdFragment()
        }
    }
}
