package bd.shad.cloud

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/**
 * The lock code. A random master key encrypts the file lists; the lock code (through Argon2) locks the master key.
 * Each file has its own random key, kept inside the encrypted file list.
 */
object Vault {
    private lateinit var dir: File
    private val headerFile get() = File(dir, "vault.json")
    private val deviceFile get() = File(dir, "vault.dev")

    var header: VaultHeader? = null
        private set
    @Volatile var master: ByteArray? = null
        private set
    /** The screen is unlocked (separate from the key being available for background work). */
    var unlocked by mutableStateOf(false)
    var exists by mutableStateOf(false)
        private set

    fun init(ctx: Context) {
        dir = ctx.filesDir
        header = runCatching { VaultHeader.parse(headerFile.readText()) }.getOrNull()
        exists = header != null
        // The key, wrapped by this phone's secure hardware, lets background uploads run while the screen is locked.
        master = Secure.read(deviceFile)?.let { runCatching { Crypto.unb64(it) }.getOrNull() }
    }

    val ready get() = master != null

    fun create(code: String, light: Boolean = false) {
        val (h, m) = VaultHeader.create(code, light)
        save(h, m)
        unlocked = true
    }

    /** True when the code is right. */
    fun check(code: String): Boolean {
        val h = header ?: return false
        return try {
            val m = h.unlock(code)
            if (master == null || !master!!.contentEquals(m)) save(h, m)
            true
        } catch (e: BadKeyException) { false }
    }

    fun changeCode(old: String, new: String): Boolean {
        val h = header ?: return false
        val m = try { h.unlock(old) } catch (e: BadKeyException) { return false }
        save(h.rewrap(m, new), m)
        return true
    }

    private fun save(h: VaultHeader, m: ByteArray) {
        headerFile.writeAtomic(h.toString().toByteArray())
        Secure.write(deviceFile, Crypto.b64(m))
        header = h; master = m; exists = true
    }

    fun key(): ByteArray = master ?: throw IllegalStateException("SYED Cloud is locked")
}
