package bd.shad.weather

import android.content.Context
import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import bd.shad.map.tools.WeatherActivity
import com.shad.syed.core.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Weather {
    fun desc(code: Int) = when (code) { 0 -> "Clear"; 1 -> "Mostly clear"; 2 -> "Partly cloudy"; 3 -> "Cloudy"; 45, 48 -> "Fog"; 51, 53, 55 -> "Drizzle"; 56, 57 -> "Freezing drizzle"
        61 -> "Light rain"; 63 -> "Rain"; 65 -> "Heavy rain"; 66, 67 -> "Freezing rain"; 71, 73, 75, 77 -> "Snow"; 80 -> "Rain showers"; 81 -> "Heavy showers"; 82 -> "Violent showers"
        85, 86 -> "Snow showers"; 95 -> "Thunderstorm"; 96, 99 -> "Thunderstorm with hail"; else -> "-" }
    /** downloads the forecast for where you are and keeps the last one */
    fun fetch(ctx: Context): JSONObject? {
        val (la, lo) = Loc.where(ctx, "loc_weather")
        val u = "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,precipitation".format(Locale.US, la, lo) +
            "&hourly=temperature_2m,precipitation_probability,precipitation,weather_code,wind_gusts_10m&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,sunrise,sunset&timezone=auto&forecast_days=7"
        val j = try { val c = URL(u).openConnection() as HttpURLConnection; c.connectTimeout = 10000; c.readTimeout = 15000; JSONObject(c.inputStream.use { it.readBytes().decodeToString() }) } catch (_: Exception) { return null }
        j.put("fetched", System.currentTimeMillis()).put("place", Loc.choice("loc_weather")); Store.write(ctx, "weather", j); return j
    }
    fun cached(ctx: Context): JSONObject? = Store.read(ctx, "weather").takeIf { it.has("current") }
    /** looks at the next 3 hours and warns once per kind of danger every 6 hours */
    fun checkAlerts(ctx: Context) {
        if (!Api.sp.getBoolean("w_alert", true)) return
        val j = fetch(ctx) ?: return; val h = j.optJSONObject("hourly") ?: return
        val times = h.optJSONArray("time") ?: return; val now = SimpleDateFormat("yyyy-MM-dd'T'HH:00", Locale.US).format(Date())
        var i0 = 0; for (i in 0 until times.length()) if (times.getString(i) >= now) { i0 = i; break }
        val warns = ArrayList<Pair<String, String>>()
        for (i in i0 until minOf(i0 + 3, times.length())) {
            val code = h.getJSONArray("weather_code").optInt(i); val rain = h.getJSONArray("precipitation").optDouble(i); val gust = h.getJSONArray("wind_gusts_10m").optDouble(i); val temp = h.getJSONArray("temperature_2m").optDouble(i)
            val at = times.getString(i).substringAfter('T')
            if (code >= 95) warns += "storm" to "Thunderstorm expected around $at"
            if (rain >= 7.5) warns += "rain" to "Heavy rain (%.0f mm) around %s".format(rain, at)
            if (gust >= 60) warns += "wind" to "Strong wind gusts %.0f km/h around %s".format(gust, at)
            if (temp >= 38) warns += "heat" to "Very hot: %.0f°C around %s".format(temp, at)
        }
        for ((k, msg) in warns.distinctBy { it.first }) {
            val key = "w_last_$k"; if (System.currentTimeMillis() - Api.sp.getLong(key, 0) < 6 * 3600_000L) continue
            Api.sp.edit().putLong(key, System.currentTimeMillis()).apply()
            toolNotify(ctx, "weather", "Weather alerts", 80 + k.hashCode() % 10, "Weather alert", msg, true, Intent(ctx, WeatherActivity::class.java), android.R.drawable.stat_sys_warning)
        }
    }
}

class WeatherScreen(private val a: Host) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private val now = Ui.card(a); private val hours = Ui.card(a); private val days = Ui.card(a); private val set = Ui.card(a)
    init { box.addView(now); box.addView(hours); box.addView(days); box.addView(set) }
    private fun draw(j: JSONObject?) {
        now.removeAllViews(); hours.removeAllViews(); days.removeAllViews(); set.removeAllViews()
        if (j == null) { now.addView(Ui.label(a, "Loading weather…", 13f, Ui.muted)); return }
        val c = j.getJSONObject("current")
        now.addView(Ui.label(a, "Now · " + Loc.label("loc_weather").substringBefore(','), 17f, Ui.text, true))
        now.addView(Ui.label(a, "%.0f°C".format(c.optDouble("temperature_2m")), 44f, Ui.text, true))
        now.addView(thin(a, Weather.desc(c.optInt("weather_code")) + " · feels %.0f°C · humidity %d%% · wind %.0f km/h".format(c.optDouble("apparent_temperature"), c.optInt("relative_humidity_2m"), c.optDouble("wind_speed_10m")), 13f))
        now.addView(thin(a, "Updated " + ago(j.optLong("fetched")), 11f, Ui.muted))
        val h = j.getJSONObject("hourly"); val t = h.getJSONArray("time"); val nowS = SimpleDateFormat("yyyy-MM-dd'T'HH:00", Locale.US).format(Date())
        hours.addView(Ui.title(a, "Next 12 hours"))
        val row = hbox(a); var n = 0
        for (i in 0 until t.length()) { if (t.getString(i) < nowS || n >= 12) continue; n++
            row.addView(vbox(a).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 8), 0, Ui.dp(a, 8), 0)
                addView(thin(a, t.getString(i).substringAfter('T'), 11f, Ui.muted)); addView(Ui.label(a, "%.0f°".format(h.getJSONArray("temperature_2m").optDouble(i)), 15f, Ui.text, true))
                addView(thin(a, "${h.getJSONArray("precipitation_probability").optInt(i)}%", 11f, 0xFF5AA9FF.toInt())) }) }
        hours.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(row) })
        val d = j.getJSONObject("daily"); val dt = d.getJSONArray("time")
        days.addView(Ui.title(a, "7 days"))
        for (i in 0 until dt.length()) days.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 5), 0, Ui.dp(a, 5))
            val day = java.time.LocalDate.parse(dt.getString(i)).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)
            addView(thin(a, if (i == 0) "Today" else day, 13f).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 56), -2) })
            addView(thin(a, Weather.desc(d.getJSONArray("weather_code").optInt(i)), 13f).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            addView(thin(a, "${d.getJSONArray("precipitation_probability_max").optInt(i)}%  ", 12f, 0xFF5AA9FF.toInt()))
            addView(thin(a, "%.0f° / %.0f°".format(d.getJSONArray("temperature_2m_max").optDouble(i), d.getJSONArray("temperature_2m_min").optDouble(i)), 13f)) })
        val on = Api.sp.getBoolean("w_alert", true)
        set.addView(hbox(a).apply { addView(vbox(a).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); addView(Ui.label(a, "Weather alerts", 14f, Ui.text, true)); addView(thin(a, "Storm, heavy rain, strong wind, heat · checked every hour", 11f, Ui.muted)) })
            addView(Ui.chip(a, if (on) "On" else "Off", on) { Api.sp.edit().putBoolean("w_alert", !on).apply(); draw(j) }) })
        set.addView(thin(a, "Forecast: Open-Meteo.com, CC BY 4.0", 11f, Ui.muted))
        set.addView(Loc.picker(a, "loc_weather") { draw(null); bg { val f = Weather.fetch(a); ui { draw(f ?: Weather.cached(a)) } } })
    }
    override fun start() { draw(Weather.cached(a)?.takeIf { it.optString("place") == Loc.choice("loc_weather") }); bg { val j = Weather.fetch(a); ui { if (j != null) draw(j) else if (Weather.cached(a) == null) { now.removeAllViews(); now.addView(Ui.label(a, "Could not load weather. Check the internet.", 13f, Ui.muted)) } } } }
}

