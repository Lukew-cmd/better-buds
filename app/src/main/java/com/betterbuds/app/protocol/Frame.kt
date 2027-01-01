package com.betterbuds.app.protocol

/** Message ids used by the Buds3 Pro control channel. */
object Msg {
    const val ACK = 66
    const val STATUS = 96
    const val EXTENDED_STATUS = 97
    const val AUTO_PAUSE = 108
    const val CALL_PATH = 110
    const val ANC_ONE_BUD = 111
    const val NOISE_UPDATE = 119
    const val NOISE_SET = 120
    const val HOLD_CYCLE = 121
    const val DETECT_CONVERSATIONS = 122
    const val DETECT_CONVERSATIONS_TIME = 123
    const val AMBIENT_VOLUME = 132
    const val LOW_LATENCY = 133
    const val EQUALIZER = 134
    const val MANAGER_INFO = 136
    const val CUSTOM_EQ = 137
    const val SIDETONE = 139
    const val BALANCE = 143
    const val GESTURES = 144
    const val TOUCH_UPDATED = 145
    const val HOLD_ACTION = 146
    const val EDGE_DOUBLE_TAP = 149
    const val AMBIENT_EXTRA_LOUD = 150
    const val FIT_TEST = 157
    const val FIT_RESULT = 158
    const val FIND_STOP = 161
    const val MUTE_BUD = 162
    const val FIND_START = 166
    const val SEAMLESS = 175
}

class Frame(val id: Int, val payload: ByteArray = ByteArray(0)) {
    constructor(id: Int, vararg bytes: Int) : this(id, ByteArray(bytes.size) { bytes[it].toByte() })

    /** FD | size (10 bits, LE) | id | payload | crc16 (LE) | DD */
    fun encode(): ByteArray {
        val size = payload.size + 3
        val crc = crc16(byteArrayOf(id.toByte()) + payload)
        return byteArrayOf(SOM, size.toByte(), (size shr 8).toByte(), id.toByte()) +
            payload + byteArrayOf(crc.toByte(), (crc shr 8).toByte(), EOM)
    }

    fun u8(i: Int): Int? = payload.getOrNull(i)?.toInt()?.and(0xFF)

    companion object {
        const val SOM = 0xFD.toByte()
        const val EOM = 0xDD.toByte()

        /** CRC-16/CCITT, polynomial 0x1021, zero initial value. */
        fun crc16(data: ByteArray): Int {
            var crc = 0
            for (b in data) {
                crc = crc xor ((b.toInt() and 0xFF) shl 8)
                repeat(8) { crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1 }
            }
            return crc and 0xFFFF
        }
    }
}

/** Turns a byte stream that may be split or corrupted anywhere into whole frames. */
class FrameReader {
    private var buffer = ByteArray(0)

    fun feed(chunk: ByteArray, length: Int = chunk.size): List<Frame> {
        buffer += chunk.copyOf(length)
        val out = mutableListOf<Frame>()
        var pos = 0
        while (pos < buffer.size) {
            if (buffer[pos] != Frame.SOM) { pos++; continue }
            if (buffer.size - pos < 3) break
            val header = (buffer[pos + 1].toInt() and 0xFF) or ((buffer[pos + 2].toInt() and 0xFF) shl 8)
            val size = header and 0x3FF
            // Bits 12 and 13 mark responses and fragments. The other high bits are never set,
            // so a stray start byte is not mistaken for a long message.
            if (size < 3 || header and 0xCC00 != 0) { pos++; continue }
            val total = size + 4
            if (buffer.size - pos < total) break
            val body = buffer.copyOfRange(pos + 3, pos + 3 + size - 2)
            val crc = (buffer[pos + size + 1].toInt() and 0xFF) or ((buffer[pos + size + 2].toInt() and 0xFF) shl 8)
            if (buffer[pos + total - 1] != Frame.EOM || crc != Frame.crc16(body)) { pos++; continue }
            val fragment = header and 0x2000 != 0
            if (!fragment) out += Frame(body[0].toInt() and 0xFF, body.copyOfRange(1, body.size))
            pos += total
        }
        buffer = buffer.copyOfRange(pos, buffer.size)
        return out
    }
}
