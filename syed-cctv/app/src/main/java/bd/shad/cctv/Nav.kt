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
}

/** How each recorder can be reached right now. */
data class Reach(val ep: Endpoint?, val busy: Boolean, val tried: Boolean = true)

object Nav {
    /** True while the app is on screen. */
    @Volatile var visible = false
    /** Ask for the background permissions once when the app opens, if something is missing. */
    val askKeepAlive = mutableStateOf(false)
    val stack = mutableStateListOf<Page>(Page.Home)
    val reach = mutableStateMapOf<String, Reach>()
    fun go(p: Page) { stack += p }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
    val camsChecked: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
}

/** Reads the camera list again once per app start, so cameras added or removed on the recorder show up. */
fun refreshCams(serial: String, ep: Endpoint) {
    val site = Store.site(serial) ?: return
    val cams = runCatching { Conn.dvr(site, ep).channels() }.getOrNull() ?: return
    if (cams == site.cams) return
    val known = site.cams.map { it.ch }.toSet()
    val newEmpty = cams.filter { it.ch !in known && it.noVideo }.map { it.ch }
    Store.updateSite(serial) { it.copy(cams = cams, hidden = (it.hidden + newEmpty).filter { h -> cams.any { c -> c.ch == h } }.toSet()) }
}
