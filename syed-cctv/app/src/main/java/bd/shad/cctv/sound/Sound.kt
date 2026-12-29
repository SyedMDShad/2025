package bd.shad.cctv

/** A piece of sound of a recording: its time (90 kHz, same clock as the pictures), its kind (see [SoundKind]) and its data. */
class Sound(val ts: Long, val kind: Int, val data: ByteArray)

/** The kinds of sound Hikvision recorders send, by the number a recording's stream map gives them. */
object SoundKind {
    const val PCMA = 0x90; const val PCMU = 0x91; const val G7221 = 0x92; const val G726 = 0x96
    const val AAC = 0x0F; const val MPEG = 0x04
    /** Plain 16 bit samples, high byte first. Only from live streams, the number is our own. */
    const val PLAIN = 0xF0
    /** A stream names a kind nobody here knows; its name is kept beside it. */
    const val OTHER = 0xF1

    /** The name of the last unknown kind a stream announced. */
    @Volatile var other = ""

    fun norm(t: Int) = when (t) { 0x03 -> MPEG; 0x11 -> AAC; else -> t }
    fun known(k: Int) = k in setOf(PCMA, PCMU, G726, AAC, MPEG, PLAIN)
    /** Kinds that come in frames which know their own length. */
    fun framed(k: Int) = k == AAC || k == MPEG

    fun name(k: Int): String = when (k) {
        PCMA -> "G.711 A-law"; PCMU -> "G.711 mu-law"; G7221 -> "G.722.1"; 0x93 -> "G.723.1"; G726 -> "G.726"; 0x99 -> "G.729"
        AAC -> "AAC"; MPEG -> "MP2"; PLAIN -> "PCM"; OTHER -> other.ifEmpty { "a kind without a name" }; else -> "number %02X".format(k)
    }

    /** From the name in a live stream's description. */
    fun ofRtp(n: String, pt: Int): Int {
        val u = n.uppercase().substringBefore('/')
        return when {
            u == "PCMA" || (u.isEmpty() && pt == 8) -> PCMA
            u == "PCMU" || (u.isEmpty() && pt == 0) -> PCMU
            u.startsWith("G726") -> G726
            u.startsWith("G7221") -> G7221
            u.startsWith("MPEG4-GENERIC") || u.startsWith("MP4A") -> AAC
            u == "MPA" || (u.isEmpty() && pt == 14) -> MPEG
            u == "L16" -> PLAIN
            else -> { other = n.ifEmpty { "RTP $pt" }; OTHER }
        }
    }
}
