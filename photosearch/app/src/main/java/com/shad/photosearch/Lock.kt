package com.shad.photosearch

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** The apps that became parts of Gallery, and how their data comes over. Drop kept nothing but its name; Wallpaper's folder has to be chosen here once. */
val OLD_APPS = listOf(
    bd.shad.movein.Old("cloud", "bd.shad.cloud", "cloud-build-", "Cloud", extra = { c, m -> bd.shad.cloud.CloudPart.bring(c, m) }),
    bd.shad.movein.Old("voice", "bd.shad.voice", "voice-build-", "Voice", extra = { c, m -> bd.shad.voice.bringKeys(c, m["keys"]) }),
    bd.shad.movein.Old("drop", "bd.shad.drop", "drop-build-", "Drop", link = { true }),
    bd.shad.movein.Old("wallpaper", "bd.shad.wallpaper", "wallpaper-build-", "Wallpaper", link = { true }))
class App : Application() {
    companion object { @Volatile var visible = false }
    override fun onCreate() { super.onCreate(); bd.shad.movein.MoveIn.list = OLD_APPS; AppTheme.cur = AppTheme.T("gallery", "gallery", false, 0xFFFBF7EE.toInt(), 0x2F7D46, 0x1D5FC4, 0xC2491D, 0xFF2F7D46.toInt(), 0xFF1D5FC4.toInt()); AppTheme.roomy = true; Api.init(this); Recent.init(this); Opt.move(); Notes.init(this); restyle(this); bd.shad.skin.Skin.ask = ::skinOf; Lock.watch(this); ThumbLoader.plug(this); startClass = HomeActivity::class.java
        try { Walls.schedule(this); Power.plan(this, false); Lan.app = this } catch (_: Exception) { } }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); restyle(this) }
}
/** the chosen colours, also for the older tool pages */
fun restyle(c: Context) { Soft.begin(c); Looks.apply(c); com.shad.photosearch.Ui.look(Ui.dark, Ui.bg1, Ui.text, Ui.muted, AppTheme.look?.solid ?: Ui.bg1, Ui.stroke, Ui.accent, Ui.accent2, Ui.fill1, Ui.fill2, Ui.onFill, Ui.bad) }

/** the look of Gallery for Cloud and Text to voice; without the box style they keep their own colours, as before 1.9 */
fun skinOf(c: Context): bd.shad.skin.Skin? { if (!Boxy.on) return null; restyle(c); val l = AppTheme.look ?: return null; val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); val d = c.resources.displayMetrics.density
    // the styles without soft surfaces: a plain card with its edge
    fun flat(cv: android.graphics.Canvas, b: android.graphics.RectF, r: Float, col: Int, edge: Boolean) { val q = minOf(r, l.radius * d, b.height() / 2); p.style = android.graphics.Paint.Style.FILL; p.color = col; cv.drawRoundRect(b, q, q, p); if (edge && l.sw > 0) { p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = l.sw * d; p.color = l.stroke; val h = p.strokeWidth / 2; cv.drawRoundRect(b.left + h, b.top + h, b.right - h, b.bottom - h, q, q, p) } }
    return bd.shad.skin.Skin(l.dark, l.bg1, l.bg2, l.solid, l.text, l.muted, l.accent, l.fill1, l.onFill, l.track, l.stroke, l.c1, l.c2, l.c3, l.c4, l.good, l.bad, if (l.soft) c.applicationContext.assets else null,
        { cv, b, r, deep, fill -> if (l.soft) Soft.up(cv, b, r, deep, l, fill) else flat(cv, b, r, if (fill != 0) fill else l.card1, fill == 0) },
        { cv, b, r, deep -> if (l.soft) Soft.well(cv, b, r, deep, l) else flat(cv, b, r, l.track, false) }) }

/** The small clocks of the pages: they rest while no page of Gallery is seen. The capture helper keeps the app awake for Android, so nothing would stop them otherwise. */
object PageClock {
    private val parked = LinkedHashSet<Runnable>()
    fun next(r: Runnable, ms: Long) { if (App.visible) mainHandler.postDelayed(r, ms) else parked += r }
    fun stop(r: Runnable) { mainHandler.removeCallbacks(r); parked -= r }
    fun wake() { val l = parked.toList(); parked.clear(); for (r in l) { mainHandler.removeCallbacks(r); mainHandler.post(r) } }
}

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
    private var shown = 0; private var leftAt = 0L
    fun opened(all: Boolean) { openApp = true; if (all) openPrivate = true }
    fun shut() { openPrivate = false }
    fun watch(a: Application) = a.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(x: Activity) { if (shown++ == 0) { App.visible = true; PageClock.wake(); if (leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > maxOf(1200L, grace * 1000L)) { openApp = false; openPrivate = false } } }
        override fun onActivityStopped(x: Activity) { if (--shown <= 0) { shown = 0; App.visible = false; leftAt = SystemClock.elapsedRealtime(); if (!x.isChangingConfigurations) mainHandler.postDelayed({ if (!App.visible) Face.change(x.applicationContext) }, 2500) } }
        override fun onActivityResumed(x: Activity) { if (app && !openApp && x !is LockActivity) x.startActivity(Intent(x, LockActivity::class.java).putExtra("mode", "app").addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
        override fun onActivityCreated(x: Activity, b: Bundle?) { if (app) x.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        override fun onActivityPaused(x: Activity) {}; override fun onActivitySaveInstanceState(x: Activity, b: Bundle) {}; override fun onActivityDestroyed(x: Activity) {} })
    /** Runs [then] once the owner has shown that it is them. Without a PIN yet, they make one first. */
    fun guard(a: Host, then: () -> Unit) { if (has && openPrivate) { then(); return }
        a.ask(Intent(a, LockActivity::class.java).putExtra("mode", if (has) "check" else "new")) { r -> if (r.resultCode == Activity.RESULT_OK) { openPrivate = true; then() } } }
    fun change(a: Host, then: () -> Unit) = a.ask(Intent(a, LockActivity::class.java).putExtra("mode", if (has) "change" else "new")) { r -> if (r.resultCode == Activity.RESULT_OK) then() }
    fun canFinger(c: Context) = c.getSystemService(BiometricManager::class.java).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
    fun canPhone(c: Context) = c.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure
}

/** The PIN page. Modes: app (opens the app), check, change (old one first), new. */
class LockActivity : AppCompatActivity() {
    private val mode by lazy { intent.getStringExtra("mode") ?: "check" }
    private var step = 0   // 0 = the PIN there is, 1 = a new one, 2 = the new one again
    private var typed = ""; private var first = ""; private lateinit var say: android.widget.TextView; private lateinit var dots: LinearLayout; private lateinit var go: View; private lateinit var forgot: View; private var busy = false
    override fun onCreate(b: Bundle?) { super.onCreate(null); Ui.init(this); window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        WindowCompat.setDecorFitsSystemWindows(window, false); WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = !Ui.dark; isAppearanceLightNavigationBars = !Ui.dark }
        val box = vbox(this).apply { gravity = Gravity.CENTER_HORIZONTAL or Gravity.CENTER_VERTICAL; background = Ui.background() }
        ViewCompat.setOnApplyWindowInsetsListener(box) { v, i -> val s = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsetsCompat.CONSUMED }
        box.addView(iconTile(this, "lock", Ui.accent, 64).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 })
        box.addView(Ui.label(this, "Gallery", 22f, Ui.text, true).apply { typeface = Ui.head; gravity = Gravity.CENTER; setPadding(0, Ui.dp(this@LockActivity, 18), 0, Ui.dp(this@LockActivity, 8)) })
        say = Ui.label(this, "", 14.5f, Ui.muted).apply { gravity = Gravity.CENTER; minLines = 2; setPadding(Ui.dp(this@LockActivity, 30), 0, Ui.dp(this@LockActivity, 30), Ui.dp(this@LockActivity, 8)) }; box.addView(say, LinearLayout.LayoutParams(-1, -2))
        dots = hbox(this).apply { gravity = Gravity.CENTER; minimumHeight = Ui.dp(this@LockActivity, 34) }; box.addView(dots, LinearLayout.LayoutParams(-1, -2))
        val pad = vbox(this); for (r in listOf("123", "456", "789", "f0x")) pad.addView(hbox(this).apply { gravity = Gravity.CENTER; for (k in r) addView(keyView(k)) }); box.addView(pad, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(this@LockActivity, 14) })
        go = Ui.button(this, "Continue") { finishTyping() }.apply { (layoutParams as LinearLayout.LayoutParams).apply { marginEnd = 0; topMargin = Ui.dp(this@LockActivity, 14) } }; box.addView(go)
        forgot = Ui.label(this, "Forgot the PIN?", 14f, Ui.accent, true).apply { setPadding(Ui.dp(this@LockActivity, 20), Ui.dp(this@LockActivity, 16), Ui.dp(this@LockActivity, 20), Ui.dp(this@LockActivity, 16)); setOnClickListener { reset() } }; box.addView(forgot, LinearLayout.LayoutParams(-2, -2))
        setContentView(box)
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) { override fun handleOnBackPressed() { if (mode == "app") moveTaskToBack(true) else { setResult(RESULT_CANCELED); finish() } } })
        step = if (mode == "new") 1 else 0
        // private pictures from before, but no PIN: the app was removed and came back, so the phone's own lock must say yes first
        if (mode == "new" && Safe.privateAlbums().values.any { it.isNotEmpty() } && Lock.canPhone(this)) { step = -1; box.post { phone("Your private pictures are still here") { step = 1; draw() } } }
        draw() }
    override fun onResume() { super.onResume(); if (step == 0 && mode != "change" && Lock.finger && Lock.canFinger(this) && !asked) { asked = true; finger() } }
    private var asked = false
    private fun keyView(k: Char): View { val s = Ui.dp(this, 74); val m = Ui.dp(this, 7); val box = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(s, s).apply { setMargins(m, m, m, m) } }
        if (k == 'f' && !(step0() && Lock.finger && Lock.canFinger(this))) return box
        box.background = if (k.isDigit()) Ui.glass(this, 99, Ui.card) else null; box.isFocusable = true; Ui.pressable(box)
        if (k.isDigit()) box.addView(Ui.label(this, k.toString(), 27f, Ui.text).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1)) else { box.contentDescription = if (k == 'f') "Fingerprint" else "Delete the last number"; box.addView(IconView(this, if (k == 'f') "privacy" else "back", Ui.text, 26), FrameLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26), Gravity.CENTER)) }
        box.setOnClickListener { it.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); when (k) { 'f' -> finger(); 'x' -> { typed = typed.dropLast(1); draw() }; else -> press(k) } }; return box }
    private fun step0() = mode != "new"
    private fun press(k: Char) { if (busy || step < 0 || typed.length >= 8) return; if (step == 0 && Lock.wait() > 0) { draw(); return }; typed += k; draw(); if (step == 0 && typed.length == Lock.length || step == 2 && typed.length == first.length) finishTyping() }
    private fun draw(msg: String? = null) { val w = if (step == 0) Lock.wait() else 0
        say.setTextColor(if (msg != null || w > 0) Ui.bad else Ui.muted)
        say.text = if (w > 0) "Too many wrong tries. Try again in $w seconds." else msg ?: when (step) { -1 -> "Confirm with the lock of your phone"; 0 -> "Enter your PIN"; 1 -> "Choose a PIN of 4 to 8 numbers"; else -> "Enter the same PIN again" }
        if (w > 0) { say.removeCallbacks(again); say.postDelayed(again, 1000) }
        dots.removeAllViews(); val n = if (step == 0) Lock.length else if (step == 2) first.length else maxOf(4, typed.length)
        for (i in 0 until n) dots.addView(View(this).apply { val s = Ui.dp(this@LockActivity, 14); layoutParams = LinearLayout.LayoutParams(s, s).apply { setMargins(s / 2, 0, s / 2, 0) }; background = Ui.roundBg(this@LockActivity, if (i < typed.length) Ui.accent else Ui.track, 99) })
        go.visibility = if (step == 1) View.VISIBLE else View.INVISIBLE; go.alpha = if (typed.length >= 4) 1f else 0.4f; forgot.visibility = if (step == 0) View.VISIBLE else View.INVISIBLE }
    private val again = Runnable { draw() }
    private fun finishTyping() { when (step) {
        0 -> { busy = true; val p = typed; bg { val ok = Lock.check(p); ui { busy = false; typed = ""; if (ok) { if (mode == "change") { step = 1; draw() } else yes() } else { dots.performHapticFeedback(android.view.HapticFeedbackConstants.REJECT); dots.animate().translationX(18f).setDuration(50).withEndAction { dots.animate().translationX(0f).setInterpolator(android.view.animation.OvershootInterpolator(6f)).setDuration(260).start() }.start(); draw("That is not the PIN") } } } }
        1 -> if (typed.length >= 4) { first = typed; typed = ""; step = 2; draw() }
        else -> if (typed == first) { busy = true; bg { Lock.set(first); ui { yes() } } } else { typed = ""; first = ""; step = 1; draw("The two were not the same. Choose again.") } } }
    private fun yes() { Lock.opened(mode != "app"); setResult(RESULT_OK); finish(); if (mode == "app") @Suppress("DEPRECATION") overridePendingTransition(0, android.R.anim.fade_out) }
    private fun finger() { if (step != 0) return
        try { BiometricPrompt.Builder(this).setTitle("Gallery").setSubtitle("Use your fingerprint or face").setNegativeButton("Use PIN", mainExecutor) { _, _ -> }.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK).build()
            .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) { if (mode == "change") { typed = ""; step = 1; draw() } else yes() } }) } catch (_: Exception) { } }
    private fun phone(why: String, then: () -> Unit) { try { BiometricPrompt.Builder(this).setTitle(why).setSubtitle("Confirm with the lock of your phone").setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL or BiometricManager.Authenticators.BIOMETRIC_WEAK).build()
        .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) { then() }; override fun onAuthenticationError(code: Int, s: CharSequence?) { if (step < 0) { setResult(RESULT_CANCELED); finish() } } }) } catch (_: Exception) { if (step < 0) { setResult(RESULT_CANCELED); finish() } } }
    private fun reset() { if (!Lock.canPhone(this)) { draw("Set a screen lock on your phone first. Then you can make a new PIN here. No picture is lost."); return }; phone("Make a new PIN") { typed = ""; step = 1; draw() } }
}
