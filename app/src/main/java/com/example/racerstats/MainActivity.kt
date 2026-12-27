package com.example.racerstats

import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.widget.ImageView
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
import com.example.racerstats.appearance.openAppearance
import com.example.racerstats.obd.ObdFragment
import com.example.racerstats.obd.ObdViewModel
import com.example.racerstats.track.TrackFragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import dagger.hilt.android.AndroidEntryPoint

internal val Configuration.compactDashboard: Boolean
    get() = orientation == Configuration.ORIENTATION_LANDSCAPE || screenHeightDp < 680 || fontScale > 1.15f

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val session: SessionViewModel by viewModels()
    private val monitor: ObdViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val skin = Skin.current(this)
        setTheme(skin.theme)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        if (skin == Skin.NIGHT_GT) {
            val banner = findViewById<ImageView>(R.id.brandArt)
            monitor.vehicle.observe(this) { banner.setImageResource(it.artwork) }
        }
        findViewById<View>(R.id.settings).setOnClickListener { openAppearance() }
        val pager = findViewById<ViewPager2>(R.id.viewPager)
        val navigation = findViewById<BottomNavigationView>(R.id.bottomNav)
        val brand = findViewById<View>(R.id.brandBar)
        val compact = resources.configuration.compactDashboard
        pager.adapter = PagerAdapter(this)
        pager.isUserInputEnabled = false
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
                brand.isVisible = !compact || destination != R.id.nav_obd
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
        if (!isChangingConfigurations) session.onBackground()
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
