package com.betterbuds.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.betterbuds.app.core.Buds
import com.betterbuds.app.system.BudsService
import com.betterbuds.app.ui.AppScreen
import com.betterbuds.app.ui.BetterBudsTheme

class MainActivity : ComponentActivity() {
    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (Buds.hasPermission(this)) BudsService.start(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { BetterBudsTheme { AppScreen(onAllow = ::askPermissions) } }
        if (savedInstanceState == null && !Buds.hasPermission(this)) askPermissions()
    }

    override fun onStart() {
        super.onStart()
        if (Buds.hasPermission(this) && !Buds.busy && Buds.phoneIsConnected()) BudsService.start(this)
    }

    private fun askPermissions() = ask.launch(
        buildList {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray(),
    )
}
