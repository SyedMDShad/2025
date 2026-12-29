package bd.shad.cctv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf

sealed class Page {
    object Home : Page()
    object Add : Page()
    object Settings : Page()
    object Downloads : Page()
    object Notes : Page()
    object Share : Page()
    object AddRemote : Page()
    data class Live(val serial: String, val ch: Int) : Page()
    data class Playback(val serial: String, val ch: Int) : Page()
    data class Edit(val serial: String) : Page()
    /** A new time for the list, or an old one to change. [seed]: what stands in it at the start. */
    data class TimeEdit(val old: TimeNote?, val seed: TimeNote? = null) : Page()
}

/** How each recorder can be reached right now. */
data class Reach(val ep: Endpoint?, val busy: Boolean, val tried: Boolean = true, /** over the free server, not straight */ val server: Boolean = false)

object Nav {
    /** True while the app is on screen. */
    @Volatile var visible = false
    /** Ask for the background permissions once when the app opens, if something is missing. */
    val askKeepAlive = mutableStateOf(false)
    val stack = mutableStateListOf<Page>(Page.Home)
    val reach = mutableStateMapOf<String, Reach>()
    /** The four pages of the bar at the bottom. */
    val tabs = listOf(Page.Home, Page.Notes, Page.Downloads, Page.Settings)
    fun go(p: Page) { if (p in tabs) root(p) else stack += p }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) else if (stack[0] != Page.Home) root(Page.Home) }
    fun home() = root(Page.Home)
    private fun root(p: Page) { while (stack.size > 1) stack.removeAt(stack.lastIndex); if (stack[0] != p) stack[0] = p }
    val camsChecked: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
    /** Why the cameras of a recorder could not be read, as long as none are known. */
    val camsErr = mutableStateMapOf<String, String>()
}

/** Reads the camera list again once per app start, so cameras added or removed on the recorder show up. */
fun refreshCams(serial: String, ep: Endpoint) {
    val site = Store.site(serial) ?: return
    if (site.cams.isEmpty() && site.passEnc.isEmpty()) return
    val cams = runCatching { Conn.dvr(site, ep).channels() }.onFailure {
        if (site.cams.isEmpty()) { if (it is Dvr.LoginError) Nav.camsErr[serial] = "The recorder refused the login it got from the sharing phone." else Nav.camsChecked.remove(serial) }
    }.getOrNull() ?: return
    Nav.camsErr.remove(serial)
    if (cams == site.cams) return
    val known = site.cams.map { it.ch }.toSet()
    val newEmpty = cams.filter { it.ch !in known && it.noVideo }.map { it.ch }
    Store.updateSite(serial) { it.copy(cams = cams, hidden = (it.hidden + newEmpty).filter { h -> cams.any { c -> c.ch == h } }.toSet()) }
}
