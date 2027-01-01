package com.betterbuds.app.core

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.betterbuds.app.protocol.Commands
import com.betterbuds.app.protocol.EqPreset
import com.betterbuds.app.protocol.Frame
import com.betterbuds.app.protocol.FrameReader
import com.betterbuds.app.protocol.Gestures
import com.betterbuds.app.protocol.NoiseMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.UUID

/** The one connection to the earbuds, shared by the app, widget, tiles and notification. */
@SuppressLint("MissingPermission")
object Buds {
    private const val TAG = "Buds"
    val CONTROL_UUID: UUID = UUID.fromString("2e73a4ad-332d-41fc-90e2-16bef06523f2")
    private val RETRY_SECONDS = listOf(2, 4, 8, 15, 30, 60)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val io = Mutex()
    private lateinit var app: Context
    lateinit var store: Store
        private set

    private val _state = MutableStateFlow(BudsState())
    val state: StateFlow<BudsState> = _state.asStateFlow()
    private val _history = MutableStateFlow<List<Sample>>(emptyList())
    val history: StateFlow<List<Sample>> = _history.asStateFlow()

    private var job: Job? = null
    @Volatile private var socket: BluetoothSocket? = null
    internal val testSocket get() = socket
    val busy get() = job?.isActive == true

    /** Called on a low battery with the title to show. */
    var onLowBattery: (String) -> Unit = {}

    fun init(context: Context) {
        app = context.applicationContext
        store = Store(app)
        _state.value = store.loadState()
        _history.value = store.loadHistory()
    }

    fun hasPermission(context: Context = app) =
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun adapter() = app.getSystemService(BluetoothManager::class.java)?.adapter

    /** The paired Buds3 Pro. A connected pair wins over one that is only paired. */
    fun findDevice(): BluetoothDevice? {
        if (!hasPermission()) return null
        val found = adapter()?.bondedDevices.orEmpty().filter(::isBuds3Pro)
        return found.firstOrNull { isConnected(it) == true }
            ?: found.firstOrNull { it.address == store.address } ?: found.firstOrNull()
    }

    fun isBuds3Pro(d: BluetoothDevice): Boolean =
        listOfNotNull(d.name, d.alias).any { it.replace(" ", "").contains("Buds3Pro", ignoreCase = true) } ||
            d.address == store.address

    /** Whether the phone itself is connected to the earbuds. Null when Android will not say. */
    fun isConnected(d: BluetoothDevice): Boolean? = try {
        BluetoothDevice::class.java.getMethod("isConnected").invoke(d) as Boolean
    } catch (e: ReflectiveOperationException) {
        null
    }

    fun phoneIsConnected() = findDevice()?.let(::isConnected) == true

    @Synchronized
    fun connect() {
        if (busy && _state.value.link != Link.Disconnected) return
        job?.cancel()
        job = scope.launch(Dispatchers.IO) { connectLoop() }
    }

    private suspend fun connectLoop() {
        if (!hasPermission()) return fail(Problem.NoPermission)
        if (adapter()?.isEnabled != true) return fail(Problem.BluetoothOff)
        val device = findDevice() ?: return fail(Problem.NotPaired)
        store.address = device.address
        _state.update { it.copy(name = device.alias ?: device.name ?: it.name) }

        var tries = 0
        while (true) {
            _state.update { it.copy(link = Link.Connecting, problem = null) }
            val worked = session(device)
            val phoneConnected = isConnected(device) == true
            fail(when { worked -> null; phoneConnected -> Problem.Busy; else -> Problem.Unreachable })
            tries = if (worked) 0 else tries + 1
            if (!phoneConnected || tries > RETRY_SECONDS.size) return
            delay((if (worked) 2 else RETRY_SECONDS[tries - 1]) * 1000L)
        }
    }

    private fun fail(why: Problem?) = change { it.disconnected(System.currentTimeMillis(), why) }

    /** Runs one connection until it drops. True if the earbuds answered. */
    private suspend fun session(device: BluetoothDevice): Boolean {
        var answered = false
        val s = try {
            device.createRfcommSocketToServiceRecord(CONTROL_UUID)
        } catch (e: IOException) {
            Log.w(TAG, "No socket", e)
            return false
        }
        socket = s
        // A silent connection is as useless as none, so give up on it.
        val watchdog = scope.launch { delay(12_000); if (!answered) s.close() }
        try {
            s.connect()
            val reader = FrameReader()
            val buf = ByteArray(1024)
            while (scope.isActive) {
                val n = s.inputStream.read(buf)
                if (n < 0) break
                for (f in reader.feed(buf, n)) {
                    change { it.receive(f, System.currentTimeMillis()) }
                    if (!answered && _state.value.settings != null) {
                        answered = true
                        _state.update { it.copy(link = Link.Connected, problem = null) }
                        onReady()
                    }
                }
            }
        } catch (e: IOException) {
            Log.i(TAG, "Connection ended: ${e.message}")
        } finally {
            watchdog.cancel()
            socket = null
            runCatching { s.close() }
        }
        return answered
    }

    private fun onReady() {
        send(Commands.hello(Build.VERSION.SDK_INT))
        // The earbuds forget custom bands when they power off.
        store.activeProfile?.let { name -> store.profiles.firstOrNull { it.name == name }?.let(::useProfile) }
    }

    fun disconnect() {
        job?.cancel()
        runCatching { socket?.close() }
    }

    private fun change(f: (BudsState) -> BudsState) {
        var before: BudsState
        var after: BudsState
        do {
            before = _state.value
            after = f(before)
        } while (!_state.compareAndSet(before, after))
        if (before.left == after.left && before.right == after.right && before.case == after.case && before.name == after.name) return
        store.saveState(after)
        if (after.left.live || after.right.live) record(after)
        alertIfLow(before, after)
    }

    private fun record(s: BudsState) {
        val sample = Sample(
            System.currentTimeMillis(),
            s.left.percent.takeIf { s.left.live }, s.right.percent.takeIf { s.right.live }, s.case.percent.takeIf { s.case.live },
            s.leftPlace == Place.Wearing || s.rightPlace == Place.Wearing,
        )
        val next = History.append(_history.value, sample)
        if (next !== _history.value) {
            _history.value = next
            store.saveHistory(next)
        }
    }

    private fun alertIfLow(before: BudsState, after: BudsState) {
        lowBatteryMessage(before, after, store.lowAlert)?.let(onLowBattery)
    }

    /** One line naming every battery that just dropped to the limit, or null. A limit of 0 is off. */
    fun lowBatteryMessage(before: BudsState, after: BudsState, limit: Int): String? {
        fun crossed(b: Battery, a: Battery) =
            a.live && !a.charging && a.percent!! <= limit && (b.percent ?: 101) > limit
        val low = listOfNotNull(
            "Left ${after.left.percent}%".takeIf { crossed(before.left, after.left) },
            "Right ${after.right.percent}%".takeIf { crossed(before.right, after.right) },
            "Case ${after.case.percent}%".takeIf { crossed(before.case, after.case) },
        )
        return low.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }

    private fun send(vararg frames: Frame) {
        scope.launch(Dispatchers.IO) {
            io.withLock {
                try {
                    val out = socket?.outputStream ?: return@withLock
                    for (f in frames) out.write(f.encode())
                    out.flush()
                } catch (e: IOException) {
                    Log.w(TAG, "Send failed", e)
                }
            }
        }
    }

    private fun set(vararg frames: Frame, edit: (BudsSettings) -> BudsSettings) {
        if (!_state.value.connected) return
        _state.update { it.copy(settings = it.settings?.let(edit)) }
        send(*frames)
    }

    fun noise(mode: NoiseMode) = set(Commands.noise(mode)) { it.copy(noise = mode) }
    fun nextNoise() = _state.value.settings?.let { noise(NEXT.getValue(it.noise)) }
    fun ambientVolume(v: Int) = set(Commands.ambientVolume(v)) { it.copy(ambientVolume = v) }
    fun ambientExtraLoud(on: Boolean) = set(Commands.ambientExtraLoud(on)) { it.copy(ambientExtraLoud = on) }
    fun ancOneBud(on: Boolean) = set(Commands.ancWithOneBud(on)) { it.copy(ancOneBud = on) }
    fun detectConversations(on: Boolean) = set(Commands.detectConversations(on)) { it.copy(detectConversations = on) }
    fun detectTime(i: Int) = set(Commands.detectConversationsTime(i)) { it.copy(detectTime = i) }
    fun balance(v: Int) = set(Commands.balance(v)) { it.copy(balance = v) }
    fun gestures(g: Gestures) = set(Commands.gestures(g)) { it.copy(gestures = g) }
    fun holdAction(l: Int, r: Int) = set(Commands.holdAction(l, r)) { it.copy(holdLeft = l, holdRight = r) }
    fun holdCycle(l: Set<NoiseMode>, r: Set<NoiseMode>) = set(Commands.holdCycle(l, r)) { it.copy(cycleLeft = l, cycleRight = r) }
    fun lowLatency(on: Boolean) = set(Commands.lowLatency(on)) { it.copy(lowLatency = on) }
    fun autoPause(on: Boolean) = set(Commands.autoPause(on)) { it.copy(autoPause = on) }
    fun sidetone(on: Boolean) = set(Commands.sidetone(on)) { it.copy(sidetone = on) }
    fun edgeDoubleTap(on: Boolean) = set(Commands.edgeDoubleTap(on)) { it.copy(edgeDoubleTap = on) }
    fun seamless(on: Boolean) = set(Commands.seamless(on)) { it.copy(seamless = on) }

    fun preset(p: EqPreset) {
        store.activeProfile = null
        set(Commands.equalizer(p)) { it.copy(eq = p) }
    }

    fun useProfile(p: EqProfile) {
        store.activeProfile = p.name
        set(Commands.customBands(p.bands), Commands.equalizer(EqPreset.Custom)) { it.copy(eq = EqPreset.Custom) }
    }

    fun find(on: Boolean) {
        if (!_state.value.connected) return
        _state.update { it.copy(finding = on, muteLeft = false, muteRight = false) }
        send(Commands.find(on))
    }

    fun mute(left: Boolean, right: Boolean) {
        _state.update { it.copy(muteLeft = left, muteRight = right) }
        send(Commands.mute(left, right))
    }

    fun fitTest(on: Boolean) {
        if (!_state.value.connected) return
        _state.update { it.copy(fitRunning = on, fit = if (on) null else it.fit) }
        send(Commands.fitTest(on))
    }

    private val NEXT = mapOf(
        NoiseMode.Off to NoiseMode.Ambient, NoiseMode.Ambient to NoiseMode.Adaptive,
        NoiseMode.Adaptive to NoiseMode.Anc, NoiseMode.Anc to NoiseMode.Off,
    )

    /** Lets screenshots and tests show a state without earbuds. */
    internal fun preview(s: BudsState, h: List<Sample> = emptyList()) {
        _state.value = s
        _history.value = h
    }
}
