package bd.shad.look

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAccessor
import java.util.Locale

/** 24 hours (18:10) or 12 hours (6:10 PM), for every time the app shows. Names of saved files do not change with it. */
object Clock {
    var h24 by mutableStateOf(true); private set
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun load(ctx: Context) { h24 = prefs(ctx).getBoolean("h24", true) }
    fun set(ctx: Context, on: Boolean) { h24 = on; prefs(ctx).edit().putBoolean("h24", on).apply() }
}

/** One way to write a time, in both clocks. */
class Shown(p24: String, p12: String) {
    private val a = DateTimeFormatter.ofPattern(p24, Locale.US); private val b = DateTimeFormatter.ofPattern(p12, Locale.US)
    fun format(t: TemporalAccessor): String = (if (Clock.h24) a else b).format(t)
}
