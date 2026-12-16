package bd.shad.browser

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Saved passwords are encrypted with a key that lives in the phone's secure hardware (Android Keystore).
 * The key never leaves the phone, so a copy of the database is useless anywhere else.
 * Seeing or filling a password needs your fingerprint (or the phone's PIN). One unlock lasts 5 minutes.
 */
object Vault {
    private const val ALIAS = "syed_browser_logins"
    private const val UNLOCK_MS = 5 * 60 * 1000L
    private var unlockedUntil = 0L

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return g.generateKey()
    }

    fun encrypt(text: String): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        return c.iv + c.doFinal(text.toByteArray(Charsets.UTF_8))
    }

    /** Null when the password can't be read (for example it came from another phone's backup). */
    fun decrypt(data: ByteArray): String? = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        String(c.doFinal(data, 12, data.size - 12), Charsets.UTF_8)
    } catch (e: Exception) { null }

    fun unlocked() = System.currentTimeMillis() < unlockedUntil
    fun lock() { unlockedUntil = 0L }

    /** False when the phone has no screen lock, so there is nothing to protect the passwords with. */
    fun phoneLocked(a: FragmentActivity): Boolean =
        BiometricManager.from(a).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

    fun unlock(a: FragmentActivity, why: String, onOk: () -> Unit) {
        if (unlocked()) { onOk(); return }
        if (!phoneLocked(a)) { unlockedUntil = System.currentTimeMillis() + UNLOCK_MS; onOk(); return }
        val prompt = BiometricPrompt(a, ContextCompat.getMainExecutor(a), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                unlockedUntil = System.currentTimeMillis() + UNLOCK_MS
                onOk()
            }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock saved logins")
                .setSubtitle(why)
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build()
        )
    }
}
