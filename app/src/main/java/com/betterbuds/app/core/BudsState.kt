package com.betterbuds.app.core

import com.betterbuds.app.protocol.EqPreset
import com.betterbuds.app.protocol.Frame
import com.betterbuds.app.protocol.Gestures
import com.betterbuds.app.protocol.Msg
import com.betterbuds.app.protocol.NoiseMode

enum class Link { Disconnected, Connecting, Connected }

enum class Place { Away, Wearing, Out, InCase, ClosedCase;
    companion object { fun of(v: Int) = entries.getOrElse(v) { Away } }
}

enum class Problem { NoPermission, BluetoothOff, NotPaired, Unreachable, Busy }

/**
 * A battery reading that survives the earbuds going away. [percent] is the newest level ever
 * reported, [live] says whether it is being reported right now, [at] is when it last was.
 */
data class Battery(val percent: Int? = null, val at: Long = 0, val live: Boolean = false, val charging: Boolean = false) {
    fun report(raw: Int, charging: Boolean, now: Long): Battery =
        if (raw in 1..100) Battery(raw, now, true, charging) else lost(now)

    fun lost(now: Long): Battery = if (live) copy(live = false, charging = false, at = now) else this
}

data class BudsSettings(
    val noise: NoiseMode = NoiseMode.Off,
    val eq: EqPreset? = EqPreset.Normal,
    val gestures: Gestures = Gestures(),
    val holdLeft: Int = 2,
    val holdRight: Int = 2,
    val cycleLeft: Set<NoiseMode> = setOf(NoiseMode.Anc, NoiseMode.Ambient),
    val cycleRight: Set<NoiseMode> = setOf(NoiseMode.Anc, NoiseMode.Ambient),
    val ambientVolume: Int = 1,
    val ambientExtraLoud: Boolean = false,
    val ancOneBud: Boolean = false,
    val detectConversations: Boolean = false,
    val detectTime: Int = 1,
    val balance: Int = 16,
    val lowLatency: Boolean = false,
    val edgeDoubleTap: Boolean = false,
    val sidetone: Boolean = false,
    val seamless: Boolean = true,
    val autoPause: Boolean? = null,
)

enum class Fit { Poor, Good, Failed }

data class BudsState(
    val name: String = "Buds3 Pro",
    val link: Link = Link.Disconnected,
    val problem: Problem? = null,
    val left: Battery = Battery(),
    val right: Battery = Battery(),
    val case: Battery = Battery(),
    val leftPlace: Place = Place.Away,
    val rightPlace: Place = Place.Away,
    /** Null until the earbuds have described themselves on this connection. */
    val settings: BudsSettings? = null,
    val finding: Boolean = false,
    val muteLeft: Boolean = false,
    val muteRight: Boolean = false,
    val fitRunning: Boolean = false,
    val fit: Pair<Fit, Fit>? = null,
) {
    val connected get() = link == Link.Connected
    val lastSeen: Long? get() = listOf(left, right, case).filter { it.percent != null }.maxOfOrNull { it.at }

    fun disconnected(now: Long, why: Problem? = null) = copy(
        link = Link.Disconnected, problem = why, settings = null,
        left = left.lost(now), right = right.lost(now), case = case.lost(now),
        leftPlace = Place.Away, rightPlace = Place.Away,
        finding = false, fitRunning = false, muteLeft = false, muteRight = false,
    )

    /** Folds one message from the earbuds into the state. Unknown or short messages change nothing. */
    fun receive(f: Frame, now: Long): BudsState = when (f.id) {
        Msg.STATUS -> if (f.payload.size < 7) this else
            batteries(f.u8(1)!!, f.u8(2)!!, f.u8(5)!!, f.u8(6)!!, f.u8(7) ?: 0, now)
        Msg.EXTENDED_STATUS -> if (f.payload.size < 34) this else
            batteries(f.u8(2)!!, f.u8(3)!!, f.u8(6)!!, f.u8(7)!!, f.u8(43) ?: 0, now).copy(settings = parseSettings(f))
        Msg.NOISE_UPDATE -> withNoise(f.u8(0))
        Msg.ACK -> when (f.u8(0)) {
            Msg.NOISE_SET -> withNoise(f.u8(1))
            else -> this
        }
        Msg.TOUCH_UPDATED -> if (settings == null || f.payload.isEmpty()) this else
            copy(settings = settings.copy(gestures = settings.gestures.copy(enabled = f.u8(0) == 0)))
        Msg.FIND_STOP -> copy(finding = false, muteLeft = false, muteRight = false)
        Msg.FIT_RESULT -> if (f.payload.size < 2) this else
            copy(fitRunning = false, fit = fitOf(f.u8(0)!!) to fitOf(f.u8(1)!!))
        else -> this
    }

    private fun withNoise(wire: Int?): BudsState {
        val mode = NoiseMode.of(wire) ?: return this
        return copy(settings = settings?.copy(noise = mode))
    }

    private fun batteries(l: Int, r: Int, place: Int, c: Int, charge: Int, now: Long) = copy(
        left = left.report(l, charge and 0x10 != 0, now),
        right = right.report(r, charge and 0x04 != 0, now),
        case = case.report(c, charge and 0x01 != 0, now),
        leftPlace = Place.of(place shr 4),
        rightPlace = Place.of(place and 0x0F),
    )

    companion object {
        private fun fitOf(v: Int) = when (v) { 0 -> Fit.Poor; 1 -> Fit.Good; else -> Fit.Failed }

        private fun cycle(bits: Int) = NoiseMode.entries.filter { bits and it.cycleBit != 0 }.toSet()

        private fun parseSettings(f: Frame): BudsSettings {
            fun v(i: Int) = f.u8(i) ?: 0
            fun on(i: Int) = v(i) == 1
            val touch = v(10)
            return BudsSettings(
                noise = NoiseMode.of(v(12)) ?: NoiseMode.Off,
                eq = EqPreset.of(v(9)),
                gestures = Gestures(
                    enabled = touch and 0x80 != 0,
                    single = touch and 0x08 != 0,
                    double = touch and 0x04 != 0,
                    triple = touch and 0x02 != 0,
                    hold = touch and 0x01 != 0,
                    callDouble = touch and 0x10 != 0,
                    callHold = touch and 0x20 != 0,
                ),
                holdLeft = v(11) shr 4,
                holdRight = v(11) and 0x0F,
                cycleLeft = cycle(v(21) shr 4),
                cycleRight = cycle(v(21) and 0x0F),
                ambientVolume = v(23).coerceIn(0, 2),
                ambientExtraLoud = on(45),
                ancOneBud = on(28),
                detectConversations = on(26),
                detectTime = v(27).takeIf { it <= 2 } ?: 1,
                balance = v(25).coerceIn(0, 32),
                lowLatency = on(8),
                edgeDoubleTap = on(32),
                sidetone = on(33),
                seamless = v(19) == 0,
                autoPause = f.u8(46)?.let { it == 1 },
            )
        }
    }
}
