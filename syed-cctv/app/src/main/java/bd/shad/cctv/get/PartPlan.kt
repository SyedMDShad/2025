package bd.shad.cctv

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.ceil
import kotlin.math.roundToLong

/** A few minutes of a clip, downloaded on its own. A finished part stays on the phone, so nothing is fetched twice. */
class Part(val i: Int, val a: LocalDateTime, val b: LocalDateTime, dir: File) {
    val secs: Double = Duration.between(a, b).toMillis() / 1000.0
    val file = File(dir, "p$i.part")
    val tmp = File(dir, "p$i.tmp")
    /** Seconds of video here so far, and its size. */
    @Volatile var got = 0.0
    @Volatile var bytes = 0L
    @Volatile var done = false

    init { if (file.exists()) { done = true; got = secs; bytes = file.length() } }

    fun finish() {
        if (!tmp.renameTo(file)) throw IOException("Can't save on this phone")
        got = secs; bytes = file.length(); done = true
    }

    /** Nothing was recorded in this part. */
    fun finishEmpty() { tmp.delete(); file.createNewFile(); got = secs; bytes = 0; done = true }
}

/** How a clip is cut into parts. It is kept beside the parts, so a stopped download goes on with the same ones. */
class PartPlan(val dir: File, val parts: List<Part>) {
    val total = parts.sumOf { it.secs }

    companion object {
        /** Seconds each part runs on into the next one, for the exact join. */
        const val OVER = 8L

        fun load(dir: File, from: String, to: String): PartPlan? = runCatching {
            val o = JSONObject(File(dir, "plan.json").readText())
            if (o.getString("from") != from || o.getString("to") != to) return null
            val a = o.getJSONArray("parts")
            PartPlan(dir, List(a.length()) { i -> a.getJSONArray(i).let { Part(i, LocalDateTime.parse(it.getString(0)), LocalDateTime.parse(it.getString(1)), dir) } })
        }.getOrNull()

        fun make(dir: File, segs: List<Seg>, from: LocalDateTime, to: LocalDateTime): PartPlan {
            dir.mkdirs(); dir.listFiles()?.forEach { it.delete() }
            val cuts = cut(segs, from, to)
            File(dir, "plan.json").writeText(JSONObject().put("from", from.toString()).put("to", to.toString())
                .put("parts", JSONArray().apply { cuts.forEach { put(JSONArray().put(it.first.toString()).put(it.second.toString())) } }).toString())
            return PartPlan(dir, cuts.mapIndexed { i, c -> Part(i, c.first, c.second, dir) })
        }

        /** Cuts the recorded time between [from] and [to] into parts of 1 to 5 minutes, never across a longer gap. */
        fun cut(segs: List<Seg>, from: LocalDateTime, to: LocalDateTime): List<Pair<LocalDateTime, LocalDateTime>> {
            val ranges = ArrayList<Pair<LocalDateTime, LocalDateTime>>()
            for (s in segs.sortedBy { it.start }) {
                val last = ranges.lastOrNull()
                val a = maxOf(s.start, from, last?.second ?: from); val b = minOf(s.end, to)
                if (!a.isBefore(b)) continue
                // Short recordings that follow each other at once (motion recording) count as one.
                val short = last != null && (Duration.between(last.first, last.second).seconds < 240 || Duration.between(a, b).seconds < 240)
                if (last != null && short && Duration.between(last.second, a).seconds <= 2) ranges[ranges.lastIndex] = last.first to b
                else ranges += a to b
            }
            val total = ranges.sumOf { Duration.between(it.first, it.second).seconds }
            val want = (total / 8.0).coerceIn(60.0, 300.0)
            val out = ArrayList<Pair<LocalDateTime, LocalDateTime>>()
            for ((a, b) in ranges) {
                val len = Duration.between(a, b).toMillis() / 1000.0
                val n = ceil(len / want - 0.2).toInt().coerceAtLeast(1)
                var t = a
                for (k in 1..n) { val e = if (k == n) b else a.plusSeconds((len * k / n).roundToLong()); out += t to e; t = e }
            }
            return out
        }
    }
}
