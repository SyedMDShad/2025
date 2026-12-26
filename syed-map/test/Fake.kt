package bd.shad.steps

import android.content.Context
import java.io.File

/** Test phones have no step sensor: this one reads the number from a file that the test writes. Never in the app that is given out. */
private data class P(val n: String, val w: Float, val h: Float, val k: Boolean)
object Fake {
    private var going = false; private var seen = -1.0
    fun on(c: Context) = true
    fun start(c: Context) { if (going) return; going = true; val f = File(c.filesDir, "fake_counter")
        Count.h.postDelayed({ if (File(c.filesDir, "want_pics").exists()) for ((n, w, h, k) in listOf(P("ring", 150f, 150f, false), P("week", 320f, 150f, true), P("low", 320f, 70f, true), P("tiny", 80f, 80f, false))) File(c.filesDir, "pic-$n.png").outputStream().use { Widgets.draw(w, h, 2.6f, k).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            if (File(c.filesDir, "want_pics").exists()) File(c.filesDir, "pic-share.png").outputStream().use { Share.picture(java.time.LocalDate.now()).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }, 2500)
        Count.h.post(object : Runnable { override fun run() { try { val v = f.readText().trim().toDouble(); if (v != seen) { seen = v; Count.reading(v, android.os.SystemClock.elapsedRealtime()) } } catch (_: Exception) { }; Count.h.postDelayed(this, 1000) } }) }
}
