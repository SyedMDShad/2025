package bd.shad.pods

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

/** Home screen widget: left, right and case battery, plus noise control. */
class PodsWidget : AppWidgetProvider() {
    companion object {
        fun refresh(ctx: Context) {
            val m = AppWidgetManager.getInstance(ctx) ?: return
            val ids = runCatching { m.getAppWidgetIds(ComponentName(ctx, PodsWidget::class.java)) }.getOrNull() ?: return
            if (ids.isEmpty()) return
            ids.forEach { runCatching { m.updateAppWidget(it, views(ctx)) } }
        }

        private fun views(ctx: Context): RemoteViews {
            val s = PodsHub.state.value
            val v = RemoteViews(ctx.packageName, R.layout.widget_pods)
            fun put(text: Int, bar: Int, b: Batt) {
                v.setTextViewText(text, b.level?.let { "$it%" + if (b.chargingNow()) " ⚡" else if (!b.fresh() && b.at > 0) " · " + PodsHub.clock(b.at) else "" } ?: "–")
                v.setProgressBar(bar, 100, b.level ?: 0, false)
            }
            put(R.id.w_left, R.id.w_left_bar, s.left)
            put(R.id.w_right, R.id.w_right_bar, s.right)
            put(R.id.w_case, R.id.w_case_bar, s.case)
            v.setTextViewText(R.id.w_title, s.deviceName.ifBlank { s.model })
            v.setTextViewText(R.id.w_mode, when {
                s.full -> PodsHub.modeName(s.mode)
                s.connected -> "Connected"
                s.nearby -> "Nearby"
                else -> "Not connected"
            })
            v.setViewVisibility(R.id.w_mode_btn, if (s.full) View.VISIBLE else View.GONE)
            v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(ctx, 10,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE))
            v.setOnClickPendingIntent(R.id.w_mode_btn, PendingIntent.getBroadcast(ctx, 11,
                Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.MODE_NEXT), PendingIntent.FLAG_IMMUTABLE))
            return v
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { runCatching { appWidgetManager.updateAppWidget(it, views(context)) } }
        if (!PodsService.running) PodsService.start(context)
    }
}
