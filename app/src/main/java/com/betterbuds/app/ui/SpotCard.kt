package com.betterbuds.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.betterbuds.app.core.BudsState
import com.betterbuds.app.core.LocationAccess
import com.betterbuds.app.core.Locator
import com.betterbuds.app.core.Spot
import com.betterbuds.app.core.SpotState
import com.betterbuds.app.core.clockTime

/** Where the earbuds were last connected, or what is missing to know it. */
@Composable
fun SpotCard(s: BudsState, spot: SpotState, actions: Actions) = Card("Last known location") {
    val context = LocalContext.current
    if (!spot.on) {
        Note("Remember where your earbuds were last connected. The location stays on this phone.")
        Buttons { Button({ Locator.turn(true); if (spot.access == LocationAccess.None) actions.allowLocation() }) { Text("Turn on") } }
        return@Card
    }
    val last = spot.spot
    if (last != null) {
        if (!s.connected) LifecycleStartEffect(spot.access, spot.phoneLocationOn) {
            val stop = Locator.follow()
            onStopOrDispose { stop() }
        }
        Text(
            when {
                s.connected -> "With your phone"
                spot.here != null -> spot.here.wayTo(last)
                else -> last.coordinates
            },
            Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
        )
        Note("Saved at ${clockTime(context, last.at)}, accurate to about ${Spot.distance(last.accuracy.toDouble())}" + if (s.connected || spot.here != null) "\n${last.coordinates}" else "")
        Buttons { Button({ actions.openMap(last) }) { Text("Open in maps") } }
        Note("Better Buds keeps this only on your phone. Open in maps passes it to your maps app, which may go online.")
    }
    val (text, button, act) = when {
        spot.access == LocationAccess.None -> Triple("Better Buds needs the Location permission to save this.", "Allow", actions.allowLocation)
        !spot.phoneLocationOn -> Triple("Location is off on your phone, so new places can't be saved.", "Turn on location", actions.locationSettings)
        !spot.precise -> Triple("Only an approximate location is allowed, which can be off by a few kilometers.", "Allow precise", actions.allowLocation)
        spot.access == LocationAccess.WhileOpen -> Triple(
            "Right now this only saves while Better Buds is open. Choose \"Allow all the time\" to save it whenever your earbuds are connected.",
            "Change permission", actions.allowLocation,
        )
        last == null -> Triple(if (s.connected) "Finding your location." else "Nothing saved yet. This fills in the next time your earbuds connect.", null, {})
        else -> return@Card
    }
    Note(text)
    if (button != null) Buttons { OutlinedButton(act) { Text(button) } }
}

@Composable
private fun Buttons(content: @Composable () -> Unit) =
    Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
