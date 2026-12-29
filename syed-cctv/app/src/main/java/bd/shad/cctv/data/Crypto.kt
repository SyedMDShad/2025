package bd.shad.cctv

import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The link code is the only secret. Both phones turn it into the same AES-256 key and the same private
 * mailbox name. Every message is sealed with AES-GCM, so the message server only ever sees noise,
 * and only a phone that has the code can talk to the sharing phone.
 */
object Crypto {
    private const val ABC = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // 32 letters, no 0/O/1/I mix-ups
    private val rnd = SecureRandom()

    fun newCode(): String {
        val b = ByteArray(15).also { rnd.nextBytes(it) } // 120 bits
        val sb = StringBuilder()
        var acc = 0; var bits = 0
        for (x in b) {
            acc = (acc shl 8) or (x.toInt() and 0xFF); bits += 8
            while (bits >= 5) { bits -= 5; sb.append(ABC[(acc shr bits) and 31]) }
        }
        return sb.chunked(4).joinToString("-")
    }

    fun normalize(code: String): String = code.uppercase().filter { it in ABC }

    fun valid(code: String) = normalize(code).length == 24

    private val GROUPS = Regex("(?<![A-Z0-9])[$ABC]{4}(?:[\\s\\-–—]+[$ABC]{4}){5}(?![A-Z0-9])")
    private val PLAIN = Regex("(?<![A-Z0-9])[$ABC]{24}(?![A-Z0-9])")
    /** Takes a link code out of any text, like a whole message. Null when there is none. */
    fun find(text: String): String? {
        val t = text.uppercase()
        val m = Regex("(?<![A-Z0-9])[$ABC]{4}(?:[-–—][$ABC]{4}){5}(?![A-Z0-9])").find(t) ?: PLAIN.find(t) ?: GROUPS.find(t)
        return (m?.value ?: text.takeIf { valid(it) && t.none { c -> c.isLetterOrDigit() && c !in ABC } })?.let { normalize(it).chunked(4).joinToString("-") }
    }

    /** What is wrong with a typed code, in words. Null when it can be used, or when nothing is typed yet. */
    fun wrong(text: String): String? {
        if (text.isBlank() || valid(text) || find(text) != null) return null
        val odd = text.uppercase().filter { it.isLetterOrDigit() && it !in ABC }
        val n = text.count { it.isLetterOrDigit() }
        return (if (n == 24) "" else if (n < 24) "$n of 24 letters so far. " else "$n letters, but a code has 24. ") + if (odd.isEmpty()) "" else "A code never has ${odd.toSet().joinToString()} in it."
    }

    class Keys(code: String) {
        private val secret = normalize(code).toByteArray()
        val key: ByteArray = hmac(secret, "syed-cctv key v1")
        val topic: String = "scctv_" + hmac(secret, "syed-cctv topic v1").take(14).joinToString("") { "%02x".format(it) }
    }

    private fun hmac(k: ByteArray, s: String): ByteArray {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(k, "HmacSHA256"))
        return m.doFinal(s.toByteArray())
    }

    fun seal(k: Keys, o: JSONObject): String {
        val plain = deflate(o.put("ts", System.currentTimeMillis()).toString().toByteArray())
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(k.key, "AES"), GCMParameterSpec(128, iv))
        c.updateAAD(k.topic.toByteArray())
        return Base64.encodeToString(iv + c.doFinal(plain), Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }

    /** Opens a message. Returns null for anything not sealed with this code, or older than [maxAgeMs]. */
    fun open(k: Keys, text: String, maxAgeMs: Long = 120_000): JSONObject? = runCatching {
        val b = Base64.decode(text.trim(), Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(k.key, "AES"), GCMParameterSpec(128, b, 0, 12))
        c.updateAAD(k.topic.toByteArray())
        val o = JSONObject(String(inflate(c.doFinal(b, 12, b.size - 12)), Charsets.UTF_8))
        val age = System.currentTimeMillis() - o.optLong("ts")
        if (age > maxAgeMs || age < -maxAgeMs) null else o
    }.getOrNull()

    private fun deflate(b: ByteArray): ByteArray {
        val d = Deflater(Deflater.BEST_COMPRESSION); d.setInput(b); d.finish()
        val out = ByteArrayOutputStream(); val buf = ByteArray(4096)
        while (!d.finished()) { val n = d.deflate(buf); out.write(buf, 0, n) }
        d.end(); return out.toByteArray()
    }

    private fun inflate(b: ByteArray): ByteArray {
        val i = Inflater(); i.setInput(b)
        val out = ByteArrayOutputStream(); val buf = ByteArray(8192)
        while (!i.finished()) {
            val n = i.inflate(buf)
            if (n == 0 && (i.needsInput() || i.needsDictionary())) break
            out.write(buf, 0, n)
            if (out.size() > 1 shl 20) break
        }
        i.end(); return out.toByteArray()
    }
}
