package com.betterbuds.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.betterbuds.app.core.Buds
import com.betterbuds.app.core.Locator
import com.betterbuds.app.core.LocationAccess
import com.betterbuds.app.system.BudsService
import com.betterbuds.app.ui.AppScreen
import com.betterbuds.app.ui.BetterBudsTheme

class MainActivity : ComponentActivity() {
    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (Buds.hasPermission(this)) BudsService.start(this)
    }

    private val askLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Locator.onShown() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { BetterBudsTheme { AppScreen(onAllow = ::askPermissions, onAllowLocation = ::askLocation) } }
        if (savedInstanceState == null && !Buds.hasPermission(this)) askPermissions()
    }

    override fun onStart() {
        super.onStart()
        if (Buds.hasPermission(this) && !Buds.busy && Buds.phoneIsConnected()) BudsService.start(this)
    }

    override fun onResume() {
        super.onResume()
        Locator.onShown()
    }

    /**
     * Asks for the next location permission that is missing. Android wants "all the time" asked on its
     * own, after the basic one. Once it stops showing the question, only its settings page can help.
     */
    private fun askLocation() {
        val now = Locator.state.value
        val basic = Manifest.permission.ACCESS_FINE_LOCATION
        val next = when {
            now.access == LocationAccess.None || !now.precise -> arrayOf(basic, Manifest.permission.ACCESS_COARSE_LOCATION)
            else -> arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
        // Android may still offer "all the time" after it stops asking, so a second try always uses the settings page.
        if (Buds.store.asked(next[0]) && (next[0] != basic || !shouldShowRequestPermissionRationale(basic))) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            return
        }
        Buds.store.setAsked(next[0])
        askLocation.launch(next)
    }

    private fun askPermissions() = ask.launch(
        buildList {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray(),
    )
}
