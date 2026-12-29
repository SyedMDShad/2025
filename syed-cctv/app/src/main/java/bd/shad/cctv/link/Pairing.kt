package bd.shad.cctv

import android.content.Context
import android.util.Log

/** Puts the recorders of a sharing phone on this phone, so that every place stands on the page Cameras as soon as the phones are paired. */
object Pairing {
    /** Takes over what [l] told: new recorders are added, known ones get what they still lack. Nothing of his own is changed. */
    fun take(l: Link, list: List<SharedDvr>): Link {
        for (d in list) {
            if (d.serial.isEmpty()) continue
            val old = Store.site(d.serial)
            if (old == null) Store.putSite(Site(d.serial, "", d.model, d.name.ifBlank { d.model }, "", user = d.user.ifEmpty { "admin" },
                passEnc = if (d.pass.isEmpty()) "" else Vault.enc(d.pass), cams = d.cams, hidden = d.cams.filter { it.noVideo }.map { it.ch }.toSet()))
            else if (old.passEnc.isEmpty() && d.pass.isNotEmpty()) Store.updateSite(d.serial) {
                it.copy(user = d.user.ifEmpty { "admin" }, passEnc = Vault.enc(d.pass), cams = it.cams.ifEmpty { d.cams }) }
        }
        val n = l.copy(serials = (list.filter { !it.away }.map { it.serial } + l.serials).distinct())
        Store.putLink(n)
        return n
    }

    @Volatile private var askedAt = 0L
    /** Paired before this version, or while the recorder was off: asks once more what that phone shares. Blocking. */
    fun fill(ctx: Context) {
        val want = Store.links.filter { l -> l.serials.isEmpty() || l.serials.any { Store.site(it) == null } }
        if (want.isEmpty() || !Net.online() || System.currentTimeMillis() - askedAt < 10 * 60_000) return
        askedAt = System.currentTimeMillis()
        for (l in want) runCatching { take(l, Signal.hello(l)) }.onFailure { Log.d(TAG, "fill: ${it.message}") }
    }

    /** A removed recorder does not come back by itself. */
    fun forget(serial: String) { for (l in Store.links.toList()) if (serial in l.serials) Store.putLink(l.copy(serials = l.serials - serial)) }
}
