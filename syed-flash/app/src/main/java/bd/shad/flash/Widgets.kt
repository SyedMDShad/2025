package bd.shad.flash

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews

class FlashWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) { Torch.init(ctx); Widgets.updateAll(ctx) }
}

class FlashWidgetSmall : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) { Torch.init(ctx); Widgets.updateAll(ctx) }
}

/** Taps on the widgets land here. */
class WidgetAction : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        Torch.init(ctx)
        when (i.action) {
            Widgets.TOGGLE -> Flash.toggle(ctx)
            Widgets.UP -> Torch.step(true)
            Widgets.DOWN -> Torch.step(false)
        }
        Widgets.updateAll(ctx)
    }
}

object Widgets {
    const val TOGGLE = "bd.shad.flash.W_TOGGLE"
    const val UP = "bd.shad.flash.W_UP"
    const val DOWN = "bd.shad.flash.W_DOWN"

    private fun pi(ctx: Context, action: String, code: Int) = PendingIntent.getBroadcast(
        ctx, code, Intent(ctx, WidgetAction::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun updateAll(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx) ?: return
        val lit = Flash.isLit()
        val big = m.getAppWidgetIds(ComponentName(ctx, FlashWidget::class.java))
        if (big.isNotEmpty()) {
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            paint(v, lit)
            v.setTextViewText(R.id.state, if (lit) "On" else "Off")
            v.setTextViewText(R.id.level, if (Torch.maxLevel > 1) "Level ${Torch.level.value} of ${Torch.maxLevel}" else "Flashlight")
            v.setOnClickPendingIntent(R.id.toggle, pi(ctx, TOGGLE, 1))
            v.setOnClickPendingIntent(R.id.plus, pi(ctx, UP, 2))
            v.setOnClickPendingIntent(R.id.minus, pi(ctx, DOWN, 3))
            runCatching { m.updateAppWidget(big, v) }
        }
        val small = m.getAppWidgetIds(ComponentName(ctx, FlashWidgetSmall::class.java))
        if (small.isNotEmpty()) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_small)
            paint(v, lit)
            v.setOnClickPendingIntent(R.id.toggle, pi(ctx, TOGGLE, 4))
            runCatching { m.updateAppWidget(small, v) }
        }
    }

    private fun paint(v: RemoteViews, lit: Boolean) {
        v.setInt(R.id.toggle, "setBackgroundResource", if (lit) R.drawable.w_on else R.drawable.w_off)
        v.setImageViewResource(R.id.toggle, if (lit) R.drawable.w_glyph_on else R.drawable.w_glyph_off)
    }
}

/** The Quick Settings tile in the pull-down panel. Long press opens the app. */
class FlashTile : TileService() {
    private val watch: () -> Unit = { paint() }
    override fun onStartListening() { Torch.init(this); Torch.removeListener(watch); Torch.onChange(watch); paint() }
    override fun onStopListening() { Torch.removeListener(watch) }
    override fun onTileAdded() { Torch.init(this); paint() }
    override fun onClick() { Torch.init(this); Flash.toggle(this); paint() }
    override fun onDestroy() { Torch.removeListener(watch); super.onDestroy() }
    private fun paint() {
        val t = qsTile ?: return
        t.state = if (Flash.isLit()) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "SYED Torch"
        if (android.os.Build.VERSION.SDK_INT >= 29) t.subtitle = if (Torch.maxLevel > 1) "Level ${Torch.level.value}" else null
        t.updateTile()
    }
}

/** Picked for the side key double press: switches the light and closes at once. */
class ToggleActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Torch.init(this)
        Flash.toggle(this)
        Widgets.updateAll(this)
        finish()
        overridePendingTransition(0, 0)
    }
}
