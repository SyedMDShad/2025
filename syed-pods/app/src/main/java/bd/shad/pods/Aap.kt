package bd.shad.pods

/**
 * Apple's AirPods control protocol ("AAP"), spoken over a Bluetooth L2CAP channel (PSM 0x1001).
 * Packet layouts follow the public notes of the LibrePods project; this file is our own code.
 */
object Aap {
    const val PSM = 0x1001
    const val SERVICE_UUID = "74ec2172-0bad-4d01-8f77-997b2be0722a"

    private val HEADER = byteArrayOf(0x04, 0x00, 0x04, 0x00)

    val HANDSHAKE = byteArrayOf(0x00, 0x00, 0x04, 0x00, 0x01, 0x00, 0x02, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
    /** Turns on conversation awareness while music plays, and Adaptive mode. */
    val FEATURES = HEADER + b(0x4D, 0x00, 0xD7, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
    /** Asks the AirPods to tell us about battery, ear, mode and setting changes. */
    val NOTIFY = HEADER + b(0x0F, 0x00, 0xFF, 0xFF, 0xFF, 0xFF)
    /** Asks for the two keys that let us read our own AirPods' broadcasts exactly (IRK 0x01 + encryption key 0x04). */
    val KEYS = HEADER + b(0x30, 0x00, 0x05, 0x00)

    // Opcodes (byte 4)
    const val OP_BATTERY = 0x04
    const val OP_EAR = 0x06
    const val OP_CONTROL = 0x09
    const val OP_STEM = 0x19
    const val OP_RENAME = 0x1A
    const val OP_INFO = 0x1D
    const val OP_KEYS = 0x31
    const val OP_CONVERSATION = 0x4B

    /** Setting numbers inside control packets. */
    object Id {
        const val MIC = 0x01
        const val LISTENING = 0x0D
        const val PRESS_SPEED = 0x17
        const val HOLD_DURATION = 0x18
        const val MODE_CYCLE = 0x1A
        const val ONE_BUD_ANC = 0x1B
        const val TONE_VOLUME = 0x1F
        const val SWIPE_INTERVAL = 0x23
        const val SWIPE = 0x25
        const val PERSONAL_VOLUME = 0x26
        const val CONVERSATION = 0x28
        const val ADAPTIVE_LEVEL = 0x2E
        const val ALLOW_OFF = 0x34
        const val SLEEP_DETECT = 0x35
        const val STEM_CONFIG = 0x39
        const val OPTIMIZED_CHARGE = 0x3B
    }

    // Listening (noise control) modes
    const val MODE_OFF = 1
    const val MODE_ANC = 2
    const val MODE_TRANSPARENCY = 3
    const val MODE_ADAPTIVE = 4

    // Bits for the press-and-hold cycle (Id.MODE_CYCLE)
    const val CYCLE_OFF = 0x01
    const val CYCLE_ANC = 0x02
    const val CYCLE_TRANSPARENCY = 0x04
    const val CYCLE_ADAPTIVE = 0x08

    fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    /** A control packet: header, 09 00, setting, then 4 value bytes (padded with zeros). */
    fun control(id: Int, vararg value: Int): ByteArray {
        val p = ByteArray(11)
        HEADER.copyInto(p)
        p[4] = OP_CONTROL.toByte(); p[5] = 0; p[6] = id.toByte()
        value.take(4).forEachIndexed { i, v -> p[7 + i] = v.toByte() }
        return p
    }

    fun toggle(id: Int, on: Boolean) = control(id, if (on) 1 else 2)

    fun rename(name: String): ByteArray {
        val n = name.toByteArray(Charsets.UTF_8).let { if (it.size > 32) it.copyOf(32) else it }
        return HEADER + b(OP_RENAME, 0x00, 0x01, n.size, 0x00) + n
    }

    /** Which presses should be sent to the phone instead of being handled by the AirPods. */
    fun stemConfig(single: Boolean, double: Boolean, triple: Boolean, long: Boolean): ByteArray {
        val v = (if (single) 1 else 0) or (if (double) 2 else 0) or (if (triple) 4 else 0) or (if (long) 8 else 0)
        return control(Id.STEM_CONFIG, v)
    }

    data class Cell(val level: Int?, val status: Int) {
        val charging get() = status == 1
        val connected get() = status != 4
    }

    sealed class Msg {
        data class Battery(val left: Cell?, val right: Cell?, val case: Cell?) : Msg()
        data class Control(val id: Int, val value: ByteArray) : Msg() {
            val first: Int get() = value.firstOrNull()?.toInt()?.and(0xFF) ?: 0
        }
        /** 0 = in ear, 1 = out of ear, 2 = in case, for the main bud and the other bud. */
        data class Ear(val primary: Int, val secondary: Int) : Msg() {
            val inEarCount get() = (if (primary == 0) 1 else 0) + (if (secondary == 0) 1 else 0)
        }
        data class Conversation(val level: Int) : Msg()
        data class Info(val name: String, val modelNumber: String, val manufacturer: String, val serial: String,
                        val firmware: String, val serialLeft: String, val serialRight: String) : Msg()
        data class Keys(val irk: ByteArray?, val enc: ByteArray?) : Msg()
        /** type: 5 single, 6 double, 7 triple, 8 long. bud: 1 left, 2 right. */
        data class Stem(val type: Int, val bud: Int) : Msg()
        data class Other(val opcode: Int) : Msg()
    }

    private fun u(p: ByteArray, i: Int) = p[i].toInt() and 0xFF

    fun parse(p: ByteArray): Msg? {
        if (p.size < 6 || u(p, 0) != 0x04 || u(p, 1) != 0x00 || u(p, 2) != 0x04 || u(p, 3) != 0x00) return null
        return when (val op = u(p, 4)) {
            OP_BATTERY -> {
                if (p.size < 7) return null
                val count = u(p, 6)
                var l: Cell? = null; var r: Cell? = null; var c: Cell? = null
                for (i in 0 until count) {
                    val o = 7 + i * 5
                    if (o + 3 >= p.size) break
                    val lvl = u(p, o + 2)
                    val cell = Cell(if (lvl in 0..100) lvl else null, u(p, o + 3))
                    when (u(p, o)) { 0x04 -> l = cell; 0x02 -> r = cell; 0x08 -> c = cell }
                }
                Msg.Battery(l, r, c)
            }
            OP_CONTROL -> if (p.size >= 8) Msg.Control(u(p, 6), p.copyOfRange(7, minOf(p.size, 11))) else null
            OP_EAR -> if (p.size >= 8) Msg.Ear(u(p, 6), u(p, 7)) else null
            OP_CONVERSATION -> if (p.size >= 10) Msg.Conversation(u(p, 9)) else null
            OP_STEM -> if (p.size >= 8) Msg.Stem(u(p, 6), u(p, 7)) else null
            OP_INFO -> parseInfo(p)
            OP_KEYS -> parseKeys(p)
            else -> Msg.Other(op)
        }
    }

    /** The device information packet is a list of zero-ended text pieces after a few header bytes. */
    fun parseInfo(p: ByteArray): Msg.Info {
        val words = ArrayList<String>()
        var start = 6
        for (i in 6..p.size) {
            if (i == p.size || p[i].toInt() == 0) {
                if (i > start) {
                    val piece = p.copyOfRange(start, i)
                    if (piece.size >= 2 && piece.all { it in 0x20..0x7E }) words.add(String(piece, Charsets.US_ASCII))
                }
                start = i + 1
            }
        }
        fun w(i: Int) = words.getOrNull(i).orEmpty()
        return Msg.Info(w(0), w(1), w(2), w(3), w(4), w(8), w(9))
    }

    fun parseKeys(p: ByteArray): Msg.Keys {
        var irk: ByteArray? = null; var enc: ByteArray? = null
        if (p.size < 7) return Msg.Keys(null, null)
        val count = u(p, 6)
        var o = 7
        repeat(count) {
            if (o + 3 >= p.size) return Msg.Keys(irk, enc)
            val type = u(p, o); val len = u(p, o + 2)
            o += 4
            if (o + len > p.size) return Msg.Keys(irk, enc)
            val key = p.copyOfRange(o, o + len)
            when (type) { 0x01 -> irk = key; 0x04 -> enc = key }
            o += len
        }
        return Msg.Keys(irk, enc)
    }

    fun hex(p: ByteArray) = p.joinToString(" ") { "%02X".format(it) }
}
