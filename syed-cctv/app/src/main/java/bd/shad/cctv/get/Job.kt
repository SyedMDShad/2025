package bd.shad.cctv

import org.json.JSONObject
import java.time.LocalDateTime

data class Job(
    val id: String, val serial: String, val ch: Int, val siteName: String, val camName: String,
    val from: String, val to: String,
    val state: String = "wait", // wait, run, convert, done, fail, pause, hold (link lost, goes on when the app opens)
    val bytes: Long = 0, val total: Long = 0, val progress: Float = 0f,
    val uri: String = "", val file: String = "", val err: String = "",
    val info: String = "",
    /** "phone" or "drive" */
    val dest: String = "phone",
    /** Drive upload: "" none, "wait", "run", "done", "fail" */
    val up: String = "", val upErr: String = "", val upSession: String = "", val upPct: Float = 0f,
    // Only while it runs, never saved: how full each part is, how many come at once, "wifi", "far" or "down", seconds of video a second
    val parts: List<Float> = emptyList(), val active: Int = 0, val link: String = "", val speed: Float = 0f,
) {
    val fromT: LocalDateTime get() = LocalDateTime.parse(from)
    val toT: LocalDateTime get() = LocalDateTime.parse(to)
    fun json(): JSONObject = JSONObject().put("id", id).put("serial", serial).put("ch", ch).put("site", siteName).put("cam", camName)
        .put("from", from).put("to", to).put("state", state).put("bytes", bytes).put("total", total)
        .put("uri", uri).put("file", file).put("err", err)
        .put("dest", dest).put("up", up).put("upErr", upErr).put("upSession", upSession)
    companion object {
        fun of(o: JSONObject) = Job(o.getString("id"), o.getString("serial"), o.getInt("ch"), o.optString("site"), o.optString("cam"),
            o.getString("from"), o.getString("to"), o.optString("state", "wait"), o.optLong("bytes"), o.optLong("total"), 0f,
            o.optString("uri"), o.optString("file"), o.optString("err"), "",
            o.optString("dest", "phone"), o.optString("up"), o.optString("upErr"), o.optString("upSession"))
    }
}
