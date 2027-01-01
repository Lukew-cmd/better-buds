package com.betterbuds.app.protocol

enum class NoiseMode(val wire: Int, val cycleBit: Int) {
    Off(0, 4), Ambient(2, 1), Adaptive(3, 2), Anc(1, 8);

    companion object {
        fun of(wire: Int?) = entries.firstOrNull { it.wire == wire }
    }
}

enum class EqPreset(val wire: Int) {
    Normal(0), BassBoost(1), Soft(2), Dynamic(3), Clear(4), TrebleBoost(5), Custom(7);

    companion object {
        fun of(wire: Int?) = entries.firstOrNull { it.wire == wire }
    }
}

/** What pinch and hold does. Other values can be set by Samsung's app and are left alone. */
object HoldAction {
    const val ASSISTANT = 1
    const val NOISE = 2
    const val VOLUME = 3
}

data class Gestures(
    val enabled: Boolean = true,
    val single: Boolean = true,
    val double: Boolean = true,
    val triple: Boolean = true,
    val hold: Boolean = true,
    val callDouble: Boolean = true,
    val callHold: Boolean = true,
)

/** Every command the app can send. */
object Commands {
    private fun Boolean.b() = if (this) 1 else 0

    fun hello(sdk: Int) = Frame(Msg.MANAGER_INFO, 1, 1, sdk)
    fun noise(mode: NoiseMode) = Frame(Msg.NOISE_SET, mode.wire)
    fun ambientVolume(level: Int) = Frame(Msg.AMBIENT_VOLUME, level.coerceIn(0, 2))
    fun ambientExtraLoud(on: Boolean) = Frame(Msg.AMBIENT_EXTRA_LOUD, on.b())
    fun ancWithOneBud(on: Boolean) = Frame(Msg.ANC_ONE_BUD, on.b())
    fun detectConversations(on: Boolean) = Frame(Msg.DETECT_CONVERSATIONS, on.b())
    fun detectConversationsTime(index: Int) = Frame(Msg.DETECT_CONVERSATIONS_TIME, index.coerceIn(0, 2))
    fun equalizer(preset: EqPreset) = Frame(Msg.EQUALIZER, preset.wire)
    fun customBands(bands: List<Int>): Frame {
        require(bands.size == 9) { "The Buds3 Pro equalizer has 9 bands" }
        return Frame(Msg.CUSTOM_EQ, 9, *bands.map { it.coerceIn(-10, 10) }.toIntArray())
    }
    /** 0 is fully left, 16 is centred, 32 is fully right. */
    fun balance(value: Int) = Frame(Msg.BALANCE, value.coerceIn(0, 32))
    fun gestures(g: Gestures) = Frame(
        Msg.GESTURES, g.enabled.b(), g.single.b(), g.double.b(), g.triple.b(), g.hold.b(), g.callDouble.b(), g.callHold.b(),
    )
    fun holdAction(left: Int, right: Int) = Frame(Msg.HOLD_ACTION, left, right)
    fun holdCycle(left: Set<NoiseMode>, right: Set<NoiseMode>) =
        Frame(Msg.HOLD_CYCLE, left.sumOf { it.cycleBit }, right.sumOf { it.cycleBit })
    fun lowLatency(on: Boolean) = Frame(Msg.LOW_LATENCY, on.b())
    fun autoPause(on: Boolean) = Frame(Msg.AUTO_PAUSE, on.b())
    fun sidetone(on: Boolean) = Frame(Msg.SIDETONE, on.b())
    fun edgeDoubleTap(on: Boolean) = Frame(Msg.EDGE_DOUBLE_TAP, on.b())
    /** Inverted on the wire: 0 means on. */
    fun seamless(on: Boolean) = Frame(Msg.SEAMLESS, (!on).b())
    fun find(on: Boolean) = Frame(if (on) Msg.FIND_START else Msg.FIND_STOP)
    fun mute(left: Boolean, right: Boolean) = Frame(Msg.MUTE_BUD, left.b(), right.b())
    fun fitTest(on: Boolean) = Frame(Msg.FIT_TEST, on.b())
}
