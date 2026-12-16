package bd.shad.cloud

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Settings. Kept in the app's private storage, so they stay through every update. */
object Prefs {
    private lateinit var p: SharedPreferences
    fun init(ctx: Context) { p = ctx.getSharedPreferences("cloud", Context.MODE_PRIVATE) }

    private fun s(k: String, d: String = "") = p.getString(k, d) ?: d
    private fun put(k: String, v: String) = p.edit().putString(k, v).apply()

    var tgApiId: String get() = s("tgApiId", BuildConfig.TG_API_ID); set(v) = put("tgApiId", v)
    var tgApiHash: String get() = s("tgApiHash", BuildConfig.TG_API_HASH); set(v) = put("tgApiHash", v)
    var tgChatId: Long get() = p.getLong("tgChatId", 0); set(v) = p.edit().putLong("tgChatId", v).apply()
    var tgIndexMsg: Long get() = p.getLong("tgIndexMsg", 0); set(v) = p.edit().putLong("tgIndexMsg", v).apply()
    var gClientId: String get() = s("gClientId", BuildConfig.G_CLIENT_ID); set(v) = put("gClientId", v)
    var gClientSecret: String get() = s("gClientSecret", BuildConfig.G_CLIENT_SECRET); set(v) = put("gClientSecret", v)
    var pieceMiB: Int get() = p.getInt("pieceMiB", 512); set(v) = p.edit().putInt("pieceMiB", v).apply()
    var wifiOnly: Boolean get() = p.getBoolean("wifiOnly", false); set(v) = p.edit().putBoolean("wifiOnly", v).apply()
    var driveEncrypt: Boolean get() = p.getBoolean("driveEncrypt", true); set(v) = p.edit().putBoolean("driveEncrypt", v).apply()
    var bio: Boolean get() = p.getBoolean("bio", false); set(v) = p.edit().putBoolean("bio", v).apply()
    var autoLockMin: Int get() = p.getInt("autoLockMin", 1); set(v) = p.edit().putInt("autoLockMin", v).apply()
    var theme: Int get() = p.getInt("theme", 0); set(v) = p.edit().putInt("theme", v).apply()
    var demo: Boolean get() = p.getBoolean("demo", false); set(v) = p.edit().putBoolean("demo", v).apply()
    var grid: Boolean get() = p.getBoolean("grid", false); set(v) = p.edit().putBoolean("grid", v).apply()
    var sort: Int get() = p.getInt("sort", 0); set(v) = p.edit().putInt("sort", v).apply()
    var backupTarget: String get() = s("backupTarget", "tg"); set(v) = put("backupTarget", v)
    var backupOn: Boolean get() = p.getBoolean("backupOn", false); set(v) = p.edit().putBoolean("backupOn", v).apply()
    var noteSeen: Boolean get() = p.getBoolean("noteSeen", false); set(v) = p.edit().putBoolean("noteSeen", v).apply()

    /** Folders picked for auto backup (content tree uris). */
    var backupFolders: List<String>
        get() = runCatching { JSONArray(s("backupFolders", "[]")).let { a -> List(a.length()) { a.getString(it) } } }.getOrDefault(emptyList())
        set(v) = put("backupFolders", JSONArray(v).toString())
}

/**
 * Small secrets on this phone (the unlocked vault key for background work, Google sign-ins, the transfer list),
 * encrypted with a key that never leaves the phone's secure hardware.
 */
object Secure {
    private const val ALIAS = "syed_cloud_device"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return g.generateKey()
    }

    fun seal(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        return c.iv + c.doFinal(plain)
    }

    fun open(blob: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob, 0, 12))
        return c.doFinal(blob, 12, blob.size - 12)
    }

    fun write(f: File, text: String) {
        val tmp = File(f.parentFile, f.name + ".new")
        tmp.writeBytes(seal(text.toByteArray()))
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    fun read(f: File): String? = if (!f.exists()) null else runCatching { String(open(f.readBytes())) }.getOrNull()
}

/** Writes a file safely: a crash in the middle never leaves a half-written file. */
fun File.writeAtomic(b: ByteArray) {
    parentFile?.mkdirs()
    val tmp = File(parentFile, "$name.new")
    tmp.writeBytes(b)
    if (!tmp.renameTo(this)) { delete(); tmp.renameTo(this) }
}
