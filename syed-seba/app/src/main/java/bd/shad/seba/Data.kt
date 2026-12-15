package bd.shad.seba

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

const val DATA_URL = "https://raw.githubusercontent.com/SyedMDShad/2025/seba/syed-seba/data/data.json"

data class Station(val en: String, val bn: String)
data class Label(val label: String, val value: String)
data class Link(val title: String, val url: String)
data class Metro(
    val line: String, val stations: List<Station>, val fares: List<List<Int?>>,
    val fareRule: String, val fareMissing: String, val passDiscount: Int,
    val hours: List<Label>, val hoursSource: String, val rules: List<String>, val links: List<Link>
)
data class ChartStop(val en: String, val bn: String, val km: Double, val fare: Int?)
data class ChartRoute(val code: String, val name: String, val nameBn: String, val stops: List<ChartStop>)
data class OpRoute(val name: String, val nameBn: String, val stops: List<String>)
data class FranchiseRoute(val name: String, val company: String, val via: List<String>, val type: String, val km: String, val note: String)
data class Bus(
    val fareRule: String, val fareSource: String, val routesSource: String, val notice: String,
    val chartSource: String, val home: String, val chart: List<ChartRoute>, val routes: List<OpRoute>,
    val franchiseInfo: List<Label>, val franchise: List<FranchiseRoute>,
    val names: Map<String, String> = emptyMap()
)
data class Fee(val item: String, val tk: String)
data class Service(
    val id: String, val category: String, val title: String, val description: String, val url: String,
    val steps: List<String>, val documents: List<String>, val fees: List<Fee>, val helpline: String, val source: String
)
data class Helpline(val number: String, val purpose: String)
data class SebaData(
    val version: Int, val checked: String, val metro: Metro, val bus: Bus,
    val services: List<Service>, val helplines: List<Helpline>
)

private fun JSONObject.s(k: String) = if (isNull(k)) "" else optString(k, "")
private fun JSONArray?.objs(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
private fun JSONArray?.strs(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }
private fun JSONObject.links(k: String) = optJSONArray(k).objs().map { Link(it.s("title"), it.s("url")) }
private fun JSONObject.fees(k: String) = optJSONArray(k).objs().map { Fee(it.s("item"), it.s("tk")) }
private fun JSONObject.anyStr(k: String): String = when (val v = opt(k)) {
    null, JSONObject.NULL -> ""
    is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
    else -> v.toString()
}

fun parseData(text: String): SebaData {
    val o = JSONObject(text)
    val m = o.getJSONObject("metro")
    val fares = m.getJSONArray("fares").let { a ->
        (0 until a.length()).map { i ->
            val row = a.getJSONArray(i)
            (0 until row.length()).map { j -> if (row.isNull(j)) null else row.getInt(j) }
        }
    }
    val metro = Metro(
        m.s("line"), m.getJSONArray("stations").objs().map { Station(it.s("en"), it.s("bn")) }, fares,
        m.s("fareRule"), m.s("fareMissing"), m.optInt("passDiscount", 0),
        m.optJSONArray("hours").objs().map { Label(it.s("label"), it.s("value")) }, m.s("hoursSource"),
        m.optJSONArray("rules").strs(), m.links("links")
    )
    val b = o.getJSONObject("bus")
    val chart = b.optJSONArray("chart").objs().map { c ->
        ChartRoute(c.s("code"), c.s("name"), c.s("nameBn"), c.getJSONArray("stops").objs().map {
            ChartStop(it.s("en"), it.s("bn"), it.optDouble("km", 0.0), if (it.isNull("fare")) null else it.optInt("fare"))
        })
    }
    val routes = b.optJSONArray("routes").objs().map { OpRoute(it.s("name"), it.s("nameBn"), it.getJSONArray("stops").strs()) }
    val fr = b.optJSONObject("franchise")
    val frInfo = mutableListOf<Label>()
    val frRoutes = mutableListOf<FranchiseRoute>()
    if (fr != null) {
        listOf("start_date" to "Started", "scheme" to "System", "plan" to "Plan", "route_numbers" to "Route numbers",
            "colours" to "Colours", "fares" to "Fares").forEach { (k, l) -> if (fr.s(k).isNotBlank()) frInfo += Label(l, fr.s(k)) }
        fr.optJSONArray("routes").objs().forEach {
            frRoutes += FranchiseRoute(it.s("name"), it.s("company"), it.optJSONArray("via").strs(), it.s("type"), it.anyStr("km"), it.s("note"))
        }
    }
    val bus = Bus(b.s("fareRule"), b.s("fareSource"), b.s("routesSource"), b.s("notice"), b.s("chartSource"),
        b.s("home").ifBlank { "Airport" }, chart, routes, frInfo, frRoutes,
        b.optJSONObject("names")?.let { n -> n.keys().asSequence().associateWith { n.optString(it) } } ?: emptyMap())
    val g = o.getJSONObject("govt")
    val services = g.getJSONArray("services").objs().map {
        Service(it.s("id"), it.s("category"), it.s("title"), it.s("description"), it.s("url"),
            it.optJSONArray("steps").strs(), it.optJSONArray("documents").strs(), it.fees("fees"), it.s("helpline"), it.s("source"))
    }
    val helplines = g.optJSONArray("helplines").objs().map { Helpline(it.anyStr("number"), it.s("purpose")) }
    return SebaData(o.optInt("version", 0), o.s("checked"), metro, bus, services, helplines)
}

/** Data lives in the app's own storage, so it survives every app update. */
class DataStore(private val ctx: Context) {
    private val file = File(ctx.filesDir, "data.json")
    val prefs = ctx.getSharedPreferences("seba", Context.MODE_PRIVATE)

    private fun bundled(): String = ctx.assets.open("data.json").bufferedReader().use { it.readText() }

    fun load(): SebaData {
        val base = parseData(bundled())
        if (file.exists()) {
            runCatching { parseData(file.readText()) }.getOrNull()?.let { if (it.version >= base.version) return it }
        }
        return base
    }

    var autoUpdate: Boolean
        get() = prefs.getBoolean("auto", true)
        set(v) { prefs.edit().putBoolean("auto", v).apply() }

    var lastCheck: Long
        get() = prefs.getLong("lastCheck", 0L)
        set(v) { prefs.edit().putLong("lastCheck", v).apply() }

    /** Returns the new data if a newer version was downloaded, null if already up to date. Throws on network error. */
    fun fetchNewer(current: Int): SebaData? {
        val conn = URL("$DATA_URL?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
        conn.connectTimeout = 15000; conn.readTimeout = 30000
        conn.setRequestProperty("Cache-Control", "no-cache")
        try {
            if (conn.responseCode != 200) error("Server answered ${conn.responseCode}")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val d = parseData(text)
            lastCheck = System.currentTimeMillis()
            if (d.version <= current) return null
            val tmp = File(ctx.filesDir, "data.json.tmp")
            tmp.writeText(text)
            tmp.renameTo(file)
            return d
        } finally { conn.disconnect() }
    }
}
