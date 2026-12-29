package com.shad.photosearch

import android.app.Application
import android.content.Context
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** The apps that became parts of Gallery, and how their data comes over. Drop kept nothing but its name; Wallpaper's folder has to be chosen here once. */
val OLD_APPS = listOf(
    bd.shad.movein.Old("voice", "bd.shad.voice", "voice-build-", "Voice", extra = { c, m -> bd.shad.voice.bringKeys(c, m["keys"]) }),
    bd.shad.movein.Old("drop", "bd.shad.drop", "drop-build-", "Drop", link = { true }),
    bd.shad.movein.Old("wallpaper", "bd.shad.wallpaper", "wallpaper-build-", "Wallpaper", link = { true }))

class App : Application() {
    companion object { @Volatile var visible = false
        /** the app came back to its first page after a long time */
        var long = false }
    override fun onCreate() { super.onCreate(); bd.shad.movein.MoveIn.list = OLD_APPS; AppTheme.cur = AppTheme.T("gallery", "gallery", false, 0xFFFBF7EE.toInt(), 0x2F7D46, 0x1D5FC4, 0xC2491D, 0xFF2F7D46.toInt(), 0xFF1D5FC4.toInt()); AppTheme.roomy = true; Api.init(this); Recent.init(this); Opt.move(); Notes.init(this); restyle(this); bd.shad.skin.Skin.ask = ::skinOf; Lock.watch(this); ThumbLoader.plug(this); startClass = HomeActivity::class.java
        try { Walls.schedule(this); Power.plan(this, false); Lan.app = this } catch (_: Exception) { } }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); restyle(this) }
}

/** the chosen colours, also for the older tool pages */
fun restyle(c: Context) { Soft.begin(c); Looks.apply(c); com.shad.photosearch.Ui.look(Ui.dark, Ui.bg1, Ui.text, Ui.muted, AppTheme.look?.solid ?: Ui.bg1, Ui.stroke, Ui.accent, Ui.accent2, Ui.fill1, Ui.fill2, Ui.onFill, Ui.bad) }

/** the look of Gallery for Text to voice */
fun skinOf(c: Context): bd.shad.skin.Skin? { restyle(c); val l = AppTheme.look ?: return null
    return bd.shad.skin.Skin(l.dark, l.bg1, l.bg2, l.solid, l.text, l.muted, l.accent, l.fill1, l.onFill, l.track, l.stroke, l.c1, l.c2, l.c3, l.c4, l.good, l.bad, c.applicationContext.assets,
        { cv, b, r, deep, fill -> Soft.up(cv, b, r, deep, l, fill) }, { cv, b, r, deep -> Soft.well(cv, b, r, deep, l) }) }

/** The small clocks of the pages: they rest while no page of Gallery is seen. The capture helper keeps the app awake for Android, so nothing would stop them otherwise. */
object PageClock {
    private val parked = LinkedHashSet<Runnable>()
    fun next(r: Runnable, ms: Long) { if (App.visible) mainHandler.postDelayed(r, ms) else parked += r }
    fun stop(r: Runnable) { mainHandler.removeCallbacks(r); parked -= r }
    fun wake() { val l = parked.toList(); parked.clear(); for (r in l) { mainHandler.removeCallbacks(r); mainHandler.post(r) } }
}
