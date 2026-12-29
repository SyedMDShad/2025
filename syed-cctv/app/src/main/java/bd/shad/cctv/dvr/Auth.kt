package bd.shad.cctv

import java.security.MessageDigest
import java.security.SecureRandom

/** Login details for one recorder, with the Digest challenge kept so later requests need one trip. */
class Auth(val user: String, val pass: String) {
    private var ch: Map<String, String>? = null
    private var basic = false
    private var nc = 0
    @Volatile var learnedAt = 0L
    private val rnd = SecureRandom()

    @Synchronized fun hasChallenge() = ch != null || basic

    @Synchronized fun learn(headers: List<String>?): Boolean {
        if (headers.isNullOrEmpty()) return false
        val d = headers.firstOrNull { it.trim().startsWith("Digest", true) }
        if (d != null) { ch = parse(d.trim().substring(6)); basic = false; nc = 0; learnedAt = System.currentTimeMillis(); return true }
        if (headers.any { it.trim().startsWith("Basic", true) }) { basic = true; ch = null; return true }
        return false
    }

    @Synchronized fun header(method: String, uri: String): String? {
        if (basic) return "Basic " + android.util.Base64.encodeToString("$user:$pass".toByteArray(), android.util.Base64.NO_WRAP)
        val c = ch ?: return null
        val realm = c["realm"] ?: ""
        val nonce = c["nonce"] ?: ""
        val qop = c["qop"]?.split(',')?.map { it.trim() }?.firstOrNull { it == "auth" }
        val ha1 = md5("$user:$realm:$pass")
        val ha2 = md5("$method:$uri")
        nc++
        val ncs = "%08x".format(nc)
        val cnonce = ByteArray(8).also { rnd.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val resp = if (qop != null) md5("$ha1:$nonce:$ncs:$cnonce:$qop:$ha2") else md5("$ha1:$nonce:$ha2")
        val sb = StringBuilder("Digest username=\"$user\", realm=\"$realm\", nonce=\"$nonce\", uri=\"$uri\", algorithm=MD5, response=\"$resp\"")
        c["opaque"]?.let { sb.append(", opaque=\"$it\"") }
        if (qop != null) sb.append(", qop=$qop, nc=$ncs, cnonce=\"$cnonce\"")
        return sb.toString()
    }

    private fun parse(s: String): Map<String, String> {
        val m = HashMap<String, String>()
        Regex("""(\w+)\s*=\s*(?:"([^"]*)"|([^,\s]+))""").findAll(s).forEach {
            m[it.groupValues[1].lowercase()] = it.groupValues[2].ifEmpty { it.groupValues[3] }
        }
        return m
    }

    companion object {
        fun md5(s: String): String = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
