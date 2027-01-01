package com.betterbuds.app.system

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.betterbuds.app.core.Buds
import com.betterbuds.app.core.BudsState
import com.betterbuds.app.core.label
import com.betterbuds.app.protocol.NoiseMode

abstract class BudsTile : TileService() {
    abstract fun Tile.draw(s: BudsState)
    abstract fun tapped(s: BudsState)

    override fun onStartListening() = render()

    override fun onClick() {
        val s = Buds.state.value
        if (s.connected) tapped(s) else BudsService.start(this)
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val s = Buds.state.value
        if (s.connected) tile.draw(s) else {
            tile.state = Tile.STATE_INACTIVE
            tile.subtitle = "Disconnected"
        }
        tile.updateTile()
    }
}

/** Steps through the noise control modes. */
class NoiseTile : BudsTile() {
    override fun Tile.draw(s: BudsState) {
        val mode = s.settings?.noise ?: NoiseMode.Off
        state = if (mode == NoiseMode.Off) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        subtitle = mode.label
    }

    override fun tapped(s: BudsState) { Buds.nextNoise() }

    companion object {
        fun refresh(c: Context) = requestListeningState(c, ComponentName(c, NoiseTile::class.java))
    }
}

/** Turns pinch controls on and off, for lying on a pillow or wearing a hat. */
class PinchTile : BudsTile() {
    override fun Tile.draw(s: BudsState) {
        val on = s.settings?.gestures?.enabled == true
        state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        subtitle = if (on) "On" else "Off"
    }

    override fun tapped(s: BudsState) {
        s.settings?.gestures?.let { Buds.gestures(it.copy(enabled = !it.enabled)) }
    }

    companion object {
        fun refresh(c: Context) = requestListeningState(c, ComponentName(c, PinchTile::class.java))
    }
}
