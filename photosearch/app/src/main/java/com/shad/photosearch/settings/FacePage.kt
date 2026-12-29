package com.shad.photosearch

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** The icons the owner can choose from. .MainActivity stands for number 5, the one it starts with. */
object Face {
    val NAMES = listOf("Soft cards", "Sunset", "Mosaic", "Ribbon", "Glass album", "Open book", "Moon hills", "Bold frame")
    val ART = intArrayOf(R.mipmap.ic_art1, R.mipmap.ic_art2, R.mipmap.ic_art3, R.mipmap.ic_art4, R.mipmap.ic_art5, R.mipmap.ic_art6, R.mipmap.ic_art7, R.mipmap.ic_art8)
    private fun part(c: Context, i: Int) = ComponentName(c.packageName, "com.shad.photosearch." + if (i == 5) "MainActivity" else "Icon$i")
    const val USUAL = 3
    /** everybody comes to the usual icon once; a later choice stays */
    fun tidy() { if (Api.sp.getInt("face_v", 0) >= 1) return; Api.sp.edit().putInt("face_v", 1).putInt("face", USUAL).putBoolean("face_due", true).apply() }
    val now get() = Api.sp.getInt("face", USUAL)
    /** Android closes an app the moment its icon changes. So the choice is only noted here, and the change is made after the owner has left the app. */
    fun set(i: Int) = Api.sp.edit().putInt("face", i).putBoolean("face_due", true).apply()
    /** the new one goes on before the old one goes off, so the app is never without an icon */
    fun change(c: Context) { if (!Api.sp.getBoolean("face_due", false)) return; Api.sp.edit().putBoolean("face_due", false).commit(); val i = now; val pm = c.packageManager; try { pm.setComponentEnabledSetting(part(c, i), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP); for (k in 1..8) if (k != i) pm.setComponentEnabledSetting(part(c, k), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP) } catch (_: Exception) { } }
    fun view(c: Context, i: Int, dp: Int) = ImageView(c).apply { val s = Ui.dp(c, dp); layoutParams = LinearLayout.LayoutParams(s, s); setImageResource(ART[i - 1]); scaleType = ImageView.ScaleType.MATRIX; imageMatrix = android.graphics.Matrix().apply { val k = s / 288f; val w = resources.getDrawable(ART[i - 1], null).intrinsicWidth / 432f; setScale(k / w, k / w); postTranslate(-72 * k, -72 * k) }; rounded(this, dp * 27 / 100) }
}

class FacePage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "App icon"; override val tag = "face"
    override fun start() { box.removeAllViews(); var row: LinearLayout? = null; for (i in 1..8) { if (i % 2 == 1) { row = LinearLayout(a); box.addView(row, LinearLayout.LayoutParams(-1, -2)) }; val on = Face.now == i
        row!!.addView(vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; val p = Ui.dp(a, 18); setPadding(p, p, p, p); background = Ui.cardBg(a).apply { if (on) setStroke(Ui.dp(a, 3), Ui.accent) }; addView(Face.view(a, i, 84)); addView(Ui.label(a, Face.NAMES[i - 1], 14f, if (on) Ui.accent else Ui.text, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 12), 0, 0) }); isFocusable = true; contentDescription = "Icon ${Face.NAMES[i - 1]}"; Ui.pressable(this); setOnClickListener { if (!on) { Face.set(i); start(); a.toast("The new icon shows after you leave the app") } } }, LinearLayout.LayoutParams(0, -2, 1f).apply { val g = Ui.dp(a, 6); setMargins(g, g, g, g) }) } }
}
