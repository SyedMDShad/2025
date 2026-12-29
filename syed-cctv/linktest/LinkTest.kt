package bd.shad.cctv

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/** Only for the two-phone test (linktest/): put into a test build by build.sh, never part of the app people get. */
object LinkTest {
    private const val T = "LTEST"
    private val on = AtomicBoolean(false)

    fun handle(ctx: Context, i: Intent?) {
        val what = i?.getStringExtra("lt") ?: return
        val code = i.getStringExtra("code") ?: ""
        if (what == "share") {
            ctx.getSharedPreferences("cctv", Context.MODE_PRIVATE).edit().putString("share_code", Vault.enc(code)).commit()
            Store.putSite(site("HOME", "10.0.2.2"))
            Store.setShare(true); Store.setKeepAlive(true); ShareService.start(ctx)
        }
        if (what == "view") {
            Store.putSite(site("HOME", "10.255.0.1")); Store.putSite(site("SCHOOL", "10.255.0.2"))
            Store.putLink(Link("t1", "Test phone", Vault.enc(code), listOf("HOME")))
        }
        if (what != "share" && on.compareAndSet(false, true)) Thread { watch() }.start()
    }

    private fun site(s: String, ip: String) = Site(s, s, "TEST", s, ip, 8097, 8097, "admin", Vault.enc("x"), emptyList(), emptySet(), emptyMap())

    private fun watch() {
        val t0 = SystemClock.elapsedRealtime(); var was = ""; var bigDone = false
        Log.i(T, "watch starts, links ${Store.links.size}, recorders ${Store.sites.size}")
        while (true) {
            val e = Nav.reach["HOME"]?.ep
            val ok = e != null && runCatching { Http.raw(e, "GET", "/hello", null, null, "", 8000).text() == "hello from recorder" }.getOrDefault(false)
            val now = if (ok) "UP" else "DOWN"
            if (now != was) { was = now; Log.i(T, "$now at ${(SystemClock.elapsedRealtime() - t0) / 1000} s ${if (ok) "far=${e!!.remote}" else Remote.lastError["HOME"] ?: ""}") }
            if (ok && !bigDone) {
                bigDone = true
                val t1 = SystemClock.elapsedRealtime()
                val n = runCatching { Http.raw(e!!, "GET", "/big", null, null, "", 30000).bytes(16 shl 20).size }.getOrDefault(-1)
                Log.i(T, "BIG $n bytes in ${SystemClock.elapsedRealtime() - t1} ms")
            }
            Thread.sleep(1000)
        }
    }
}
