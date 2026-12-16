package bd.shad.health

import android.content.Context
import org.json.JSONArray

/** One medicine in the offline Bangla medicine guide (assets/medinfo.json). */
data class MedInfo(
    val generic: String,
    val brands: List<String>,
    val group: String,
    val use: String,
    val dose: String,
    val side: String,
    val warn: String
) {
    fun matches(q: String): Boolean {
        val t = q.trim().lowercase()
        if (t.isEmpty()) return true
        return generic.lowercase().contains(t) || brands.any { it.lowercase().contains(t) } ||
            group.lowercase().contains(t) || use.contains(t)
    }

    /** How closely a typed medicine name fits this entry (lower is better), or null when it doesn't. */
    fun score(name: String): Int? {
        val t = name.trim().lowercase()
        if (t.length < 2) return null
        if (generic.lowercase() == t || brands.any { it.lowercase() == t }) return 0
        if (generic.lowercase().startsWith(t) || brands.any { it.lowercase().startsWith(t) }) return 1
        if (t.startsWith(generic.lowercase()) || brands.any { t.startsWith(it.lowercase()) }) return 2
        return null
    }

    companion object {
        const val NOTE = "এই তথ্য শুধু জানার জন্য। ডাক্তারের দেওয়া প্রেসক্রিপশন মেনে চলুন।"

        fun load(ctx: Context): List<MedInfo> = runCatching {
            val a = JSONArray(ctx.assets.open("medinfo.json").bufferedReader().use { it.readText() })
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                val b = o.optJSONArray("brands")
                MedInfo(
                    o.getString("generic"),
                    if (b == null) emptyList() else (0 until b.length()).map { b.getString(it) },
                    o.optString("group"), o.optString("use"), o.optString("dose"), o.optString("side"), o.optString("warn")
                )
            }.sortedBy { it.generic.lowercase() }
        }.getOrDefault(emptyList())

        /** The guide entry that fits a medicine the user added, if any. */
        fun find(all: List<MedInfo>, name: String): Int? =
            all.indices.mapNotNull { i -> all[i].score(name)?.let { i to it } }.minByOrNull { it.second }?.first
    }
}
