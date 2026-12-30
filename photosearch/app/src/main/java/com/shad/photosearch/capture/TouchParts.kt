package com.shad.photosearch

import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.abs
import kotlin.math.max

/** Where a finger starts a recording or a screenshot: a clear place of any size, at first at the top in the middle, or a floating button. */
object Spot {
    private val sp get() = Api.sp
    val button get() = sp.getString("cap_where", "hole") == "button"
    /** the pictures of the floating button */
    val ICONS = listOf("camera", "recorder", "phone", "audio", "dot", "bolt", "heart", "moon", "apps", "hand", "plus", "keyboard")
    val icon get() = sp.getString("cap_bicon", null)?.takeIf { it in ICONS } ?: "camera"
    val size get() = sp.getInt("cap_bsize", 52).coerceIn(28, 96)
    val clear get() = sp.getInt("cap_bclear", 80).coerceIn(15, 100)
    var bx get() = sp.getFloat("cap_bx", 1f); set(v) { sp.edit().putFloat("cap_bx", v.coerceIn(0f, 1f)).apply() }
    var by get() = sp.getFloat("cap_by", 0.45f); set(v) { sp.edit().putFloat("cap_by", v.coerceIn(0f, 1f)).apply() }
    /** the owner's own place: middle in parts of the screen, size in dp; without one it is the usual place */
    val own get() = sp.contains("cap_w")
    fun reset() = sp.edit().remove("cap_w").remove("cap_h").remove("cap_x").remove("cap_y").apply()
    fun put(r: Rect, sw: Int, sh: Int, d: Float) = sp.edit().putFloat("cap_w", r.width() / d).putFloat("cap_h", r.height() / d).putFloat("cap_x", r.exactCenterX() / sw).putFloat("cap_y", r.exactCenterY() / sh).apply()
    /** the place it starts with: the owner's own numbers, in the middle at the very top */
    const val WIDE = 100; const val HIGH = 50
    fun area(sw: Int, sh: Int, hole: Rect?, bar: Int, d: Float): Rect { val w = (sp.getFloat("cap_w", WIDE.toFloat()) * d).toInt(); val h = (sp.getFloat("cap_h", HIGH.toFloat()) * d).toInt(); return fit(Rect(0, 0, w, h).apply { offset((sp.getFloat("cap_x", .5f) * sw - w / 2f).toInt(), (sp.getFloat("cap_y", 0f) * sh - h / 2f).toInt()) }, sw, sh, d) }
    /** the same place of the phone while it lies on its side: [turn] is the display's rotation, [w] and [h] are the upright screen */
    fun lying(r: Rect, turn: Int, w: Int, h: Int): Rect = if (turn == 3) Rect(h - r.bottom, r.left, h - r.top, r.right) else Rect(r.top, w - r.right, r.bottom, w - r.left)
    /** the camera hole as it is on the upright phone, from where the lying phone says it is */
    fun upright(r: Rect, turn: Int, w: Int, h: Int): Rect = if (turn == 3) Rect(r.top, h - r.right, r.bottom, h - r.left) else Rect(w - r.bottom, r.left, w - r.top, r.right)
    /** never smaller than a fingertip can find, never outside the screen, never most of it */
    fun fit(r: Rect, sw: Int, sh: Int, d: Float): Rect { val w = r.width().coerceIn((24 * d).toInt(), sw); val h = r.height().coerceIn((16 * d).toInt(), sh / 3); val x = r.left.coerceIn(0, max(0, sw - w)); val y = r.top.coerceIn(0, max(0, sh - h)); return Rect(x, y, x + w, y + h) }
}

/** Knows one touch, two touches and holding. The phone's own reader lost a touch that slid a few steps of the screen or stayed a little long, and both happen all the time on so small a place.
 *  [uses]: is "tap", "double" or "long" in use; [ends]: would it stop a recording, then the finger is told later; [go] gets "felt" the moment a touch is taken, then what it was, or "down" for a pull down. */
class Taps(private val d: Float, private val uses: (String) -> Boolean, private val ends: (String) -> Boolean, private val go: (String) -> Unit) {
    companion object { const val SLIP = 26f; const val HOLD = 600L; const val AGAIN = 300L }
    private var x = 0f; private var y = 0f; private var down = false; private var far = false; private var held = false; private var first = false; private var second = false
    private val hold = Runnable { if (down && !far && uses("long")) { held = true; if (first) { first = false; second = false }; go("long") } }
    private val single = Runnable { if (first) { first = false; if (uses("tap")) { if (ends("double") && !ends("tap")) go("felt"); go("tap") } } }
    fun drop() { down = false; mainHandler.removeCallbacks(hold) }
    fun on(e: MotionEvent) { when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> { x = e.rawX; y = e.rawY; down = true; far = false; held = false; second = first; if (first) mainHandler.removeCallbacks(single); mainHandler.removeCallbacks(hold); mainHandler.postDelayed(hold, HOLD) }
        MotionEvent.ACTION_MOVE -> if (down && !far && (abs(e.rawX - x) > SLIP * d || abs(e.rawY - y) > SLIP * d)) { far = true; mainHandler.removeCallbacks(hold) }
        MotionEvent.ACTION_UP -> { if (!down) return; drop(); if (abs(e.rawX - x) > SLIP * d || abs(e.rawY - y) > SLIP * d) far = true; if (held) return
            if (far) { if (first) single.run(); if (e.rawY - y > SLIP * d && e.rawY - y > abs(e.rawX - x)) go("down"); return }
            if (second) { first = false; second = false; if (!ends("double")) go("felt"); go("double"); return }
            if (uses("double")) { first = true; if (uses("tap") && !ends("double") && !ends("tap")) go("felt"); mainHandler.postDelayed(single, AGAIN) } else if (uses("tap")) { if (!ends("tap")) go("felt"); go("tap") } }
        MotionEvent.ACTION_CANCEL -> { drop(); if (first) single.run() } } }
}

/** The small picture of a screenshot and its tools in one slim column at its right edge, from its top to its bottom. */
object Side {
    class Key(val icon: String, val name: String, val sign: String = "", val act: () -> Unit)
    const val WIDE = 64; private const val LEAST = 27; private const val MORE = 8
    /** The marks are tiny, but what feels the finger is wider and leaves no gap between two of them; the first and the last reach a little further. [h]: height of the picture in pixels, [left] and [bottom]: what the phone keeps for itself. */
    fun row(c: Context, pic: View?, h: Int, keys: List<Key>, left: Int, bottom: Int): LinearLayout = LinearLayout(c).apply { gravity = Gravity.BOTTOM; clipChildren = false; val q = Ui.dp(c, 12); setPadding(left + q, 0, 0, bottom + Ui.dp(c, 10 - MORE)); val more = Ui.dp(c, MORE); val cell = max(Ui.dp(c, LEAST), h / keys.size); val s = Ui.dp(c, 24)
        if (pic != null) addView(pic, LinearLayout.LayoutParams(Ui.dp(c, WIDE), h).apply { bottomMargin = more })
        addView(LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; keys.forEachIndexed { i, k -> val up = if (i == 0) more else 0; val low = if (i == keys.lastIndex) more else 0
            addView(FrameLayout(c).apply { contentDescription = k.name; isFocusable = true; Ui.pressable(this); setOnClickListener { k.act() }
                addView(FrameLayout(c).apply { background = Ui.roundBg(c, 0xE6202226.toInt(), 12, 0x59FFFFFF); if (k.sign.isEmpty()) addView(IconView(c, k.icon, Color.WHITE, 14), FrameLayout.LayoutParams(Ui.dp(c, 14), Ui.dp(c, 14), Gravity.CENTER)) else addView(Ui.label(c, k.sign, 10.5f, Color.WHITE, true), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)) }, FrameLayout.LayoutParams(s, s, Gravity.CENTER_VERTICAL or Gravity.START).apply { leftMargin = Ui.dp(c, 6); topMargin = up / 2; bottomMargin = low / 2 }) }, LinearLayout.LayoutParams(Ui.dp(c, 46), cell + up + low)) } }, LinearLayout.LayoutParams(-2, -2)) }
}

/** The question of Edit beside the small picture: the original itself, with its name, or a copy. */
fun Side.ask(c: Context, pic: View, h: Int, name: String, left: Int, bottom: Int, own: () -> Unit, copy: () -> Unit, back: () -> Unit): LinearLayout = LinearLayout(c).apply { gravity = Gravity.BOTTOM; val q = Ui.dp(c, 12); setPadding(left + q, 0, q, bottom + q); addView(pic, LinearLayout.LayoutParams(Ui.dp(c, Side.WIDE), h).apply { marginEnd = Ui.dp(c, 10) })
    addView(LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; background = Ui.roundBg(c, 0xF2202226.toInt(), 18, 0x59FFFFFF); val p = Ui.dp(c, 10); setPadding(p, p, p, p)
        fun choice(icon: String, t: String, sub: String, f: () -> Unit) = addView(LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = Ui.dp(c, 50); val x = Ui.dp(c, 6); setPadding(x, x, x, x); isFocusable = true; contentDescription = "$t. $sub"; Ui.pressable(this); setOnClickListener { f() }; addView(IconView(c, icon, Color.WHITE, 20), LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)).apply { marginEnd = Ui.dp(c, 12) })
            addView(LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; addView(Ui.label(c, t, 14f, Color.WHITE, true)); addView(Ui.label(c, sub, 11.5f, 0xFFC9CCD2.toInt()).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }) }, LinearLayout.LayoutParams(Ui.dp(c, 172), -2)) })
        choice("edit", "Edit the original", name.ifEmpty { "Saving it…" }, own); choice("clone", "Edit a copy", "The original stays as it is", copy); choice("back", "Back", "To the other tools", back) }) }

/** One short push of the phone under the finger. */
object Buzz {
    /** Sent as the answer of an accessibility helper: Android lets this kind through while the phone is muted, with the touch vibration turned off and from an app that is not in front. While the phone saves power only the kind of its own buttons gets through. */
    fun now(c: Context) { try { val v = c.getSystemService(android.os.VibratorManager::class.java).defaultVibrator; if (!v.hasVibrator()) return; val e = android.os.VibrationEffect.createOneShot(35, if (v.hasAmplitudeControl()) 220 else android.os.VibrationEffect.DEFAULT_AMPLITUDE)
        if (android.os.Build.VERSION.SDK_INT >= 33) v.vibrate(e, android.os.VibrationAttributes.createForUsage(if (c.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode) android.os.VibrationAttributes.USAGE_HARDWARE_FEEDBACK else android.os.VibrationAttributes.USAGE_ACCESSIBILITY)) else @Suppress("DEPRECATION") v.vibrate(e, android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY).build()) } catch (e: Exception) { android.util.Log.w("SyedGallery", "buzz", e) } }
}
