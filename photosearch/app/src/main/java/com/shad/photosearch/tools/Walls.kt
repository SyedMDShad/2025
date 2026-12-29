package com.shad.photosearch

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** A new wallpaper by itself, from one album. Android wakes the app only when the next change is due. */
object Walls {
    val EVERY = listOf(60, 180, 360, 720, 1440)
    val on get() = Api.sp.getBoolean("aw_on", false)
    val every get() = Api.sp.getInt("aw_every", 60)
    val key get() = Api.sp.getString("aw_album", null)
    val name get() = Api.sp.getString("aw_album_name", "") ?: ""
    /** choosing the album is enough: the change starts by itself, once an hour as long as nothing else is chosen */
    fun album(c: Context, k: String, n: String) { Api.sp.edit().putString("aw_album", k).putString("aw_album_name", n).putBoolean("aw_on", true).apply(); schedule(c) }
    fun next() = maxOf(System.currentTimeMillis() + 60_000, Api.sp.getLong("aw_last", 0) + every * 60_000L)
    private fun pi(c: Context) = PendingIntent.getBroadcast(c, 7, Intent(c, WallTick::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun schedule(c: Context) { val am = c.getSystemService(AlarmManager::class.java); if (!on) am.cancel(pi(c)) else am.setAndAllowWhileIdle(AlarmManager.RTC, next(), pi(c)) }   // waits while the phone sleeps: no need to wake it for a picture
    /** 0 home, 1 lock, 2 both. The middle of the picture, in the shape of the screen. */
    fun put(c: Context, u: Uri, where: Int): Boolean = try { val b = c.resources.displayMetrics.let { d -> val b = Tools.load(c, u, maxOf(d.widthPixels, d.heightPixels) * 2); val s = c.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds; val want = minOf(s.width(), s.height()).toFloat() / maxOf(s.width(), s.height()); val w: Int; val h: Int; if (b.width.toFloat() / b.height > want) { h = b.height; w = (h * want).toInt() } else { w = b.width; h = (w / want).toInt() }; Bitmap.createBitmap(b, (b.width - w) / 2, (b.height - h) / 2, w.coerceAtLeast(1), h.coerceAtLeast(1)) }
        WallpaperManager.getInstance(c).setBitmap(b, null, true, when (where) { 0 -> WallpaperManager.FLAG_SYSTEM; 1 -> WallpaperManager.FLAG_LOCK; else -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK }); true } catch (_: Throwable) { false }
    private fun pictures(c: Context): List<Media> { val k = key ?: return emptyList(); val l = Media.load(c.contentResolver, false).filter { !it.video }; return when (k) { "favorites" -> l.filter { it.favorite }; else -> l.filter { it.bucket.toString() == k } } }
    fun change(c: Context): Boolean { val l = pictures(c); if (l.isEmpty()) return false; val last = Api.sp.getLong("aw_lastid", 0); val m = l.filter { it.id != last }.randomOrNull() ?: l[0]; if (!put(c, m.uri, Api.sp.getInt("aw_where", 2))) return false; Api.sp.edit().putLong("aw_lastid", m.id).putLong("aw_last", System.currentTimeMillis()).apply(); return true }
}

class WallTick : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { Api.init(c); val r = goAsync(); Thread { try { if (Walls.on && !Walls.change(c)) Api.sp.edit().putLong("aw_last", System.currentTimeMillis()).apply() } catch (_: Exception) { } finally { Walls.schedule(c); r.finish() } }.start() } }

class WallBoot : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (i.action != Intent.ACTION_BOOT_COMPLETED && i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return; Api.init(c); Walls.schedule(c); Power.plan(c) } }

class WallPage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Wallpaper"; override val tag = "wall"
    private fun left(ms: Long): String { val m = maxOf(0L, ms / 60_000); return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min" }
    override fun start() { box.removeAllViews(); val on = Walls.on
        box.addView(Ui.card(a).apply { gravity = Gravity.CENTER_HORIZONTAL; addView(Ui.label(a, if (on) "Next picture in" else "Automatic change", 14f, Ui.muted)); addView(Ui.bigNum(a, if (on) left(Walls.next() - System.currentTimeMillis()) else "Off", 38f, if (on) Ui.text else Ui.muted).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 14)) })
            addView(Ui.button(a, "Change now") { if (Walls.key == null) choose() else { a.toast("Changing…"); bg { val ok = Walls.change(a.applicationContext); ui { a.toast(if (ok) "The wallpaper changed" else "No pictures found in that album"); Walls.schedule(a); start() } } } }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2) }) })
        box.addView(Ui.card(a).apply { addView(optRow(a, "Change by itself", "", SwitchView(a, on) { v -> if (v && Walls.key == null) { start(); choose() } else { Api.sp.edit().putBoolean("aw_on", v).apply(); Walls.schedule(a); start() } })); addView(optRow(a, "Pictures from", Walls.name.ifEmpty { "No album yet" }, Ui.chip(a, "Choose", false) { choose() }))
            addView(Ui.label(a, "Every", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 8)) }); addView(flow(a).apply { for (m in Walls.EVERY) addView(Ui.chip(a, if (m < 1440) "${m / 60} h" else "1 day", Walls.every == m) { Api.sp.edit().putInt("aw_every", m).apply(); Walls.schedule(a); start() }) })
            addView(Ui.label(a, "Where", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 8)) }); addView(flow(a).apply { for ((i, s) in listOf("Home", "Lock", "Both").withIndex()) addView(Ui.chip(a, s, Api.sp.getInt("aw_where", 2) == i) { Api.sp.edit().putInt("aw_where", i).apply(); start() }) }) })
        if (try { a.packageManager.getPackageInfo("bd.shad.wallpaper", 0); true } catch (_: Exception) { false }) box.addView(Ui.card(a).apply { addView(Ui.label(a, "SYED Wallpaper is on this phone too. Turn the automatic change on in only one of the two, or they change each other's picture.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) }) }
    private fun choose() { Sheet(a, "Pictures from").apply { row("heart", "Favorites") { Walls.album(a, "favorites", "Favorites"); start() }; for (x in Lib.albums) if (!x.locked && x.items.any { !it.video }) row("folder", x.name, n(x.items.count { !it.video }, "photo")) { Walls.album(a, x.key, x.name); start() } }.show() }
}
