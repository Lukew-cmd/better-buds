package com.betterbuds.app

import com.betterbuds.app.core.Battery
import com.betterbuds.app.core.BudsState
import com.betterbuds.app.core.Fit
import com.betterbuds.app.core.History
import com.betterbuds.app.core.Place
import com.betterbuds.app.core.Sample
import com.betterbuds.app.protocol.Commands
import com.betterbuds.app.protocol.EqPreset
import com.betterbuds.app.protocol.Frame
import com.betterbuds.app.protocol.FrameReader
import com.betterbuds.app.protocol.Gestures
import com.betterbuds.app.protocol.Msg
import com.betterbuds.app.protocol.NoiseMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

fun status(l: Int, r: Int, case: Int, place: Int = 0x11, charge: Int = 0) = Frame(Msg.STATUS, 2, l, r, 1, 1, place, case, charge)

/** An extended status laid out like firmware R630XXU0AZL1. */
fun extended(vararg at: Pair<Int, Int>): Frame {
    val p = IntArray(65)
    p[0] = 2; p[2] = 82; p[3] = 79; p[4] = 1; p[5] = 1; p[6] = 0x11; p[7] = 64
    p[10] = 0xBF; p[11] = 0x22; p[12] = 1; p[21] = 0x99; p[25] = 16; p[46] = 1
    for ((i, v) in at) p[i] = v
    return Frame(Msg.EXTENDED_STATUS, *p)
}

class ProtocolTest {
    private fun hex(s: String) = s.split(' ').map { it.toInt(16).toByte() }.toByteArray()

    @Test fun crcMatchesCapturedPacket() {
        // Captured status packet from the GalaxyBudsClient protocol notes; its checksum is 0F F3 on the wire.
        assertEquals(0xF30F, Frame.crc16(hex("61 02 00 4B 5F 01 00 00 00 01 05 00 02 00 13")))
    }

    @Test fun encodesNoiseControl() {
        val b = Commands.noise(NoiseMode.Adaptive).encode()
        assertArrayEquals(hex("FD 04 00 78 03"), b.copyOf(5))
        assertEquals(8, b.size)
        assertEquals(0xDD.toByte(), b.last())
    }

    @Test fun readsSplitFramesAndSkipsDamage() {
        val good = status(82, 79, 64).encode()
        val bad = good.clone().also { it[6] = 0 }
        val r = FrameReader()
        val stream = byteArrayOf(1, 2, 0xFD.toByte()) + bad + good + good
        val got = stream.toList().chunked(5).flatMap { r.feed(it.toByteArray()) }
        assertEquals(2, got.size)
        assertEquals(82, got[0].u8(1))
    }

    @Test fun commandBytes() {
        assertArrayEquals(byteArrayOf(9, -10, 10, 0, 0, 0, 0, 0, 0, 3), Commands.customBands(listOf(-12, 10, 0, 0, 0, 0, 0, 0, 3)).payload)
        assertEquals(7, Commands.equalizer(EqPreset.Custom).u8(0))
        assertArrayEquals(byteArrayOf(5, 9), Commands.holdCycle(setOf(NoiseMode.Ambient, NoiseMode.Off), setOf(NoiseMode.Anc, NoiseMode.Ambient)).payload)
        assertArrayEquals(byteArrayOf(0, 1, 1, 1, 1, 1, 1), Commands.gestures(Gestures(enabled = false)).payload)
        assertEquals(0, Commands.seamless(true).u8(0))
    }

    @Test fun readsExtendedStatus() {
        val s = BudsState().receive(extended(43 to 0x14, 9 to 7, 26 to 1, 27 to 2, 21 to 0x59), 1000)
        assertEquals(Battery(82, 1000, true, true), s.left)
        assertEquals(Battery(64, 1000, true, false), s.case)
        assertEquals(Place.Wearing, s.rightPlace)
        val set = s.settings!!
        assertEquals(NoiseMode.Anc, set.noise)
        assertEquals(EqPreset.Custom, set.eq)
        assertEquals(Gestures(), set.gestures)
        assertEquals(2, set.detectTime)
        assertEquals(setOf(NoiseMode.Ambient, NoiseMode.Off), set.cycleLeft)
        assertEquals(setOf(NoiseMode.Anc, NoiseMode.Ambient), set.cycleRight)
        assertEquals(true, set.autoPause)
        assertTrue(set.seamless)
    }

    @Test fun keepsLastKnownBatteryForEachPart() {
        var s = BudsState().receive(status(82, 79, 64), 1000)
        // Both buds leave the case: it reports 101, meaning unknown.
        s = s.receive(status(81, 78, 101), 2000)
        assertEquals(Battery(64, 2000, live = false), s.case)
        assertEquals(Battery(81, 2000, live = true), s.left)
        // The right bud goes back in a closed case and drops to 0.
        s = s.receive(status(80, 0, 101), 3000)
        assertEquals(Battery(78, 3000, live = false), s.right)
        s = s.disconnected(4000).disconnected(9000)
        assertEquals(listOf(80, 78, 64), listOf(s.left, s.right, s.case).map { it.percent })
        assertEquals(listOf(4000L, 3000L, 2000L), listOf(s.left, s.right, s.case).map { it.at })
        assertFalse(s.left.live)
        assertNull(s.settings)
    }

    @Test fun shortAndUnknownMessagesChangeNothing() {
        val s = BudsState().receive(extended(), 1)
        for (id in 0..255) assertEquals("message $id", s.left, s.receive(Frame(id), 5).left)
        assertEquals(s, s.receive(Frame(Msg.NOISE_UPDATE, 9), 5))
    }

    @Test fun followsNoiseAndFit() {
        val s = BudsState().receive(extended(), 1)
        assertEquals(NoiseMode.Adaptive, s.receive(Frame(Msg.NOISE_UPDATE, 3, 17), 2).settings!!.noise)
        assertEquals(NoiseMode.Off, s.receive(Frame(Msg.ACK, Msg.NOISE_SET, 0), 2).settings!!.noise)
        assertEquals(Fit.Good to Fit.Poor, s.receive(Frame(Msg.FIT_RESULT, 1, 0), 2).fit)
    }

    @Test fun estimatesTimeLeft() {
        fun at(min: Int, l: Int, r: Int = 90, worn: Boolean = true) = Sample(min * 60_000L, l, r, null, worn)
        assertEquals(null, History.minutesLeft(listOf(at(0, 80), at(5, 79))))
        // 10% in 40 minutes, so 60% lasts 240 minutes. The earlier charge is ignored.
        assertEquals(240, History.minutesLeft(listOf(at(-5, 40, worn = false), at(0, 70), at(15, 66), at(28, 63), at(40, 60))))
        val h = listOf(at(0, 80), Sample(5, null, 7, null, false))
        assertEquals(h, History.decode(History.encode(h)))
    }
}
