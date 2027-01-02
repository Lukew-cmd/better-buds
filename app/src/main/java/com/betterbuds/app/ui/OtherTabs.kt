package com.betterbuds.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.betterbuds.app.core.Buds
import com.betterbuds.app.core.BudsSettings
import com.betterbuds.app.core.BudsState
import com.betterbuds.app.core.EqProfile
import com.betterbuds.app.core.Fit
import com.betterbuds.app.core.LocationAccess
import com.betterbuds.app.core.Locator
import com.betterbuds.app.core.Place
import com.betterbuds.app.core.SpotState
import com.betterbuds.app.core.label
import com.betterbuds.app.protocol.EqPreset
import com.betterbuds.app.protocol.HoldAction
import com.betterbuds.app.protocol.NoiseMode
import kotlin.math.roundToInt

@Composable
private fun NeedsBuds(s: BudsState) {
    if (!s.connected) Note("Connect your earbuds to change these settings.")
}

@Composable
fun SoundTab(s: BudsState) {
    var profiles by remember { mutableStateOf(Buds.store.profiles) }
    var active by remember { mutableStateOf(Buds.store.activeProfile) }
    var open by remember { mutableStateOf(active ?: profiles.first().name) }
    var naming by remember { mutableStateOf(false) }
    val set = s.settings
    fun save(list: List<EqProfile>) { profiles = list; Buds.store.profiles = list }

    TabTitle("Sound")
    NeedsBuds(s)
    Card("Presets") {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (p in EqPreset.entries.filter { it != EqPreset.Custom }) FilterChip(
                selected = set != null && active == null && set.eq == p, enabled = s.connected,
                onClick = { Buds.preset(p); active = null }, label = { Text(p.label) },
            )
        }
    }
    Card("Your sound profiles") {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (p in profiles) FilterChip(open == p.name, onClick = { open = p.name; if (active != null) { Buds.useProfile(p); active = p.name } }, label = { Text(p.name) })
            FilterChip(false, onClick = { naming = true }, label = { Text("New") })
        }
        if (naming) NewProfile(profiles, cancel = { naming = false }) { name ->
            save(profiles + EqProfile(name, profiles.firstOrNull { it.name == open }?.bands ?: List(9) { 0 }))
            open = name
            naming = false
        }
        val current = profiles.firstOrNull { it.name == open } ?: profiles.first()
        EqEditor(current.bands) { bands, done ->
            val next = current.copy(bands = bands)
            if (done) {
                save(profiles.map { if (it.name == next.name) next else it })
                if (active == next.name) Buds.useProfile(next)
            } else profiles = profiles.map { if (it.name == next.name) next else it }
        }
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (active == current.name) OutlinedButton({ Buds.preset(EqPreset.Normal); active = null }) { Text("Stop using") }
            else Button({ Buds.useProfile(current); active = current.name }) { Text("Use this sound") }
            if (profiles.size > 1) TextButton({
                if (active == current.name) { Buds.preset(EqPreset.Normal); active = null }
                save(profiles - current); open = profiles.first().name
            }) { Text("Delete") }
        }
        if (active != null) Note("$active is sent to your earbuds every time they connect.", Modifier.padding(top = 6.dp))
    }
    Card("Balance") {
        var v by remember(set?.balance) { mutableFloatStateOf((set?.balance ?: 16).toFloat()) }
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Left", color = LocalSides.current.left, style = MaterialTheme.typography.labelLarge)
            Slider(
                v, { v = it }, Modifier.weight(1f).semantics { contentDescription = "Left and right balance" }, enabled = s.connected,
                valueRange = 0f..32f, onValueChangeFinished = { Buds.balance(v.roundToInt()) },
            )
            Text("Right", color = LocalSides.current.right, style = MaterialTheme.typography.labelLarge)
        }
    }
    Card { Toggle("Low delay for games and video", set?.lowLatency == true, s.connected, set = Buds::lowLatency) }
}

/** Asks for a name. The new profile starts from the bands currently shown. */
@Composable
private fun NewProfile(profiles: List<EqProfile>, cancel: () -> Unit, create: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    val clean = name.trim()
    val taken = profiles.any { it.name.equals(clean, true) }
    OutlinedTextField(
        name, { name = it.take(24) }, Modifier.fillMaxWidth().padding(horizontal = 20.dp), label = { Text("Profile name") },
        singleLine = true, isError = taken, supportingText = if (taken) ({ Text("You already have a profile with this name.") }) else null,
    )
    Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ create(clean) }, enabled = clean.isNotEmpty() && !taken) { Text("Create") }
        TextButton(cancel) { Text("Cancel") }
    }
}

private val EqPreset.label get() = when (this) {
    EqPreset.Normal -> "Normal"
    EqPreset.BassBoost -> "Bass boost"
    EqPreset.Soft -> "Soft"
    EqPreset.Dynamic -> "Dynamic"
    EqPreset.Clear -> "Clear"
    EqPreset.TrebleBoost -> "Treble boost"
    EqPreset.Custom -> "Custom"
}

/** Nine draggable bands. [change] gets every move, and done = true when the finger lifts. */
@Composable
private fun EqEditor(bands: List<Int>, change: (List<Int>, Boolean) -> Unit) {
    val now by rememberUpdatedState(bands)
    val send by rememberUpdatedState(change)
    val line = MaterialTheme.colorScheme.onSurface
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(Modifier.fillMaxWidth().height(190.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
        bands.forEachIndexed { i, gain ->
            fun with(v: Int) = now.toMutableList().also { it[i] = v.coerceIn(-10, 10) }
            Column(
                Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) {
                    contentDescription = "Band ${i + 1} of 9, from low to high"
                    progressBarRangeInfo = ProgressBarRangeInfo(gain.toFloat(), -10f..10f, 19)
                    setProgress { send(with(it.roundToInt()), true); true }
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(if (gain > 0) "+$gain" else "$gain", style = MaterialTheme.typography.labelMedium)
                Canvas(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp)
                        .pointerInput(i) {
                            fun at(y: Float) = ((0.5f - y / size.height) * 20).roundToInt()
                            detectVerticalDragGestures(onDragEnd = { send(now, true) }, onDragCancel = { send(now, true) }) { c, _ ->
                                c.consume(); send(with(at(c.position.y)), false)
                            }
                        }
                        .pointerInput(i) { detectTapGestures { send(with(((0.5f - it.y / size.height) * 20).roundToInt()), true) } },
                ) {
                    val x = size.width / 2
                    val y = size.height * (0.5f - gain / 20f)
                    drawLine(track, Offset(x, 0f), Offset(x, size.height), 5.dp.toPx(), StrokeCap.Round)
                    drawLine(line, Offset(x, size.height / 2), Offset(x, y), 5.dp.toPx(), StrokeCap.Round)
                    drawCircle(line, 9.dp.toPx(), Offset(x, y))
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 10.dp)) {
        val dim = MaterialTheme.colorScheme.onSurfaceVariant
        Text("Bass", Modifier.weight(1f), color = dim, style = MaterialTheme.typography.labelMedium)
        Text("Voices", color = dim, style = MaterialTheme.typography.labelMedium)
        Text("Treble", Modifier.weight(1f), color = dim, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
    }
}

@Composable
fun ControlsTab(s: BudsState) {
    val set = s.settings ?: BudsSettings()
    val g = set.gestures
    val on = s.connected
    TabTitle("Controls")
    NeedsBuds(s)
    Card {
        Toggle("Pinch controls", g.enabled, on, "Turn off to stop accidental pinches") { Buds.gestures(g.copy(enabled = it)) }
    }
    Card("Pinch") {
        val each = on && g.enabled
        Toggle("Play or pause", g.single, each, "Pinch once") { Buds.gestures(g.copy(single = it)) }
        Toggle("Next track", g.double, each, "Pinch twice") { Buds.gestures(g.copy(double = it)) }
        Toggle("Previous track", g.triple, each, "Pinch three times") { Buds.gestures(g.copy(triple = it)) }
        Toggle("Pinch and hold", g.hold, each) { Buds.gestures(g.copy(hold = it)) }
        Line()
        Toggle("Answer or end calls", g.callDouble, each, "Pinch twice") { Buds.gestures(g.copy(callDouble = it)) }
        Toggle("Decline calls", g.callHold, each, "Pinch and hold") { Buds.gestures(g.copy(callHold = it)) }
    }
    val hold = on && g.enabled && g.hold
    for (left in listOf(true, false)) {
        val action = if (left) set.holdLeft else set.holdRight
        val cycle = if (left) set.cycleLeft else set.cycleRight
        Card(if (left) "Pinch and hold, left" else "Pinch and hold, right") {
            Choices(listOf(HoldAction.NOISE to "Noise control", HoldAction.ASSISTANT to "Assistant"), action, hold) {
                if (left) Buds.holdAction(it, set.holdRight) else Buds.holdAction(set.holdLeft, it)
            }
            if (action == HoldAction.NOISE) {
                Note("Switch between at least two:", Modifier.padding(top = 4.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).alpha(if (hold) 1f else 0.45f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (m in NoiseMode.entries) FilterChip(
                        m in cycle, enabled = hold && (m !in cycle || cycle.size > 2), label = { Text(m.label) },
                        onClick = {
                            val next = if (m in cycle) cycle - m else cycle + m
                            if (left) Buds.holdCycle(next, set.cycleRight) else Buds.holdCycle(set.cycleLeft, next)
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun MoreTab(s: BudsState, spot: SpotState, actions: Actions) {
    val set = s.settings
    val on = s.connected
    TabTitle("More")
    Card("Find my earbuds") {
        val worn = s.leftPlace == Place.Wearing || s.rightPlace == Place.Wearing
        Note(
            when {
                !on -> "Your earbuds can only ring while they are connected."
                worn -> "Take your earbuds out first. The sound is loud."
                else -> "Plays a sound that gets louder."
            },
        )
        Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ Buds.find(!s.finding) }, enabled = on && (!worn || s.finding)) { Text(if (s.finding) "Stop" else "Ring earbuds") }
        }
        if (s.finding) {
            Toggle("Mute left", s.muteLeft) { Buds.mute(it, s.muteRight) }
            Toggle("Mute right", s.muteRight) { Buds.mute(s.muteLeft, it) }
        }
    }
    Card("Ear tip fit") {
        val both = s.leftPlace == Place.Wearing && s.rightPlace == Place.Wearing
        Note(
            s.fit?.let { (l, r) -> "Left: ${l.label}. Right: ${r.label}." }
                ?: if (both) "Plays a short tune to check the seal." else "Wear both earbuds to check the seal.",
        )
        Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            Button({ Buds.fitTest(!s.fitRunning) }, enabled = on && (both || s.fitRunning)) { Text(if (s.fitRunning) "Stop" else "Check fit") }
        }
    }
    Card("Low battery alert") {
        var limit by remember { mutableStateOf(Buds.store.lowAlert) }
        Choices(listOf(0 to "Off", 10 to "10%", 20 to "20%", 30 to "30%"), limit) { limit = it; Buds.store.lowAlert = it }
    }
    Card("Location") {
        Toggle("Save last known location", spot.on, note = "Kept only on this phone. Turning this off deletes it.") {
            Locator.turn(it)
            if (it && spot.access == LocationAccess.None) actions.allowLocation()
        }
    }
    Card("Shortcuts") {
        Note("Put battery and noise control on your home screen. Noise control and Pinch controls are also available as Quick Settings tiles.")
        Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) { Button(actions.addWidget) { Text("Add widget") } }
    }
    Card("Earbuds") {
        NeedsBuds(s)
        if (!on || set?.autoPause != null) Toggle("Pause when you take one out", set?.autoPause == true, on, set = Buds::autoPause)
        Toggle("Noise control with one earbud", set?.ancOneBud == true, on, set = Buds::ancOneBud)
        Toggle("Double tap the edge for volume", set?.edgeDoubleTap == true, on, set = Buds::edgeDoubleTap)
        Toggle("Hear your own voice on calls", set?.sidetone == true, on, set = Buds::sidetone)
        Toggle("Switch between nearby devices", set?.seamless == true, on, set = Buds::seamless)
    }
}

private val Fit.label get() = when (this) {
    Fit.Good -> "good seal"
    Fit.Poor -> "poor seal, try another tip size"
    Fit.Failed -> "test did not finish"
}
