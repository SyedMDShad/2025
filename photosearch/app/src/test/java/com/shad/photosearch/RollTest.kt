package com.shad.photosearch

import android.content.Intent
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every page can be pulled up until its last thing is free of the floating bar, the camera button and the phone's own bar. The screen is that of the owner's phone. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class, qualifiers = "w384dp-h832dp-xhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class RollTest {
    private fun rest() { repeat(6) { Thread.sleep(20); shadowOf(Looper.getMainLooper()).idle() } }
    private fun <T : View> find(v: View, c: Class<T>, out: ArrayList<T> = ArrayList()): ArrayList<T> { if (c.isInstance(v)) out += c.cast(v)!!; if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), c, out); return out }
    private fun top(v: View) = IntArray(2).also { v.getLocationInWindow(it) }[1]
    /** a finger that goes from [y] up by [far], beginning on whatever lies there */
    private fun pull(w: View, x: Float, y: Float, far: Float) { val t = SystemClock.uptimeMillis(); fun e(a: Int, q: Float, d: Long) = MotionEvent.obtain(t, t + d, a, x, q, 0).let { w.dispatchTouchEvent(it); it.recycle() }
        e(MotionEvent.ACTION_DOWN, y, 0); for (i in 1..20) e(MotionEvent.ACTION_MOVE, y - far * i / 20, i * 16L); e(MotionEvent.ACTION_CANCEL, y - far, 340); rest() }
    private fun open(tab: Int, bottom: Int, act: (MainActivity, View) -> Unit) { val app = RuntimeEnvironment.getApplication(); org.robolectric.shadows.ShadowEnvironment.addExternalDir("phone"); Api.init(app); Notes.init(app); Recent.init(app); shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, MusicService::class.java))
        Api.sp.edit().clear().putInt("look_v", 4).putInt("was_tab", tab).putLong("was_at", System.currentTimeMillis()).putLong("was_ver", app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode).putBoolean("stay_closed", true).commit(); restyle(app); val h = Robolectric.buildActivity(HomeActivity::class.java, Intent(Intent.ACTION_MAIN)).setup(); rest(); val a = h.get(); val w = a.window.decorView; val d = a.resources.displayMetrics.density
        ViewCompat.dispatchApplyWindowInsets(w, WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, (34 * d).toInt(), 0, (bottom * d).toInt())).build()); rest(); assertEquals((bottom * d).toInt(), a.bottomInset); act(a, w); h.pause().stop().destroy() }

    /** the fault itself: the phone's own ScrollView says there is nothing to scroll while the end lies in its padding */
    @Test fun why() { val c = RuntimeEnvironment.getApplication(); fun ask(s: ScrollView): Boolean { s.addView(View(c).apply { minimumHeight = 1900 }); s.setPadding(0, 0, 0, 240); s.clipToPadding = false; val m = { z: Int -> View.MeasureSpec.makeMeasureSpec(z, View.MeasureSpec.EXACTLY) }; s.measure(m(800), m(2000)); s.layout(0, 0, 800, 2000); return s.canScrollVertically(1) }
        assertFalse(ask(ScrollView(c))); assertTrue(ask(Roll(c))) }

    @Test fun bar() { for (tab in listOf(0, 1, 2)) for (inset in listOf(16, 24, 48)) open(tab, inset) { a, w -> val bar = find(w, FloatBar::class.java).single(); assertTrue(bar.isShown); if (tab == 2) { val last = find(w, BoxGrid::class.java).single().let { it.getChildAt(it.childCount - 1) }; val d = a.resources.displayMetrics.density
            assertTrue("this list must reach under the bar, else nothing is proved", top(last) + last.height > top(bar)); repeat(3) { pull(w, 80 * d, 500 * d, 400 * d) }; assertTrue("tab $tab, inset $inset: ${top(last) + last.height} under ${top(bar)}", top(last) + last.height <= top(bar))
            val b = android.graphics.Bitmap.createBitmap(w.width, w.height, android.graphics.Bitmap.Config.ARGB_8888); w.draw(android.graphics.Canvas(b)); b.eraseColor(0); w.draw(android.graphics.Canvas(b)); java.io.File("build/pictures").apply { mkdirs() }.resolve("end-tools-$inset.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        } else { val l = find(w, LowList::class.java).first(); assertTrue("tab $tab, inset $inset: ${l.height - l.paddingBottom + top(l)} under ${top(bar)}", l.height - l.paddingBottom + top(l) <= top(bar)) } } }

    @Test fun pages() = open(0, 48) { a, w -> val d = a.resources.displayMetrics.density; for ((n, s) in listOf("Settings" to SettingsPage(a), "Look" to LookPage(a), "Clean" to CleanPage(a), "Capture" to CapturePage(a), "Icons" to FacePage(a), "Share" to SharePage(a), "Power" to PowerPage(a))) { a.open(n, s); rest(); val r = s.view as Roll; val box = r.getChildAt(0) as android.widget.LinearLayout
            // the page made just so long that its end lies under the phone's own bar: the length at which the old one was stuck
            val more = r.height - box.height - r.paddingTop - (20 * d).toInt(); if (more > 0) { box.addView(View(a), android.widget.LinearLayout.LayoutParams(1, more)); rest() }
            repeat(8) { pull(w, 60 * d, 600 * d, 500 * d) }; assertTrue("$n: ${top(box) + box.height} of ${w.height}", top(box) + box.height <= w.height - 48 * d); a.pop(); rest() } }
}
