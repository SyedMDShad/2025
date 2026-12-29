package bd.shad.map

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * Where the offline map lies on the phone. Read by the map and by the tools, which are two processes, so nothing is kept open or remembered here.
 *
 * files/bd/ready.json + v<N>/      the whole country
 * files/bd/parts.json + parts<N>/  some divisions: the same three files with zeros where a division is missing (data/divide.py)
 */
object MapFiles {
    /** [parts]: the divisions that are here (with "base"), null = the whole country */
    class Have(val dir: File, val version: Int, val date: String, val parts: Set<String>?)

    val NAMES = listOf("bd.map", "bd.graph", "bd.places")
    fun root(c: Context) = File(c.filesDir, "bd")

    fun have(c: Context): Have? = whole(c) ?: some(c)

    fun whole(c: Context): Have? = runCatching {
        val o = JSONObject(File(root(c), "ready.json").readText())
        val d = File(root(c), "v${o.getInt("version")}")
        if (NAMES.all { File(d, it).exists() }) Have(d, o.getInt("version"), o.optString("date"), null) else null
    }.getOrNull()

    fun some(c: Context): Have? = runCatching {
        val o = JSONObject(File(root(c), "parts.json").readText())
        val d = File(root(c), "parts${o.getInt("version")}")
        val l = o.getJSONArray("have")
        val p = (0 until l.length()).map { l.getString(it) }.toSet()
        if ("base" in p && NAMES.all { File(d, it).exists() }) Have(d, o.getInt("version"), o.optString("date"), p) else null
    }.getOrNull()

    fun file(c: Context, name: String): File? = have(c)?.let { File(it.dir, name) }?.takeIf { it.exists() }

    /** The small map that comes inside the app: main roads, rivers and towns. */
    @Synchronized fun overview(c: Context): File? {
        val f = File(c.filesDir, "overview.map")
        val stamp = File(c.filesDir, "overview.stamp")
        val ver = BuildConfig.VERSION_CODE.toString()
        if (f.exists() && stamp.exists() && stamp.readText() == ver) return f
        return try {
            val tmp = File(c.filesDir, "overview.${android.os.Process.myPid()}.tmp")
            c.assets.open("overview.map").use { i -> tmp.outputStream().use { i.copyTo(it) } }
            tmp.renameTo(f)
            stamp.writeText(ver)
            f
        } catch (e: Exception) {
            f.takeIf { it.exists() }
        }
    }
}

/** Which squares of the map (zoom 13) belong to which divisions; bit i = the i-th division of the list. */
class Squares(private val x0: Int, private val y0: Int, private val w: Int, private val h: Int, private val bits: ByteArray) {
    /** true when a tile is drawn completely from the divisions in [mask]; below zoom 12 everything is in the base */
    fun has(z: Int, x: Int, y: Int, mask: Int): Boolean {
        if (z < 12) return true
        if (z == 12) return (0..1).any { i -> (0..1).any { j -> at(x * 2 + i, y * 2 + j) and mask != 0 } }
        return at(x shr (z - 13), y shr (z - 13)) and mask != 0
    }
    private fun at(x: Int, y: Int) = if (x - x0 in 0 until w && y - y0 in 0 until h) bits[(y - y0) * w + x - x0].toInt() and 255 else 0

    companion object {
        fun parse(o: JSONObject) = Squares(o.getInt("x"), o.getInt("y"), o.getInt("w"), o.getInt("h"),
            GZIPInputStream(Base64.decode(o.getString("bits"), Base64.DEFAULT).inputStream()).use { it.readBytes() })
    }
}
