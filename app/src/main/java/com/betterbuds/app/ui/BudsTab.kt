package com.betterbuds.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.betterbuds.app.R
import com.betterbuds.app.core.Battery
import com.betterbuds.app.core.Buds
import com.betterbuds.app.core.BudsState
import com.betterbuds.app.core.History
import com.betterbuds.app.core.Link
import com.betterbuds.app.core.Place
import com.betterbuds.app.core.Problem
import com.betterbuds.app.core.Sample
import com.betterbuds.app.core.SpotState
import com.betterbuds.app.core.clockTime
import com.betterbuds.app.core.label
import com.betterbuds.app.core.text
import com.betterbuds.app.protocol.NoiseMode

@Composable
fun BudsTab(s: BudsState, history: List<Sample>, spot: SpotState, actions: Actions) {
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
        Text(s.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            when (s.link) {
                Link.Connected -> "Connected"
                Link.Connecting -> "Connecting"
                Link.Disconnected -> s.lastSeen?.let { "Disconnected, last seen ${clockTime(context, it)}" } ?: "Disconnected"
            },
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Card {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.Bottom) {
            Gauge("Left", s.left, place(s.leftPlace, s.left), LocalSides.current.left, Modifier.weight(1f)) { bud(false) }
            Gauge("Case", s.case, if (s.case.charging) "Charging" else "", LocalSides.current.case, Modifier.weight(1f)) { case() }
            Gauge("Right", s.right, place(s.rightPlace, s.right), LocalSides.current.right, Modifier.weight(1f)) { bud(true) }
        }
        val left = if (s.connected) History.minutesLeft(history) else null
        if (left != null) Note("About ${left / 60} h ${left % 60} min of listening left", Modifier.padding(top = 8.dp))
    }
    if (s.link == Link.Disconnected) ProblemCard(s, actions)
    // Away from the earbuds, where they are matters more than controls that are greyed out.
    val spotFirst = s.link == Link.Disconnected && spot.on
    if (spotFirst) SpotCard(s, spot, actions)
    Card("Noise control") {
        val noise = s.settings?.noise
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).alpha(if (s.connected) 1f else 0.45f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in NoiseMode.entries) {
                val on = m == noise
                val ink = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                        .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .selectable(on, s.connected, Role.RadioButton, onClick = { Buds.noise(m) }).padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(painterResource(m.icon), null, Modifier.size(28.dp), ink)
                    Text(m.label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
                }
            }
        }
        s.settings?.let { set ->
            if (set.noise == NoiseMode.Ambient) {
                Note("Ambient volume")
                Choices(listOf(0 to "Low", 1 to "Medium", 2 to "High"), set.ambientVolume) { Buds.ambientVolume(it) }
                Toggle("Extra loud ambient", set.ambientExtraLoud, set = Buds::ambientExtraLoud)
            }
            Toggle("Switch to ambient when you talk", set.detectConversations, set = Buds::detectConversations)
            if (set.detectConversations) Choices(listOf(0 to "5 s", 1 to "10 s", 2 to "15 s"), set.detectTime) { Buds.detectTime(it) }
        }
    }
    if (!spotFirst) SpotCard(s, spot, actions)
    if (history.size > 1) Card("Battery, last 24 hours") { Chart(history) }
}

private val NoiseMode.icon get() = when (this) {
    NoiseMode.Off -> R.drawable.ic_off
    NoiseMode.Ambient -> R.drawable.ic_ambient
    NoiseMode.Adaptive -> R.drawable.ic_adaptive
    NoiseMode.Anc -> R.drawable.ic_anc
}

private fun place(p: Place, b: Battery) = when {
    b.charging -> "Charging"
    p == Place.Wearing -> "In ear"
    p == Place.Out -> "Out"
    p == Place.InCase || p == Place.ClosedCase -> "In case"
    else -> ""
}

/** An earbud or the case drawn as a container filled to its battery level. Hatched when the level is not live. */
@Composable
private fun Gauge(name: String, b: Battery, where: String, color: Color, modifier: Modifier, shape: () -> Path) {
    val context = LocalContext.current
    val below = when {
        b.percent == null -> "Not seen yet"
        b.live -> where
        else -> "at ${clockTime(context, b.at)}"
    }
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(
        modifier.semantics(mergeDescendants = true) {
            contentDescription = if (b.percent == null) "$name battery not seen yet"
            else "$name battery ${if (b.live) "" else "last known "}${b.percent} percent $below"
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(84.dp, 148.dp)) {
            val path = shape()
            val box = path.getBounds()
            scale(size.width / 84f, size.height / 148f, Offset.Zero) {
                drawPath(path, track)
                val top = box.bottom - box.height * (b.percent ?: 0) / 100f
                clipPath(path) {
                    clipRect(0f, top, 84f, 148f) {
                        if (b.live) drawPath(path, color) else {
                            drawPath(path, color.copy(alpha = 0.28f))
                            var x = -148f
                            while (x < 84f) {
                                drawLine(color.copy(alpha = 0.65f), Offset(x, 148f), Offset(x + 148f, 0f), 2.2f)
                                x += 8f
                            }
                        }
                    }
                }
            }
        }
        Text(b.text(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
        Text(name, style = MaterialTheme.typography.labelLarge, color = color)
        Text(
            below, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, maxLines = 1,
        )
    }
}

/** Front view of a bud, 84 by 148 units: round head, angular blade. */
private fun bud(mirror: Boolean): Path {
    fun x(v: Float) = if (mirror) 84f - v else v
    val head = Path().apply { addOval(Rect(minOf(x(10f), x(62f)), 4f, maxOf(x(10f), x(62f)), 58f)) }
    val blade = Path().apply {
        moveTo(x(42f), 10f)
        quadraticTo(x(70f), 12f, x(70f), 36f)
        lineTo(x(62f), 138f)
        quadraticTo(x(61f), 144f, x(55f), 144f)
        lineTo(x(51f), 144f)
        quadraticTo(x(46f), 144f, x(45f), 138f)
        lineTo(x(36f), 50f)
        close()
    }
    return Path.combine(PathOperation.Union, head, blade)
}

private fun case() = Path().apply { addRoundRect(RoundRect(Rect(6f, 78f, 78f, 144f), CornerRadius(22f))) }

@Composable
private fun ProblemCard(s: BudsState, actions: Actions) {
    val (text, button, act) = when (s.problem) {
        Problem.NoPermission -> Triple("Better Buds needs the Nearby devices permission to talk to your earbuds.", "Allow", actions.allow)
        Problem.BluetoothOff -> Triple("Bluetooth is off.", "Turn on Bluetooth", actions.bluetooth)
        Problem.NotPaired -> Triple("No Buds3 Pro are paired with this phone.", "Open Bluetooth settings", actions.bluetooth)
        Problem.Busy -> Triple(
            "Your phone is connected to the earbuds, but another app is using their control channel. " +
                "Force stop Samsung's Galaxy Buds app, then try again.",
            "Open Samsung's app info", actions.samsungApp,
        )
        Problem.Unreachable -> Triple("Could not reach your earbuds. Open the case near your phone, then try again.", "Try again", actions.connect)
        null -> Triple("These are the last levels your earbuds reported.".takeIf { s.lastSeen != null } ?: "Open the case near your phone to connect.", "Connect", actions.connect)
    }
    Card {
        Note(text)
        Row(Modifier.padding(horizontal = 20.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(act) { Text(button) }
            if (s.problem == Problem.Busy) androidx.compose.material3.OutlinedButton(actions.connect) { Text("Try again") }
        }
    }
}

@Composable
private fun Chart(history: List<Sample>) {
    val sides = LocalSides.current
    val grid = MaterialTheme.colorScheme.outlineVariant
    val end = history.last().at
    val start = end - 24 * 3600_000L
    Canvas(
        Modifier.fillMaxWidth().height(110.dp).padding(horizontal = 20.dp, vertical = 6.dp)
            .semantics { contentDescription = "Chart of earbud and case battery over the last 24 hours" },
    ) {
        for (i in 0..2) drawLine(grid, Offset(0f, size.height * i / 2), Offset(size.width, size.height * i / 2), 1.dp.toPx())
        fun line(color: Color, of: (Sample) -> Int?) {
            var last: Pair<Long, Offset>? = null
            for (p in history) {
                val v = of(p)
                if (p.at < start || v == null) { last = null; continue }
                val here = Offset(size.width * (p.at - start) / (end - start).toFloat(), size.height * (1 - v / 100f))
                // Leave a gap where the earbuds were away.
                last?.let { (t, o) -> if (p.at - t < 45 * 60_000L) drawLine(color, o, here, 2.5.dp.toPx(), StrokeCap.Round) }
                last = p.at to here
            }
        }
        line(sides.case) { it.case }
        line(sides.right) { it.right }
        line(sides.left) { it.left }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        for ((n, c) in listOf("Left" to sides.left, "Right" to sides.right, "Case" to sides.case))
            Text(n, style = MaterialTheme.typography.labelMedium, color = c)
        Text(
            "to ${clockTime(LocalContext.current, end)}", Modifier.weight(1f), textAlign = TextAlign.End,
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
