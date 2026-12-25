package bd.shad.cloud

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Thrown when the lock code is wrong or the data was changed or damaged. */
class BadKeyException(msg: String = "Wrong lock code or damaged data") : Exception(msg)

object Crypto {
    val rnd = SecureRandom()
    const val TAG = 16
    const val NONCE = 12

    fun random(n: Int): ByteArray = ByteArray(n).also { rnd.nextBytes(it) }
    fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
    fun unb64(s: String): ByteArray = Base64.getDecoder().decode(s)

    /** Argon2id: turns the lock code into a 256-bit key. Slow on purpose so guessing codes is very slow. */
    fun argon2(code: String, salt: ByteArray, memKiB: Int, iters: Int, par: Int): ByteArray {
        val p = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withSalt(salt).withMemoryAsKB(memKiB).withIterations(iters).withParallelism(par).build()
        val g = Argon2BytesGenerator(); g.init(p)
        val out = ByteArray(32)
        g.generateBytes(code.toByteArray(Charsets.UTF_8), out)
        return out
    }

    private fun cipher(mode: Int, key: ByteArray, nonce: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG * 8, nonce)) }

    /** AES-256-GCM with a fresh random nonce. Output = nonce + ciphertext + tag. */
    fun seal(key: ByteArray, plain: ByteArray, aad: String): ByteArray {
        val n = random(NONCE)
        val c = cipher(Cipher.ENCRYPT_MODE, key, n); c.updateAAD(aad.toByteArray())
        return n + c.doFinal(plain)
    }

    fun open(key: ByteArray, blob: ByteArray, aad: String): ByteArray {
        if (blob.size < NONCE + TAG) throw BadKeyException("Data too short")
        val c = cipher(Cipher.DECRYPT_MODE, key, blob.copyOfRange(0, NONCE)); c.updateAAD(aad.toByteArray())
        try { return c.doFinal(blob, NONCE, blob.size - NONCE) } catch (e: AEADBadTagException) { throw BadKeyException() }
    }

    fun segCipher(mode: Int, key: ByteArray, prefix: ByteArray, index: Long, last: Boolean): Cipher {
        val n = ByteBuffer.allocate(NONCE).put(prefix, 0, 7).putInt(index.toInt()).put(if (last) 1 else 0).array()
        return cipher(mode, key, n).also { it.updateAAD("syc-seg".toByteArray()) }
    }
}

/** Lock-code settings, saved next to every vault so it can be opened again on a new phone. */
data class Kdf(val salt: ByteArray, val memKiB: Int = 65536, val iters: Int = 3, val par: Int = 1) {
    fun derive(code: String) = Crypto.argon2(code, salt, memKiB, iters, par)
    fun json() = JSONObject().put("salt", Crypto.b64(salt)).put("m", memKiB).put("t", iters).put("p", par)
    companion object {
        fun from(o: JSONObject) = Kdf(Crypto.unb64(o.getString("salt")), o.getInt("m"), o.getInt("t"), o.getInt("p"))
    }
}

/**
 * The vault header. One random master key (made once) encrypts everything; the lock code only unlocks that master key.
 * Changing the lock code just re-wraps the master key, so no file has to be uploaded again.
 */
data class VaultHeader(val id: String, val kdf: Kdf, val wrapped: ByteArray, val created: Long) {
    fun unlock(code: String): ByteArray = Crypto.open(kdf.derive(code), wrapped, "syc-master:$id")

    fun rewrap(master: ByteArray, newCode: String, light: Boolean = false): VaultHeader {
        val k = if (light) Kdf(Crypto.random(16), 1024, 1, 1) else Kdf(Crypto.random(16))
        return copy(kdf = k, wrapped = Crypto.seal(k.derive(newCode), master, "syc-master:$id"))
    }

    fun json(): JSONObject = JSONObject().put("v", 1).put("id", id).put("kdf", kdf.json())
        .put("key", Crypto.b64(wrapped)).put("created", created)

    override fun toString() = json().toString()

    companion object {
        /** light = small Argon2 settings, only for fast unit tests. */
        fun create(code: String, light: Boolean = false): Pair<VaultHeader, ByteArray> {
            val master = Crypto.random(32)
            val id = Crypto.b64(Crypto.random(9)).replace('/', '_').replace('+', '-')
            val h = VaultHeader(id, Kdf(ByteArray(0)), ByteArray(0), System.currentTimeMillis()).rewrap(master, code, light)
            return h to master
        }
        fun from(o: JSONObject) = VaultHeader(o.getString("id"), Kdf.from(o.getJSONObject("kdf")),
            Crypto.unb64(o.getString("key")), o.optLong("created"))
        fun parse(s: String) = from(JSONObject(s))
    }
}

/**
 * File encryption in segments (like Google Tink's streaming AEAD): each 1 MiB piece is sealed on its own with
 * AES-256-GCM, its number and a "last piece" flag go into the nonce, so pieces can't be swapped, dropped or cut off.
 * Every file has its own random key.
 */
object Seg {
    const val SIZE = 1 shl 20

    fun count(total: Long, seg: Int = SIZE): Long = if (total <= 0) 1 else (total + seg - 1) / seg
    fun plainLen(total: Long, index: Long, seg: Int = SIZE): Int =
        if (total <= 0) 0 else minOf(seg.toLong(), total - index * seg).toInt()
    fun encLen(total: Long, index: Long, seg: Int = SIZE): Int = plainLen(total, index, seg) + Crypto.TAG
    fun encSize(total: Long, seg: Int = SIZE): Long = (if (total <= 0) 0 else total) + count(total, seg) * Crypto.TAG

    fun encrypt(key: ByteArray, prefix: ByteArray, total: Long, index: Long, plain: ByteArray, len: Int, seg: Int = SIZE): ByteArray {
        val last = index == count(total, seg) - 1
        return Crypto.segCipher(Cipher.ENCRYPT_MODE, key, prefix, index, last).doFinal(plain, 0, len)
    }

    fun decrypt(key: ByteArray, prefix: ByteArray, total: Long, index: Long, enc: ByteArray, len: Int, seg: Int = SIZE): ByteArray {
        val last = index == count(total, seg) - 1
        try {
            return Crypto.segCipher(Cipher.DECRYPT_MODE, key, prefix, index, last).doFinal(enc, 0, len)
        } catch (e: AEADBadTagException) { throw BadKeyException("A piece of this file is damaged (piece ${index + 1})") }
    }
}

/** Reads exactly n bytes (or less only at the end of the stream). */
fun InputStream.readFully(buf: ByteArray, n: Int): Int {
    var got = 0
    while (got < n) { val r = read(buf, got, n - got); if (r < 0) break; got += r }
    return got
}

/** Skips exactly n bytes, also on streams that skip less than asked. */
fun InputStream.skipFully(n: Long) {
    var left = n
    val tmp = ByteArray(64 * 1024)
    while (left > 0) {
        val s = skip(left)
        if (s > 0) { left -= s; continue }
        val r = read(tmp, 0, minOf(tmp.size.toLong(), left).toInt())
        if (r < 0) throw java.io.EOFException("File is shorter than expected")
        left -= r
    }
}

fun OutputStream.writeInt(v: Int) = write(ByteBuffer.allocate(4).putInt(v).array())
