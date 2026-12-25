package bd.shad.steps

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.*
import android.os.Bundle
import android.widget.RemoteViews
import bd.shad.map.R
import com.shad.syed.core.*
import java.time.LocalDate

/** Two boxes for the home screen: today's ring, and today with the last 7 days. */
object Widgets {
    private var last = 0L; private var waits = false
    /** at most once a minute, and only when a box is on the home screen */
    fun soon(c: Context) { val t = android.os.SystemClock.elapsedRealtime(); if (t - last > 60_000) now(c) else if (!waits) { waits = true; Count.h.postDelayed({ waits = false; now(c) }, 61_000 - (t - last)) } }
    fun now(c: Context) { last = android.os.SystemClock.elapsedRealtime(); try { val m = AppWidgetManager.getInstance(c) ?: return; for (k in listOf(RingWidget::class.java, WeekWidget::class.java)) for (id in m.getAppWidgetIds(ComponentName(c, k))) one(c, m, id, k == WeekWidget::class.java) } catch (_: Exception) { } }
    fun one(c: Context, m: AppWidgetManager, id: Int, week: Boolean) {
        val o = m.getAppWidgetOptions(id); val d = c.resources.displayMetrics.density; val w = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: if (week) 250 else 130).coerceIn(60, 420); val h = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).takeIf { it > 0 } ?: 130).coerceIn(50, 260); val s = minOf(d, 2.6f)
        val v = RemoteViews(c.packageName, R.layout.widget); v.setImageViewBitmap(R.id.pic, draw(w.toFloat(), h.toFloat(), s, week)); v.setContentDescription(R.id.pic, "${Fmt.n(Count.today())} steps today")
        v.setOnClickPendingIntent(R.id.pic, PendingIntent.getActivity(c, 20, launchIntent(c).putExtra("tab", "0"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)); m.updateAppWidget(id, v)
    }
    fun draw(w: Float, h: Float, s: Float, week: Boolean): Bitmap {
        val b = Bitmap.createBitmap((w * s).toInt(), (h * s).toInt(), Bitmap.Config.ARGB_8888); val c = Canvas(b); c.scale(s, s); val p = Draw.paint(); val k = AppTheme.look!!; val t = Count.today(); val g = Body.goal(); val L = Paint.Align.LEFT
        p.color = k.solid; c.drawRoundRect(0f, 0f, w, h, 24f, 24f, p); val m = if (minOf(w, h) < 90) 11f else 16f; val lw = if (week) minOf(w * 0.36f, 130f) else w - 2 * m
        val tall = h >= 105; val big = minOf(if (tall) 38f else h * 0.36f, lw * 0.4f); val y0 = if (tall) (h - (big + 62)) / 2 else (h - (big + 15)) / 2
        Draw.text(c, Fmt.n(t), m, y0 + big * 0.82f, big, k.text, lw, Draw.bold, L)
        if (tall) { Draw.text(c, "steps", m, y0 + big + 11, 12.5f, k.muted, lw, al = L); Draw.text(c, Body.km(t), m, y0 + big + 33, 16f, k.accent, lw, Draw.bold, L) }
        val yb = if (tall) y0 + big + 48 else y0 + big + 5; Draw.meter(c, m, yb, m + lw, yb + if (tall) 10f else 8f, (t / g).toFloat())
        if (week) { val x0 = m + lw + 16; val cw = (w - x0 - m + 4) / 7; val top = m; val bot = h - m - 13; val l = (6L downTo 0L).map { LocalDate.now().minusDays(it) }; val mx = maxOf(1.0, l.maxOf { Count.of(it) })
            for ((i, d) in l.withIndex()) { val x = x0 + cw * (i + 0.5f); val v = Count.of(d); val bw = minOf(cw * 0.68f, 20f); val q = Draw.paint(); q.color = k.track; c.drawRoundRect(x - bw / 2, top, x + bw / 2, bot, 5f, 5f, q); val z = if (v >= Body.goal(d)) Themes.hit else Themes.plain; if (v > 0) Draw.bar(c, x - bw / 2, bot - maxOf(3f, ((bot - top) * v / mx).toFloat()), x + bw / 2, bot, 5f, z.first, z.second); Draw.text(c, Fmt.wd(d).take(2), x, h - m, 10.5f, if (i == 6) k.accent else k.muted) } }
        return b
    }
}
abstract class BoxWidget(private val week: Boolean) : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { Count.init(c); for (i in ids) Widgets.one(c, m, i, week) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) { Count.init(c); Widgets.one(c, m, id, week) }
}
class RingWidget : BoxWidget(false)
class WeekWidget : BoxWidget(true)
