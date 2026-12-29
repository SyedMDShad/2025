package com.shad.photosearch

import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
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

/** The PIN page. Modes: app (opens the app), check, change (old one first), new. */
class LockActivity : AppCompatActivity() {
    private val mode by lazy { intent.getStringExtra("mode") ?: "check" }
    private val fingers by lazy { Lock.finger && !intent.getBooleanExtra("pin", false) && Lock.canFinger(this) }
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
    override fun onResume() { super.onResume(); if (step == 0 && mode != "change" && fingers && !asked) { asked = true; finger() } }
    private var asked = false
    private fun keyView(k: Char): View { val s = Ui.dp(this, 74); val m = Ui.dp(this, 7); val box = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(s, s).apply { setMargins(m, m, m, m) } }
        if (k == 'f' && !(step0() && fingers)) return box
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
        0 -> { busy = true; val p = typed; bg { val ok = Lock.check(p); ui { busy = false; typed = ""; if (ok) { if (mode == "change") { step = 1; draw() } else yes(true) } else { dots.performHapticFeedback(android.view.HapticFeedbackConstants.REJECT); dots.animate().translationX(18f).setDuration(50).withEndAction { dots.animate().translationX(0f).setInterpolator(android.view.animation.OvershootInterpolator(6f)).setDuration(260).start() }.start(); draw("That is not the PIN") } } } }
        1 -> if (typed.length >= 4) { first = typed; typed = ""; step = 2; draw() }
        else -> if (typed == first) { busy = true; bg { Lock.set(first); ui { yes(true) } } } else { typed = ""; first = ""; step = 1; draw("The two were not the same. Choose again.") } } }
    private fun yes(pin: Boolean = false) { Lock.opened(mode != "app", pin); setResult(RESULT_OK); finish(); if (mode == "app") @Suppress("DEPRECATION") overridePendingTransition(0, android.R.anim.fade_out) }
    private fun finger() { if (step != 0) return
        try { BiometricPrompt.Builder(this).setTitle("Gallery").setSubtitle("Use your fingerprint or face").setNegativeButton("Use PIN", mainExecutor) { _, _ -> }.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK).build()
            .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) { if (mode == "change") { typed = ""; step = 1; draw() } else yes() } }) } catch (_: Exception) { } }
    private fun phone(why: String, then: () -> Unit) { try { BiometricPrompt.Builder(this).setTitle(why).setSubtitle("Confirm with the lock of your phone").setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL or BiometricManager.Authenticators.BIOMETRIC_WEAK).build()
        .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) { then() }; override fun onAuthenticationError(code: Int, s: CharSequence?) { if (step < 0) { setResult(RESULT_CANCELED); finish() } } }) } catch (_: Exception) { if (step < 0) { setResult(RESULT_CANCELED); finish() } } }
    private fun reset() { if (!Lock.canPhone(this)) { draw("Set a screen lock on your phone first. Then you can make a new PIN here. No picture is lost."); return }; phone("Make a new PIN") { typed = ""; step = 1; draw() } }
}
