package com.shad.photosearch

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import android.view.WindowManager
import com.shad.syed.core.*
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Private pages may be photographed by their owner (his choice, 2.7), but the list of recent apps still shows nothing of them. Android 12 cannot tell the two apart, so there they stay shut. */
fun Activity.veil(on: Boolean) { if (android.os.Build.VERSION.SDK_INT >= 33) try { setRecentsScreenshotEnabled(!on) } catch (e: RuntimeException) { android.util.Log.w("Gallery", "recents", e) } else if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }

/** One PIN for the whole app and for everything private. The PIN itself is never saved, only a slow one-way sum of it. */
object Lock {
    private val sp get() = Api.sp
    val has get() = sp.contains("pin_sum")
    var app get() = has && sp.getBoolean("lock_app", false); set(v) = sp.edit().putBoolean("lock_app", v).apply()
    var finger get() = sp.getBoolean("lock_finger", true); set(v) = sp.edit().putBoolean("lock_finger", v).apply()
    /** seconds away before it locks again */
    var grace get() = sp.getInt("lock_grace", 0); set(v) = sp.edit().putInt("lock_grace", v).apply()
    private fun sum(pin: String, salt: ByteArray) = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)).encoded
    fun set(pin: String) { val s = ByteArray(16).also { SecureRandom().nextBytes(it) }; sp.edit().putString("pin_salt", Base64.encodeToString(s, Base64.NO_WRAP)).putString("pin_sum", Base64.encodeToString(sum(pin, s), Base64.NO_WRAP)).putInt("pin_len", pin.length).putInt("pin_bad", 0).commit() }
    fun check(pin: String): Boolean { val ok = try { MessageDigest.isEqual(sum(pin, Base64.decode(sp.getString("pin_salt", ""), Base64.NO_WRAP)), Base64.decode(sp.getString("pin_sum", ""), Base64.NO_WRAP)) } catch (_: Exception) { false }
        sp.edit().putInt("pin_bad", if (ok) 0 else sp.getInt("pin_bad", 0) + 1).putLong("pin_at", System.currentTimeMillis()).commit(); return ok }
    val length get() = sp.getInt("pin_len", 4)
    /** seconds to wait after many wrong tries */
    fun wait(): Int { val n = sp.getInt("pin_bad", 0); if (n < 5) return 0; val need = if (n < 8) 30 else 300; val gone = ((System.currentTimeMillis() - sp.getLong("pin_at", 0)) / 1000).toInt(); return if (gone < 0) need else maxOf(0, need - gone) }

    // ── when it is open ──
    @Volatile private var openApp = false; @Volatile var openPrivate = false
    /** opened with the PIN itself, not with a finger */
    @Volatile private var byPin = false
    private var shown = 0; private var leftAt = 0L
    fun opened(all: Boolean, pin: Boolean = false) { openApp = true; if (all) openPrivate = true; byPin = pin }
    fun shut() { openPrivate = false; byPin = false }
    fun watch(a: Application) = a.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(x: Activity) { if (shown++ == 0) { App.visible = true; App.long = x is MainActivity && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > MainActivity.SHORT; PageClock.wake(); if (leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > maxOf(1200L, grace * 1000L)) { openApp = false; shut() } } }
        override fun onActivityStopped(x: Activity) { if (--shown <= 0) { shown = 0; App.visible = false; leftAt = SystemClock.elapsedRealtime(); if (!x.isChangingConfigurations) mainHandler.postDelayed({ if (!App.visible) Face.change(x.applicationContext) }, 2500) } }
        override fun onActivityResumed(x: Activity) { if (app && !openApp && x !is LockActivity) x.startActivity(Intent(x, LockActivity::class.java).putExtra("mode", "app").addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
        override fun onActivityCreated(x: Activity, b: Bundle?) { if (app && x !is LockActivity) x.veil(true) }
        override fun onActivityPaused(x: Activity) {}; override fun onActivitySaveInstanceState(x: Activity, b: Bundle) {}; override fun onActivityDestroyed(x: Activity) {} })
    /** Runs [then] once the owner has shown that it is them. Without a PIN yet, they make one first. [pin]: a finger is not enough */
    fun guard(a: Host, pin: Boolean = false, then: () -> Unit) { if (has && openPrivate && (!pin || byPin)) { then(); return }
        a.ask(Intent(a, LockActivity::class.java).putExtra("mode", if (has) "check" else "new").putExtra("pin", pin)) { r -> if (r.resultCode == Activity.RESULT_OK) { openPrivate = true; then() } } }
    fun change(a: Host, then: () -> Unit) = a.ask(Intent(a, LockActivity::class.java).putExtra("mode", if (has) "change" else "new")) { r -> if (r.resultCode == Activity.RESULT_OK) then() }
    fun canFinger(c: Context) = c.getSystemService(BiometricManager::class.java).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
    fun canPhone(c: Context) = c.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure
}
