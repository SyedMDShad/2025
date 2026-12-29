package bd.shad.cctv

import androidx.compose.foundation.layout.size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Names for the owner's two recorders, used the first time each is added. */
private val KNOWN = mapOf("AW5786180" to "Home", "FC0048217" to "Madrasa")

sealed class TryResult {
    data class Ok(val site: Site) : TryResult()
    data class Stop(val msg: String) : TryResult()
}

/**
 * Logs in carefully: one password at a time, with a pause between tries, and it stops well before
 * the recorder's lock-out (Hikvision locks logins after a few wrong tries).
 */
object LoginRunner {
    suspend fun run(ep: Endpoint, found: Found?, user: String, candidates: List<String>, keyHint: String,
                    say: (String) -> Unit): TryResult = withContext(Dispatchers.IO) {
        val key = found?.serial?.ifEmpty { null } ?: keyHint
        if (candidates.isEmpty()) return@withContext TryResult.Stop("Type the recorder's password, or save some passwords in Settings.")
        var tried = 0
        for (pw in candidates.distinct()) {
            val wait = Store.minutesUntilTryAllowed(key)
            if (wait > 0) return@withContext TryResult.Stop("To keep the recorder from locking, the app waits before more tries. Try again in about $wait min.")
            if (tried > 0) { say("Trying the next password…"); delay(5000) } else say("Checking the password…")
            tried++
            when (val r = Dvr(ep, Auth(user, pw)).userCheck()) {
                is bd.shad.cctv.Login.Ok -> {
                    Store.clearWrong(key)
                    say("Reading the cameras…")
                    return@withContext runCatching { build(ep, found, user, pw) }
                        .fold({ TryResult.Ok(it) }, { TryResult.Stop("Logged in, but couldn't read the recorder: ${it.message}") })
                }
                is bd.shad.cctv.Login.Wrong -> {
                    Store.addWrong(key)
                    if (r.lockedMin != null) return@withContext TryResult.Stop("The recorder has locked logins for about ${r.lockedMin} min. Try again after that.")
                    if (r.triesLeft != null && r.triesLeft <= 2) return@withContext TryResult.Stop(
                        "Wrong password. The recorder allows only ${r.triesLeft} more tries before it locks, so the app stopped here.")
                }
                is bd.shad.cctv.Login.Fail -> return@withContext TryResult.Stop(r.msg)
            }
        }
        TryResult.Stop(if (candidates.size > 1) "None of these passwords worked." else "Wrong password.")
    }

    private fun build(ep: Endpoint, found: Found?, user: String, pw: String): Site {
        val d = Dvr(ep, Auth(user, pw))
        val info = d.deviceInfo()
        val serial = info.serial.ifEmpty { found?.serial ?: ep.host }
        val old = Store.site(serial)
        val cams = d.channels()
        val rtsp = if (ep.remote) old?.rtsp ?: 554 else d.rtspPort()
        val name = old?.name ?: KNOWN[serial] ?: info.name.ifBlank { info.model }
        val hidden = old?.hidden ?: cams.filter { it.noVideo }.map { it.ch }.toSet()
        val ip = if (ep.remote) old?.ip ?: "" else ep.host
        return Site(serial, info.fullSerial, info.model.ifEmpty { found?.model ?: "Hikvision" }, name, ip,
            if (ep.remote) old?.http ?: 80 else ep.http, rtsp, user, Vault.enc(pw), cams, hidden, old?.names ?: emptyMap())
    }
}
