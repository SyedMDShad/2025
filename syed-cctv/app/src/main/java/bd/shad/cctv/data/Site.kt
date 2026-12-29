package bd.shad.cctv

import org.json.JSONArray
import org.json.JSONObject

data class Cam(val ch: Int, val name: String, val w: Int = 0, val h: Int = 0, val noVideo: Boolean = false) {
    fun json() = JSONObject().put("ch", ch).put("name", name).put("w", w).put("h", h).put("nv", noVideo)
    companion object {
        fun of(o: JSONObject) = Cam(o.getInt("ch"), o.optString("name"), o.optInt("w"), o.optInt("h"), o.optBoolean("nv"))
    }
}

/** One recorder (DVR). Its password is stored encrypted. */
data class Site(
    val serial: String,
    val fullSerial: String,
    val model: String,
    val name: String,
    val ip: String,
    val http: Int = 80,
    val rtsp: Int = 554,
    val user: String = "admin",
    val passEnc: String = "",
    val cams: List<Cam> = emptyList(),
    val hidden: Set<Int> = emptySet(),
    val names: Map<Int, String> = emptyMap(),
) {
    val pass: String get() = Vault.dec(passEnc) ?: ""
    fun camName(ch: Int): String = names[ch] ?: cams.firstOrNull { it.ch == ch }?.name ?: "Camera $ch"
    fun shownCams(): List<Cam> = cams.filter { it.ch !in hidden }
    fun cam(ch: Int): Cam? = cams.firstOrNull { it.ch == ch }

    fun json(): JSONObject = JSONObject().put("serial", serial).put("full", fullSerial).put("model", model).put("name", name)
        .put("ip", ip).put("http", http).put("rtsp", rtsp).put("user", user).put("pass", passEnc)
        .put("cams", JSONArray().apply { cams.forEach { put(it.json()) } })
        .put("hidden", JSONArray().apply { hidden.forEach { put(it) } })
        .put("names", JSONObject().apply { names.forEach { (k, v) -> put(k.toString(), v) } })

    companion object {
        fun of(o: JSONObject): Site {
            val cams = o.optJSONArray("cams")?.let { a -> (0 until a.length()).map { Cam.of(a.getJSONObject(it)) } } ?: emptyList()
            val hidden = o.optJSONArray("hidden")?.let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() } ?: emptySet()
            val names = o.optJSONObject("names")?.let { n -> n.keys().asSequence().associate { it.toInt() to n.getString(it) } } ?: emptyMap()
            return Site(o.getString("serial"), o.optString("full"), o.optString("model"), o.optString("name"), o.optString("ip"),
                o.optInt("http", 80), o.optInt("rtsp", 554), o.optString("user", "admin"), o.optString("pass"), cams, hidden, names)
        }
    }
}

/** A paired sharing phone (the phone kept on a recorder's Wi-Fi). Its code is stored encrypted. */
data class Link(val id: String, val name: String, val codeEnc: String, val serials: List<String> = emptyList()) {
    val code: String get() = Vault.dec(codeEnc) ?: ""
    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("code", codeEnc)
        .put("serials", JSONArray().apply { serials.forEach { put(it) } })
    companion object {
        fun of(o: JSONObject) = Link(o.getString("id"), o.optString("name"), o.optString("code"),
            o.optJSONArray("serials")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList())
    }
}
