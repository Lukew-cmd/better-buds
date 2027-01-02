package com.betterbuds.app

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.betterbuds.app.core.Battery
import com.betterbuds.app.core.Buds
import com.betterbuds.app.core.BudsState
import com.betterbuds.app.core.Link
import com.betterbuds.app.core.LocationAccess
import com.betterbuds.app.core.Locator
import com.betterbuds.app.core.Place
import com.betterbuds.app.core.Problem
import com.betterbuds.app.core.Sample
import com.betterbuds.app.core.Spot
import com.betterbuds.app.core.SpotState
import com.betterbuds.app.protocol.NoiseMode
import com.betterbuds.app.system.BudsWidget
import com.betterbuds.app.system.Notices
import com.betterbuds.app.ui.AppScreen
import com.betterbuds.app.ui.BetterBudsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private const val PHONE = "w360dp-h780dp-night-xxhdpi"

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = PHONE)
class ScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val now = System.currentTimeMillis()

    private val live = BudsState(name = "Galaxy Buds3 Pro", link = Link.Connected)
        .receive(extended(6 to 0x11, 26 to 1, 27 to 1), now)
    private val away = live.disconnected(now - 25 * 60_000)

    @Before fun allow() {
        androidx.test.espresso.IdlingPolicies.setMasterPolicyTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
    }

    private fun history(): List<Sample> = (0..140).mapNotNull { i ->
        val at = now - (140 - i) * 10 * 60_000L
        when {
            i in 20..44 -> Sample(at, 100 - (i - 20) * 3, 99 - (i - 20) * 3, null, true)
            i in 45..51 -> Sample(at, 28 + (i - 45) * 12, 27 + (i - 45) * 12, 92 - (i - 45) * 4, false)
            i > 134 -> Sample(at, 82 + (140 - i) * 3, 79 + (140 - i) * 3, 64, true)
            else -> null
        }
    }

    private fun save(name: String, b: Bitmap) {
        val dir = File("build/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun screen(name: String, s: BudsState, tab: Int, then: () -> Unit = {}) {
        Buds.preview(s, history())
        rule.setContent { BetterBudsTheme { AppScreen({}, tab) } }
        rule.waitForIdle()
        rule.runOnUiThread(then)
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        rule.runOnUiThread {
            save(name, Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) })
        }
    }

    @Test fun connected() = screen("app-connected", live, 0)
    @Test fun sound() = screen("app-sound", live, 1)
    @Test fun controls() = screen("app-controls", live, 2)
    @Test fun more() = screen("app-more", live, 3)
    private val spot = Spot(40.78255, -73.96555, 12f, now - 25 * 60_000)
    private val spotOn = SpotState(on = true, access = LocationAccess.Always, precise = true, spot = spot)

    @Test fun locationShowsWhereTheyWere() {
        Locator.preview(spotOn)
        screen("app-location", away, 0) { Locator.preview(spotOn.copy(here = Spot(40.78102, -73.96757, 8f, now))) }
        rule.onNodeWithText("240 m northeast of you").assertExists()
        rule.onNodeWithText("Open in maps").performScrollTo().performClick()
        val sent = shadowOf(app).nextStartedActivity
        assertEquals("geo:40.782550,-73.965550?q=40.782550,-73.965550(Earbuds)", sent.dataString)
    }

    @Test fun locationExplainsWhatIsMissing() {
        Locator.preview(spotOn.copy(access = LocationAccess.WhileOpen, spot = null))
        screen("app-location-partly", away, 0)
        rule.onNodeWithText("Change permission").assertExists()
        rule.runOnUiThread { Locator.preview(spotOn.copy(access = LocationAccess.None, spot = null)) }
        rule.onNodeWithText("Allow").assertExists()
        rule.runOnUiThread { Locator.preview(spotOn.copy(phoneLocationOn = false)) }
        rule.onNodeWithText("Turn on location").assertExists()
        rule.onNodeWithText("40.78255, -73.96555").assertExists()
        rule.runOnUiThread { Locator.preview(SpotState()) }
        rule.onNodeWithText("Turn on").assertExists()
    }

    @Config(qualifiers = "w360dp-h780dp-notnight-xxhdpi")
    @Test fun lightMode() = screen("app-light", live, 0)

    @Test fun disconnectedShowsLastKnown() {
        screen("app-disconnected", away, 0)
        for (t in listOf("82%", "79%", "64%")) rule.onNodeWithText(t, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Adaptive").assertIsNotEnabled()
    }

    @Test fun busyExplainsSamsungApp() {
        screen("app-busy", away.copy(problem = Problem.Busy), 0)
        rule.onNodeWithText("Open Samsung's app info").assertExists()
    }

    @Test fun newProfileNeedsAName() {
        screen("x", live, 1)
        rule.onNodeWithText("New").performClick()
        rule.onNodeWithText("Create").assertIsNotEnabled()
        rule.onNodeWithText("Profile name").performTextInput("my sound")
        rule.onNodeWithText("Create").assertIsNotEnabled()
        rule.onNodeWithText("my sound").performTextReplacement("Gym")
        rule.onNodeWithText("Create").performClick()
        rule.onNodeWithText("Gym").assertIsSelected()
        assertEquals(listOf("My sound", "Gym"), Buds.store.profiles.map { it.name })
        rule.onNodeWithText("Use this sound").performScrollTo().performClick()
        assertEquals("Gym", Buds.store.activeProfile)
    }

    private fun texts(v: View): List<TextView> = when (v) {
        is TextView -> listOf(v)
        is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }

    private fun widget(c: Context, s: BudsState, fit: BudsWidget.Companion.Fit, w: Int = fit.width, h: Int = fit.height): View {
        val d = c.resources.displayMetrics.density
        val parent = FrameLayout(c)
        val v = BudsWidget.layout(c, s, fit).apply(c, parent)
        parent.addView(v)
        parent.measure(
            View.MeasureSpec.makeMeasureSpec((w * d).toInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((h * d).toInt(), View.MeasureSpec.EXACTLY),
        )
        parent.layout(0, 0, parent.measuredWidth, parent.measuredHeight)
        return parent
    }

    private fun checkWidgets(tag: String) {
        val c = app
        val d = c.resources.displayMetrics.density
        val sizes = BudsWidget.FITS
        for ((state, s) in listOf("disconnected" to away, "connected" to live, "new" to BudsState())) {
            val pad = (14 * d).toInt()
            val views = sizes.map { widget(c, s, it) }
            val out = Bitmap.createBitmap((420 * d).toInt(), views.sumOf { it.height + pad } + pad, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, out.width.toFloat(), out.height.toFloat(), 0xFF8A6A4A.toInt(), 0xFF2B4A52.toInt(), Shader.TileMode.CLAMP) })
            var y = pad
            views.forEachIndexed { i, v ->
                val fit = sizes[i]
                val where = "$tag $state ${fit.width}x${fit.height}"
                canvas.save(); canvas.translate(pad.toFloat(), y.toFloat()); v.draw(canvas); canvas.restore()
                y += v.height + pad
                if (fit.button > 0) {
                    val spots = listOf(R.id.off, R.id.ambient, R.id.adaptive, R.id.anc).map { id ->
                        val b = v.findViewById<View>(id)
                        assertEquals("$where button size", (fit.button * d).toInt(), minOf(b.width, b.height))
                        android.graphics.Rect(0, 0, b.width, b.height).also { (v as ViewGroup).offsetDescendantRectToMyCoords(b, it) }
                    }
                    for (r in spots) assertTrue("$where button cut off: $r", r.top >= 0 && r.left >= 0 && r.bottom <= v.height && r.right <= v.width)
                    for ((a, b) in spots.zipWithNext()) assertTrue("$where buttons overlap", a.right <= b.left)
                }
                for (t in texts(v)) {
                    if (fit.layout == R.layout.widget_row) assertTrue("$where '${t.text}' is tiny: ${t.textSize / d}", t.textSize / d >= 10)
                    assertEquals("$where '${t.text}' lines", 1, t.lineCount)
                    val status = t.id == R.id.status || t.id == R.id.levels
                    if (status) {
                        val need = t.layout.paint.measureText(t.text.toString())
                        assertTrue("$where '${t.text}' needs $need of ${t.width}", need <= t.width - t.paddingLeft - t.paddingRight + 1)
                        assertTrue("$where '${t.text}' too tall", t.layout.height <= t.height + 1)
                    }
                    val r = android.graphics.Rect(0, 0, t.width, t.height)
                    (v as ViewGroup).offsetDescendantRectToMyCoords(t, r)
                    assertTrue("$where '${t.text}' is cut off: $r in ${v.height}", r.top >= 0 && r.bottom <= v.height)
                }
            }
            save("widget-$state-$tag", out)
        }
    }

    @Test fun widgetStaysOnOneLine() {
        rule.setContent {}
        checkWidgets("normal")
    }

    @Test fun widgetStaysOnOneLineWithHugeText() {
        RuntimeEnvironment.setFontScale(2f)
        rule.setContent {}
        checkWidgets("hugefont")
    }

    @Test fun widgetKeepsBatteryWhenDisconnected() {
        rule.setContent {}
        val all = texts(widget(app, away, BudsWidget.FITS.first { it.button == 54 })).joinToString(" ") { it.text }.replace('\u00A0', ' ')
        assertEquals("Disconnected L 82  R 79  C 64", all)
    }

    @Test fun notificationOffersOtherModes() {
        rule.setContent {}
        val n = Notices.status(app, live)
        assertEquals(listOf("Ambient", "Adaptive", "Off"), n.actions.map { it.title.toString() })
    }

    @Test fun lowBatteryNamesOnlyWhatJustDropped() {
        rule.setContent {}
        val before = live.receive(status(21, 20, 64), now)
        val after = before.receive(status(20, 19, 64), now)
        assertEquals("Left 20%", Buds.lowBatteryMessage(before, after, 20))
        assertEquals(null, Buds.lowBatteryMessage(before, after, 0))
        assertEquals(null, Buds.lowBatteryMessage(after, after, 20))
    }

    /** Runs the real connection code against a stand-in for the earbuds. */
    @Test fun connectsReadsAndSends() {
        rule.setContent {}
        val adapter: BluetoothAdapter = app.getSystemService(BluetoothManager::class.java).adapter
        shadowOf(adapter).setState(BluetoothAdapter.STATE_ON)
        val device = adapter.getRemoteDevice("00:11:22:33:44:55")
        shadowOf(device).setName("Galaxy Buds3 Pro")
        shadowOf(adapter).setBondedDevices(setOf(device))
        Buds.init(app)
        assertEquals(device, Buds.findDevice())
        Buds.connect()
        fun until(what: String, ok: () -> Boolean) {
            val end = System.currentTimeMillis() + 5000
            while (!ok()) { assertTrue("Timed out: $what", System.currentTimeMillis() < end); Thread.sleep(10) }
        }
        until("socket") { Buds.state.value.link == Link.Connecting }
        until("open") { shadowOf(device).let { Buds.testSocket != null } }
        val socket = Buds.testSocket!!
        val wire = shadowOf(socket)
        wire.inputStreamFeeder.apply { write(extended().encode()); flush() }
        until("connected") { Buds.state.value.connected }
        assertEquals(82, Buds.state.value.left.percent)
        assertEquals(Place.Wearing, Buds.state.value.leftPlace)
        Buds.noise(NoiseMode.Ambient)
        val want = byteArrayOf(0xFD.toByte(), 4, 0, 120, 2)
        val sent = java.io.ByteArrayOutputStream()
        until("noise command") {
            val s = wire.outputStreamSink
            while (s.available() > 0) sent.write(s.read())
            sent.toByteArray().toList().windowed(5).any { it == want.toList() }
        }
        // The earbuds go away.
        wire.inputStreamFeeder.close()
        until("disconnected") { Buds.state.value.link == Link.Disconnected }
        assertEquals(Battery(82, Buds.state.value.left.at, live = false), Buds.state.value.left)
        // A fresh start still knows the levels.
        Buds.init(app)
        assertEquals(listOf(82, 79, 64), Buds.state.value.run { listOf(left, right, case) }.map { it.percent })
    }
}
