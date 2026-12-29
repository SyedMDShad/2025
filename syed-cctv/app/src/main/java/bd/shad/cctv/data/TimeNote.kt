package bd.shad.cctv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime

/** A time he wants saved: picked by hand after watching, downloaded later. */
data class TimeNote(
    val id: String, val serial: String, val ch: Int, val from: String, val to: String,
    val word: String = "", val jobs: List<String> = emptyList(), val done: Boolean = false,
    /** ticked in the list: goes with the next "Download" */
    val pick: Boolean = true,
) {
    val fromT: LocalDateTime get() = LocalDateTime.parse(from)
    val toT: LocalDateTime get() = LocalDateTime.parse(to)
    fun json(): JSONObject = JSONObject().put("id", id).put("serial", serial).put("ch", ch).put("from", from).put("to", to)
        .put("word", word).put("jobs", JSONArray(jobs)).put("done", done).put("pick", pick)
    companion object {
        fun of(o: JSONObject) = TimeNote(o.getString("id"), o.getString("serial"), o.getInt("ch"), o.getString("from"), o.getString("to"),
            o.optString("word"), o.optJSONArray("jobs")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            o.optBoolean("done"), o.optBoolean("pick", !o.optBoolean("done")))
    }
}
