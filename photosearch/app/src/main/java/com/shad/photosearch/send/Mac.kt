package com.shad.photosearch

import android.os.Build
import com.shad.syed.core.*
import java.io.IOException

/** The MacBook this phone is connected with. The 6 numbers are written once; after that it is found again by itself, also with a new address. */
object Mac {
    private const val PORT = 47800; private val sp get() = Api.sp
    private val key get() = sp.getString("mb_key", "") ?: ""; val name get() = (sp.getString("mb_name", "") ?: "").ifEmpty { "MacBook" }; val home get() = sp.getString("mb_home", "/") ?: "/"
    val on get() = key.isNotEmpty()
    /** null = not looked yet */
    @Volatile var here: Boolean? = null; @Volatile private var way: Pair<Lan.Net, String>? = null
    /** it is being looked for in this moment */
    val seeking get() = seek.get() > 0; private val seek = java.util.concurrent.atomic.AtomicInteger(); /** only for the build's own tests */ @Volatile internal var finder: (() -> MacTalk?)? = null
    /** looks once whether it is there */
    fun look() { if (!on || seeking) return; seek.incrementAndGet(); Thread { try { find() } catch (_: Throwable) { } finally { seek.decrementAndGet() } }.start() }
    /** What stands under its name on the page of a sending. The row is there at all times; only these words change. */
    fun word(r: Round?): String = when { !on -> "Not connected yet. Tap, then write its 6 numbers once"; r != null && r.pushing && r.mac.isNotEmpty() -> if (r.waiting) "The connection is gone, waiting for it" else "Sending to it now"; seeking || here == null -> "Looking for it…"; r != null && r.pushing -> "The other phone gets the files now"
        here == true -> if (r != null && r.over && r.mac.isNotEmpty() && r.done == r.gives.size) "Connected. These files are there" else if (r == null) "Connected" else "Connected. Tap to send"; else -> "Not found now. SYED MacBook must be open there, on the same Wi-Fi or hotspot. Tap to try again.$vpnWord" }
    fun forget() { sp.edit().remove("mb_key").remove("mb_host").remove("mb_name").remove("mb_home").apply(); here = null; way = null }
    private fun talk(n: Lan.Net, h: String, k: String = key, ms: Long = 2500) = MacTalk(k) { wait -> Lan.dial(n, h, PORT, ms, wait) }
    /** every computer near this phone where the app answers */
    private fun near(): List<Pair<Lan.Net, String>> { val jobs = Lan.nets().flatMap { n -> val p = n.ip.substringBeforeLast('.'); (1..254).map { n to "$p.$it" }.filter { it.second != n.ip } }; val next = java.util.concurrent.atomic.AtomicInteger(); val out = java.util.Collections.synchronizedList(ArrayList<Pair<Lan.Net, String>>())
        List(48) { Thread { while (true) { val j = jobs.getOrNull(next.getAndIncrement()) ?: break; try { Lan.dial(j.first, j.second, PORT, 700, 700).close(); out += j } catch (_: Exception) { } } }.apply { start() } }.forEach { it.join() }; return out }
    val vpnWord get() = if (Lan.vpn()) " Your VPN is on: if it goes on like this, let Gallery go past it (in Surfshark: Settings, VPN settings, Bypasser)." else ""
    /** what went wrong, or null */
    fun pair(pin: String): String? { if (Lan.nets().isEmpty()) return "This phone is on no Wi-Fi and its hotspot is off."; val l = near(); if (l.isEmpty()) return "No MacBook found. SYED MacBook must be open there, on the same Wi-Fi or hotspot as this phone.$vpnWord"
        for ((n, h) in l) { val j = try { talk(n, h, "", 4000).pair(pin, "Gallery on ${Build.MODEL}") } catch (_: Exception) { null } ?: continue; sp.edit().putString("mb_key", j.getString("token")).putString("mb_host", h).putString("mb_name", j.optString("mac", "MacBook")).putString("mb_home", j.optString("home", "/")).apply(); way = n to h; here = true; return null }
        return "These numbers did not fit. They last 5 minutes: choose Pair a new phone on the MacBook again and write the new ones." }
    /** the open way to it, looked for again when its address changed */
    fun find(): MacTalk? { seek.incrementAndGet(); try { return search() } finally { seek.decrementAndGet() } }
    @Synchronized private fun search(): MacTalk? { if (!on) return null; finder?.let { return it().also { t -> here = t != null } }; way?.let { (n, h) -> if (talk(n, h).here()) { here = true; return talk(n, h) } }; val nets = Lan.nets(); val old = sp.getString("mb_host", "") ?: ""
        for (n in nets) if (old.startsWith(n.ip.substringBeforeLast('.') + ".") && talk(n, old).here()) { way = n to old; here = true; return talk(n, old) }
        for ((n, h) in near()) if (talk(n, h).here()) { way = n to h; sp.edit().putString("mb_host", h).apply(); here = true; return talk(n, h) }
        way = null; here = false; return null }
    const val PLACE = "Gallery"
    /** sends the files of this round into Downloads, Gallery on the MacBook */
    fun send(r: Round) { if (r.pushing || r.over) return; Thread { try { r.pushing = true; val t = find(); if (t == null) { r.lastAt = System.currentTimeMillis(); r.pushing = false; return@Thread }   // the round stays open: the row says so, and the next tap tries again
            val down = home.trimEnd('/') + "/Downloads"; val dir = try { t.folder("$down/$PLACE"); "$down/$PLACE" } catch (_: Exception) { try { t.make(down, PLACE); t.folder("$down/$PLACE"); "$down/$PLACE" } catch (_: Exception) { down } }
            r.haul(name, { find() }, dir) } catch (e: Throwable) { android.util.Log.w("SyedGallery", "mac", e); r.pushing = false; r.close(reason(e)) } }.start() }
    /** what stopped it, in words a person can use */
    fun reason(e: Throwable) = when { e is MacTalk.No && e.code == 401 || e is MacTalk.No && e.code == 403 -> "$name refused it. If Tools, Send and receive cannot show its files either, disconnect there and connect again with 6 new numbers. The app on the Mac must be 8.4 or newer"
        e is MacTalk.No && e.code >= 500 -> "$name could not save it. Look if its disk is full"; e is MacTalk.No -> e.message!!; e is OutOfMemoryError -> "The phone ran out of memory"; e is IOException -> "The connection to $name broke (${e.message ?: "no answer"})"; else -> "Gallery made a mistake (${e.javaClass.simpleName}: ${e.message})" }
    @Volatile private var openTill = 0L
    /** The Mac's own files show only after the phone's lock, because other people hold this phone too. Sending needs no lock. */
    fun unlocked(a: MainActivity, go: () -> Unit) { val now = android.os.SystemClock.elapsedRealtime(); if (now < openTill) { openTill = now + 600_000; go(); return }
        if (!Lock.canPhone(a)) { a.toast("Set a screen lock on this phone first. The Mac's files open only with it."); return }
        try { val m = android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL or android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
            android.hardware.biometrics.BiometricPrompt.Builder(a).setTitle("Open the files of $name").setAllowedAuthenticators(m).build().authenticate(android.os.CancellationSignal(), a.mainExecutor, object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) { openTill = android.os.SystemClock.elapsedRealtime() + 600_000; go() } }) } catch (e: Exception) { a.toast("The phone's lock did not open: ${e.message}") } }
}
