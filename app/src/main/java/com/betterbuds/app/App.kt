package com.betterbuds.app

import android.app.Application
import android.content.res.Configuration
import com.betterbuds.app.core.Buds
import com.betterbuds.app.core.Locator
import com.betterbuds.app.system.BudsWidget
import com.betterbuds.app.system.NoiseTile
import com.betterbuds.app.system.Notices
import com.betterbuds.app.system.PinchTile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Buds.init(this)
        Notices.createChannels(this)
        Buds.onLowBattery = { Notices.lowBattery(this, it) }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        Locator.init(this, scope)
        scope.launch {
            Buds.state.distinctUntilChangedBy {
                listOf(it.link, it.name, it.left, it.right, it.case, it.settings?.noise, it.settings?.gestures?.enabled)
            }.collect {
                BudsWidget.refresh(this@App)
                NoiseTile.refresh(this@App)
                PinchTile.refresh(this@App)
            }
        }
    }

    /** Redraws the widget so its colored letters follow light and dark mode. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        BudsWidget.refresh(this)
    }
}
