package bd.shad.pods

import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/** One "proximity pairing" broadcast from AirPods (Apple company id 76, type 0x07). Readable without pairing or root. */
data class ProxAd(
    val address: String,
    val rssi: Int,
    val modelId: Int,
    val left: Int?, val right: Int?, val case: Int?,
    val leftCharging: Boolean, val rightCharging: Boolean, val caseCharging: Boolean,
    val leftInEar: Boolean, val rightInEar: Boolean,
    val lidOpen: Boolean,
    val bothInCase: Boolean,
    val color: Int,
    val exact: Boolean,
    val time: Long = System.currentTimeMillis()
)

object Proximity {
    val MODELS = mapOf(
        0x0220 to "AirPods", 0x0F20 to "AirPods 2", 0x1320 to "AirPods 3",
        0x1920 to "AirPods 4", 0x1B20 to "AirPods 4 (ANC)",
        0x0E20 to "AirPods Pro", 0x1420 to "AirPods Pro 2", 0x2420 to "AirPods Pro 2 (USB-C)",
        0x2720 to "AirPods Pro 3",
        0x0A20 to "AirPods Max", 0x1F20 to "AirPods Max (USB-C)"
    )

    /** Model numbers printed on the AirPods and sent in the device information packet. */
    val MODEL_NUMBERS = mapOf(
        "A2698" to "AirPods Pro 2 (Lightning)", "A2699" to "AirPods Pro 2 (Lightning)", "A2700" to "AirPods Pro 2 case (Lightning)",
        "A2931" to "AirPods Pro 2 (Lightning)", "A2968" to "AirPods Pro 2 case (MagSafe USB-C)",
        "A3047" to "AirPods Pro 2 (USB-C)", "A3048" to "AirPods Pro 2 (USB-C)", "A3049" to "AirPods Pro 2 (USB-C)",
        "A2083" to "AirPods Pro", "A2084" to "AirPods Pro", "A2190" to "AirPods Pro case"
    )

    val COLORS = mapOf(0 to "White", 1 to "Black", 2 to "Red", 3 to "Blue", 4 to "Pink", 5 to "Gray", 6 to "Silver",
        7 to "Gold", 8 to "Rose Gold", 9 to "Space Gray", 10 to "Dark Blue", 11 to "Light Blue", 12 to "Yellow")

    fun modelName(id: Int) = MODELS[id] ?: "AirPods"

    private fun u(p: ByteArray, i: Int) = p[i].toInt() and 0xFF

    private fun nibble(n: Int): Int? = when (n) { in 0..9 -> n * 10; in 10..14 -> 100; else -> null }

    /**
     * @param data manufacturer data for company 76 (Apple), starting with 0x07 0x19
     * @param encKey the AirPods' own encryption key (from the control channel); gives exact 1% battery
     */
    fun parse(address: String, rssi: Int, data: ByteArray, encKey: ByteArray? = null): ProxAd? {
        if (data.size < 11 || u(data, 0) != 0x07 || u(data, 1) != 0x19) return null
        val modelId = (u(data, 3) shl 8) or u(data, 4)
        val status = u(data, 5)
        val pods = u(data, 6)
        val flagsCase = u(data, 7)
        val lid = u(data, 8)
        val color = u(data, 9)

        val primaryLeft = (status shr 5) and 1 == 1
        val thisInCase = (status shr 6) and 1 == 1
        val x = primaryLeft xor thisInCase
        val leftEar = if (x) status and 0x08 != 0 else status and 0x02 != 0
        val rightEar = if (x) status and 0x02 != 0 else status and 0x08 != 0
        val flipped = !primaryLeft

        val flags = (flagsCase shr 4) and 0x0F
        var l = nibble(if (flipped) (pods shr 4) and 0x0F else pods and 0x0F)
        var r = nibble(if (flipped) pods and 0x0F else (pods shr 4) and 0x0F)
        var c = nibble(flagsCase and 0x0F)
        var lc = if (flipped) flags and 0x02 != 0 else flags and 0x01 != 0
        var rc = if (flipped) flags and 0x01 != 0 else flags and 0x02 != 0
        var cc = flags and 0x04 != 0
        var exact = false

        if (encKey != null && encKey.size == 16 && data.size >= 27) {
            val dec = decrypt(data.copyOfRange(data.size - 16, data.size), encKey)
            if (dec != null) {
                fun cell(b: Int): Pair<Int?, Boolean> = (b and 0x7F).let { lv -> (if (lv in 0..100) lv else null) to (b and 0x80 != 0) }
                val (dl, dlc) = cell(dec[if (flipped) 2 else 1].toInt() and 0xFF)
                val (dr, drc) = cell(dec[if (flipped) 1 else 2].toInt() and 0xFF)
                val cb = dec[3].toInt() and 0xFF
                val (dc, dcc) = cell(cb)
                // Only trust the decrypted values if they agree roughly with the open (10% step) values.
                val sane = (dl == null || l == null || kotlin.math.abs(dl - l) <= 15) && (dr == null || r == null || kotlin.math.abs(dr - r) <= 15)
                if (sane) {
                    if (dl != null) { l = dl; lc = dlc }
                    if (dr != null) { r = dr; rc = drc }
                    if (cb != 0xFF && dc != null) { c = dc; cc = dcc }
                    exact = true
                }
            }
        }
        return ProxAd(
            address = address, rssi = rssi, modelId = modelId,
            left = l, right = r, case = c,
            leftCharging = lc, rightCharging = rc, caseCharging = cc,
            leftInEar = leftEar, rightInEar = rightEar,
            lidOpen = (lid shr 3) and 1 == 0,
            bothInCase = status and 0x04 != 0,
            color = color, exact = exact
        )
    }

    private fun decrypt(block: ByteArray, key: ByteArray): ByteArray? = runCatching {
        val c = Cipher.getInstance("AES/ECB/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
        c.doFinal(block)
    }.getOrNull()

    /** Checks that a random Bluetooth address belongs to the AirPods whose identity key (IRK) we hold. */
    fun addressMatches(address: String, irk: ByteArray): Boolean {
        if (irk.size != 16) return false
        val parts = address.split(":")
        if (parts.size != 6) return false
        val a = parts.map { it.toInt(16).toByte() }.reversed().toByteArray() // least significant byte first
        val hash = a.copyOfRange(0, 3)
        val prand = a.copyOfRange(3, 6)
        val r = ByteArray(16); prand.copyInto(r, 0)
        val e = aes(irk, r)
        return e.copyOfRange(0, 3).contentEquals(hash)
    }

    /** Bluetooth's e() function. Keys and data are little-endian here, AES wants big-endian. */
    fun aes(keyLe: ByteArray, dataLe: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/ECB/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyLe.reversedArray(), "AES"))
        return c.doFinal(dataLe.reversedArray()).reversedArray()
    }
}
