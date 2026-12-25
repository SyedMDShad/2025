package bd.shad.cloud

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** One stored piece of a file. store = which account/channel holds it, ref = message id or Drive file id. */
data class Part(val store: String, val ref: String, val size: Long) {
    fun json(): JSONObject = JSONObject().put("s", store).put("r", ref).put("z", size)
    companion object { fun from(o: JSONObject) = Part(o.getString("s"), o.getString("r"), o.getLong("z")) }
}

/** A file or folder. Names, sizes and keys live only here, inside the encrypted index. */
data class Node(
    val id: String,
    val parent: String,          // "" = top level
    val name: String,
    val folder: Boolean,
    val size: Long = 0,
    val mime: String = "",
    val created: Long = System.currentTimeMillis(),
    val modified: Long = created,
    val enc: Boolean = true,     // encrypted pieces (false = plain copy, Google Drive only)
    val key: String = "",        // file key, base64
    val nonce: String = "",      // nonce prefix, base64
    val seg: Int = Seg.SIZE,
    val parts: List<Part> = emptyList(),
    val origin: String = "",     // where an auto-backup copy came from
) {
    val kind: Kind get() = if (folder) Kind.FOLDER else Kind.of(name, mime)

    fun json(): JSONObject = JSONObject().put("id", id).put("p", parent).put("n", name).put("f", folder).put("z", size)
        .put("m", mime).put("c", created).put("t", modified).put("e", enc).put("k", key).put("nc", nonce).put("sg", seg)
        .put("o", origin).put("pt", JSONArray().apply { parts.forEach { put(it.json()) } })

    companion object {
        fun from(o: JSONObject): Node {
            val pa = o.optJSONArray("pt") ?: JSONArray()
            return Node(o.getString("id"), o.optString("p"), o.getString("n"), o.optBoolean("f"), o.optLong("z"),
                o.optString("m"), o.optLong("c"), o.optLong("t"), o.optBoolean("e", true), o.optString("k"),
                o.optString("nc"), o.optInt("sg", Seg.SIZE), List(pa.length()) { Part.from(pa.getJSONObject(it)) }, o.optString("o"))
        }
        fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(20)
    }
}

enum class Kind(val label: String) {
    FOLDER("Folders"), IMAGE("Photos"), VIDEO("Videos"), AUDIO("Audio"), PDF("PDF"), DOC("Documents"), ARCHIVE("Archives"), APK("Apps"), OTHER("Other");

    companion object {
        fun of(name: String, mime: String): Kind {
            val ext = name.substringAfterLast('.', "").lowercase()
            return when {
                mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp") -> IMAGE
                mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "3gp", "webm", "avi", "m4v") -> VIDEO
                mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac", "amr") -> AUDIO
                mime == "application/pdf" || ext == "pdf" -> PDF
                ext == "apk" -> APK
                ext in setOf("zip", "rar", "7z", "tar", "gz", "xz") -> ARCHIVE
                mime.startsWith("text/") || ext in setOf("txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "odt", "rtf", "json", "md") -> DOC
                else -> OTHER
            }
        }
    }
}

data class Totals(val files: Int, val folders: Int, val bytes: Long, val parts: Int, val byKind: Map<Kind, Pair<Int, Long>>)

/** The whole file tree of one section (Telegram or Google Drive). Kept encrypted on the phone and in the cloud. */
class CloudIndex(nodes: Collection<Node> = emptyList(), var version: Long = 0) {
    private val map = LinkedHashMap<String, Node>().apply { nodes.forEach { put(it.id, it) } }

    val all: Collection<Node> get() = map.values
    operator fun get(id: String): Node? = map[id]
    val size get() = map.size

    fun children(parent: String): List<Node> = map.values.filter { it.parent == parent }

    fun path(id: String): List<Node> {
        val out = ArrayList<Node>()
        var cur = map[id]; var guard = 0
        while (cur != null && guard++ < 200) { out.add(0, cur); cur = map[cur.parent] }
        return out
    }

    /** Folder and everything inside it. */
    fun subtree(id: String): List<Node> {
        val out = ArrayList<Node>(); val stack = ArrayDeque<String>().apply { add(id) }
        while (stack.isNotEmpty()) {
            val n = map[stack.removeLast()] ?: continue
            out.add(n)
            if (n.folder) map.values.filter { it.parent == n.id }.forEach { stack.add(it.id) }
        }
        return out
    }

    fun search(q: String, under: String = ""): List<Node> {
        val t = q.trim().lowercase(); if (t.isEmpty()) return emptyList()
        val words = t.split(Regex("\\s+"))
        val inside = if (under.isEmpty()) null else subtree(under).map { it.id }.toHashSet()
        return map.values.filter { n -> words.all { n.name.lowercase().contains(it) } && (inside == null || n.id in inside) && n.id != under }
    }

    /** A name that does not clash with another item in the same folder: "photo.jpg" becomes "photo (2).jpg". */
    fun freeName(parent: String, name: String, except: String = ""): String {
        val taken = map.values.filter { it.parent == parent && it.id != except }.map { it.name.lowercase() }.toHashSet()
        if (name.lowercase() !in taken) return name
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val base = name.substring(0, dot); val ext = name.substring(dot)
        var i = 2
        while ("$base ($i)$ext".lowercase() in taken) i++
        return "$base ($i)$ext"
    }

    fun put(n: Node) { map[n.id] = n; version++ }
    fun remove(ids: Collection<String>) { ids.forEach { map.remove(it) }; version++ }

    fun folderByName(parent: String, name: String): Node? = map.values.firstOrNull { it.folder && it.parent == parent && it.name.equals(name, true) }

    /** Finds or makes a folder path like "Auto backup/Camera". Returns the last folder's id. */
    fun ensurePath(parent: String, segments: List<String>): String {
        var cur = parent
        for (s in segments.filter { it.isNotBlank() }) {
            cur = (folderByName(cur, s) ?: Node(Node.newId(), cur, s, true).also { put(it) }).id
        }
        return cur
    }

    /** True if [target] is [id] itself or inside it (a folder can't be moved into itself). */
    fun isInside(target: String, id: String): Boolean = path(target).any { it.id == id }

    fun totals(): Totals {
        val by = HashMap<Kind, Pair<Int, Long>>()
        var files = 0; var folders = 0; var bytes = 0L; var parts = 0
        for (n in map.values) {
            if (n.folder) { folders++; continue }
            files++; bytes += n.size; parts += n.parts.size
            val k = n.kind; val p = by[k] ?: (0 to 0L); by[k] = (p.first + 1) to (p.second + n.size)
        }
        return Totals(files, folders, bytes, parts, by)
    }

    fun toJson(): JSONObject = JSONObject().put("v", 1).put("ver", version)
        .put("nodes", JSONArray().apply { map.values.forEach { put(it.json()) } })

    /** gzip(JSON) sealed with the master key. */
    fun seal(master: ByteArray, space: String): ByteArray {
        val bo = ByteArrayOutputStream()
        GZIPOutputStream(bo).use { it.write(toJson().toString().toByteArray()) }
        return Crypto.seal(master, bo.toByteArray(), "syc-index:$space")
    }

    fun copy() = CloudIndex(map.values.toList(), version)

    companion object {
        fun fromJson(o: JSONObject): CloudIndex {
            val a = o.optJSONArray("nodes") ?: JSONArray()
            return CloudIndex(List(a.length()) { Node.from(a.getJSONObject(it)) }, o.optLong("ver"))
        }

        fun open(master: ByteArray, space: String, blob: ByteArray): CloudIndex {
            val z = Crypto.open(master, blob, "syc-index:$space")
            val txt = GZIPInputStream(ByteArrayInputStream(z)).use { it.readBytes() }.toString(Charsets.UTF_8)
            return fromJson(JSONObject(txt))
        }
    }
}

/**
 * The index file kept in the cloud: "SYCIDX1\n" + vault header JSON + "\n" + sealed index.
 * The header (salt and the wrapped master key, never the code) lets a new phone open it with only the lock code.
 */
object IndexFile {
    private val MAGIC = "SYCIDX1\n".toByteArray()

    fun pack(header: VaultHeader, sealed: ByteArray): ByteArray =
        MAGIC + (header.toString() + "\n").toByteArray() + sealed

    fun unpack(b: ByteArray): Pair<VaultHeader, ByteArray> {
        if (b.size < MAGIC.size || !b.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw IllegalArgumentException("Not a SYED Cloud index")
        var nl = MAGIC.size
        while (nl < b.size && b[nl] != '\n'.code.toByte()) nl++
        val h = VaultHeader.parse(String(b, MAGIC.size, nl - MAGIC.size))
        return h to b.copyOfRange(nl + 1, b.size)
    }
}
