package com.shad.photosearch

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.shad.syed.core.*

/** the buttons on the home screen: one touch starts, the next one stops */
open class CaptureWidget : AppWidgetProvider() {
    companion object { private val ALL = listOf(Triple(CaptureWidget::class.java, "video", "●  Video"), Triple(SoundWidget::class.java, "audio", "●  Audio"), Triple(ShotWidget::class.java, "shot", "Screenshot"))
        fun draw(c: Context) { for ((i, x) in ALL.withIndex()) try { val (cls, k, word) = x; val m = AppWidgetManager.getInstance(c); val ids = m.getAppWidgetIds(ComponentName(c, cls)); if (ids.isEmpty()) continue; val runs = Capture.running && k != "shot" && (Capture.kind == "video") == (k == "video"); val v = RemoteViews(c.packageName, R.layout.capture_widget); v.setTextViewText(R.id.cap_btn, if (runs) "■  Stop" else word)
            v.setOnClickPendingIntent(R.id.cap_btn, PendingIntent.getActivity(c, 46 + i * 100, Intent(c, CaptureStart::class.java).putExtra("kind", k).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)); m.updateAppWidget(ids, v) } catch (_: Exception) { } }
        fun pin(c: Context, cls: Class<*>) = try { val m = AppWidgetManager.getInstance(c); m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(c, cls), null, null) } catch (_: Exception) { false } }
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { Api.init(c); draw(c) }
}

class SoundWidget : CaptureWidget()

class ShotWidget : CaptureWidget()
