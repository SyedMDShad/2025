package com.shad.photosearch

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.annotation.RequiresApi
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** The styles a person can choose from, each with its own surface, corners and colours. All text colours were checked for contrast on every surface. */
object Looks {
    class Two(val dark: Look, val light: Look?)
    private val ALL = listOf(
        // raised and recessed surfaces, made after the pictures the owner gave (THEME.md); the second one turns to glass under the finger
        Two(Look("soft", "Soft", true, 0xFF2D313A.toInt(), 0xFF24272F.toInt(), 0xFF24272F.toInt(), 0xFF24272F.toInt(), 0xFF24272F.toInt(), 0, 0xFF2D313A.toInt(), 0xFF24272F.toInt(), 0x1AFFFFFF, 0, 0xFFECEFF5.toInt(), 0xFF969EAF.toInt(), 0xFFFF8A58.toInt(), 0xFFFFB591.toInt(), 0xFFFF7033.toInt(), 0xFFFF7033.toInt(), 0xFFFFFFFF.toInt(), 0xFF5CD69A.toInt(), 0xFFFFC266.toInt(), 0xFFFF8585.toInt(), 24, 99, 99, 0, 0xFF1B1E24.toInt(), false, 0xFFFF8A58.toInt(), 0xFF8FB4FF.toInt(), 0xFF7FD8C0.toInt(), 0xFFFFC266.toInt(), false, true, false),
            Look("soft", "Soft", false, 0xFFEFF2F7.toInt(), 0xFFE4E8F0.toInt(), 0xFFE4E8F0.toInt(), 0xFFE4E8F0.toInt(), 0xFFE4E8F0.toInt(), 0, 0xFFEFF2F7.toInt(), 0xFFE4E8F0.toInt(), 0x1F4A5878, 0, 0xFF24272F.toInt(), 0xFF687082.toInt(), 0xFFC84810.toInt(), 0xFF9A3A10.toInt(), 0xFFFF6A2B.toInt(), 0xFFFF6A2B.toInt(), 0xFFFFFFFF.toInt(), 0xFF1B7A45.toInt(), 0xFF8A5200.toInt(), 0xFFB3261E.toInt(), 24, 99, 99, 0, 0xFFDDE2EC.toInt(), false, 0xFFC84810.toInt(), 0xFF2F62C4.toInt(), 0xFF1E7D6B.toInt(), 0xFF8A5A00.toInt(), false, true, false)),
        Two(Look("softglass", "Soft glass", true, 0xFF2D313A.toInt(), 0xFF24272F.toInt(), 0xFF24272F.toInt(), 0xFF24272F.toInt(), 0xFF24272F.toInt(), 0, 0xFF2D313A.toInt(), 0xFF24272F.toInt(), 0x1AFFFFFF, 0, 0xFFECEFF5.toInt(), 0xFF969EAF.toInt(), 0xFFFF8A58.toInt(), 0xFFFFB591.toInt(), 0xFFFF7033.toInt(), 0xFFFF7033.toInt(), 0xFFFFFFFF.toInt(), 0xFF5CD69A.toInt(), 0xFFFFC266.toInt(), 0xFFFF8585.toInt(), 24, 99, 99, 0, 0xFF1B1E24.toInt(), false, 0xFFFF8A58.toInt(), 0xFF8FB4FF.toInt(), 0xFF7FD8C0.toInt(), 0xFFFFC266.toInt(), false, true, true),
            Look("softglass", "Soft glass", false, 0xFFEFF2F7.toInt(), 0xFFE4E8F0.toInt(), 0xFFE4E8F0.toInt(), 0xFFE4E8F0.toInt(), 0xFFE4E8F0.toInt(), 0, 0xFFEFF2F7.toInt(), 0xFFE4E8F0.toInt(), 0x1F4A5878, 0, 0xFF24272F.toInt(), 0xFF687082.toInt(), 0xFFC84810.toInt(), 0xFF9A3A10.toInt(), 0xFFFF6A2B.toInt(), 0xFFFF6A2B.toInt(), 0xFFFFFFFF.toInt(), 0xFF1B7A45.toInt(), 0xFF8A5200.toInt(), 0xFFB3261E.toInt(), 24, 99, 99, 0, 0xFFDDE2EC.toInt(), false, 0xFFC84810.toInt(), 0xFF2F62C4.toInt(), 0xFF1E7D6B.toInt(), 0xFF8A5A00.toInt(), false, true, true)),
        Two(Look("glass", "Glass", true, 0xFF0B1226.toInt(), 0xFF1B1030.toInt(), 0xFF3B82F6.toInt(), 0xFFEC4899.toInt(), 0xFF14B8A6.toInt(), 144, 0x6B1B2446, 0x5C171B38, 0x66FFFFFF, 1, 0xFFFFFFFF.toInt(), 0xFFDFE4F3.toInt(), 0xFFA8DDFF.toInt(), 0xFFFFC4E2.toInt(), 0xFF2F6FD6.toInt(), 0xFF7A55D8.toInt(), 0xFFFFFFFF.toInt(), 0xFF8AF0AE.toInt(), 0xFFFFD978.toInt(), 0xFFFFB9B9.toInt(), 32, 99, 22, 0, 0x33FFFFFF, false, 0xFF8FD3FF.toInt(), 0xFFFFB3DA.toInt(), 0xFF7CF0D8.toInt(), 0xFFFFD08A.toInt(), true),
            Look("glass", "Glass", false, 0xFFDCEBFF.toInt(), 0xFFFCE4F3.toInt(), 0xFF60A5FA.toInt(), 0xFFF9A8D4.toInt(), 0xFF5EEAD4.toInt(), 128, 0xC7FFFFFF.toInt(), 0x8FFFFFFF.toInt(), 0xE6FFFFFF.toInt(), 1, 0xFF0F1B33.toInt(), 0xFF3F4C68.toInt(), 0xFF0F5DB8.toInt(), 0xFFA8246E.toInt(), 0xFF2467CC.toInt(), 0xFF7A4FD0.toInt(), 0xFFFFFFFF.toInt(), 0xFF0B6B31.toInt(), 0xFF7F4600.toInt(), 0xFFA81E1E.toInt(), 32, 99, 22, 0, 0x16000000, false, 0xFF1F6FD1.toInt(), 0xFFC2417F.toInt(), 0xFF0B8273.toInt(), 0xFFA85A00.toInt(), true)),
        // the two colours of the flag, side by side: green buttons and icons, red round buttons, chosen chips, icons and edges
        Two(Look("bangladesh", "Bangladesh", true, 0xFF012A1D.toInt(), 0xFF33070F.toInt(), 0xFF00A070.toInt(), 0xFFE8243C.toInt(), 0xFFC41A30.toInt(), 96, 0xFF0B3526.toInt(), 0xFF0A2A1E.toInt(), 0x8CE0263C.toInt(), 1, 0xFFF4FBF7.toInt(), 0xFFA6C9BA.toInt(), 0xFF4FE3A9.toInt(), 0xFFFF8A94.toInt(), 0xFF007A5A.toInt(), 0xFF007A5A.toInt(), 0xFFFFFFFF.toInt(), 0xFF4ADE80.toInt(), 0xFFFBBF24.toInt(), 0xFFFF9A9A.toInt(), 24, 99, 20, 0, 0xFF24503F.toInt(), false, 0xFF4FE3A9.toInt(), 0xFFFF7A86.toInt(), 0xFF8EDCC0.toInt(), 0xFFFFC9A0.toInt(), false),
            Look("bangladesh", "Bangladesh", false, 0xFFDDF5E8.toInt(), 0xFFFFDCE0.toInt(), 0xFF19A97C.toInt(), 0xFFF0304A.toInt(), 0xFFF0304A.toInt(), 92, 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0x66D8203A, 1, 0xFF05281C.toInt(), 0xFF43604F.toInt(), 0xFF006A4E.toInt(), 0xFFC4152E.toInt(), 0xFF006A4E.toInt(), 0xFF006A4E.toInt(), 0xFFFFFFFF.toInt(), 0xFF15803D.toInt(), 0xFF8F5200.toInt(), 0xFFB3122A.toInt(), 24, 99, 20, 2, 0xFFD6EADF.toInt(), false, 0xFF006A4E.toInt(), 0xFFD0182F.toInt(), 0xFF2C7F67.toInt(), 0xFFA8541A.toInt(), false)),
        Two(Look("midnight", "Midnight", true, 0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt(), 0, 0xFF0D0D10.toInt(), 0xFF0D0D10.toInt(), 0xFF24242B.toInt(), 1, 0xFFF5F5F7.toInt(), 0xFF9A9AA6.toInt(), 0xFF8AB4FF.toInt(), 0xFFC5C5D0.toInt(), 0xFF2E62C9.toInt(), 0xFF2E62C9.toInt(), 0xFFFFFFFF.toInt(), 0xFF4ADE80.toInt(), 0xFFFBBF24.toInt(), 0xFFFB7A7A.toInt(), 20, 99, 14, 0, 0xFF22222A.toInt(), false, 0xFF8AB4FF.toInt(), 0xFFC084FC.toInt(), 0xFF5EEAD4.toInt(), 0xFFFFB454.toInt(), false),
            null),
        Two(Look("neon", "Neon", true, 0xFF05030F.toInt(), 0xFF0A0620.toInt(), 0xFFD946EF.toInt(), 0xFF06B6D4.toInt(), 0xFF7C3AED.toInt(), 60, 0xCC0D0A22.toInt(), 0xCC0A0818.toInt(), 0x9922D3EE.toInt(), 2, 0xFFF2FBFF.toInt(), 0xFFA7B3D6.toInt(), 0xFF22E6F5.toInt(), 0xFFFF6BE6.toInt(), 0xFFA21CAF.toInt(), 0xFF6D28D9.toInt(), 0xFFFFFFFF.toInt(), 0xFF5CFF9D.toInt(), 0xFFFFE45C.toInt(), 0xFFFF7A9C.toInt(), 14, 10, 10, 0, 0xFF2B2550.toInt(), false, 0xFF22E6F5.toInt(), 0xFFFF6BE6.toInt(), 0xFF5CFF9D.toInt(), 0xFFFFE45C.toInt(), false),
            null))
    val ids get() = ALL.map { it.dark.id }
    const val DARK = 0; const val LIGHT = 1; const val PHONE = 2
    var reopen = false
    fun id() = (Api.sp.getString("look_id", "soft") ?: "soft").takeIf { it in ids } ?: "soft"
    fun mode() = Api.sp.getInt("look_mode", LIGHT)
    /**
     * Soft, light and without glass, is what the app starts with. With 1.9 everybody comes here once, whatever was chosen before; every choice
     * after that stays. Before that (look_v 2), once, the order and the size of the pictures go back to newest first, by day, four in a row.
     */
    private fun tidy() { val sp = Api.sp; val gone = sp.getString("look_id", null).let { it == null || it !in ids }; if (sp.getInt("look_v", 0) >= 4 && (!gone || !sp.contains("look_id"))) return; val e = sp.edit().putInt("look_v", 4).remove("look_id").remove("look_mode")
        if (sp.getInt("look_v", 0) < 2) e.remove("look_style").remove("look_before").remove("newest").remove("group").remove("columns").remove("at_size"); e.apply() }
    fun wantDark(ctx: Context) = when (mode()) { LIGHT -> false; PHONE -> ctx.applicationContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_NO; DARK -> true; else -> false }
    fun onlyDark(id: String) = ALL.first { it.dark.id == id }.light == null
    fun of(ctx: Context, id: String, dark: Boolean): Look { val t = ALL.firstOrNull { it.dark.id == id } ?: ALL[0]; return if (dark) t.dark else t.light ?: t.dark }
    /** true when the style is now another one */
    fun apply(ctx: Context): Boolean { tidy(); Face.tidy(); val l = try { of(ctx, id(), wantDark(ctx)) } catch (_: Exception) { ALL[0].dark }; val same = AppTheme.look?.key == l.key; AppTheme.look = l; Ui.dark = l.dark; return !same }
}

// ───────────────────────────── Parts that every page is made of ─────────────────────────────

/** a gradient at full strength: a paint keeps the see-through part of its last colour, and that would dim the gradient too */
fun Paint.wash(s: Shader) { color = 0xFF000000.toInt(); shader = s }

/** a real switch: the knob slides, and TalkBack says on or off */
class SwitchView(c: Context, private var on: Boolean, /** told at once, before the knob has arrived */ private val first: ((Boolean) -> Unit)? = null, private val change: (Boolean) -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val sp = Sp(if (on) 1f else 0f, 430f, 0.74f); private val beat = Beat(this)
    init { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, 52), Ui.dp(c, 44)); isClickable = true; isFocusable = true; setOnClickListener { on = !on; first?.invoke(on); sp.to = if (on) 1f else 0f; invalidate(); performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); removeCallbacks(tell); postDelayed(tell, if (Motion.on) 330 else 0) } }
    private val tell: Runnable by lazy { Runnable { if (on != told) { told = on; change(on) } } }; private var told = on
    override fun onDetachedFromWindow() { removeCallbacks(tell); if (on != told) mainHandler.post(tell); super.onDetachedFromWindow() }   // never at once: this runs while the page is being taken apart
    override fun onInitializeAccessibilityNodeInfo(i: android.view.accessibility.AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(i); i.className = "android.widget.Switch"; i.isCheckable = true; i.isChecked = on }
    /** the knob of the soft switch, for its surface and for the glass over it */
    private fun knob(): RectF { val d = resources.displayMetrics.density; val x = (width - 50 * d) / 2 + 4 * d + 20 * d * sp.x.coerceIn(0f, 1f); val y = height / 2f - 11 * d; return RectF(x, y, x + 22 * d, y + 22 * d) }
    @android.annotation.SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: android.view.MotionEvent): Boolean { if (Soft.lens) Lens.touch(this, e, true) { knob() }; return super.onTouchEvent(e) }
    private fun soft(cv: Canvas, l: Look) { val d = resources.displayMetrics.density; val x = (width - 50 * d) / 2; val y = height / 2f; Soft.well(cv, RectF(x, y - 15 * d, x + 50 * d, y + 15 * d), 15 * d, 3 * d, l); val k = knob(); val t = sp.x.coerceIn(0f, 1f); Soft.up(cv, k, 11 * d, 2.2f * d, l); if (t > 0f) { p.shader = null; p.color = Look.alpha(l.fill1, (255 * t).toInt()); cv.drawCircle(k.centerX(), k.centerY(), 11 * d, p) } }
    override fun onDraw(cv: Canvas) { beat.start(); val more = sp.step(beat.dt); if (Soft.on) { soft(cv, AppTheme.look!!); if (more && Soft.lens) Lens.follow(this, knob()); beat.end(more); return }; val pos = sp.x.coerceIn(0f, 1f); val d = resources.displayMetrics.density; val w = 50 * d; val h = 30 * d; val x = (width - w) / 2; val y = (height - h) / 2; val r = minOf(h / 2, (AppTheme.look?.chip ?: 99) * d); val b = RectF(x, y, x + w, y + h)
        p.color = Ui.track; cv.drawRoundRect(b, r, r, p); p.color = Ui.stroke; p.style = Paint.Style.STROKE; p.strokeWidth = d; cv.drawRoundRect(b, r, r, p); p.style = Paint.Style.FILL
        if (pos > 0) { p.wash(LinearGradient(b.left, 0f, b.right, 0f, Ui.fill1, Ui.fill2, Shader.TileMode.CLAMP)); p.alpha = (255 * pos).toInt(); cv.drawRoundRect(b, r, r, p); p.shader = null; p.alpha = 255 }
        val k = h - 7 * d; val long = min(9 * d, abs(sp.v) * 1.1f * d); val kx = x + 3.5f * d + (w - k - long - 7 * d) * pos; val kr = minOf(k / 2, maxOf(0f, r - 3 * d)); p.color = if (pos > 0.5f) Ui.onFill else if (Ui.dark) 0xFFE4E4EA.toInt() else Color.WHITE; if (!Ui.dark) p.setShadowLayer(2 * d, 0f, d, 0x33000000); cv.drawRoundRect(RectF(kx, y + 3.5f * d + long * 0.12f, kx + k + long, y + 3.5f * d + k - long * 0.12f), kr, kr, p); p.clearShadowLayer(); beat.end(more) }
}

/** the round-cornered tile behind the icon of a headline */
fun iconTile(a: Context, kind: String, ink: Int = Ui.accent, size: Int = 34): View = android.widget.FrameLayout(a).apply { val col = if (ink == Ui.accent && Boxy.on) Boxy.ink(kind) else if (ink == Ui.accent && AppTheme.look?.id == "bangladesh" && kind.sumOf { it.code } % 2 == 1) Ui.accent2 else ink; val s = Ui.dp(a, size); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(a, 12) }
    background = if (Soft.on) Soft.recessed(Ui.dp(a, 11).toFloat(), 3f) else Ui.roundBg(a, Look.alpha(col, if (Ui.dark) 0x2B else 0x1C), minOf(11, AppTheme.look?.radius ?: 11), 0); addView(IconView(a, kind, col, size * 6 / 10), android.widget.FrameLayout.LayoutParams(Ui.dp(a, size * 6 / 10), Ui.dp(a, size * 6 / 10), Gravity.CENTER)) }

/** nothing to show yet: a quiet icon and one sentence */
fun empty(a: Host, icon: String, text: String, good: Boolean = false): View = hbox(a).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8)); addView(IconView(a, icon, if (good) Ui.good else Ui.muted, 20).apply { alpha = 0.8f; (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(a, 10) }); addView(thin(a, text, 13.5f, if (good) Ui.good else Ui.muted).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }) }

/** grey lines in the shape of a list while it is being read */
class Skeleton(c: Context, private val rows: Int = 3) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var an: ValueAnimator? = null
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, 52 * rows)); contentDescription = "Loading" }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); an = ValueAnimator.ofFloat(0.35f, 0.85f).apply { duration = 750; repeatMode = ValueAnimator.REVERSE; repeatCount = 14; addUpdateListener { alpha = it.animatedValue as Float }; start() } }
    override fun onDetachedFromWindow() { an?.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(cv: Canvas) { val d = resources.displayMetrics.density; p.color = Ui.track; for (i in 0 until rows) { val y = (i * 52 + 8) * d; cv.drawRoundRect(RectF(0f, y, 34 * d, y + 34 * d), 10 * d, 10 * d, p); cv.drawRoundRect(RectF(46 * d, y + 3 * d, 46 * d + (width - 46 * d) * (0.55f - i * 0.08f), y + 14 * d), 5 * d, 5 * d, p); cv.drawRoundRect(RectF(46 * d, y + 21 * d, 46 * d + (width - 46 * d) * 0.32f, y + 30 * d), 4 * d, 4 * d, p) } }
}

/** a page that fades out at the bottom, so no edge of a card shows under the floating bar */
class FadeScroll(c: Context) : Roll(c) { init { isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(Ui.dp(c, 58)) }; override fun getTopFadingEdgeStrength() = 0f; override fun getBottomFadingEdgeStrength() = 1f }

/** The clear drop of glass of the bar: it makes what is under it larger, bends it at its edge and splits the light there a little. Android 13 and newer. */
@RequiresApi(33) private object Drop {
    const val CODE = """
uniform shader content; uniform float2 size; uniform float2 box; uniform float rad; uniform float lift; uniform float dp;
half4 main(float2 at) {
    float2 q = at - size * 0.5; float2 a = abs(q) - box + rad;
    float sd = length(max(a, float2(0.0))) + min(max(a.x, a.y), 0.0) - rad;
    if (sd > 1.0) return half4(0.0);
    float2 n = q / box; n = n / max(length(n), 0.001);
    float edge = clamp(1.0 + sd / (13.0 * dp), 0.0, 1.0); float bend = edge * edge * edge;
    float2 s = size * 0.5 + q * mix(1.0, 0.88, lift) - n * bend * 9.0 * dp * lift;
    float2 split = n * bend * 1.7 * dp * lift;
    half4 g = content.eval(s); half4 c = half4(content.eval(s - split).r, g.g, content.eval(s + split).b, 1.0);
    float rim = smoothstep(-2.6 * dp, -0.4 * dp, sd); float up = abs(n.y); up = up * up * up;
    float w = q.x / box.x * 0.42; half3 rain = half3(0.55 + 0.45 * cos(6.283 * (w + float3(0.0, 0.33, 0.67))));
    c.rgb = mix(c.rgb, rain, half(rim * up * 0.55 * lift));
    c.rgb += half3(rim * (0.10 + 0.24 * up) * lift);
    c.rgb = clamp(c.rgb, half3(0.0), half3(1.0));
    return c * half(clamp(0.5 - sd, 0.0, 1.0));
}"""
}

/**
 * The bar that floats over the pages. In the Glass style the page behind it is really blurred (Android 12 and newer): the page is drawn a second time,
 * only the strip under the bar, and only while something moves. A finger on the bar lifts the chosen part up; it follows the finger and springs to the nearest page.
 * In Glass it lifts up as a lens. Everywhere else the bar is a plain, solid surface.
 */
class FloatBar(c: Context, private val labels: List<Pair<String, String>>, private var sel: Int, private val behind: View, private val pick: (Int) -> Unit) : LinearLayout(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val clip = Path(); private val d = resources.displayMetrics.density
    private val at = Sp(sel.toFloat(), 340f, 0.72f); private val lift = Sp(0f, 420f, 0.78f); private val beat = Beat(this); private var lit = sel; private var held = false; private var moving = false
    private val r = min(30, (AppTheme.look?.radius ?: 26) + 4) * d; private val glass = AppTheme.look?.blur == true; private val soft = Soft.on
    private val node: RenderNode? = if (glass && Build.VERSION.SDK_INT >= 31) try { make() } catch (_: Throwable) { null } else null
    private val lens: RenderNode? = if (glass && Build.VERSION.SDK_INT >= 33) RenderNode("lens") else null; private var shader: android.graphics.RuntimeShader? = null; private var noLens = false; private val solid = ArrayList<View>()
    private var drawnAt = 0L; private val back = Ui.background()
    @RequiresApi(31) private fun make() = RenderNode("bar").apply { setRenderEffect(RenderEffect.createBlurEffect(22 * d, 22 * d, Shader.TileMode.CLAMP)) }
    private val before = android.view.ViewTreeObserver.OnPreDrawListener { if (node != null && isShown && android.os.SystemClock.uptimeMillis() - drawnAt > 250) invalidate(); true }   // one more look after the page changed; it ends by itself
    init { orientation = HORIZONTAL; setWillNotDraw(false); val q = Ui.dp(c, 5); setPadding(q, q, q, q); elevation = if (soft) 0f else 10 * d; clipToOutline = false; clipChildren = false
        outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, r); o.alpha = if (AppTheme.look?.dark == false) 0.35f else 0.9f } }; cells() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); (parent as? android.view.ViewGroup)?.clipChildren = false; if (node != null) { viewTreeObserver.addOnPreDrawListener(before); behind.setOnScrollChangeListener { _, _, _, _, _ -> invalidate() } } }
    override fun onDetachedFromWindow() { viewTreeObserver.removeOnPreDrawListener(before); super.onDetachedFromWindow() }
    private fun cell(icon: String, name: String, col: Int, z: Int) = LinearLayout(context).apply { orientation = VERTICAL; gravity = Gravity.CENTER; addView(IconView(context, icon, col, z)); addView(Ui.label(context, name, 11.5f, col, true).apply { maxLines = 1; gravity = Gravity.CENTER; setPadding(0, Ui.dp(context, 4), 0, 0) }) }
    private fun tint(i: Int) = if (i != lit) (if (soft) Ui.muted else Ui.text) else if (glass || soft) Ui.accent else Ui.onFill
    private fun cells() { removeAllViews(); labels.forEachIndexed { i, (icon, name) -> addView(cell(icon, name, tint(i), 20).apply { layoutParams = LayoutParams(0, Ui.dp(context, 50), 1f); isSelected = i == sel; contentDescription = name; isFocusable = true; setOnClickListener { choose(i) } }) } }
    /** the colours follow the pill, also while a finger moves it */
    private fun light(i: Int) { if (i == lit) return; lit = i; for (k in labels.indices) (getChildAt(k) as? LinearLayout)?.let { val col = tint(k); (it.getChildAt(0) as IconView).set(labels[k].first, col); (it.getChildAt(1) as android.widget.TextView).setTextColor(col) } }
    private fun choose(i: Int) { val new = i != sel; select(i); if (new) pick(i) }
    fun select(i: Int) { sel = i; at.to = i.toFloat(); light(i); for (k in 0 until childCount) getChildAt(k).isSelected = k == i; invalidate() }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { clip.reset(); clip.addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, Path.Direction.CW); solid.clear() }

    // ── the finger ──
    private var downX = 0f; private var downY = 0f
    override fun onInterceptTouchEvent(e: android.view.MotionEvent) = true
    private fun spot(x: Float) = ((x - paddingLeft) / ((width - paddingLeft - paddingRight).toFloat() / labels.size) - 0.5f).coerceIn(-0.12f, labels.size - 0.88f)
    private fun near(x: Float) = Math.round(spot(x)).coerceIn(0, labels.size - 1)
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean { when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; held = true; moving = false; lift.to = 1f; at.to = near(e.x).toFloat(); light(near(e.x)); parent?.requestDisallowInterceptTouchEvent(true) }
            android.view.MotionEvent.ACTION_MOVE -> if (held) { if (abs(e.x - downX) > 6 * d) moving = true; if (moving) { at.to = spot(e.x); val n = near(e.x); if (n != lit) { performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); light(n) } } }
            android.view.MotionEvent.ACTION_UP -> { if (held) { held = false; lift.to = 0f; if (e.y > -60 * d && e.y < height + 60 * d) choose(near(e.x)) else select(sel) } }
            android.view.MotionEvent.ACTION_CANCEL -> { held = false; lift.to = 0f; select(sel) } }
        if (Soft.lens) Lens.touch(this, e, true) { RectF(s) }; invalidate(); return true }

    /** the page and the background as they are under the bar, moved to the place of the bar */
    @RequiresApi(29) private fun under(rc: Canvas) { val f = parent as View; val root = f.rootView; val a = IntArray(2); val b = IntArray(2); f.getLocationInWindow(a); root.getLocationInWindow(b); rc.save(); rc.translate(-left.toFloat(), -top.toFloat())
        rc.save(); rc.translate((b[0] - a[0]).toFloat(), (b[1] - a[1]).toFloat()); back.setBounds(0, 0, root.width, root.height); back.draw(rc); rc.restore()
        rc.translate((behind.left - behind.scrollX).toFloat(), (behind.top - behind.scrollY).toFloat()); behind.draw(rc); rc.restore() }
    @RequiresApi(31) private fun blurred(cv: Canvas, n: RenderNode) { drawnAt = android.os.SystemClock.uptimeMillis(); val m = (30 * d).toInt()   // a wider strip, so the blur has something to take in at the edges
        n.setPosition(-m, -m, width + m, height + m); val rc = n.beginRecording(); try { rc.translate(m.toFloat(), m.toFloat()); under(rc) } finally { n.endRecording() }
        cv.save(); cv.clipPath(clip); cv.drawRenderNode(n); cv.restore() }
    private var clear = false; private val s = RectF(); private var more = false
    private fun surface(cv: Canvas, w: Float, h: Float, see: Boolean) { val l = AppTheme.look; p.shader = null; p.style = Paint.Style.FILL; p.color = if (see) Look.alpha(if (Ui.dark) 0x10152A else 0xFFFFFF, if (Ui.dark) 0x8C else 0xA0) else Look.over(l?.track ?: 0, l?.solid ?: Ui.bg1); cv.drawRoundRect(RectF(0f, 0f, w, h), r, r, p) }
    override fun onDraw(cv: Canvas) { beat.start(); more = at.step(beat.dt) or lift.step(beat.dt); val l = AppTheme.look; val w = width.toFloat(); val h = height.toFloat(); clear = false; if (soft && l != null) { groove(cv, l, w, h); return }
        if (node != null && Build.VERSION.SDK_INT >= 31 && cv.isHardwareAccelerated) try { blurred(cv, node); clear = true } catch (_: Throwable) { }
        surface(cv, w, h, clear)
        val q = d * 0.75f; p.style = Paint.Style.STROKE; p.strokeWidth = d * (l?.sw ?: 1).coerceAtLeast(1); if (glass) p.wash(LinearGradient(0f, 0f, 0f, h, if (Ui.dark) 0x80FFFFFF.toInt() else -1, 0x1AFFFFFF, Shader.TileMode.CLAMP)) else p.color = if ((l?.sw ?: 1) == 0) Look.alpha(Ui.text, 0x14) else l?.stroke ?: Ui.stroke
        cv.drawRoundRect(RectF(q, q, w - q, h - q), r - q, r - q, p); p.shader = null; p.style = Paint.Style.FILL
        val cw = (w - paddingLeft - paddingRight) / labels.size; val x = paddingLeft + cw * at.x.coerceIn(-0.12f, labels.size - 0.88f); val up = lift.x.coerceIn(0f, 1.15f); val long = min(cw * 0.16f, abs(at.v) * cw * 0.02f)   // it stretches a little while it moves fast
        s.set(x - long / 2, paddingTop + long * 0.05f, x + cw + long / 2, h - paddingBottom - long * 0.05f)
        val k = max(r - paddingTop, 2 * d)
        if (glass) { p.color = Look.alpha(if (Ui.dark) 0xFFFFFF else 0x1B2440, ((if (Ui.dark) 0x30 else 0x1C) * (1f - up).coerceIn(0f, 1f)).toInt()); cv.drawRoundRect(s, k, k, p); s.inset(-7 * d * up, -11 * d * up) }
        else { s.inset(-2.5f * d * up, -2.5f * d * up); p.wash(LinearGradient(s.left, 0f, s.right, 0f, Ui.fill1, Ui.fill2, Shader.TileMode.CLAMP)); cv.drawRoundRect(s, k + 2.5f * d * up, k + 2.5f * d * up, p); p.shader = null } }
    /** Soft: a raised bar with a groove, and in it the raised button of the page; while glass lies over it the button itself is away */
    private fun groove(cv: Canvas, l: Look, w: Float, h: Float) { val i = 4 * d; Soft.up(cv, RectF(0f, 0f, w, h), r, 6 * d, l); Soft.well(cv, RectF(i, i, w - i, h - i), r - i, 3.5f * d, l)
        val cw = (w - paddingLeft - paddingRight) / labels.size; val x = paddingLeft + cw * at.x.coerceIn(-0.02f, labels.size - 0.98f); s.set(x + 2 * d, paddingTop + 2 * d, x + cw - 2 * d, h - paddingBottom - 2 * d)
        Soft.up(cv, s, s.height() / 2, 2.5f * d, l, 0, if (Soft.lens) (255 * (1f - lift.x.coerceIn(0f, 1f))).toInt() else 255); if (Soft.lens && more) Lens.follow(this, s) }
    override fun dispatchDraw(cv: Canvas) { super.dispatchDraw(cv); if (glass && lift.x > 0.02f) { val ok = !noLens && lens != null && Build.VERSION.SDK_INT >= 33 && cv.isHardwareAccelerated && try { drop(cv, lens); true } catch (_: Throwable) { noLens = true; false }; if (!ok) frost(cv) }; beat.end(more) }
    /** the second set of buttons, larger and in the colour of the style: they show through the lens */
    private fun big(cv: Canvas) { if (solid.isEmpty()) labels.forEachIndexed { i, (ic, n) -> val o = getChildAt(i); solid += cell(ic, n, Ui.accent, 22).apply { measure(MeasureSpec.makeMeasureSpec(o.width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(o.height, MeasureSpec.EXACTLY)); layout(0, 0, o.width, o.height) } }
        solid.forEachIndexed { i, v -> val o = getChildAt(i); cv.save(); cv.translate(o.left.toFloat(), o.top.toFloat()); v.draw(cv); cv.restore() } }
    @RequiresApi(33) private fun drop(cv: Canvas, n: RenderNode) { val m = (12 * d).toInt(); val x = (s.left - m).toInt(); val y = (s.top - m).toInt(); val nw = (s.width() + 2 * m).toInt(); val nh = (s.height() + 2 * m).toInt(); val up = lift.x.coerceIn(0f, 1f)
        val sh = shader ?: android.graphics.RuntimeShader(Drop.CODE).also { shader = it }
        sh.setFloatUniform("size", nw.toFloat(), nh.toFloat()); sh.setFloatUniform("box", s.width() / 2, s.height() / 2); sh.setFloatUniform("rad", min(s.height() / 2, r + 8 * d)); sh.setFloatUniform("lift", up); sh.setFloatUniform("dp", d)
        n.setPosition(x, y, x + nw, y + nh); n.setRenderEffect(RenderEffect.createRuntimeShaderEffect(sh, "content")); n.alpha = Motion.inOut(up * 1.8f)
        val rc = n.beginRecording(); try { rc.translate(-x.toFloat(), -y.toFloat()); under(rc); p.shader = null; p.style = Paint.Style.FILL; p.color = Look.alpha(if (Ui.dark) 0x10152A else 0xFFFFFF, if (Ui.dark) 0xA0 else 0xA8); rc.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), r, r, p); big(rc) } finally { n.endRecording() }
        // a soft shadow lifts it from the bar
        val k = min(s.height() / 2, r + 8 * d); p.shader = null; p.style = Paint.Style.STROKE; for (i in 1..4) { p.strokeWidth = 2.4f * d * i; p.color = Look.alpha(0, (9 * up).toInt()); cv.drawRoundRect(RectF(s.left, s.top + 1.5f * d, s.right, s.bottom + 2 * d), k, k, p) }; p.style = Paint.Style.FILL
        cv.drawRenderNode(n) }
    /** Android 12 and older: a milky drop with a bright edge */
    private fun frost(cv: Canvas) { val up = lift.x.coerceIn(0f, 1f); val k = min(s.height() / 2, r + 8 * d); p.shader = null; p.style = Paint.Style.FILL; p.color = Look.alpha(0xFFFFFF, ((if (Ui.dark) 0x34 else 0x78) * up).toInt()); cv.drawRoundRect(s, k, k, p); p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * d; p.wash(LinearGradient(0f, s.top, 0f, s.bottom, Look.alpha(0xFFFFFF, (0xE0 * up).toInt()), Look.alpha(0xFFFFFF, (0x40 * up).toInt()), Shader.TileMode.CLAMP)); cv.drawRoundRect(s, k, k, p); p.shader = null; p.style = Paint.Style.FILL
        cv.save(); cv.clipPath(Path().apply { addRoundRect(s, k, k, Path.Direction.CW) }); val b = lit.coerceIn(0, childCount - 1); getChildAt(b)?.let { o -> cv.translate(o.left.toFloat(), o.top.toFloat()); cv.scale(1f + 0.1f * up, 1f + 0.1f * up, o.width / 2f, o.height / 2f); o.draw(cv) }; cv.restore() }
}

// ───────────────────────────── Settings › Appearance ─────────────────────────────

/** a small drawing of the app in one style */
class LookTile(c: Context, private val l: Look, private val on: Boolean) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density
    init { contentDescription = l.name + (if (on) ", chosen" else ""); isClickable = true; isFocusable = true; Ui.pressable(this) }
    override fun onDraw(cv: Canvas) { val w = width.toFloat(); val h = height.toFloat(); val cr = 20 * d; val b = RectF(0f, 0f, w, h); val clip = Path().apply { addRoundRect(b, cr, cr, Path.Direction.CW) }; cv.save(); cv.clipPath(clip)
        p.style = Paint.Style.FILL; p.wash(LinearGradient(0f, 0f, w * 0.3f, h, l.bg1, l.bg2, Shader.TileMode.CLAMP)); cv.drawRect(b, p)
        if (l.glow > 0) for ((x, y, g) in listOf(Triple(0.05f, 0.05f, l.g1), Triple(1f, 0.4f, l.g2), Triple(0.15f, 0.95f, l.g3))) { p.wash(RadialGradient(w * x, h * y, w * 0.9f, Look.alpha(g, l.glow), Look.alpha(g, 0), Shader.TileMode.CLAMP)); cv.drawRect(b, p) }
        val m = 11 * d; val k = minOf(l.radius * 0.62f, 18f) * d
        fun box(t: Float, bo: Float) { val r = RectF(m, t, w - m, bo); if (l.soft) { Soft.up(cv, r, k, 4 * d, l); return }; if (l.shadow > 0) { p.shader = null; p.color = 0x14000000; cv.drawRoundRect(RectF(r.left, r.top + 2 * d, r.right, r.bottom + 2 * d), k, k, p) }; p.wash(LinearGradient(0f, t, 0f, bo, l.card1, l.card2, Shader.TileMode.CLAMP)); cv.drawRoundRect(r, k, k, p); p.shader = null; if (l.sw > 0) { p.style = Paint.Style.STROKE; p.strokeWidth = l.sw * d * 0.8f; p.color = l.stroke; cv.drawRoundRect(r, k, k, p); p.style = Paint.Style.FILL } }
        fun t(s: String, x: Float, y: Float, sz: Float, col: Int, bold: Boolean = false) { p.shader = null; p.color = col; p.textSize = sz * d; p.typeface = if (bold) (if (l.serif) Typeface.create("serif", Typeface.BOLD) else Typeface.create("sans-serif-medium", Typeface.BOLD)) else Typeface.DEFAULT; cv.drawText(s, x, y, p) }
        box(12 * d, 92 * d); t("Photos", m + 10 * d, 30 * d, 10.5f, l.text, true); t("248", m + 10 * d, 55 * d, 19f, l.text, true); t("new", m + 46 * d, 55 * d, 8.5f, l.muted); t("12 GB", w - m - 38 * d, 54 * d, 9f, l.accent2)
        val pa = Path(); val ys = floatArrayOf(.7f, .5f, .62f, .25f, .42f, .1f, .35f); val x0 = m + 10 * d; val gw = w - 2 * m - 20 * d; for (i in ys.indices) { val x = x0 + gw * i / 6; val y = (63 + 20 * ys[i]) * d; if (i == 0) pa.moveTo(x, y) else { val px = x0 + gw * (i - 1) / 6; val py = (63 + 20 * ys[i - 1]) * d; pa.cubicTo((px + x) / 2, py, (px + x) / 2, y, x, y) } }
        p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.strokeCap = Paint.Cap.ROUND; p.color = l.accent; cv.drawPath(pa, p); p.style = Paint.Style.FILL
        box(100 * d, 146 * d); for ((i, c) in listOf(l.c1, l.c2, l.c4).withIndex()) { val y = (111 + i * 11) * d; p.color = l.track; if (l.soft) Soft.well(cv, RectF(x0, y - d, w - m - 10 * d, y + 6 * d), 4 * d, 1.5f * d, l) else cv.drawRoundRect(RectF(x0, y, w - m - 10 * d, y + 5 * d), 3 * d, 3 * d, p); p.color = c; cv.drawRoundRect(RectF(x0, y, x0 + gw * (0.85f - i * 0.25f), y + 5 * d), 3 * d, 3 * d, p) }
        val by = h - 34 * d; val br = minOf(l.btn * 0.7f, 12f) * d; val bb = RectF(m, by, m + 62 * d, by + 24 * d); if (l.soft) Soft.up(cv, bb, br, 3 * d, l, l.fill1) else { p.wash(LinearGradient(m, 0f, m + 62 * d, 0f, l.fill1, l.fill2, Shader.TileMode.CLAMP)); cv.drawRoundRect(bb, br, br, p) }
        if (l.lens) { bb.inset(-3.5f * d, -3.5f * d); val q = bb.height() / 2; p.wash(LinearGradient(0f, bb.top, 0f, bb.bottom, 0x66FFFFFF, 0x0AFFFFFF, Shader.TileMode.CLAMP)); cv.drawRoundRect(bb, q, q, p); p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * d; p.color = 0xD9FFFFFF.toInt(); cv.drawRoundRect(bb, q, q, p); p.style = Paint.Style.FILL }
        p.shader = null; p.textAlign = Paint.Align.CENTER; t("Button", m + 31 * d, by + 15.5f * d, 9.5f, l.onFill, true); p.textAlign = Paint.Align.LEFT
        cv.restore(); p.style = Paint.Style.STROKE; p.color = if (on) Ui.accent else Ui.stroke; p.strokeWidth = (if (on) 3 else 1) * d; val q = p.strokeWidth / 2; cv.drawRoundRect(RectF(q, q, w - q, h - q), cr - q, cr - q, p); p.style = Paint.Style.FILL
        if (on) { p.color = Ui.fill1; cv.drawCircle(w - 21 * d, h - 22 * d, 11 * d, p); p.style = Paint.Style.STROKE; p.color = Ui.onFill; p.strokeWidth = 2.2f * d; p.strokeJoin = Paint.Join.ROUND; val x = w - 21 * d; val y = h - 22 * d; cv.drawPath(Path().apply { moveTo(x - 4.5f * d, y); lineTo(x - 1.2f * d, y + 3.6f * d); lineTo(x + 5 * d, y - 3.6f * d) }, p); p.style = Paint.Style.FILL } }
}

